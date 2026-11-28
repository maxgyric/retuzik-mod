package com.retuzik.brain;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Підключає мозок до системи цілей Minecraft. Поступається лише плаванню, дверям і прямим командам. */
public class BrainGoal extends Goal {
    private final RetuzikEntity cat;

    public BrainGoal(RetuzikEntity cat) {
        this.cat = cat;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return !this.cat.isIncapacitated();
    }

    @Override
    public boolean canContinueToUse() {
        return !this.cat.isIncapacitated();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.cat.brain().stopAll();
    }

    @Override
    public void tick() {
        this.cat.brain().tick();
    }
}
