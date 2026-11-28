package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.build.BuildJob;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.hobby.Hobbies.Hobby;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Будівництво (навичка «Будівництво»): за дорученням — стіна чи хатинка перед тобою; сам — навіс
 * над своїм ліжком, якщо воно стоїть просто неба. Ставить блоки з рюкзака, як гравець (знизу
 * вгору, підходячи на відстань руки); бракує блоків — каже скільки й іде їх добути (камінь
 * кіркою, без кірки — землю), а потім повертається до будови.
 */
public class BuildActivity extends Activity {
    private int placeIn;
    private int stuck;
    private int recompute;
    @Nullable
    private BlockPos target;
    @Nullable
    private BlockPos stand;
    private List<BlockPos> remaining = List.of();
    private final Map<BlockPos, Long> skip = new HashMap<>();
    private int placed;
    private long autoCooldownUntil;

    public BuildActivity() {
        super("build", "будує");
    }

    public static Order orderFor(BuildJob.Kind k) {
        return switch (k) {
            case WALL -> Order.BUILD_WALL;
            case SHELTER -> Order.BUILD_SHELTER;
            case HUT -> Order.FREE;
        };
    }

    @Override
    public float score(Brain b) {
        BuildJob job = b.cat.buildJob();
        if (!b.cat.settings().blocks()) return 0;
        if (b.order().is(Order.BUILD_WALL) || b.order().is(Order.BUILD_SHELTER)) {
            return job != null && !job.gatheringMaterials && b.perception.threat < 0.4f ? 0.86f : 0f;
        }
        if (!b.order().is(Order.FREE) || b.perception.threat > 0.05f) return 0;
        // власний навіс над ліжком (почав — доробляє)
        if (job != null && job.kind == BuildJob.Kind.HUT) return b.cat.inventory().buildBlockSlot() >= 0 ? 0.55f : 0f;
        if (job != null) return 0;
        long now = b.cat.level().getGameTime();
        if (now < this.autoCooldownUntil || b.perception.night || !b.cat.settings().autonomous()) return 0;
        if (b.cat.skills().level(Skill.BUILDING) < BuildJob.Kind.HUT.minLevel || b.needs().fatigue > 0.5f) return 0;
        if (b.cat.getRandom().nextInt(6) != 0) return 0; // не перевіряти щоразу
        BlockPos bed = b.cat.catBed();
        if (bed == null || !b.cat.level().canSeeSky(bed.above())) {
            this.autoCooldownUntil = now + 2400;
            return 0;
        }
        BuildJob hut = new BuildJob(BuildJob.Kind.HUT, bed, entrance(b.cat.level(), bed));
        int need = hut.remaining(b.cat.level()).size();
        if (need == 0 || b.cat.inventory().countBuildBlocks() < need) {
            this.autoCooldownUntil = now + 2400;
            return 0;
        }
        b.cat.setBuildJob(hut);
        return clamp01(0.4f + 0.25f * b.cat.hobbies().love(Hobby.BUILD));
    }

