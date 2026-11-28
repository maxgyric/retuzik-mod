package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.hobby.Hobbies.Hobby;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import com.retuzik.work.BlockBreaker;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Прогулянка: Ретузік іде далеко сам (не на повідку від тебе), роздивляється нові місця, збирає
 * по дорозі цікаве (квіти, гриби, пірʼя, насіння — усе, що лежить чи росте), а тоді повертається
 * до тебе (або додому, якщо тебе немає) і віддає знахідки з розповіддю, де був і що бачив.
 * Буває за дорученням «Погуляй» (і вночі теж), а самостійний кіт іноді ходить гуляти й сам.
 * Поки гуляє далеко, його ділянка світу лишається «живою» (тимчасовий квиток завантаження).
 */
public class WalkActivity extends Activity {
    /** Квиток, що тримає ділянку з котом завантаженою, поки він гуляє (гасне сам за 5 с). */
    public static final TicketType<ChunkPos> WALK_TICKET = TicketType.create("retuzik_walk", Comparator.comparingLong(ChunkPos::toLong), 100);

    private enum Phase { OUT, BACK }

    private Phase phase = Phase.OUT;
    private long session = -1;
    private Vec3 origin = Vec3.ZERO;
    private double heading;
    private double maxDist;
    private long outUntil;
    private long backUntil;
    @Nullable
    private BlockPos waypoint;
    private int wpTicks;
    private int stuckLegs;
    private double lastLegDist;
    private final List<ItemStack> finds = new ArrayList<>();
    @Nullable
    private BlockPos pick;
    @Nullable
    private String newBiome;
    private long autoCooldownUntil;
    private boolean autonomous;
    private boolean active;
    @Nullable
    private ItemEntity groundItem;

    public WalkActivity() {
        super("walk", "гуляє сам по собі");
    }

    @Override
    public float score(Brain b) {
        if (b.order().is(Order.WALK)) return b.perception.threat > 0.4f ? 0.25f : 0.86f;
        if (!b.order().is(Order.FREE)) return 0;
        long now = b.cat.level().getGameTime();
        // самостійна прогулянка ще триває (перервалася на щось нагальне) — продовжити
        if (this.active && this.autonomous && now < this.backUntil + 600) return 0.5f;
        if (now < this.autoCooldownUntil || !b.cat.settings().autonomous()) return 0;
        if (b.cat.skills().level(Skill.INDEPENDENCE) < 2 || b.perception.night || b.perception.threat > 0.02f) return 0;
        if (b.needs().fatigue > 0.4f || b.needs().hunger > 0.5f || b.cat.inventory().isFull()) return 0;
        float love = b.cat.hobbies().love(Hobby.WALKS);
        return clamp01(0.18f + 0.3f * love + 0.1f * b.personality().independence);
    }

    @Override
    public void start(Brain b) {
        long now = b.cat.level().getGameTime();
        boolean ordered = b.order().is(Order.WALK);
        // перервався на щось нагальне (бій, їжа) — продовжуємо ту саму прогулянку
        if (this.active && (ordered ? this.session == b.order().since : this.autonomous)) return;
        this.active = true;
        this.session = ordered ? b.order().since : -1;
        this.autonomous = !ordered;
        this.phase = Phase.OUT;
        this.origin = b.cat.position();
        int exp = b.cat.skills().level(Skill.EXPLORATION);
        this.maxDist = ordered ? Math.min(160, 56 + 12 * exp) : Math.min(80, 28 + 6 * exp);
        this.outUntil = now + (ordered ? 3000 : 1400);
        this.backUntil = this.outUntil + 3600;
        this.heading = this.pickHeading(b);
        this.finds.clear();
        this.newBiome = null;
        this.waypoint = null;
        this.stuckLegs = 0;
        this.lastLegDist = 0;
        if (ordered) b.cat.speaker().say(Speaker.Priority.NORMAL, b.perception.night ? "walk.start_night" : null, "walk.start");
        else b.cat.speaker().say(Speaker.Priority.CHATTER, "walk.start_self");
    }

    /** Куди йти: подалі від дому й місць, де вже бував, з урахуванням того, що він хоче побачити. */
    private double pickHeading(Brain b) {
        var home = b.cat.places().home();
        double base = b.cat.getRandom().nextDouble() * Math.PI * 2;
        if (home != null && home.dimension().equals(b.cat.level().dimension())) {
            double away = Math.atan2(b.cat.getZ() - home.pos().getZ(), b.cat.getX() - home.pos().getX());
            if (b.cat.blockPosition().distSqr(home.pos()) > 9) base = away + (b.cat.getRandom().nextDouble() - 0.5) * 1.6;
        }
        return base;
    }

