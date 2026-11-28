package com.retuzik.entity.goal;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Іти в точку, яку задали командою (/retuzik goto, автотести, пізніше — доручення). */
public class MoveCommandGoal extends Goal {
    private final RetuzikEntity cat;

    public MoveCommandGoal(RetuzikEntity cat) {
        this.cat = cat;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return this.cat.getCommandedPos() != null && !this.cat.isIncapacitated();
    }

    @Override
    public boolean canContinueToUse() {
        return this.cat.getCommandedPos() != null && !this.cat.movement().hasArrived();
    }

    @Override
    public void start() {
        BlockPos pos = this.cat.getCommandedPos();
        if (pos != null) this.cat.movement().moveTo(pos, 1.0, 1.2);
    }

    @Override
    public void stop() {
        this.cat.clearCommandedPos();
        this.cat.movement().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        this.cat.movement().tick();
    }
}
