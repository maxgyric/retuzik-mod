package com.retuzik.navigation;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Високорівневий рух Ретузіка: «іди до гравця», «іди в точку».
 *
 *  - Перераховує шлях не щотіку: лише коли ціль помітно змістилась або старий шлях скінчився
 *    (частіше поблизу, рідше здалеку).
 *  - Стежить, чи є поступ. Якщо ~2 с стоїть на місці — запускає відновлення по сходинках:
 *      1) запамʼятати місце як складне і перебудувати шлях;
 *      2) підстрибнути і зробити крок убік;
 *      3) піти до проміжної точки поруч із ціллю;
 *      4) крайній захід: телепорт у безпечне місце біля гравця (тільки якщо ціль — гравець).
 *  - Телепорт також дозволений, якщо гравець дуже далеко (летить, скаче на коні тощо).
 */
public final class MovementController {
    /** Далі цього гравець уже «втік» — кіт може телепортуватися до нього. */
    public static final double FAR_TELEPORT_DIST = 48.0;

    private final RetuzikEntity cat;
    @Nullable
    private Entity targetEntity;
    @Nullable
    private BlockPos targetPos;
    private double speed = 1.0;
    private double stopDist = 2.0;

    private int repathIn;
    private Vec3 lastGoal = Vec3.ZERO;
    private Vec3 lastProgressPos = Vec3.ZERO;
    private double lastGoalDist = Double.MAX_VALUE;
    private int noProgressChecks;
    private int recoveryStage;
    private boolean arrived;
    private String status = "спокій";
    private String lastPathInfo = "";
    private final Parkour parkour;

    public MovementController(RetuzikEntity cat) {
        this.cat = cat;
        this.parkour = new Parkour(cat);
    }

    public Parkour parkour() {
        return this.parkour;
    }

    // ------------------------------------------------------------ команди руху
    public void follow(Entity entity, double speed, double stopDist) {
        boolean changed = this.targetEntity != entity;
        this.targetEntity = entity;
        this.targetPos = null;
        this.speed = speed;
        this.stopDist = stopDist;
        if (changed) this.resetProgress();
    }

    public void moveTo(BlockPos pos, double speed, double stopDist) {
        boolean changed = !pos.equals(this.targetPos);
        this.targetPos = pos.immutable();
        this.targetEntity = null;
        this.speed = speed;
        this.stopDist = stopDist;
        if (changed) this.resetProgress();
    }

    public void stop() {
        this.parkour.cancel();
        this.targetEntity = null;
        this.targetPos = null;
        this.cat.getNavigation().stop();
        this.status = "спокій";
    }

    public boolean hasTarget() {
        return this.targetEntity != null || this.targetPos != null;
    }

    public boolean hasArrived() {
        return this.arrived;
    }

    public String status() {
        return this.lastPathInfo.isEmpty() ? this.status : this.status + " (" + this.lastPathInfo + ")";
    }

    private int finalStepTicks;

    private void resetProgress() {
        this.finalStepTicks = 0;
        this.repathIn = 0;
        this.noProgressChecks = 0;
        this.recoveryStage = 0;
        this.arrived = false;
        this.lastGoalDist = Double.MAX_VALUE;
        this.lastProgressPos = this.cat.position();
    }

    @Nullable
    private Vec3 goal() {
        if (this.targetEntity != null) {
            if (!this.targetEntity.isAlive() || this.targetEntity.level() != this.cat.level()) return null;
            return this.targetEntity.position();
        }
        return this.targetPos != null ? Vec3.atBottomCenterOf(this.targetPos) : null;
    }

    // ------------------------------------------------------------ щотіку (сервер)
    public void tick() {
        Vec3 goal = this.goal();
        if (goal == null) {
            if (this.hasTarget()) this.stop();
            return;
        }
        double dist = this.cat.position().distanceTo(goal);
        if (this.parkour.active()) {
            this.status = "лізе нагору";
            this.parkour.tick();
            return;
        }

        if (dist <= this.stopDist) {
            if (!this.arrived) {
                this.cat.getNavigation().stop();
                this.arrived = true;
            }
            this.status = "на місці";
            this.noProgressChecks = 0;
            this.recoveryStage = 0;
            return;
        }
        // гравець відійшов — знову в дорогу (з невеликим запасом, щоб не смикатися)
        if (this.arrived && dist < this.stopDist + 1.5) return;
        this.arrived = false;

        // останній крок (менше ~1.6 блока до точки): пошук шляху тут каже «вже на місці» і не веде,
        // тож доходимо самі — інакше стояв би й «вибирався», стрибаючи на місці
        double dy = goal.y - this.cat.getY();
        if (this.targetEntity == null && dist < 1.6 && dy > -1.5 && dy < 1.2) {
            this.cat.getNavigation().stop();
            this.cat.getMoveControl().setWantedPosition(goal.x, goal.y, goal.z, Math.min(this.speed, 1.0));
            if (dy > 0.5 && this.cat.onGround() && this.cat.horizontalCollision) this.cat.getJumpControl().jump();
            this.status = "підходить";
            this.noProgressChecks = 0;
            // не виходить підійти впритул за 1.5 с — вважаємо, що дійшов (ближче вже не треба)
            if (++this.finalStepTicks > 30) {
                this.arrived = true;
                this.finalStepTicks = 0;
            }
            return;
        }
        this.finalStepTicks = 0;

        // гравець дуже далеко (летить/скаче) — наздогнати телепортом
        if (this.targetEntity instanceof Player p && dist > FAR_TELEPORT_DIST && this.canTeleportNow(p)) {
            if (this.teleportNear(p)) return;
        }

        // перерахунок шляху: лише коли треба
        boolean pathOver = this.cat.getNavigation().isDone();
        boolean goalMoved = goal.distanceToSqr(this.lastGoal) > (dist > 16 ? 9.0 : 2.25);
        if (--this.repathIn <= 0 && (pathOver || goalMoved)) {
            this.repath(goal);
        }
        this.status = dist > 12 ? "біжить" : "іде";

        // контроль поступу раз на секунду
        if (this.cat.tickCount % 20 == 0) {
            this.checkProgress(dist);
        }
    }

