#!/usr/bin/env bash
# Друкує лише сигнатури потрібних методів (не код), щоб звіряти API 1.21.1.
set -e
ls build/moddev/artifacts; JAR=$(find build/moddev/artifacts -name "*-sources.jar" | head -1)
echo "sources jar: $JAR"
mkdir -p /tmp/src && cd /tmp/src && unzip -q -o "$OLDPWD/$JAR"
sig() { f=$(find . -path "*$1.java" | head -1); echo "===== $1"; grep -nE "^\s*(public|protected)[^=;]*(\(|\{)|^\s*(public|protected) [^(]*;" "$f" | grep -vE "^\s*[0-9]+:\s*(public|protected) (static )?final [A-Z_ ]+=" | cut -c1-170 | head -${2:-80}; }
sig net/minecraft/world/level/pathfinder/WalkNodeEvaluator 90
sig net/minecraft/world/level/pathfinder/NodeEvaluator 60
sig net/minecraft/world/level/pathfinder/PathfindingContext 40
sig net/minecraft/world/level/pathfinder/Node 40
sig net/minecraft/world/level/pathfinder/PathFinder 20
sig net/minecraft/world/level/pathfinder/Path 50
sig net/minecraft/world/entity/ai/navigation/PathNavigation 90
sig net/minecraft/world/entity/ai/navigation/GroundPathNavigation 30
sig net/minecraft/world/entity/ai/goal/OpenDoorGoal 10
sig net/minecraft/world/entity/ai/goal/Goal 30
sig net/minecraft/world/entity/TamableAnimal 70
echo "===== PathType values"; grep -nE "^\s+[A-Z_]+\(" $(find . -path "*pathfinder/PathType.java") | cut -c1-90
echo "===== Mob pathfinding/fall/jump"; grep -nE "public .*(Malus|MaxFallDistance|getJumpControl|getMoveControl|getNavigation|createNavigation|setTarget|getTarget|doHurtTarget|isWithinMeleeAttackRange|getMaxHeadYRot|setLeftHanded|getItemBySlot|setItemSlot|pickUpItem|wantsToPickUp|canHoldItem|equipItemIfPossible|getMainHandItem)\(" $(find . -path "*world/entity/Mob.java") | cut -c1-170
echo "===== LivingEntity climb/swim/hurt"; grep -nE "public .*(onClimbable|isInWater|isUnderWater|getAirSupply|isOnFire|hurt|heal|getLastHurtByMob|eat|getFoodData|isSleeping|startSleeping|stopSleeping|swing|isSprinting|setSprinting|getAttackAnim)\(" $(find . -path "*world/entity/LivingEntity.java") | cut -c1-170
echo "===== Entity"; grep -nE "public .*(teleportTo|moveTo|isInLava|fallDistance|getBlockPosBelowThatAffectsMyMovement|level\(\)|onGround\(|isInWaterOrBubble|isInWaterOrRain|isInPowderSnow)\(" $(find . -path "*world/entity/Entity.java") | cut -c1-170
echo "===== Level time/weather"; grep -nE "public .*(isNight|isDay|isRaining|isThundering|getDayTime|getBrightness|getMaxLocalRawBrightness|canSeeSky)\(" $(find . -path "*world/level/Level.java") $(find . -path "*world/level/LevelReader.java") $(find . -path "*world/level/BlockAndTintGetter.java") | cut -c1-170
