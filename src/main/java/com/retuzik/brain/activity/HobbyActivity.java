package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.hobby.Hobbies.Hobby;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import com.retuzik.work.BlockBreaker;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Улюблені справи у вільний час (коли ти нічого не просиш): збирає квіти й гриби собі в рюкзак,
 * гріється на сонечку, «полює» на тварин без шкоди (підкрадається пригнувшись і стрибає), садить
 * зібрані квіти біля свого ліжка. Що обирає — залежить від його захоплень (hobby.Hobbies).
 */
public class HobbyActivity extends Activity {
    @Nullable
    private Hobby hobby;
    @Nullable
    private BlockPos spot;
    @Nullable
    private LivingEntity animal;
    private int timer;
    private int count;
    private int goal;
    private int phase;
    private int stuck;
    private long cooldownUntil;

    public HobbyActivity() {
        super("hobby", "займається улюбленою справою");
    }

    @Override
    public float score(Brain b) {
        if (!b.order().is(Order.FREE)) return 0;
        long now = b.cat.level().getGameTime();
        if (now < this.cooldownUntil || b.perception.threat > 0.05f) return 0;
        if (b.needs().fatigue > 0.65f || b.needs().hunger > 0.6f) return 0;
        // поруч із тобою (до ~32 блоків) або вдома, коли тебе немає
        var p = b.perception.player;
        boolean atHome = b.cat.places().isNear(Places.Kind.HOME, b.cat.level().dimension(), b.cat.blockPosition(), 32);
        if (p == null ? !atHome : b.perception.playerDist > 32) return 0;
        var top = b.cat.hobbies().favourites(1).get(0);
        return clamp01(0.36f + 0.2f * b.cat.hobbies().love(top) + 0.08f * b.personality().independence);
    }

    @Override
    public void start(Brain b) {
        this.hobby = null;
        this.spot = null;
        this.animal = null;
        this.count = 0;
        this.phase = 0;
        this.stuck = 0;
        // з того, що можливо зараз, — найулюбленіше (з дрібкою випадковості)
        List<Hobby> order = new ArrayList<>(List.of(Hobby.FLOWERS, Hobby.MUSHROOMS, Hobby.SUNBATHE, Hobby.STALK, Hobby.DECORATE));
        var rnd = b.cat.getRandom();
        order.sort((x, y) -> Float.compare(b.cat.hobbies().love(y) + rnd.nextFloat() * 0.35f, b.cat.hobbies().love(x) + rnd.nextFloat() * 0.35f));
        for (Hobby h : order) {
            if (this.prepare(b, h)) {
                this.hobby = h;
                b.cat.speaker().say(Speaker.Priority.CHATTER, "hobby." + h.key() + ".start", "hobby.start");
                return;
            }
        }
        this.cooldownUntil = b.cat.level().getGameTime() + 600;
    }

    private boolean prepare(Brain b, Hobby h) {
        Level level = b.cat.level();
        switch (h) {
            case FLOWERS, MUSHROOMS -> {
                if (b.cat.inventory().isFull() || !b.cat.settings().blocks()) return false;
                if (h == Hobby.FLOWERS && b.cat.inventory().count(s -> s.is(ItemTags.SMALL_FLOWERS)) >= 16) return false;
                this.spot = this.findPlant(b, h);
                this.goal = 2 + b.cat.getRandom().nextInt(4);
                this.timer = 1800;
                return this.spot != null;
            }
            case SUNBATHE -> {
                if (b.perception.night || b.perception.raining) return false;
                long t = level.getDayTime() % 24000;
                if (t > 11000) return false;
                this.spot = this.findSun(b);
                this.timer = 400 + b.cat.getRandom().nextInt(400);
                return this.spot != null;
            }
            case STALK -> {
                this.animal = this.findAnimal(b);
                this.goal = 2 + b.cat.getRandom().nextInt(2);
                this.timer = 1200;
                return this.animal != null;
            }
            case DECORATE -> {
                BlockPos bed = b.cat.catBed();
                if (bed == null || !b.cat.settings().blocks()) return false;
                if (b.cat.inventory().find(s -> s.is(ItemTags.SMALL_FLOWERS) && s.getItem() instanceof BlockItem) < 0) return false;
                this.spot = this.findBedSpot(b, bed);
                this.goal = 1 + b.cat.getRandom().nextInt(3);
                this.timer = 1200;
                return this.spot != null;
            }
            default -> {
                return false;
            }
        }
    }

