package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.config.RetuzikConfig;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.knowledge.ContentClassifier;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import com.retuzik.work.BlockBreaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Добування (етап 8): рубати дерева або добувати руду — за дорученням або самостійно, коли
 * навчився (Самостійність 2+) і має доречний інструмент. Правила гри дотримуються: руду, яку
 * інструмент не здобуде, не чіпає (і пояснює чому); руду поруч із лавою — оминає.
 * Дерево рубає знизу вгору, доки дістає; верхівку, до якої не дотягнутися, лишає.
 */
public class GatherActivity extends Activity {
    public enum Mode { WOOD, ORE, STONE }

    private final Mode mode;
    private final List<BlockPos> queue = new ArrayList<>();
    @Nullable
    private BlockPos stand;
    private int stuckTicks;
    private int done;
    private long cooldownUntil;
    private long noTargetUntil;
    private int idleTicks;
    /** Листя (чи трава/ліани), що заважає дістати колоду, — спершу прибрати його. */
    @Nullable
    private BlockPos clearing;
    private int deliverIn;
    /** Дерева, до яких не вдалося пробитися, — тимчасово не чіпати (інакше «застрягав» на одному). */
    private final java.util.Map<BlockPos, Long> skip = new java.util.HashMap<>();
    /** Пробивається крізь листя до стовбура (як гравець, що прорубує гущавину). */
    private boolean tunnel;
    private boolean tunnelApproached;
    private int approachTicks;
    private int tunnelSteps;
    private double tunnelBest;
    @Nullable
    private String lastCant;
    /** Для каменю: копає поруч із попереднім блоком, а не стрибає по всій місцевості. */
    @Nullable
    private BlockPos lastBroken;

    public GatherActivity(Mode mode) {
        super(switch (mode) { case WOOD -> "gather_wood"; case ORE -> "gather_ore"; case STONE -> "gather_stone"; },
                switch (mode) { case WOOD -> "рубає дерево"; case ORE -> "добуває руду"; case STONE -> "добуває камінь"; });
        this.mode = mode;
    }

    private Order order() {
        return switch (this.mode) { case WOOD -> Order.GATHER_WOOD; case ORE -> Order.GATHER_ORE; case STONE -> Order.GATHER_STONE; };
    }

    /** Чи блок — те, що він зараз добуває. */
    private boolean matches(Brain b, BlockState s) {
        return switch (this.mode) {
            case WOOD -> s.is(BlockTags.LOGS);
            case ORE -> s.is(Tags.Blocks.ORES);
            case STONE -> hasPick(b) ? isNaturalStone(s) : isSoil(s);
        };
    }

    private static boolean hasPick(Brain b) {
        return b.cat.inventory().canHarvest(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState())
                && b.cat.inventory().count(st -> st.getItem() instanceof PickaxeItem) > 0;
    }

    /** Природний камінь (не цегла й не те, що поставив гравець із бруківки). */
    public static boolean isNaturalStone(BlockState s) {
        return s.is(net.minecraft.world.level.block.Blocks.STONE) || s.is(net.minecraft.world.level.block.Blocks.DEEPSLATE)
                || s.is(net.minecraft.world.level.block.Blocks.GRANITE) || s.is(net.minecraft.world.level.block.Blocks.DIORITE)
                || s.is(net.minecraft.world.level.block.Blocks.ANDESITE) || s.is(net.minecraft.world.level.block.Blocks.TUFF)
                || s.is(net.minecraft.world.level.block.Blocks.CALCITE) || s.is(net.minecraft.world.level.block.Blocks.SANDSTONE)
                || s.is(net.minecraft.world.level.block.Blocks.NETHERRACK) || s.is(net.minecraft.world.level.block.Blocks.BLACKSTONE)
                || s.is(net.minecraft.world.level.block.Blocks.BASALT) || s.is(net.minecraft.world.level.block.Blocks.END_STONE);
    }

