#!/usr/bin/env bash
JAR=build/moddev/artifacts/neoforge-21.1.267.jar
./gradlew compileJava -q > /dev/null 2>&1 || true
GECKO=$(find ~/.gradle -name 'geckolib-neoforge-1.21.1-*.jar' ! -name '*sources*' | head -1)
FML=$(find ~/.gradle -name 'loader-4*.jar' ! -name '*sources*' | head -1)
CP="$JAR:$GECKO:$FML"
echo "gecko=$GECKO fml=$FML"
p() { echo "===== $1"; javap -cp "$CP" "$1" 2>&1 | cut -c1-300 | head -${2:-200}; }
g() { echo "===== $1 [$2]"; javap -cp "$CP" "$1" 2>&1 | grep -E "$2" | cut -c1-300 | head -60; }
p software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer
p software.bernie.geckolib.renderer.layer.ItemArmorGeoLayer
p software.bernie.geckolib.renderer.layer.GeoRenderLayer
g software.bernie.geckolib.renderer.GeoEntityRenderer "addRenderLayer|getRenderLayers|public GeoEntityRenderer"
g software.bernie.geckolib.cache.object.GeoBone "public"
g software.bernie.geckolib.util.RenderUtil "public static"
g net.minecraft.client.gui.screens.inventory.InventoryScreen "public static"
unzip -l "$JAR" | grep -i "brew" | head
g net.neoforged.fml.ModContainer "public"
g 'net.neoforged.neoforge.common.ModConfigSpec$Builder' "defineInRange|comment|push|pop|build|translation"
g 'net.neoforged.neoforge.common.ModConfigSpec$IntValue' "public"
g net.minecraft.world.entity.Mob "protected void pickUpItem|getEquipmentDropChance|populateDefaultEquipmentSlots|dropCustomDeathLoot|setLeftHanded|isLeftHanded"
g net.minecraft.world.entity.LivingEntity "getArmorValue|hurtArmor|getEquipmentSlotForItem|onEquipItem|canUseSlot"
g net.minecraft.client.player.LocalPlayer "public"
g net.minecraft.world.entity.player.Player "getRespawnPosition|isSleeping|getSleepingPos|isBlocking|isCreative|isFallFlying|getLastHurtByMob|getLastHurtMob|getArmorValue"
g net.minecraft.server.level.ServerPlayer "getRespawnPosition|getRespawnDimension|getAdvancements|getStats|getRecipeBook"
g net.minecraft.world.level.biome.Biome "getBaseTemperature|coldEnoughToSnow|getPrecipitationAt|hasPrecipitation|warmEnoughToRain"
g net.minecraft.world.level.Level "getRaid|isRaided|canSeeSky|getBrightness|getMaxLocalRawBrightness|getChunkAt|getChunk\(|getHeight|getMinBuildHeight|clip"
g net.minecraft.server.level.ServerLevel "getRaidAt|isRaided|isVillage"
g net.minecraft.world.level.chunk.LevelChunk "getBlockEntities"
g net.minecraft.world.level.ClipContext "public"
g net.minecraft.world.entity.ai.util.LandRandomPos "public static"
g net.minecraft.world.entity.ai.util.DefaultRandomPos "public static"
g net.minecraft.world.entity.ai.navigation.PathNavigation "createPath|moveTo|isDone|stop|getPath"
g net.minecraft.util.Util "makeDescriptionId"
g net.minecraft.network.chat.Component "static"
g net.minecraft.world.item.SmithingTemplateItem "public"
g net.minecraft.world.item.ArmorItem "getType|getDefense|getMaterial|getEquipmentSlot"
g net.minecraft.world.item.TieredItem "getTier"
g net.minecraft.world.item.Tier "public"
g net.minecraft.world.item.Tiers "public static final"
g net.minecraft.world.entity.animal.Animal "isFood|isBaby|canFallInLove|isInLove"
g net.minecraft.world.entity.Leashable "isLeashed"
g net.minecraft.world.entity.Entity "hasCustomName|isPassenger|getPassengers|isVehicle|getControllingPassenger|isInvisible|isSteppingCarefully|isCrouching|isShiftKeyDown"
g net.minecraft.client.Minecraft "public net.minecraft.client.player.LocalPlayer player|hitResult|crosshairPickEntity|public net.minecraft.client.multiplayer.ClientLevel level|getWindow|options"
g net.minecraft.world.entity.EquipmentSlot "public static final"
g net.minecraft.world.Container "public"
g net.minecraft.world.entity.ai.control.LookControl "setLookAt"
g net.minecraft.world.entity.monster.Creeper "getSwellDir|isIgnited|isPowered"
g net.minecraft.world.entity.NeutralMob "public"
g net.minecraft.world.entity.TamableAnimal "isTame|getOwner"
g net.minecraft.world.phys.HitResult "getType|getLocation"
g net.minecraft.world.phys.BlockHitResult "getBlockPos|getDirection"
g net.minecraft.client.gui.components.AbstractWidget "setTooltip|active|visible|setMessage|getX|getY|setX|setY|getWidth"
g net.minecraft.client.gui.components.Tooltip "create"
g net.neoforged.neoforge.client.event.ScreenEvent\$Init\$Post "public"
