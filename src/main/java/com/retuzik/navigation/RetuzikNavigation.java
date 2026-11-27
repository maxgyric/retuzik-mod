package com.retuzik.navigation;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;

/** Навігація Ретузіка: ванільний A* + наш оцінювач вузлів; відкриває двері й плаває. */
public class RetuzikNavigation extends GroundPathNavigation {
    /** Лише для діагностики в автотестах: створювати ванільний оцінювач замість нашого. */
    public static boolean debugUseVanillaEvaluator = false;

    public RetuzikNavigation(Mob mob, Level level) {
        super(mob, level);
        this.setCanOpenDoors(true);
        this.setCanPassDoors(true);
        this.setCanFloat(true);
        // трохи більше «бюджету» на пошук — щоб знаходити обхідні шляхи довкола перешкод
        this.setMaxVisitedNodesMultiplier(1.5f);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = debugUseVanillaEvaluator
                ? new net.minecraft.world.level.pathfinder.WalkNodeEvaluator() : new RetuzikNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        this.nodeEvaluator.setCanOpenDoors(true);
        this.nodeEvaluator.setCanFloat(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }
}