    @Override
    public boolean tick(Brain b) {
        long now = b.cat.level().getGameTime();
        boolean ordered = b.order().is(Order.WALK);
        if (!ordered && !this.autonomous) return false;
        if (!ordered && !b.order().is(Order.FREE)) return this.end(b, false);
        this.keepLoaded(b);
        // нове місце? (біом, якого ще не бачив)
        if (b.cat.tickCount % 40 == 0) {
            var biome = b.cat.level().getBiome(b.cat.blockPosition()).unwrapKey().map(k -> k.location().toString()).orElse(null);
            if (biome != null && this.newBiome == null && b.cat.memory().recentlyHappened(MemoryEvent.VISITED_BIOME, now, 200)) this.newBiome = biome;
        }
        // по дорозі — знахідки
        if (this.tickPick(b)) return true;
        if (this.phase == Phase.OUT) {
            double d = b.cat.position().distanceTo(this.origin);
            if (d >= this.maxDist || now > this.outUntil || this.finds.size() >= 8 || b.cat.inventory().isFull()) {
                this.phase = Phase.BACK;
                this.waypoint = null;
                b.cat.speaker().say(Speaker.Priority.CHATTER, "walk.turn_back");
            } else if (this.waypoint == null || --this.wpTicks <= 0 || b.cat.position().distanceTo(Vec3.atBottomCenterOf(this.waypoint)) < 3) {
                if (this.waypoint != null && d < this.lastLegDist + 4) {
                    // не просувається — інший напрям
                    this.heading += (b.cat.getRandom().nextBoolean() ? 1 : -1) * (0.8 + b.cat.getRandom().nextDouble() * 0.6);
                    if (++this.stuckLegs > 6) this.phase = Phase.BACK;
                }
                this.lastLegDist = d;
                double step = Math.min(this.maxDist, d + 18);
                double a = this.heading + (b.cat.getRandom().nextDouble() - 0.5) * 0.5;
                this.waypoint = this.ground(b, this.origin.x + Math.cos(a) * step, this.origin.z + Math.sin(a) * step);
                this.wpTicks = 260;
                b.cat.movement().moveTo(this.waypoint, b.speed(1.0), 2.0);
            }
            return true;
        }
        // повернення: до тебе (якщо ти в цьому світі), інакше додому, інакше туди, звідки вийшов
        Player p = this.whoToReturnTo(b);
        Vec3 target = p != null ? p.position() : this.homeOrOrigin(b);
        double dist = b.cat.position().distanceTo(target);
        if (dist < (p != null ? 4 : 3)) return this.end(b, true);
        if (now > this.backUntil && dist > 24) {
            // заблукав — «прибіг коротшою дорогою»
            b.cat.teleportTo(target.x + 1, target.y, target.z + 1);
            return this.end(b, true);
        }
        if (this.waypoint == null || --this.wpTicks <= 0 || b.cat.position().distanceTo(Vec3.atBottomCenterOf(this.waypoint)) < 3) {
            Vec3 dir = target.subtract(b.cat.position());
            double len = Math.min(20, dir.horizontalDistance());
            Vec3 h = new Vec3(dir.x, 0, dir.z).normalize();
            this.waypoint = len < 20 ? BlockPos.containing(target) : this.ground(b, b.cat.getX() + h.x * len, b.cat.getZ() + h.z * len);
            this.wpTicks = 260;
            b.cat.movement().moveTo(this.waypoint, b.speed(1.1), 1.5);
        }
        return true;
    }

    @Nullable
    private Player whoToReturnTo(Brain b) {
        if (b.order().issuer != null) {
            Player p = b.cat.level().getPlayerByUUID(b.order().issuer);
            if (p != null && p.isAlive()) return p;
        }
        Player near = b.cat.level().getNearestPlayer(b.cat, 256);
        return near != null && b.cat.mind().relationshipOrNull(near.getUUID()) != null ? near : null;
    }

    private Vec3 homeOrOrigin(Brain b) {
        var home = b.cat.places().home();
        if (home != null && home.dimension().equals(b.cat.level().dimension())) return Vec3.atBottomCenterOf(home.pos());
        return this.origin;
    }

