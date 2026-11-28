package com.retuzik.navigation;

import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.skill.Skill;
import com.retuzik.skill.SkillEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Дії «як у гравця», коли звичайний пошук шляху не допомагає:
 *  - перестрибнути яму в 1 блок (Спритність 2) або в 2 блоки (Спритність 5);
 *  - закласти провал блоком (Будівництво 2, «Місток»);
 *  - вилізти з ями чи на уступ стовпом — стрибок і блок під себе (Будівництво 1: до 3 блоків,
 *    Будівництво 4: до 8). Ставить лише непотрібні блоки зі свого рюкзака (земля, бруківка, незерак…).
 */
public final class Parkour {
    private final RetuzikEntity cat;
    private int pillarLeft;
    private double pillarGoalY;
    private int pillarTimeout;
    private int baseY;

    public Parkour(RetuzikEntity cat) {
        this.cat = cat;
    }

    public boolean active() {
        return this.pillarLeft > 0;
    }

    public void cancel() {
        this.pillarLeft = 0;
    }

    /** Спробувати щось зробити, щоб дістатися до goal. @return true — дія почалася. */
    public boolean tryStart(Vec3 goal) {
        if (!this.cat.onGround() || this.cat.isInWater()) return false;
        Level level = this.cat.level();
        BlockPos feet = this.cat.blockPosition();
        Vec3 d = goal.subtract(this.cat.position());
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        // 0) застряг у ямі (довкола стіни вище за стрибок) — вилізти стовпом на висоту стін
        int wall = enclosure(level, feet);
        if (wall >= 2) {
            d = new Vec3(d.x, wall + 0.1, d.z);
            goal = new Vec3(goal.x, feet.getY() + wall + 0.1, goal.z);
            horiz = 0;
        }
        // 1) ціль вище, а дорога не знаходиться — стовпом угору
        if (d.y >= 1.5 && horiz < 4.5) {
            int max = SkillEffects.has(this.cat, Skill.BUILDING, "pillar") ? 8 : SkillEffects.has(this.cat, Skill.BUILDING, "scaffold") ? 3 : 0;
            if (max == 0) {
                this.cat.failReason("cant_climb");
                return false;
            }
            int need = (int) Math.ceil(d.y - 0.2);
            if (need > max) {
                this.cat.failReason("too_high");
                return false;
            }
            if (this.cat.inventory().junkBlockSlot() < 0) {
                this.cat.failReason("no_blocks");
                return false;
            }
            if (!level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty()) return false;
            this.pillarLeft = need;
            this.pillarGoalY = goal.y;
            this.pillarTimeout = 40 * need + 20;
            this.baseY = feet.getY();
            this.cat.getNavigation().stop();
            this.cat.speaker().say(Speaker.Priority.NORMAL, "build.pillar");
            return true;
        }
        if (horiz < 1.5) return false;
        Direction dir = Direction.getNearest(d.x, 0, d.z);
        if (dir.getAxis().isVertical()) return false;
        // 2) яма попереду
        BlockPos a1 = feet.relative(dir);
        if (!free(level, a1) || hasFloor(level, a1)) return false;
        for (int n = 2; n <= 3; n++) {
            BlockPos land = feet.relative(dir, n);
            if (!free(level, land) || !hasFloor(level, land)) {
                if (n == 2 && !free(level, land)) break;
                continue;
            }
            boolean can = n == 2 ? SkillEffects.has(this.cat, Skill.ACROBATICS, "gap") : SkillEffects.has(this.cat, Skill.ACROBATICS, "long_jump");
            if (can) {
                Vec3 v = Vec3.atBottomCenterOf(land).subtract(this.cat.position()).multiply(1, 0, 1).normalize().scale(n == 2 ? 0.38 : 0.52);
                this.cat.getNavigation().stop();
                this.cat.setDeltaMovement(v.x, 0.42, v.z);
                this.cat.hasImpulse = true;
                this.cat.gainXp(Skill.ACROBATICS, 4);
                this.cat.speaker().say(Speaker.Priority.CHATTER, "jump.gap");
                return true;
            }
            // 3) не перестрибне — закласти яму блоком (лише вузьку)
            if (n == 2 && SkillEffects.has(this.cat, Skill.BUILDING, "bridge") && this.cat.placeJunkBlock(a1.below())) {
                this.cat.gainXp(Skill.BUILDING, 3);
                this.cat.speaker().say(Speaker.Priority.CHATTER, "build.bridge");
                return true;
            }
            this.cat.failReason(n == 2 ? "gap" : "gap_wide");
            return false;
        }
        return false;
    }

    /** Щотіку, поки будує стовп. */
    public void tick() {
        if (this.pillarLeft <= 0) return;
        if (--this.pillarTimeout <= 0 || this.cat.isInWater()) {
            this.pillarLeft = 0;
            return;
        }
        this.cat.getNavigation().stop();
        BlockPos feet = this.cat.blockPosition();
        if (this.cat.onGround()) {
            if (this.cat.getY() >= this.pillarGoalY - 0.2) {
                this.pillarLeft = 0;
                this.cat.speaker().say(Speaker.Priority.CHATTER, "build.out");
                return;
            }
            this.cat.getJumpControl().jump();
            return;
        }
        // у польоті: щойно піднявся над блоком — поставити під себе
        BlockPos under = BlockPos.containing(this.cat.getX(), this.baseY, this.cat.getZ());
        if (this.cat.getY() > this.baseY + 1.05 && this.cat.getDeltaMovement().y < 0.15 && this.cat.level().getBlockState(under).isAir()) {
            if (this.cat.placeJunkBlock(under)) {
                this.baseY++;
                this.pillarLeft--;
                this.cat.gainXp(Skill.BUILDING, 3);
            } else {
                this.pillarLeft = 0;
                this.cat.failReason("no_blocks");
            }
        }
    }

    /** Яма: з усіх 4 боків стіни; повертає висоту найнижчої з них (0 — не яма). */
    private static int enclosure(Level level, BlockPos feet) {
        int min = Integer.MAX_VALUE;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int h = 0;
            BlockPos q = feet.relative(dir);
            while (h < 9 && !level.getBlockState(q.above(h)).getCollisionShape(level, q.above(h)).isEmpty()) h++;
            min = Math.min(min, h);
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    private static boolean free(Level level, BlockPos p) {
        BlockState a = level.getBlockState(p), b = level.getBlockState(p.above());
        return a.getCollisionShape(level, p).isEmpty() && b.getCollisionShape(level, p.above()).isEmpty()
                && level.getFluidState(p).isEmpty();
    }

    private static boolean hasFloor(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p.below());
        return !s.getCollisionShape(level, p.below()).isEmpty();
    }
}
