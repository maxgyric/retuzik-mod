package com.retuzik.entity.goal;

import com.retuzik.entity.BodyPose;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/**
 * ТИМЧАСОВО (етап 2): Ретузік час від часу сідає, лягає або засинає, щоб було видно анімації.
 * На етапі 4/7 це рішення прийматиме система потреб (втома, сон, безпека).
 */
public class RestPoseGoal extends Goal {
    private final RetuzikEntity cat;
    private BodyPose pose = BodyPose.SIT;
    private int ticksLeft;

    public RestPoseGoal(RetuzikEntity cat) {
        this.cat = cat;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        BodyPose requested = this.cat.takeRequestedPose();
        if (requested != null) {
            this.pose = requested;
            this.ticksLeft = requested == BodyPose.SLEEP ? 2400 : 1200;
            return true;
        }
        if (!this.cat.onGround() || this.cat.isInWater() || !this.cat.getNavigation().isDone()) return false;
        if (this.cat.getRandom().nextInt(this.reducedTickDelay(240)) != 0) return false;

        boolean night = this.cat.level().isNight();
        int r = this.cat.getRandom().nextInt(100);
        if (night && r < 45) {
            this.pose = BodyPose.SLEEP;
        } else if (r < 55) {
            this.pose = BodyPose.SIT;
        } else if (r < 88) {
            this.pose = BodyPose.LIE;
        } else {
            this.pose = BodyPose.SLEEP;
        }
        this.ticksLeft = switch (this.pose) {
            case SIT -> 200 + this.cat.getRandom().nextInt(600);
            case LIE -> 400 + this.cat.getRandom().nextInt(800);
            case SLEEP -> 1200 + this.cat.getRandom().nextInt(2400);
            default -> 200;
        };
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.ticksLeft > 0 && this.cat.getBodyPose() == this.pose && !this.cat.isInWater();
    }

    @Override
    public void start() {
        this.cat.getNavigation().stop();
        this.cat.setBodyPose(this.pose);
    }

    @Override
    public void stop() {
        BodyPose was = this.pose;
        if (this.cat.getBodyPose() == was) {
            this.cat.setBodyPose(BodyPose.STAND);
        }
        if (was == BodyPose.SLEEP || was == BodyPose.LIE) {
            this.cat.triggerAction(this.cat.getRandom().nextBoolean() ? "stretch" : "yawn");
        }
    }

    @Override
    public void tick() {
        this.ticksLeft--;
        if (this.pose == BodyPose.SIT || this.pose == BodyPose.LIE) {
            Player p = this.cat.level().getNearestPlayer(this.cat, 8.0);
            if (p != null) {
                this.cat.getLookControl().setLookAt(p, 6.0f, 20.0f);
            }
        }
    }
}
