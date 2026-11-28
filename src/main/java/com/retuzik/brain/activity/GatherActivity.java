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
    public enum Mode { WOOD, ORE }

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

    public GatherActivity(Mode mode) {
        super(mode == Mode.WOOD ? "gather_wood" : "gather_ore", mode == Mode.WOOD ? "рубає дерево" : "добуває руду");
        this.mode = mode;
    }

    private Order order() {
        return this.mode == Mode.WOOD ? Order.GATHER_WOOD : Order.GATHER_ORE;
    }

    @Override
    public float score(Brain b) {
        if (!b.cat.settings().blocks()) return 0;
        long now = b.cat.level().getGameTime();
        if (now < this.noTargetUntil) return 0;
        if (b.cat.inventory().isFull()) return 0;
        if (b.order().is(this.order())) return b.perception.threat > 0.5f ? 0.3f : 0.85f;
        if (!b.order().is(Order.FREE) || now < this.cooldownUntil) return 0;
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
        if (!this.findTarget(b)) {
            this.noTargetUntil = b.cat.level().getGameTime() + 600;
            if (b.order().is(this.order())) {
                b.cat.speaker().say(Speaker.Priority.URGENT, this.mode == Mode.WOOD ? "gather.no_trees" : "gather.no_ore");
                b.cat.clearOrder();
            }
        } else if (b.order().is(this.order())) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, this.mode == Mode.WOOD ? "gather.wood.start" : "gather.ore.start");
        }
    }

    // ------------------------------------------------------------ пошук цілі
    private boolean findTarget(Brain b) {
        Level level = b.cat.level();
        BlockPos c = b.cat.blockPosition();
        int r = 12 + b.cat.skills().level(Skill.EXPLORATION);
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        String reasonCant = null;
        BlockState cantState = null;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -4; dy <= 6; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    BlockState s = level.getBlockState(m);
                    if (this.mode == Mode.WOOD) {
                        if (!s.is(BlockTags.LOGS) || !this.isTreeBase(level, m)) continue;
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
            List<BlockPos> logs = this.treeLogs(level, best);
            // без «Цілого дерева» (Добування 4) — лише стовбур до висоти лап
            if (!com.retuzik.skill.SkillEffects.has(b.cat, Skill.GATHERING, "whole_tree") && logs.size() > 3) logs = logs.subList(0, 3);
            this.queue.addAll(logs);
        }
        else this.queue.add(best);
        return !this.queue.isEmpty();
    }

    /** Колода, що стоїть на землі (основа дерева), а не частина будинку. */
    private boolean isTreeBase(Level level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        if (!(below.is(BlockTags.DIRT) || below.is(net.minecraft.world.level.block.Blocks.MUD))) return false;
        // над колодою мають бути колоди й листя (дерево), а не дошки
        for (int i = 1; i <= 8; i++) {
            BlockState s = level.getBlockState(pos.above(i));
            if (s.is(BlockTags.LEAVES)) return true;
            if (!s.is(BlockTags.LOGS)) return false;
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
            b.cat.speaker().say(Speaker.Priority.NORMAL, "gather.done");
            b.cat.clearOrder();
            return false;
        }
        if (b.cat.inventory().isFull()) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, "inv.full");
            if (b.order().is(this.order())) b.cat.clearOrder();
            return false;
        }
        BlockBreaker br = b.cat.breaker();
        if (b.order().is(this.order()) && --this.deliverIn <= 0) {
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
        if (this.queue.isEmpty()) {
            if (this.done > 0 && this.mode == Mode.WOOD) {
                b.cat.memory().record(MemoryEvent.CHOPPED_TREE, "", b.cat.level().getGameTime());
            }
            // ще одне дерево/руда, якщо це доручення
            if (b.order().is(this.order()) && this.findTarget(b)) return true;
            if (b.order().is(this.order())) {
                b.cat.speaker().say(Speaker.Priority.NORMAL, "gather.done");
                b.cat.clearOrder();
            } else {
                this.cooldownUntil = b.cat.level().getGameTime() + 2400;
            }
            return false;
        }
        BlockPos target = this.queue.get(0);
        Level level = b.cat.level();
        BlockState st = level.getBlockState(target);
        if (st.isAir() || (this.mode == Mode.WOOD ? !st.is(BlockTags.LOGS) : !st.is(Tags.Blocks.ORES))) {
            this.queue.remove(0);
            return true;
        }
        double reach = b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(target));
        if (reach <= 4.4) {
            b.cat.movement().stop();
            // між ним і колодою листя? — спершу прорубати його (як гравець)
            BlockPos block = this.obstruction(b, target);
            if (block != null) {
                this.clearing = block;
                br.start(block);
                return true;
            }
            this.equipTool(b, st);
            br.start(target);
            return true;
        }
        if (this.stand == null) {
            this.stand = this.findStand(b, target);
            if (this.stand == null && this.mode == Mode.WOOD && reach < 9) {
                // дерево в гущавині: пробиратися крізь листя, що попереду
                BlockPos block = this.obstruction(b, target);
                if (block != null && b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(block)) <= 4.4) {
                    this.clearing = block;
                    br.start(block);
                    return true;
                }
            }
            if (this.stand == null) {
                // не дістати (верхівка дерева) — пропускаємо
                if (this.done == 0) b.cat.failReason(this.mode == Mode.WOOD ? "tree_unreachable" : "ore_unreachable",
                        SpeechArgs.of("block", st.getBlock().getName()));
                this.queue.remove(0);
                if (this.mode == Mode.WOOD && this.done > 0 && this.queue.stream().allMatch(p -> p.getY() > target.getY() - 1)) {
                    b.cat.speaker().say(Speaker.Priority.CHATTER, "gather.cant_reach_top");
                    this.queue.clear();
                }
                return true;
            }
            b.cat.movement().moveTo(this.stand, b.speed(1.0), 0.6);
            this.stuckTicks = 0;
        }
        if (++this.stuckTicks > 200) {
            // підійти не вдається: спершу спробувати прорубатися крізь листя, інакше — пояснити й узяти інше
            BlockPos block = this.obstruction(b, target);
            if (block != null && b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(block)) <= 4.4) {
                this.clearing = block;
                br.start(block);
                this.stuckTicks = 120;
                return true;
            }
            b.cat.failReason(this.mode == Mode.WOOD ? "tree_unreachable" : "ore_unreachable", SpeechArgs.of("block", st.getBlock().getName()));
            this.queue.remove(0);
            this.stand = null;
        }
        return true;
    }

    /** Що з того, що він добуває, — «твоє» (віддає одразу). */
    private boolean wanted(net.minecraft.world.item.ItemStack s) {
        if (this.mode == Mode.WOOD) return s.is(net.minecraft.tags.ItemTags.LOGS);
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
        for (BlockPos p : BlockPos.betweenClosed(target.offset(-3, -3, -3), target.offset(3, 1, 3))) {
            if (!level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()) continue;
            BlockState floor = level.getBlockState(p.below());
            if (floor.getCollisionShape(level, p.below()).isEmpty() || !level.getFluidState(p).isEmpty()) continue;
            Vec3 eye = new Vec3(p.getX() + 0.5, p.getY() + b.cat.getEyeHeight(), p.getZ() + 0.5);
            if (eye.distanceTo(Vec3.atCenterOf(target)) > 4.3) continue;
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
        if (b.order().is(this.order())) b.cat.deliverToIssuer(this::wanted);
        long now = b.cat.level().getGameTime();
        if (this.mode == Mode.WOOD) {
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
    }
}