    // ------------------------------------------------------------ пошук
    private static boolean isPlant(BlockState s, Hobby h) {
        if (h == Hobby.MUSHROOMS) return s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM);
        return s.is(BlockTags.SMALL_FLOWERS) && !s.is(Blocks.WITHER_ROSE);
    }

    @Nullable
    private BlockPos findPlant(Brain b, Hobby h) {
        Level level = b.cat.level();
        BlockPos c = b.cat.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-16, -4, -16), c.offset(16, 4, 16))) {
            if (!isPlant(level.getBlockState(p), h)) continue;
            // не твій сад: не біля дому, не за огорожею, не в горщику
            if (b.cat.places().isNear(Places.Kind.HOME, level.dimension(), p, 14) || HuntActivity.inPen(b, p)) continue;
            double d = p.distSqr(c);
            if (d < bd) {
                bd = d;
                best = p.immutable();
            }
        }
        return best;
    }

    @Nullable
    private BlockPos findSun(Brain b) {
        Level level = b.cat.level();
        BlockPos c = b.cat.blockPosition();
        for (int i = 0; i < 24; i++) {
            BlockPos p = c.offset(b.cat.getRandom().nextInt(13) - 6, 0, b.cat.getRandom().nextInt(13) - 6);
            p = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            if (Math.abs(p.getY() - c.getY()) > 3 || !level.canSeeSky(p) || !level.getFluidState(p).isEmpty()) continue;
            BlockState below = level.getBlockState(p.below());
            if (below.is(BlockTags.DIRT) || below.is(BlockTags.SAND) || below.is(BlockTags.LOGS) || below.is(BlockTags.PLANKS)) return p.immutable();
        }
        return level.canSeeSky(c) ? c : null;
    }

    @Nullable
    private LivingEntity findAnimal(Brain b) {
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (Animal a : b.cat.level().getEntitiesOfClass(Animal.class, b.cat.getBoundingBox().inflate(14, 4, 14),
                a -> a.isAlive() && !(a instanceof net.minecraft.world.entity.animal.Wolf) && !a.isInWater())) {
            double d = b.cat.distanceToSqr(a);
            if (d < bd) {
                bd = d;
                best = a;
            }
        }
        return best;
    }

    /** Місце для квітки біля ліжка: трава/земля, 2–3 блоки від ліжка, не перед входом у навіс. */
    @Nullable
    private BlockPos findBedSpot(Brain b, BlockPos bed) {
        Level level = b.cat.level();
        int flowers = 0;
        List<BlockPos> free = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-3, -1, -3), bed.offset(3, 1, 3))) {
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.FLOWERS)) {
                flowers++;
                continue;
            }
            int dx = Math.abs(p.getX() - bed.getX()), dz = Math.abs(p.getZ() - bed.getZ());
            if (Math.max(dx, dz) < 2) continue;
            if (!s.isAir() && !s.canBeReplaced()) continue;
            BlockState below = level.getBlockState(p.below());
            if (!(below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT) || below.is(Blocks.PODZOL) || below.is(Blocks.COARSE_DIRT))) continue;
            if (!level.getFluidState(p).isEmpty()) continue;
            free.add(p.immutable());
        }
        if (flowers >= 10 || free.isEmpty()) return null;
        return free.get(b.cat.getRandom().nextInt(free.size()));
    }

    // ------------------------------------------------------------ справа
    @Override
    public boolean tick(Brain b) {
        if (this.hobby == null || --this.timer <= 0) return false;
        if (b.perception.threat > 0.1f || !b.order().is(Order.FREE)) return false;
        return switch (this.hobby) {
            case FLOWERS, MUSHROOMS -> this.tickPick(b);
            case SUNBATHE -> this.tickSun(b);
            case STALK -> this.tickStalk(b);
            case DECORATE -> this.tickDecorate(b);
            default -> false;
        };
    }

    private boolean tickPick(Brain b) {
        BlockBreaker br = b.cat.breaker();
        if (br.target() != null) {
            BlockBreaker.Result r = br.tick();
            if (r == BlockBreaker.Result.WORKING) return true;
            if (r == BlockBreaker.Result.DONE) {
                this.count++;
                b.cat.gainXp(Skill.FORAGING, 1);
                if (this.count == 1) {
                    ItemStack got = b.cat.inventory().storage.getItem(Math.max(0, b.cat.inventory().find(s ->
                            this.hobby == Hobby.FLOWERS ? s.is(ItemTags.SMALL_FLOWERS) : (s.is(net.minecraft.world.item.Items.BROWN_MUSHROOM) || s.is(net.minecraft.world.item.Items.RED_MUSHROOM)))));
                    if (!got.isEmpty()) b.cat.speaker().say(Speaker.Priority.CHATTER, SpeechArgs.of("item", got.getHoverName()), "hobby." + this.hobby.key() + ".got");
                }
            }
            this.spot = this.count >= this.goal ? null : this.findPlant(b, this.hobby);
            if (this.spot == null) return this.finish(b);
            return true;
        }
        if (this.spot == null) return this.finish(b);
        if (!isPlant(b.cat.level().getBlockState(this.spot), this.hobby)) {
            this.spot = this.findPlant(b, this.hobby);
            return this.spot != null || this.finish(b);
        }
        if (b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(this.spot)) <= 3.5) {
            b.cat.movement().stop();
            // нахиляється до квітки — трішки пригнувшись
            b.cat.crouchFor(14);
            br.start(this.spot);
            return true;
        }
        b.cat.movement().moveTo(this.spot, b.speed(0.9), 1.2);
        if (++this.stuck > 300) {
            this.stuck = 0;
            this.spot = null;
        }
        return true;
    }

    private boolean tickSun(Brain b) {
        if (this.spot == null) return false;
        if (this.phase == 0) {
            if (b.cat.position().distanceTo(Vec3.atBottomCenterOf(this.spot)) > 1.2 && ++this.stuck < 200) {
                b.cat.movement().moveTo(this.spot, b.speed(0.8), 0.5);
                return true;
            }
            b.cat.movement().stop();
            this.phase = 1;
            b.cat.speaker().say(Speaker.Priority.CHATTER, "hobby.sunbathe.lie");
        }
        b.cat.getNavigation().stop();
        if (b.cat.onGround()) b.cat.setPosture(RetuzikEntity.POSTURE_SIT);
        if (b.perception.raining || b.perception.night) return this.finish(b);
        if (this.timer % 200 == 0) b.cat.playVoice(com.retuzik.registry.ModSounds.Kind.CONTENT);
        b.mind().emotions.add(com.retuzik.mind.Emotion.CONTENTMENT, 0.002f);
        if (this.timer <= 1) return this.finish(b);
        return true;
    }

    private boolean tickStalk(Brain b) {
        LivingEntity a = this.animal;
        if (a == null || !a.isAlive() || b.cat.distanceTo(a) > 24) return this.finish(b);
        b.cat.getLookControl().setLookAt(a, 30f, 30f);
        double d = b.cat.distanceTo(a);
        switch (this.phase) {
            case 0 -> {
                // підкрадається пригнувшись
                b.cat.crouchFor(10);
                if (d > 3.2) {
                    b.cat.movement().follow(a, b.speed(0.55), 3.0);
                } else {
                    b.cat.movement().stop();
                    this.phase = 1;
                    this.stuck = 25 + b.cat.getRandom().nextInt(25);
                }
            }
            case 1 -> {
                // завмер, ворушить хвостом — і…
                b.cat.crouchFor(10);
                if (--this.stuck <= 0) {
                    if (b.cat.onGround()) {
                        Vec3 dir = a.position().subtract(b.cat.position()).multiply(1, 0, 1).normalize();
                        b.cat.setDeltaMovement(dir.x * 0.5, 0.45, dir.z * 0.5);
                        b.cat.hasImpulse = true;
                    }
                    this.count++;
                    b.cat.gainXp(Skill.ACROBATICS, 1);
                    b.cat.gainXp(Skill.HUNTING, 0.5f);
                    if (this.count == 1) b.cat.speaker().say(Speaker.Priority.CHATTER, SpeechArgs.of("mob", a.getType().getDescription()), "hobby.stalk.pounce");
                    this.phase = 2;
                    this.stuck = 30;
                }
            }
            default -> {
                if (--this.stuck <= 0) {
                    if (this.count >= this.goal) return this.finish(b);
                    this.phase = 0;
                }
            }
        }
        return true;
    }

    private boolean tickDecorate(Brain b) {
        BlockPos bed = b.cat.catBed();
        if (bed == null || this.spot == null) return this.finish(b);
        if (b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(this.spot)) > 3.5) {
            b.cat.movement().moveTo(this.spot, b.speed(0.9), 1.5);
            if (++this.stuck > 300) return this.finish(b);
            return true;
        }
        b.cat.movement().stop();
        int slot = b.cat.inventory().find(s -> s.is(ItemTags.SMALL_FLOWERS) && s.getItem() instanceof BlockItem);
        if (slot < 0) return this.finish(b);
        var bi = (BlockItem) b.cat.inventory().storage.getItem(slot).getItem();
        b.cat.crouchFor(12);
        if (b.cat.placeBlock(this.spot, bi.getBlock().defaultBlockState(), slot)) {
            this.count++;
            b.cat.gainXp(Skill.BUILDING, 1);
            if (this.count == 1) b.cat.speaker().say(Speaker.Priority.CHATTER, "hobby.decorate.planted");
        }
        this.spot = this.count >= this.goal ? null : this.findBedSpot(b, bed);
        this.stuck = 0;
        return this.spot != null || this.finish(b);
    }

    private boolean finish(Brain b) {
        if (this.hobby != null && this.count > 0) {
            b.cat.hobbies().enjoyed(this.hobby, 0.03f);
            b.mind().emotions.add(com.retuzik.mind.Emotion.JOY, 0.12f);
        }
        return false;
    }

    @Override
    public void stop(Brain b) {
        b.cat.breaker().cancel();
        if (this.hobby == Hobby.SUNBATHE) b.cat.setPosture(RetuzikEntity.POSTURE_STAND);
        if (this.hobby != null && this.count > 0) b.cat.hobbies().enjoyed(this.hobby, 0.01f);
        this.hobby = null;
        // після улюбленої справи — перерва, щоб займався й іншим
        this.cooldownUntil = b.cat.level().getGameTime() + 900 + b.cat.getRandom().nextInt(900);
    }

    /** Чим зараз займається (для меню). */
    @Nullable
    public Hobby current() {
        return this.hobby;
    }
}
