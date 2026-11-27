package com.retuzik.entity.goal;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * ТИМЧАСОВО (етап 2): не відходити далеко від найближчого гравця.
 * На етапі 3 буде замінено власною навігацією й «рішенням» йти за гравцем.
 */
public class StayNearPlayerGoal extends Goal {
    private final RetuzikEntity cat;
    private final double speed;
    private final double startDistSq;
    private final double stopDistSq;
    @Nullable
    private Player target;
    private int repathIn;

    public StayNearPlayerGoal(RetuzikEntity cat, double speed, double startDist, double stopDist) {
        this.cat = cat;
        this.speed = speed;
        this.startDistSq = startDist * startDist;
        this.stopDistSq = stopDist * stopDist;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        Player p = this.cat.level().getNearestPlayer(this.cat, 48.0);
        if (p == null || p.isSpectator()) return false;
        if (this.cat.distanceToSqr(p) < this.startDistSq) return false;
        this.target = p;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.target != null && this.target.isAlive() && !this.target.isSpectator()
                && this.cat.distanceToSqr(this.target) > this.stopDistSq;
    }

    @Override
    public void start() {
        this.repathIn = 0;
    }

    @Override
    public void stop() {
        this.target = null;
        this.cat.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (this.target == null) return;
        this.cat.getLookControl().setLookAt(this.target, 10.0f, this.cat.getMaxHeadXRot());
        if (--this.repathIn <= 0) {
            this.repathIn = this.adjustedTickDelay(10);
            double d = this.cat.distanceToSqr(this.target);
            // далеко — біжить, близько — йде
            double s = d > 144.0 ? this.speed * 1.35 : this.speed;
            this.cat.getNavigation().moveTo(this.target, s);
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