    private void repath(Vec3 goal) {
        Path path = this.targetEntity != null
                ? this.cat.getNavigation().createPath(this.targetEntity, 1)
                : this.cat.getNavigation().createPath(BlockPos.containing(goal), 1);
        double s = this.speed;
        if (this.cat.position().distanceTo(goal) > 12 && s < 1.3) s = 1.3; // далеко — бігом
        this.lastPathInfo = path == null ? "шлях не знайдено"
                : "шлях " + path.getNodeCount() + " вузлів" + (path.canReach() ? "" : ", неповний");
        if (path != null) {
            boolean ok = this.cat.getNavigation().moveTo(path, s);
            if (!ok) this.lastPathInfo += ", не прийнято";
        }
        this.lastGoal = goal;
        double dist = this.cat.position().distanceTo(goal);
        this.repathIn = dist > 24 ? 20 : 10;
    }

    private void checkProgress(double dist) {
        Vec3 pos = this.cat.position();
        double moved = pos.distanceTo(this.lastProgressPos);
        boolean closer = dist < this.lastGoalDist - 0.3;
        this.lastProgressPos = pos;
        this.lastGoalDist = Math.min(this.lastGoalDist, dist);
        if (moved > 0.5 || closer) {
            this.noProgressChecks = 0;
            if (closer) this.recoveryStage = 0;
            return;
        }
        if (++this.noProgressChecks >= 2) {
            this.noProgressChecks = 0;
            this.recover();
        }
    }

    private void recover() {
        RandomSource rnd = this.cat.getRandom();
        this.cat.getNavMemory().markHard(this.cat.blockPosition());
        int stage = this.recoveryStage++;
        RetuzikMod.LOGGER.debug("[Retuzik nav] застряг біля {}, крок відновлення {}", this.cat.blockPosition(), stage);
        switch (stage) {
            case 0 -> {
                this.status = "шукає інший шлях";
                this.cat.getNavigation().stop();
                this.repathIn = 0;
                this.lastGoal = Vec3.ZERO; // змусити перебудувати
            }
            case 1 -> {
                // як гравець: перестрибнути яму, закласти її, вилізти стовпом
                Vec3 g0 = this.goal();
                if (g0 != null && this.parkour.tryStart(g0)) {
                    this.status = "перебирається";
                    this.repathIn = 20;
                    return;
                }
                this.status = "вибирається";
                this.cat.getJumpControl().jump();
                double a = rnd.nextDouble() * Math.PI * 2;
                this.cat.getMoveControl().setWantedPosition(this.cat.getX() + Math.cos(a) * 1.5,
                        this.cat.getY(), this.cat.getZ() + Math.sin(a) * 1.5, this.speed);
                this.repathIn = 15;
            }
            case 2 -> {
                this.status = "обходить";
                Vec3 g = this.goal();
                if (g != null) {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    BlockPos side = BlockPos.containing(g.x + Math.cos(a) * 4, g.y, g.z + Math.sin(a) * 4);
                    Path p = this.cat.getNavigation().createPath(side, 1);
                    if (p != null) this.cat.getNavigation().moveTo(p, this.speed);
                }
                this.repathIn = 40;
            }
            default -> {
                if (this.targetEntity instanceof Player p && this.canTeleportNow(p)
                        && this.cat.distanceTo(p) > 6 && this.teleportNear(p)) {
                    return;
                }
                this.status = "не може пройти";
                this.recoveryStage = 0;
                this.repathIn = 60;
            }
        }
    }

    // ------------------------------------------------------------ телепорт (крайній захід)
    private boolean canTeleportNow(Player p) {
        return !p.isSpectator() && !this.cat.isLeashed() && !this.cat.isPassenger()
                && (p.onGround() || p.isInWater()) && p.level() == this.cat.level();
    }

    private boolean teleportNear(Player p) {
        BlockPos base = p.blockPosition();
        RandomSource rnd = this.cat.getRandom();
        for (int i = 0; i < 12; i++) {
            int dx = Mth.randomBetweenInclusive(rnd, -3, 3);
            int dz = Mth.randomBetweenInclusive(rnd, -3, 3);
            if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
            for (int dy = 1; dy >= -1; dy--) {
                BlockPos c = base.offset(dx, dy, dz);
                if (this.isSafeSpot(c)) {
                    this.cat.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, this.cat.getYRot(), this.cat.getXRot());
                    this.cat.getNavigation().stop();
                    this.cat.getNavMemory().noteTeleport();
                    this.resetProgress();
                    this.status = "наздогнав";
                    RetuzikMod.LOGGER.debug("[Retuzik nav] телепорт до гравця: {}", c);
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isSafeSpot(BlockPos pos) {
        if (!(this.cat.level() instanceof ServerLevel level)) return false;
        PathType t = WalkNodeEvaluator.getPathTypeStatic(this.cat, pos);
        if (t != PathType.WALKABLE) return false;
        Vec3 delta = Vec3.atBottomCenterOf(pos).subtract(this.cat.position());
        return level.noCollision(this.cat, this.cat.getBoundingBox().move(delta));
    }
}