    /** З якого боку від ліжка лишити вхід: де вільно й можна стати. */
    public static Direction entrance(Level level, BlockPos bed) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = bed.relative(d);
            if (level.getBlockState(p).canBeReplaced() && level.getBlockState(p.above()).canBeReplaced()
                    && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()) return d;
        }
        return Direction.SOUTH;
    }

    @Override
    public void start(Brain b) {
        this.placeIn = 0;
        this.stuck = 0;
        this.recompute = 0;
        this.target = null;
        this.stand = null;
        this.placed = 0;
        this.skip.clear();
        BuildJob job = b.cat.buildJob();
        if (job == null) return;
        b.cat.speaker().say(Speaker.Priority.NORMAL, "build.start." + job.kind.key(), "build.start");
    }

    @Override
    public boolean tick(Brain b) {
        BuildJob job = b.cat.buildJob();
        if (job == null) return false;
        Level level = b.cat.level();
        long now = level.getGameTime();
        if (--this.recompute <= 0) {
            this.recompute = 20;
            this.skip.values().removeIf(t -> t < now);
            this.remaining = job.remaining(level).stream().filter(p -> !this.skip.containsKey(p)).toList();
        }
        if (this.remaining.isEmpty()) {
            boolean partial = !job.remaining(level).isEmpty();
            this.finish(b, job, partial);
            return false;
        }
        // блоки скінчились — сказати скільки бракує й піти добути
        if (b.cat.inventory().buildBlockSlot() < 0) {
            int missing = job.remaining(level).size();
            if (job.kind == BuildJob.Kind.HUT) {
                b.cat.speaker().say(Speaker.Priority.CHATTER, new SpeechArgs().count(missing), "build.out_self");
                b.cat.setBuildJob(null);
                this.autoCooldownUntil = now + 6000;
                return false;
            }
            b.cat.speaker().say(Speaker.Priority.URGENT, new SpeechArgs().count(missing), "build.need");
            job.gatheringMaterials = true;
            b.order().set(Order.GATHER_STONE, b.order().issuer, now, null);
            return false;
        }
        if (this.target == null || !this.remaining.contains(this.target)) this.target = this.pickNext(b);
        if (this.target == null) return true;
        Vec3 eye = b.cat.getEyePosition();
        double reach = eye.distanceTo(Vec3.atCenterOf(this.target));
        boolean inside = b.cat.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(this.target));
        if (reach <= 4.4 && !inside) {
            b.cat.movement().stop();
            b.cat.getLookControl().setLookAt(Vec3.atCenterOf(this.target));
            if (--this.placeIn > 0) return true;
            int lvl = b.cat.skills().level(Skill.BUILDING);
            this.placeIn = Math.max(3, 12 - lvl - (com.retuzik.skill.SkillEffects.has(b.cat, Skill.BUILDING, "builder_pro") ? 3 : 0));
            int slot = b.cat.inventory().buildBlockSlot();
            var bi = (BlockItem) b.cat.inventory().storage.getItem(slot).getItem();
            // на краю й угорі — пригинається, як гравець на Shift
            if (this.target.getY() > b.cat.getBlockY()) b.cat.crouchFor(8);
            if (b.cat.placeBlock(this.target, bi.getBlock().defaultBlockState(), slot)) {
                this.placed++;
                this.stuck = 0;
                b.cat.gainXp(Skill.BUILDING, 0.6f);
                if (this.placed == 12 && b.cat.getRandom().nextBoolean()) b.cat.speaker().say(Speaker.Priority.CHATTER, "build.progress");
                this.recompute = 0;
                this.target = null;
            } else {
                // хтось стоїть на місці або блок не тримається — пізніше
                this.skip.put(this.target, now + 200);
                this.recompute = 0;
                this.target = null;
            }
            return true;
        }
        if (this.stand == null || ++this.stuck % 80 == 0) {
            this.stand = this.findStand(b, job, this.target);
            if (this.stand == null) {
                this.skip.put(this.target, now + 400);
                this.target = null;
                this.recompute = 0;
                return true;
            }
            b.cat.movement().moveTo(this.stand, b.speed(1.0), 0.4);
        }
        if (this.stuck > 240) {
            this.skip.put(this.target, now + 600);
            this.target = null;
            this.stand = null;
            this.stuck = 0;
        }
        return true;
    }

    @Nullable
    private BlockPos pickNext(Brain b) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        for (BlockPos p : this.remaining) minY = Math.min(minY, p.getY());
        for (BlockPos p : this.remaining) {
            if (p.getY() != minY) continue;
            // кожен блок має на щось опиратися (на землю чи на вже поставлений)
            double d = p.distToCenterSqr(b.cat.position());
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    /** Де стати, щоб дотягнутися: вільне місце з опорою, не там, де має стояти стіна. */
    @Nullable
    private BlockPos findStand(Brain b, BuildJob job, BlockPos t) {
        Level level = b.cat.level();
        Set<BlockPos> plan = new HashSet<>(job.positions());
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(t.offset(-3, -4, -3), t.offset(3, 1, 3))) {
            if (plan.contains(p) || plan.contains(p.above())) continue;
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) continue;
            if (level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty() || !level.getFluidState(p).isEmpty()) continue;
            Vec3 eye = new Vec3(p.getX() + 0.5, p.getY() + b.cat.getEyeHeight(), p.getZ() + 0.5);
            if (eye.distanceTo(Vec3.atCenterOf(t)) > 4.2) continue;
            double d = p.distSqr(b.cat.blockPosition()) + 0.5 * p.distSqr(t);
            if (d < bd) {
                bd = d;
                best = p.immutable();
            }
        }
        return best;
    }

    private void finish(Brain b, BuildJob job, boolean partial) {
        b.cat.speaker().say(Speaker.Priority.NORMAL, partial ? "build.partial" : null, "build.done." + job.kind.key(), "build.done");
        b.cat.gainXp(Skill.BUILDING, partial ? 4 : 10);
        b.cat.hobbies().enjoyed(Hobby.BUILD, 0.05f);
        b.mind().emotions.add(com.retuzik.mind.Emotion.JOY, 0.2f);
        b.cat.setBuildJob(null);
        if (b.order().is(Order.BUILD_WALL) || b.order().is(Order.BUILD_SHELTER)) b.cat.clearOrder();
        this.autoCooldownUntil = b.cat.level().getGameTime() + 12000;
    }

    @Override
    public void stop(Brain b) {
        this.target = null;
        this.stand = null;
    }
}
