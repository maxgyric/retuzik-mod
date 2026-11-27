package com.retuzik.entity.goal;

import com.retuzik.entity.BodyPose;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * ТИМЧАСОВО (етап 2): дрібні «живі» дії без команди — позіхнути, потягнутися, понюхати,
 * роззирнутися. Не займає жодних прапорців руху, тому нічому не заважає.
 */
public class IdleActionsGoal extends Goal {
    private final RetuzikEntity cat;
    private int cooldown = 200;

    public IdleActionsGoal(RetuzikEntity cat) {
        this.cat = cat;
    }

    @Override
    public boolean canUse() {
        if (this.cooldown > 0) {
            this.cooldown--;
            return false;
        }
        if (!this.cat.onGround() || !this.cat.getNavigation().isDone()) return false;
        BodyPose pose = this.cat.getBodyPose();
        if (pose == BodyPose.SLEEP) return false;
        return this.cat.getRandom().nextInt(this.reducedTickDelay(300)) == 0;
    }

    @Override
    public void start() {
        BodyPose pose = this.cat.getBodyPose();
        String action;
        if (pose == BodyPose.LIE || pose == BodyPose.SIT) {
            action = this.cat.getRandom().nextInt(3) == 0 ? "look_around" : "yawn";
        } else {
            int r = this.cat.getRandom().nextInt(100);
            boolean night = this.cat.level().isNight();
            if (r < (night ? 35 : 15)) action = "yawn";
            else if (r < 40) action = "look_around";
            else if (r < 65) action = "sniff";
            else if (r < 85) action = "stretch";
            else action = "meow";
        }
        this.cat.triggerAction(action);
        this.cooldown = 400 + this.cat.getRandom().nextInt(800);
    }

    @Override
    public boolean canContinueToUse() {
        return false;
    }
}