    private BlockPos ground(Brain b, double x, double z) {
        return b.cat.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z));
    }

    private void keepLoaded(Brain b) {
        if (b.cat.tickCount % 40 != 0 || !(b.cat.level() instanceof ServerLevel sl)) return;
        ChunkPos cp = b.cat.chunkPosition();
        sl.getChunkSource().addRegionTicket(WALK_TICKET, cp, 2, cp);
    }

    /** Квіти, гриби, речі на землі — по дорозі. @return зайнятий збиранням */
    private boolean tickPick(Brain b) {
        BlockBreaker br = b.cat.breaker();
        if (br.target() != null) {
            BlockState was = b.cat.level().getBlockState(br.target());
            BlockBreaker.Result r = br.tick();
            if (r == BlockBreaker.Result.WORKING) return true;
            if (r == BlockBreaker.Result.DONE) this.noteFind(b, new ItemStack(was.getBlock().asItem()));
            this.pick = null;
            return true;
        }
        if (this.groundItem != null) {
            if (!this.groundItem.isAlive()) {
                if (!this.groundItem.getItem().isEmpty()) this.noteFind(b, this.groundItem.getItem().copy());
                this.groundItem = null;
                return true;
            }
            if (b.cat.distanceTo(this.groundItem) > 12) {
                this.groundItem = null;
                return false;
            }
            b.cat.movement().moveTo(this.groundItem.blockPosition(), b.speed(1.0), 0.3);
            return true;
        }
        if (this.pick != null) {
            BlockState s = b.cat.level().getBlockState(this.pick);
            if (!souvenir(s)) {
                this.pick = null;
                return false;
            }
            if (b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(this.pick)) <= 3.5) {
                b.cat.movement().stop();
                b.cat.crouchFor(12);
                br.start(this.pick);
            } else {
                b.cat.movement().moveTo(this.pick, b.speed(1.0), 1.2);
            }
            return true;
        }
        if (b.cat.tickCount % 20 != 0 || this.finds.size() >= 8 || b.cat.inventory().isFull()) return false;
        if (!b.cat.settings().blocks()) return false;
        // що росте поруч?
        BlockPos c = b.cat.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 2, 5))) {
            if (souvenir(b.cat.level().getBlockState(q)) && !b.cat.places().isNear(Places.Kind.HOME, b.cat.level().dimension(), q, 16)
                    && !HuntActivity.inPen(b, q) && b.cat.getRandom().nextInt(3) == 0) {
                this.pick = q.immutable();
                // повертаємо, щоб не було відкладено на наступний тік
                return true;
            }
        }
        for (ItemEntity ie : b.cat.level().getEntitiesOfClass(ItemEntity.class, b.cat.getBoundingBox().inflate(6, 2, 6), ItemEntity::isAlive)) {
            this.groundItem = ie;
            return true;
        }
        return false;
    }

    private static boolean souvenir(BlockState s) {
        return (s.is(BlockTags.SMALL_FLOWERS) && !s.is(Blocks.WITHER_ROSE)) || s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM)
                || s.is(Blocks.FERN) || s.is(Blocks.DEAD_BUSH) || s.is(Blocks.LILY_OF_THE_VALLEY) || s.is(Blocks.SEA_PICKLE);
    }

    private void noteFind(Brain b, ItemStack st) {
        if (st.isEmpty()) return;
        for (ItemStack f : this.finds) {
            if (ItemStack.isSameItemSameComponents(f, st)) {
                f.grow(st.getCount());
                return;
            }
        }
        this.finds.add(st.copy());
        if (this.finds.size() == 1 || b.cat.getRandom().nextInt(3) == 0) {
            b.cat.speaker().say(Speaker.Priority.CHATTER, SpeechArgs.of("item", st.getHoverName()), "walk.found");
        }
    }

    /** Кінець прогулянки: віддати знахідки й розповісти. */
    private boolean end(Brain b, boolean arrived) {
        long now = b.cat.level().getGameTime();
        Player p = arrived ? this.whoToReturnTo(b) : null;
        double walked = Math.max(this.maxDist * 0.5, b.cat.position().distanceTo(this.origin));
        b.cat.gainXp(Skill.EXPLORATION, (float) Math.min(25, walked / 6));
        b.cat.gainXp(Skill.INDEPENDENCE, 3);
        b.cat.hobbies().enjoyed(Hobby.WALKS, 0.04f);
        if (arrived) {
            // розповідь
            SpeechArgs a = new SpeechArgs();
            if (this.newBiome != null) {
                var rl = net.minecraft.resources.ResourceLocation.tryParse(this.newBiome);
                if (rl != null) a = a.with("biome", com.retuzik.knowledge.Names.biome(rl));
            }
            ItemStack best = this.finds.stream().max(Comparator.comparingInt(ItemStack::getCount)).orElse(ItemStack.EMPTY);
            if (!best.isEmpty()) a = a.with("item", best.getHoverName()).count(best.getCount());
            b.cat.speaker().say(Speaker.Priority.URGENT, a, this.newBiome != null ? "walk.back.biome" : null,
                    !best.isEmpty() ? "walk.back.found" : null, "walk.back");
            // знахідки — тобі (з рюкзака беремо саме те, що знайшов на прогулянці)
            if (p != null && p.distanceTo(b.cat) < 8) {
                int given = 0;
                var st = b.cat.inventory().storage;
                for (ItemStack f : this.finds) {
                    int need = f.getCount();
                    for (int i = 0; i < st.getContainerSize() && need > 0; i++) {
                        ItemStack s = st.getItem(i);
                        if (!ItemStack.isSameItemSameComponents(s, f)) continue;
                        // їжу й квіти для власних справ трохи лишає собі
                        int take = Math.min(need, s.getCount());
                        com.retuzik.skill.SkillEffects.throwTo(b.cat, p, s.split(take));
                        need -= take;
                        given += take;
                    }
                }
                if (given > 0) {
                    st.setChanged();
                    b.cat.mind().relationship(p).addAttachment(0.01f);
                }
            }
            b.cat.memory().record(MemoryEvent.EXPLORED, "walk", now, false);
        }
        this.finds.clear();
        this.active = false;
        this.autonomous = false;
        this.autoCooldownUntil = now + 9600 + b.cat.getRandom().nextInt(6000);
        if (b.order().is(Order.WALK)) b.cat.clearOrder();
        return false;
    }

    @Override
    public void stop(Brain b) {
        b.cat.breaker().cancel();
        this.pick = null;
        this.groundItem = null;
    }

    public boolean isOut() {
        return this.active;
    }
}
