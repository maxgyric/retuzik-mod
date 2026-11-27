#!/usr/bin/env bash
# Друкує лише сигнатури (javap), щоб звіряти API Minecraft 1.21.1 + NeoForge. Без коду.
JAR=build/moddev/artifacts/neoforge-21.1.267.jar
CP="$JAR"
p() { echo "===== $1"; javap -cp "$CP" -p "$1" 2>&1 | grep -vE "^\s*(private|static \{)" | cut -c1-200 | head -${2:-120}; }
p net.minecraft.world.level.pathfinder.WalkNodeEvaluator
p net.minecraft.world.level.pathfinder.NodeEvaluator
p net.minecraft.world.level.pathfinder.PathfindingContext
p net.minecraft.world.level.pathfinder.Node 60
p net.minecraft.world.level.pathfinder.PathFinder
p net.minecraft.world.level.pathfinder.Path
p net.minecraft.world.level.pathfinder.PathType 60
p net.minecraft.world.entity.ai.navigation.PathNavigation
p net.minecraft.world.entity.ai.navigation.GroundPathNavigation
p net.minecraft.world.entity.ai.goal.OpenDoorGoal
p net.minecraft.world.entity.ai.goal.Goal
p net.minecraft.world.entity.ai.control.MoveControl
p net.minecraft.world.entity.ai.control.JumpControl
p net.minecraft.world.entity.TamableAnimal
p net.minecraft.world.entity.Mob 400 | grep -E "Malus|Fall|Control|Navigation|Target|Hurt|Item|Slot|PickUp|Equip|Hand|Leash|Jump|Persist|NoAi|ambient|Sound"
p net.minecraft.world.entity.LivingEntity 600 | grep -E "Climb|Water|Air|Fire|hurt|heal|eat|Sleep|swing|Sprint|Attack|LastHurt|Food|Armor|Effect|canBreathe|isInvulnerable|knockback|die"
p net.minecraft.world.entity.Entity 900 | grep -E "teleport|moveTo|Lava|fallDistance|level\(|onGround|Water|Powder|isFree|getBoundingBox|blockPosition|getOnPos|position\(|isPassenger|getDimensions"
p net.minecraft.world.level.Level 500 | grep -E "isNight|isDay|Raining|Thundering|DayTime|explode"