    /** Земля, пісок, гравій, глина — це можна копати й лапами. */
    public static boolean isSoil(BlockState s) {
        return s.is(net.minecraft.world.level.block.Blocks.DIRT) || s.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT)
                || s.is(net.minecraft.world.level.block.Blocks.SAND) || s.is(net.minecraft.world.level.block.Blocks.RED_SAND)
                || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.CLAY)
                || s.is(net.minecraft.world.level.block.Blocks.SOUL_SAND) || s.is(net.minecraft.world.level.block.Blocks.SOUL_SOIL);
    }

    @Override
    public float score(Brain b) {
        if (!b.cat.settings().blocks()) return 0;
        long now = b.cat.level().getGameTime();
        if (now < this.noTargetUntil) return 0;
        if (b.cat.inventory().isFull()) return 0;
        if (b.order().is(this.order())) return b.perception.threat > 0.5f ? 0.3f : 0.85f;
        if (!b.order().is(Order.FREE) || now < this.cooldownUntil) return 0;
        if (this.mode == Mode.STONE) return 0; // камінь — лише за дорученням (чи для будівництва)
        // самостійно — лише навчений, спокійний, бадьорий і з інструментом
        if (!b.cat.settings().autonomous()) return 0;
        if (b.cat.skills().level(Skill.INDEPENDENCE) < 2 || b.personality().independence < 0.45f) return 0;
        if (b.needs().fatigue > 0.5f || b.needs().hunger > 0.6f || b.perception.threat > 0.05f) return 0;
        // «Довірений» (Самостійність 6) працює й далеко від тебе
        double far = com.retuzik.skill.SkillEffects.has(b.cat, Skill.INDEPENDENCE, "trusted") ? 40 : 20;
        if (b.perception.player == null || b.perception.playerDist > far) return 0;
        boolean tool = this.mode == Mode.WOOD
                ? b.cat.inventory().count(s -> s.getItem() instanceof AxeItem) > 0
                : b.cat.inventory().count(s -> s.getItem() instanceof PickaxeItem) > 0 && b.cat.skills().level(Skill.GATHERING) >= 1;
        if (!tool) return 0;
        return 0.3f + 0.1f * b.personality().independence;
    }

    @Override
    public void start(Brain b) {
        this.queue.clear();
        this.stand = null;
        this.done = 0;
        this.stuckTicks = 0;
        this.idleTicks = 0;
        this.tunnel = false;
        this.lastBroken = null;
        long now0 = b.cat.level().getGameTime();
        this.skip.values().removeIf(t -> t < now0);
        if (!this.findTarget(b)) {
            if (b.order().is(this.order())) {
                if (this.lastCant != null) {
                    // є що, але не можна (лава, інструмент, навичка) — уже пояснив
                    this.noTargetUntil = now0 + 600;
                    b.cat.clearOrder();
                } else {
                    // поруч немає — піде пошукати (SearchActivity), а за кілька секунд спробує знову
                    this.noTargetUntil = now0 + 140;
                    b.cat.speaker().say(Speaker.Priority.NORMAL, switch (this.mode) {
                        case WOOD -> "gather.no_trees"; case ORE -> "gather.no_ore"; case STONE -> "gather.no_stone"; });
                }
            } else {
                this.noTargetUntil = now0 + 600;
            }
        } else if (b.order().is(this.order())) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, switch (this.mode) {
                case WOOD -> "gather.wood.start"; case ORE -> "gather.ore.start";
                case STONE -> hasPick(b) ? "gather.stone.start" : "gather.soil.start"; });
        }
    }

    /** Основа дерева, яке рубає зараз (щоб дорубати й верх, коли низ уже зрубано). */
    @Nullable
    private BlockPos treeBase;

    // ------------------------------------------------------------ пошук цілі
    private boolean findTarget(Brain b) {
        Level level = b.cat.level();
        BlockPos c = b.cat.blockPosition();
        if (this.mode == Mode.WOOD && this.treeBase != null && !this.skip.containsKey(this.treeBase)) {
            // недорубане дерево: колоди над пеньком, що лишилися в кроні
            for (int dy = 0; dy <= 12; dy++) {
                BlockPos q = this.treeBase.above(dy);
                if (level.getBlockState(q).is(BlockTags.LOGS)) {
                    List<BlockPos> rest = this.treeLogs(level, q);
                    if (!this.canClimbTree(b)) {
                        int top = this.treeBase.getY() + 5;
                        rest = new ArrayList<>(rest.stream().filter(p -> p.getY() <= top).toList());
                    }
                    if (!rest.isEmpty()) {
                        this.queue.addAll(rest);
                        return true;
                    }
                    break;
                }
            }
            this.treeBase = null;
        }
        int r = 12 + b.cat.skills().level(Skill.EXPLORATION);
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        String reasonCant = null;
        BlockState cantState = null;
        boolean pick = hasPick(b);
        BlockPos from = this.mode == Mode.STONE && this.lastBroken != null ? this.lastBroken : c;
        if (this.mode == Mode.STONE) r = 10;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -4; dy <= 6; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    BlockState s = level.getBlockState(m);
                    if (this.mode == Mode.STONE) {
                        if (!(pick ? isNaturalStone(s) : isSoil(s)) || !exposed(level, m)) continue;
                        if (!this.okToDig(b, m)) continue;
                        if (lavaNear(level, m)) continue;
                        double d = m.distSqr(from) + 0.3 * m.distSqr(c);
                        if (d < bd) {
                            bd = d;
                            best = m.immutable();
                        }
                        continue;
                    }
                    if (this.mode == Mode.WOOD) {
                        if (!s.is(BlockTags.LOGS) || !this.isTreeBase(level, m)) continue;
                        if (this.skip.containsKey(m)) continue;
                        // дерево біля лави — ні; над водою — лише якщо не боїться води (або не дуже обережний)
                        if (lavaNear(level, m)) {
                            reasonCant = "lava";
                            cantState = s;
                            continue;
                        }
                        if (waterAround(level, m) && b.cat.skills().level(Skill.SWIMMING) < 1 && b.personality().caution > 0.5f) {
                            reasonCant = "water";
                            cantState = s;
                            continue;
                        }
                    } else {
                        if (!s.is(Tags.Blocks.ORES) || !exposed(level, m)) continue;
                        String why = this.whyCantMine(b, s);
                        if (why != null) {
                            reasonCant = why;
                            cantState = s;
                            continue;
                        }
                        if (lavaNear(level, m)) {
                            reasonCant = "lava";
                            cantState = s;
                            continue;
                        }
                    }
                    double d = m.distSqr(c);
                    if (d < bd) {
                        bd = d;
                        best = m.immutable();
                    }
                }
            }
        }
        this.lastCant = best == null && b.order().is(this.order()) ? reasonCant : null;
        if (best == null) {
            if ("tool".equals(reasonCant) && !b.cat.knowledge().knows("mech:tool_tiers", KnowledgeLevel.SURFACE)) {
                // спробував — не піддається: висновок про інструменти
                b.cat.knowledge().raise("mech:tool_tiers", KnowledgeLevel.SURFACE);
                b.cat.speaker().say(Speaker.Priority.URGENT, "learn.tool_tiers");
                return false;
            }
            if (reasonCant != null && cantState != null && b.order().is(this.order())) {
                SpeechArgs a = SpeechArgs.of("block", cantState.getBlock().getName());
                b.cat.speaker().say(Speaker.Priority.URGENT, a, "gather.cant." + reasonCant, "gather.cant");
            }
            return false;
        }
        if (this.mode == Mode.WOOD) {
            this.treeBase = best;
            this.tunnel = false;
            this.tunnelSteps = 0;
            this.tunnelBest = Double.MAX_VALUE;
            List<BlockPos> logs = this.treeLogs(level, best);
            // без «Цілого дерева» (Добування 4) і без «Підставки» (Будівництво 1) — лише те, до чого
            // дотягнеться з землі (стоячи на місці зрубаного стовбура — колоди до ~6 блоків заввишки)
            if (!this.canClimbTree(b)) {
                int top = best.getY() + 5;
                logs = new ArrayList<>(logs.stream().filter(p -> p.getY() <= top).toList());
            }
            this.queue.addAll(logs);
        }
        else this.queue.add(best);
        return !this.queue.isEmpty();
    }

    /**
     * Чи можна тут копати: не біля дому (там твої споруди), не під собою чи тобою, і не так,
     * щоб на голову обвалився пісок.
     */
    private boolean okToDig(Brain b, BlockPos p) {
        if (b.cat.places().isNear(Places.Kind.HOME, b.cat.level().dimension(), p, 16)) return false;
        if (p.equals(b.cat.blockPosition().below())) return false;
        var pl = b.perception.player;
        if (pl != null && (p.equals(pl.blockPosition().below()) || p.equals(pl.blockPosition()))) return false;
        BlockState above = b.cat.level().getBlockState(p.above());
        if (above.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) return false;
        // не руйнувати те, що схоже на будівлю: поруч дошки, цегла, скло, двері
        for (Direction d : Direction.values()) {
            BlockState n = b.cat.level().getBlockState(p.relative(d));
            if (n.is(BlockTags.PLANKS) || n.is(BlockTags.DOORS) || n.is(net.minecraft.world.level.block.Blocks.GLASS)
                    || n.is(BlockTags.STONE_BRICKS) || n.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)
                    || n.is(BlockTags.BEDS) || n.is(net.minecraft.world.level.block.Blocks.TORCH)) return false;
        }
        return true;
    }

    /** Колода, що стоїть на землі (основа дерева), а не частина будинку. */
    private boolean isTreeBase(Level level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        if (!(below.is(BlockTags.DIRT) || below.is(net.minecraft.world.level.block.Blocks.MUD))) return false;
        // над колодою мають бути колоди й листя (дерево), а не дошки
        for (int i = 1; i <= 10; i++) {
            BlockPos q = pos.above(i);
            BlockState s = level.getBlockState(q);
            if (s.is(BlockTags.LEAVES)) return true;
            if (!s.is(BlockTags.LOGS)) return false;
            // листя довкола стовбура — теж дерево (крона обступає колоди)
            for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(q.relative(d)).is(BlockTags.LEAVES)) return true;
        }
        return false;
    }

    private List<BlockPos> treeLogs(Level level, BlockPos base) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(base);
        seen.add(base);
        List<BlockPos> out = new ArrayList<>();
        while (!q.isEmpty() && out.size() < 48) {
            BlockPos p = q.poll();
            out.add(p);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos n = p.offset(dx, dy, dz);
                        if (seen.contains(n) || Math.abs(n.getX() - base.getX()) > 4 || Math.abs(n.getZ() - base.getZ()) > 4) continue;
                        if (level.getBlockState(n).is(BlockTags.LOGS)) {
                            seen.add(n);
                            q.add(n);
                        }
                    }
                }
            }
        }
        out.sort(Comparator.comparingInt(BlockPos::getY));
        return out;
    }

    private static boolean exposed(Level level, BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockState n = level.getBlockState(p.relative(d));
            if (n.isAir() || !n.isSolidRender(level, p.relative(d))) return true;
        }
        return false;
    }

    /** Дерево серед води (острівець, берег): з трьох-чотирьох боків вода. */
    private static boolean waterAround(Level level, BlockPos p) {
        int n = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getFluidState(p.relative(d)).is(net.minecraft.tags.FluidTags.WATER)
                    || level.getFluidState(p.relative(d).below()).is(net.minecraft.tags.FluidTags.WATER)) n++;
        }
        return n >= 3;
    }

    private static boolean lavaNear(Level level, BlockPos p) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -1, -2), p.offset(2, 2, 2))) {
            if (level.getFluidState(q).is(Fluids.LAVA) || level.getFluidState(q).is(Fluids.FLOWING_LAVA)) return true;
        }
        return false;
    }

    /** Чому не може добути цю руду (null — може). Тут живуть правила навички й інструментів. */
    @Nullable
    private String whyCantMine(Brain b, BlockState s) {
        int lvl = b.cat.skills().level(Skill.GATHERING);
        int need = oreSkill(s);
        if (lvl < need) return "skill";
        // руду, яку інструмент не здобуде, не чіпаємо — вона б просто зникла
        if (!b.cat.inventory().canHarvest(s)) return "tool";
        return null;
    }

    public static int oreSkill(BlockState s) {
        if (s.is(Tags.Blocks.ORES_COAL) || s.is(Tags.Blocks.ORES_COPPER) || s.is(Tags.Blocks.ORES_QUARTZ)) return 1;
        if (s.is(Tags.Blocks.ORES_IRON) || s.is(Tags.Blocks.ORES_LAPIS)) return 3;
        if (s.is(Tags.Blocks.ORES_GOLD) || s.is(Tags.Blocks.ORES_REDSTONE) || s.is(Tags.Blocks.ORES_DIAMOND)) return 5;
        if (s.is(Tags.Blocks.ORES_EMERALD) || s.is(Tags.Blocks.ORES_NETHERITE_SCRAP)) return 7;
        return 4;
    }

    // ------------------------------------------------------------ робота
    @Override
    public boolean tick(Brain b) {
        if (b.order().is(this.order()) && b.order().expired(b.cat.level().getGameTime())) {
            if (this.backToBuild(b)) return false;
            this.sayDone(b);
            b.cat.clearOrder();
            return false;
        }
        if (b.cat.inventory().isFull()) {
            if (this.backToBuild(b)) return false;
            b.cat.speaker().say(Speaker.Priority.NORMAL, "inv.full");
            if (b.order().is(this.order())) b.cat.clearOrder();
            return false;
        }
        BlockBreaker br = b.cat.breaker();
        var job = b.cat.buildJob();
        boolean forBuild = this.mode == Mode.STONE && job != null && job.gatheringMaterials;
        if (forBuild && b.cat.inventory().countBuildBlocks() >= Math.min(job.remaining(b.cat.level()).size(), 20)) {
            // назбирав на будову — повертаємося будувати
            job.gatheringMaterials = false;
            b.order().set(BuildActivity.orderFor(job.kind), b.order().issuer, b.cat.level().getGameTime(), null);
            b.cat.speaker().say(Speaker.Priority.NORMAL, "build.resume");
            return false;
        }
        if (b.order().is(this.order()) && !forBuild && --this.deliverIn <= 0) {
            this.deliverIn = 30;
            b.cat.deliverToIssuer(this::wanted);
        }
        if (br.target() != null && this.clearing != null && br.target().equals(this.clearing)) {
            BlockBreaker.Result res = br.tick();
            if (res == BlockBreaker.Result.WORKING) return true;
            this.clearing = null;
            this.stand = null;
            return true;
        }
        if (br.target() != null) {
            BlockBreaker.Result res = br.tick();
            if (res == BlockBreaker.Result.WORKING) return true;
            BlockPos t = this.queue.isEmpty() ? null : this.queue.get(0);
            if (res == BlockBreaker.Result.DONE && t != null) this.onBroken(b, t, br.lastDropped);
            if (!this.queue.isEmpty()) this.queue.remove(0);
            this.stand = null;
            return true;
        }
        if (this.queue.isEmpty() && !this.pillar.isEmpty()) return this.descend(b);
        if (this.queue.isEmpty()) {
            if (this.done > 0 && this.mode == Mode.WOOD) {
                b.cat.memory().record(MemoryEvent.CHOPPED_TREE, "", b.cat.level().getGameTime());
            }
            // ще одне дерево/руда, якщо це доручення
            if (b.order().is(this.order()) && this.findTarget(b)) return true;
            if (b.order().is(this.order())) {
                if (this.backToBuild(b)) return false;
                this.sayDone(b);
                b.cat.clearOrder();
            } else {
                this.cooldownUntil = b.cat.level().getGameTime() + 2400;
            }
            return false;
        }
        BlockPos target = this.queue.get(0);
        Level level = b.cat.level();
        BlockState st = level.getBlockState(target);
        if (st.isAir() || !this.matches(b, st)) {
            this.queue.remove(0);
            return true;
        }
        double reach = b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(target));
        // дійшов до місця — дотягнеться й трохи далі (лапа сягає ~4.8)
        if (reach <= 4.4 || (this.stand != null && b.cat.movement().hasArrived() && reach <= 4.75)) {
            b.cat.movement().stop();
            // між ним і колодою листя? — спершу прорубати його (як гравець)
            BlockPos block = this.obstruction(b, target);
            if (block != null) {
                this.clearing = block.immutable();
                br.start(block);
                return true;
            }
            this.equipTool(b, st);
            br.start(target);
            return true;
        }
        if (this.tunnel) return this.tunnelStep(b, target);
        // колода високо в кроні, а він стоїть у стовбурі — підставити під себе блок і піднятися
        if (this.mode == Mode.WOOD && this.canClimbTree(b) && this.pillar.size() < 8
                && Math.hypot(target.getX() + 0.5 - b.cat.getX(), target.getZ() + 0.5 - b.cat.getZ()) < 0.8
                && target.getY() - b.cat.getBlockY() >= 4 && b.cat.inventory().buildBlockSlot() >= 0) {
            return this.pillarStep(b);
        }
        if (this.stand == null) {
            this.stand = this.findStand(b, target);
            if (this.stand == null && this.mode == Mode.WOOD) {
                // дерево в гущавині: підійти якомога ближче й прорубуватися крізь листя
                double hd = Math.sqrt(b.cat.blockPosition().distSqr(new BlockPos(target.getX(), b.cat.getBlockY(), target.getZ())));
                if (hd < 24) {
                    this.tunnel = true;
                    this.tunnelApproached = false;
                    this.tunnelSteps = 0;
                    this.tunnelBest = Double.MAX_VALUE;
                    this.stuckTicks = 0;
                    return true;
                }
            }
            if (this.stand == null) {
                // не дістати (верхівка дерева) — пропускаємо
                if (this.done == 0) b.cat.failReason(this.mode == Mode.WOOD ? "tree_unreachable" : "ore_unreachable",
                        SpeechArgs.of("block", st.getBlock().getName()));
                if (this.mode == Mode.WOOD && this.done == 0) this.skipTree(b, target);
                this.queue.remove(0);
                if (this.mode == Mode.WOOD && this.done > 0 && this.queue.stream().allMatch(p -> p.getY() > target.getY() - 1)) {
                    b.cat.speaker().say(Speaker.Priority.CHATTER, "gather.cant_reach_top");
                    this.queue.clear();
                }
                return true;
            }
            b.cat.movement().moveTo(this.stand, b.speed(1.0), 0.3);
            this.stuckTicks = 0;
        } else if (b.cat.movement().hasArrived() && this.stuckTicks > 20 && this.mode == Mode.WOOD) {
            // дійшов, а не дістає — пробиратися ближче напряму (крізь листя)
            this.tunnel = true;
                    this.tunnelApproached = false;
            this.tunnelSteps = 0;
            this.tunnelBest = Double.MAX_VALUE;
            this.stuckTicks = 0;
            return true;
        }
        if (++this.stuckTicks > 200) {
            // підійти не вдається: спершу спробувати прорубатися крізь листя, інакше — пояснити й узяти інше
            BlockPos block = this.obstruction(b, target);
            if (block != null && b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(block)) <= 4.4) {
                this.clearing = block.immutable();
                br.start(block);
                this.stuckTicks = 120;
                return true;
            }
            if (this.mode == Mode.WOOD) {
                this.tunnel = true;
                    this.tunnelApproached = false;
                this.tunnelSteps = 0;
                this.tunnelBest = Double.MAX_VALUE;
                this.stuckTicks = 0;
                return true;
            }
            b.cat.failReason(this.mode == Mode.ORE ? "ore_unreachable" : "block_unreachable", SpeechArgs.of("block", st.getBlock().getName()));
            this.queue.remove(0);
            this.stand = null;
        }
        return true;
    }

    /** Готово: якщо віддавати одразу не треба — сказати, що все в рюкзаку. */
    private void sayDone(Brain b) {
        int n = b.cat.inventory().count(this::wanted);
        if (!b.cat.settings().giveLoot && n > 0) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, new SpeechArgs().count(n), "gather.done.kept");
        } else {
            b.cat.speaker().say(Speaker.Priority.NORMAL, "gather.done");
        }
    }

    /** Для автотестів: стан роботи. */
    public String debug(Brain b) {
        return "черга " + this.queue + ", тунель " + this.tunnel + "/" + this.tunnelSteps + ", стати " + this.stand + ", прорубує " + this.clearing
                + ", ламає " + b.cat.breaker().target() + ", кіт " + b.cat.blockPosition() + ", зроблено " + this.done + ", застряг " + this.stuckTicks;
    }

    /** Чи вміє залізти вище (підставляючи блоки) — «Ціле дерево» або «Підставка». */
    private boolean canClimbTree(Brain b) {
        return com.retuzik.skill.SkillEffects.has(b.cat, Skill.GATHERING, "whole_tree") || b.cat.skills().level(Skill.BUILDING) >= 1;
    }

    /** Блоки, які він підставив під себе в стовбурі (потім розбере, спускаючись). */
    private final List<BlockPos> pillar = new ArrayList<>();
    private boolean pillarJump;
    private int jumpFromY;

    /** Стрибнути й підставити під себе блок (як гравець, що «стовпиться»). */
    private boolean pillarStep(Brain b) {
        Level level = b.cat.level();
        b.cat.movement().stop();
        b.cat.getNavigation().stop();
        if (b.cat.onGround() && !this.pillarJump) {
            BlockPos head = b.cat.blockPosition().above(2);
            if (soft(level, head)) {
                // над головою листя — спершу прибрати
                this.clearing = head.immutable();
                b.cat.breaker().start(head);
                return true;
            }
            if (!level.getBlockState(head).isAir()) {
                // впирається — далі не вийде
                this.queue.clear();
                return true;
            }
            this.jumpFromY = b.cat.getBlockY();
            this.pillarJump = true;
            b.cat.hop();
            return true;
        }
        if (this.pillarJump && b.cat.getY() >= this.jumpFromY + 1.0) {
            BlockPos at = new BlockPos(b.cat.getBlockX(), this.jumpFromY, b.cat.getBlockZ());
            int slot = b.cat.inventory().buildBlockSlot();
            if (slot >= 0 && b.cat.inventory().storage.getItem(slot).getItem() instanceof net.minecraft.world.item.BlockItem bi
                    && b.cat.placeBlock(at, bi.getBlock().defaultBlockState(), slot)) {
                this.pillar.add(at);
                b.cat.gainXp(Skill.BUILDING, 1);
            }
            this.pillarJump = false;
            return true;
        }
        if (this.pillarJump && b.cat.onGround() && b.cat.getY() < this.jumpFromY + 0.5) this.pillarJump = false;
        return true;
    }

    /** Дерево зрубано — спуститися, розбираючи свій «стовпчик». */
    private boolean descend(Brain b) {
        BlockBreaker br = b.cat.breaker();
        BlockPos top = this.pillar.get(this.pillar.size() - 1);
        if (b.cat.level().getBlockState(top).isAir()) {
            this.pillar.remove(this.pillar.size() - 1);
            return true;
        }
        if (b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(top)) > 4.4) {
            this.pillar.clear(); // відійшов — хай стоїть
            return true;
        }
        if (br.target() == null) br.start(top);
        if (br.tick() != BlockBreaker.Result.WORKING) this.pillar.remove(this.pillar.size() - 1);
        return true;
    }

    /** Добував камінь для будови — повернутися будувати з тим, що є. */
    private boolean backToBuild(Brain b) {
        var job = b.cat.buildJob();
        if (this.mode != Mode.STONE || job == null || !job.gatheringMaterials) return false;
        job.gatheringMaterials = false;
        if (b.cat.inventory().buildBlockSlot() < 0) {
            b.cat.setBuildJob(null);
            b.cat.speaker().say(Speaker.Priority.URGENT, "build.no_materials");
            b.cat.clearOrder();
            return true;
        }
        b.order().set(BuildActivity.orderFor(job.kind), b.order().issuer, b.cat.level().getGameTime(), null);
        b.cat.speaker().say(Speaker.Priority.NORMAL, "build.resume");
        return true;
    }

    private void skipTree(Brain b, BlockPos log) {
        // основа дерева — найнижча колода в черзі або сама ця
        BlockPos base = log;
        for (BlockPos q : this.queue) if (q.getY() < base.getY()) base = q;
        this.skip.put(base.immutable(), b.cat.level().getGameTime() + 6000);
        if (this.treeBase != null) this.skip.put(this.treeBase, b.cat.level().getGameTime() + 6000);
        this.skip.put(log.immutable(), b.cat.level().getGameTime() + 6000);
    }

    /** «Мʼякий» блок, який можна прорубати руками: листя, ліани, кущі, трава. */
    private static boolean soft(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir()) return false;
        return (s.is(BlockTags.LEAVES) || s.canBeReplaced() || s.is(net.minecraft.world.level.block.Blocks.VINE)
                || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(net.minecraft.world.level.block.Blocks.BAMBOO)
                || s.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH) || s.is(net.minecraft.world.level.block.Blocks.COCOA))
                && s.getDestroySpeed(level, p) >= 0 && s.getFluidState().isEmpty();
    }

    private static boolean passable(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty() && !s.is(BlockTags.LEAVES);
    }

    /**
     * Крок «прорубування» до стовбура: якщо попереду (на рівні ніг чи голови) листя — рубає його,
     * інакше робить крок уперед; уступ — запригує. Здається лише тоді, коли попереду камінь чи
     * вода, а довкола не обійти, або коли за 40 кроків так і не наблизився.
     */
    private boolean tunnelStep(Brain b, BlockPos target) {
        Level level = b.cat.level();
        BlockBreaker br = b.cat.breaker();
        // з того місця, де стоїть, уже дістає? (перевірка нагорі tick-у)
        double hd = Math.hypot(target.getX() + 0.5 - b.cat.getX(), target.getZ() + 0.5 - b.cat.getZ());
        if (hd < this.tunnelBest - 0.3) {
            this.tunnelBest = hd;
            this.stuckTicks = 0;
        }
        if (++this.stuckTicks > 160 || this.tunnelSteps > 60) {
            this.tunnel = false;
            b.cat.failReason("tree_unreachable", SpeechArgs.of("block", level.getBlockState(target).getBlock().getName()));
            this.skipTree(b, target);
            this.queue.clear();
            return true;
        }
        // спершу — звичайним шляхом якомога ближче, а далі вже крок за кроком крізь листя
        if (this.tunnelSteps == 0 && !this.tunnelApproached && hd > 3) {
            this.tunnelApproached = true;
            this.approachTicks = 0;
            b.cat.movement().moveTo(target, b.speed(1.0), 2.5);
            return true;
        }
        if (b.cat.movement().hasTarget() && !b.cat.movement().hasArrived() && ++this.approachTicks < 200
                && (b.cat.getNavigation().isInProgress() || this.approachTicks < 15)) {
            this.stuckTicks = Math.min(this.stuckTicks, 100);
            return true;
        }
        b.cat.movement().stop();
        // лінія погляду до колоди перекрита листям? — рубати те, що ближче
        BlockPos see = this.obstruction(b, target);
        if (see != null && b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(see)) <= 4.4 && b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(target)) < 7) {
            this.clearing = see.immutable();
            br.start(see);
            this.tunnelSteps++;
            return true;
        }
        BlockPos feet = b.cat.blockPosition();
        double dx = target.getX() + 0.5 - b.cat.getX(), dz = target.getZ() + 0.5 - b.cat.getZ();
        Direction main = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        Direction side = Math.abs(dx) > Math.abs(dz) ? (dz > 0 ? Direction.SOUTH : Direction.NORTH) : (dx > 0 ? Direction.EAST : Direction.WEST);
        for (Direction d : new Direction[]{main, side, side.getOpposite()}) {
            BlockPos f = feet.relative(d);
            // уступ на блок угору — тоді перевіряємо на рівень вище
            boolean step = !passable(level, f) && !soft(level, f) && !level.getBlockState(f).is(BlockTags.LOGS)
                    && (passable(level, f.above()) || soft(level, f.above()));
            BlockPos at = step ? f.above() : f;
            for (BlockPos q : new BlockPos[]{at, at.above()}) {
                if (soft(level, q)) {
                    this.clearing = q.immutable();
                    br.start(q);
                    this.tunnelSteps++;
                    return true;
                }
            }
            if (level.getBlockState(at).is(BlockTags.LOGS) || level.getBlockState(at.above()).is(BlockTags.LOGS)) {
                // уперся в стовбур — значить, уже поруч: колоду рубатиме основна гілка
                this.tunnel = false;
                return true;
            }
            if (passable(level, at) && passable(level, at.above())) {
                if (step) b.cat.hop();
                b.cat.movement().moveTo(at, b.speed(0.9), 0.15);
                this.tunnelSteps++;
                return true;
            }
        }
        // з усіх боків тверде — не пробитися
        this.stuckTicks = 1000;
        return true;
    }

    /** Що з того, що він добуває, — «твоє» (віддає одразу). */
    private boolean wanted(net.minecraft.world.item.ItemStack s) {
        if (this.mode == Mode.WOOD) return s.is(net.minecraft.tags.ItemTags.LOGS);
        if (this.mode == Mode.STONE) return s.is(net.minecraft.tags.ItemTags.STONE_TOOL_MATERIALS) || s.is(Tags.Items.COBBLESTONES)
                || s.is(net.minecraft.world.item.Items.DIRT) || s.is(net.minecraft.world.item.Items.SAND) || s.is(net.minecraft.world.item.Items.RED_SAND)
                || s.is(net.minecraft.world.item.Items.GRAVEL) || s.is(net.minecraft.world.item.Items.FLINT) || s.is(net.minecraft.world.item.Items.CLAY_BALL)
                || s.is(net.minecraft.world.item.Items.GRANITE) || s.is(net.minecraft.world.item.Items.DIORITE) || s.is(net.minecraft.world.item.Items.ANDESITE)
                || s.is(net.minecraft.world.item.Items.TUFF) || s.is(net.minecraft.world.item.Items.CALCITE) || s.is(net.minecraft.world.item.Items.SANDSTONE)
                || s.is(net.minecraft.world.item.Items.NETHERRACK) || s.is(net.minecraft.world.item.Items.SOUL_SAND) || s.is(net.minecraft.world.item.Items.SOUL_SOIL);
        return s.is(Tags.Items.RAW_MATERIALS) || s.is(Tags.Items.GEMS) || s.is(Tags.Items.ORES) || s.is(Tags.Items.DUSTS)
                || s.is(net.minecraft.world.item.Items.COAL) || s.is(net.minecraft.world.item.Items.ANCIENT_DEBRIS)
                || s.is(net.minecraft.world.item.Items.QUARTZ) || s.is(net.minecraft.world.item.Items.LAPIS_LAZULI);
    }

    /**
     * Перший «мʼякий» блок (листя, ліани, трава) на лінії від очей до цілі — те, що треба прибрати,
     * щоб дістати. Камінь і інше тверде не чіпає.
     */
    @Nullable
    private BlockPos obstruction(Brain b, BlockPos target) {
        Level level = b.cat.level();
        Vec3 from = b.cat.getEyePosition();
        Vec3 to = Vec3.atCenterOf(target);
        var hit = level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, b.cat));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        BlockPos hp = hit.getBlockPos();
        if (hp.equals(target)) return null;
        BlockState hs = level.getBlockState(hp);
        boolean soft = hs.is(BlockTags.LEAVES) || hs.canBeReplaced() || hs.is(net.minecraft.world.level.block.Blocks.VINE)
                || hs.is(BlockTags.REPLACEABLE_BY_TREES);
        return soft && hs.getDestroySpeed(level, hp) >= 0 ? hp : null;
    }

    private void equipTool(Brain b, BlockState st) {
        int best = b.cat.inventory().bestToolFor(st);
        if (best >= 0) b.cat.inventory().equipFromStorage(best);
    }

    @Nullable
    private BlockPos findStand(Brain b, BlockPos target) {
        Level level = b.cat.level();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        // униз — до 6 блоків: стати можна й на місці вже зрубаного стовбура, під кроною
        for (BlockPos p : BlockPos.betweenClosed(target.offset(-3, -6, -3), target.offset(3, 1, 3))) {
            if (!level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()) continue;
            BlockState floor = level.getBlockState(p.below());
            if (floor.getCollisionShape(level, p.below()).isEmpty() || !level.getFluidState(p).isEmpty()) continue;
            Vec3 eye = new Vec3(p.getX() + 0.5, p.getY() + b.cat.getEyeHeight(), p.getZ() + 0.5);
            // із запасом: кіт рідко стає точно в центр блока
            if (eye.distanceTo(Vec3.atCenterOf(target)) > 3.8) continue;
            double d = p.distSqr(b.cat.blockPosition());
            if (d < bd) {
                bd = d;
                best = p.immutable();
            }
        }
        return best;
    }

    private void onBroken(Brain b, BlockPos pos, boolean dropped) {
        this.done++;
        var job = b.cat.buildJob();
        if (b.order().is(this.order()) && !(job != null && job.gatheringMaterials)) b.cat.deliverToIssuer(this::wanted);
        long now = b.cat.level().getGameTime();
        if (this.mode == Mode.STONE) {
            this.lastBroken = pos.immutable();
            b.cat.gainXp(Skill.GATHERING, 1);
            b.cat.gainXp(Skill.BUILDING, 0.5f);
        } else if (this.mode == Mode.WOOD) {
            b.cat.gainXp(Skill.GATHERING, 2);
        } else {
            b.cat.places().forget(Places.Kind.ORE, b.cat.level().dimension(), pos);
            if (dropped) {
                b.cat.gainXp(Skill.GATHERING, 5);
                if (b.cat.memory().record(MemoryEvent.MINED_ORE, String.valueOf(this.done), now, false) || this.done == 1) {
                    b.cat.speaker().say(Speaker.Priority.NORMAL, "gather.ore.got");
                }
            } else {
                // нічого не випало — висновок про інструменти
                KnowledgeLevel before = b.cat.knowledge().touch("mech:tool_tiers", Knowledge.Contact.USED, b.cat.learning());
                b.cat.speaker().say(Speaker.Priority.URGENT, before.atLeast(KnowledgeLevel.SURFACE) ? "gather.wrong_tool" : "learn.tool_tiers");
            }
        }
        if (b.order().is(this.order()) && b.cat.getRandom().nextInt(6) == 0) {
            b.cat.speaker().say(Speaker.Priority.CHATTER, "work.chatter");
        }
        if (b.cat.getRandom().nextInt(30) == 0) b.needs().fatigue = Math.min(1f, b.needs().fatigue + 0.02f);
    }

    @Override
    public void stop(Brain b) {
        b.cat.breaker().cancel();
        this.queue.clear();
        this.stand = null;
        this.clearing = null;
        this.tunnel = false;
    }
}
