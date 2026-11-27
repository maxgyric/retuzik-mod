package com.retuzik.entity.goal;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Іти за гравцем через MovementController (власна навігація + відновлення).
 * На етапі 4 цю ціль замінить «мозок», який сам вирішує, коли йти за гравцем.
 */
public class FollowPlayerGoal extends Goal {
    private final RetuzikEntity cat;
    private final double startDist;
    private final double stopDist;
    @Nullable
    private Player target;

    public FollowPlayerGoal(RetuzikEntity cat, double startDist, double stopDist) {
        this.cat = cat;
        this.startDist = startDist;
        this.stopDist = stopDist;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        Player p = this.cat.level().getNearestPlayer(this.cat, 128.0);
        if (p == null || p.isSpectator() || this.cat.distanceTo(p) < this.startDist) return false;
        this.target = p;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.target != null && this.target.isAlive() && !this.target.isSpectator()
                && !this.cat.movement().hasArrived();
    }

    @Override
    public void start() {
        if (this.target != null) this.cat.movement().follow(this.target, 1.0, this.stopDist);
    }

    @Override
    public void stop() {
        this.cat.movement().stop();
        this.target = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.target != null) {
            this.cat.getLookControl().setLookAt(this.target, 10.0f, this.cat.getMaxHeadXRot());
        }
        this.cat.movement().tick();
    }
}
