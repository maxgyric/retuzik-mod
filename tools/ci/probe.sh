#!/usr/bin/env bash
# Друкує лише сигнатури (javap), щоб звіряти API Minecraft 1.21.1 + NeoForge + GeckoLib. Без коду.
JAR=build/moddev/artifacts/neoforge-21.1.267.jar
GECKO=$(find ~/.gradle -name 'geckolib-neoforge-1.21.1-*.jar' ! -name '*sources*' | head -1)
CP="$JAR:$GECKO"
echo "gecko=$GECKO"
p() { echo "===== $1"; javap -cp "$CP" "$1" 2>&1 | cut -c1-260 | head -${2:-200}; }
g() { echo "===== $1 [$2]"; javap -cp "$CP" "$1" 2>&1 | grep -E "$2" | cut -c1-260 | head -60; }
p net.neoforged.neoforge.client.event.RegisterGuiLayersEvent
g net.neoforged.neoforge.client.gui.VanillaGuiLayers "HOTBAR|CHAT|OVERLAY|SUBTITLE|SELECTED"
p 'net.minecraft.client.gui.LayeredDraw$Layer'
g net.minecraft.client.DeltaTracker "get"
g net.minecraft.client.gui.GuiGraphics "drawString|fill\(|blit\(|renderItem|drawCenteredString|guiWidth|guiHeight|pose|renderTooltip|drawWordWrap|enableScissor|fillGradient"
g net.minecraft.client.gui.Gui "Height|overlayMessage|toolHighlight|public"
p net.neoforged.neoforge.common.extensions.IMenuTypeExtension
p net.neoforged.neoforge.network.IContainerFactory
g net.neoforged.neoforge.common.extensions.IPlayerExtension "openMenu"
p net.neoforged.neoforge.client.event.RegisterMenuScreensEvent
g net.minecraft.world.inventory.AbstractContainerMenu "public|protected"
g net.minecraft.world.SimpleContainer "public"
g net.minecraft.world.inventory.Slot "public"
g net.minecraft.client.gui.screens.inventory.AbstractContainerScreen "protected|public"
g net.minecraft.client.gui.screens.Screen "protected|public"
g net.minecraft.client.gui.components.Button "public|builder"
g 'net.minecraft.client.gui.components.Button$Builder' "public"
p net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
p net.neoforged.neoforge.network.registration.PayloadRegistrar
p net.minecraft.network.protocol.common.custom.CustomPacketPayload
p 'net.minecraft.network.protocol.common.custom.CustomPacketPayload$Type'
g net.neoforged.neoforge.network.PacketDistributor "public static"
g net.neoforged.neoforge.network.handling.IPayloadContext "player|enqueueWork|reply"
g net.minecraft.network.codec.StreamCodec "static.*composite|static.*of|unit|ofMember"
g net.minecraft.network.codec.ByteBufCodecs "public static final|public static"
p software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer
g software.bernie.geckolib.renderer.GeoEntityRenderer "addRenderLayer|getRenderLayers"
g net.minecraft.world.level.Level "destroyBlock|destroyBlockProgress|getRecipeManager|getDayTime|isDay|getMoonPhase|dragonFight|getDragonFight"
g net.minecraft.world.level.block.Block "getDrops|popResource|dropResources"
g net.minecraft.world.level.block.state.BlockBehaviour\$BlockStateBase "getDestroySpeed|requiresCorrectToolForDrops|getDestroyProgress|is\(|getBlock|isAir|canBeReplaced"
g net.minecraft.world.item.ItemStack "getDestroySpeed|isCorrectToolForDrops|hurtAndBreak|getRarity|isEnchanted|getHoverName|getDescriptionId|is\(|has\(|getItemHolder|getMaxDamage|getDamageValue"
g net.minecraft.world.item.crafting.RecipeManager "public"
g net.minecraft.world.item.crafting.Recipe "public"
g net.minecraft.world.item.crafting.Ingredient "public"
g net.minecraft.world.item.crafting.CraftingInput "public static|public"
g net.minecraft.world.item.crafting.RecipeHolder "public"
g net.minecraft.server.ServerAdvancementManager "public"
g net.minecraft.server.PlayerAdvancements "public"
g net.minecraft.advancements.AdvancementProgress "isDone"
g net.minecraft.world.level.StructureManager "public"
g net.minecraft.world.level.levelgen.structure.StructureStart "isValid|getStructure|getBoundingBox"
g net.minecraft.world.level.dimension.end.EndDragonFight "public"
g net.minecraft.world.level.portal.DimensionTransition "public|DO_NOTHING|PLAY|PLACE"
g net.minecraft.world.entity.Entity "changeDimension|teleportTo|canChangeDimensions|isInWater|isInLava|isOnFire|getRootVehicle|getVehicle|level\(\)"
p net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent
g 'net.neoforged.neoforge.event.entity.player.PlayerEvent$PlayerChangedDimensionEvent' "public"
g 'net.neoforged.neoforge.event.entity.player.PlayerEvent$ItemCraftedEvent' "public"
g 'net.neoforged.neoforge.event.entity.player.PlayerEvent$ItemSmeltedEvent' "public"
g net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent\$Post "public"
g net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent "public"
g net.neoforged.neoforge.event.entity.player.PlayerBrewedPotionEvent "public"
g net.neoforged.neoforge.event.entity.player.ItemFishedEvent "public"
g net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent "public"
g 'net.neoforged.neoforge.event.level.BlockEvent$BreakEvent' "public"
g net.neoforged.neoforge.event.entity.living.LivingDeathEvent "public"
g net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent "public"
g net.neoforged.neoforge.event.entity.EntityJoinLevelEvent "public"
g 'net.neoforged.neoforge.event.tick.PlayerTickEvent$Post' "public"
g net.neoforged.neoforge.event.entity.player.AnvilRepairEvent "public"
g net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent "public"
ls_ev() { unzip -l "$JAR" | grep -oE "net/neoforged/neoforge/event/[a-z/]+/[A-Za-z]+(Enchant|Bonemeal|Tame|Mount|Use)[A-Za-z$]*\.class" | head -30; }
ls_ev
g net.neoforged.neoforge.common.ModConfigSpec "public"
g 'net.neoforged.neoforge.common.ModConfigSpec$Builder' "public"
g net.neoforged.fml.ModContainer "registerConfig|registerExtensionPoint"
g net.minecraft.world.entity.LivingEntity "die\(|setItemSlot|getItemBySlot|getMainHandItem|doHurtTarget|swing\(|canPickUpLoot|pickUpItem|take\(|isDeadOrDying|checkTotemDeathProtection|getAttributeValue"
g net.minecraft.world.entity.Mob "doHurtTarget|setTarget|getTarget|isWithinMeleeAttackRange|pickUpItem|wantsToPickUp|canHoldItem|setDropChance|setGuaranteedDrop|equipItemIfPossible|onItemPickup"
g net.minecraft.world.damagesource.DamageSource "is\(|getMsgId|getDirectEntity"
g net.minecraft.world.damagesource.DamageTypes "GENERIC_KILL|FELL_OUT|OUT_OF_WORLD"
g net.minecraft.tags.DamageTypeTags "BYPASSES_INVULN|IS_FIRE|IS_EXPLOSION|IS_PROJECTILE"
g net.neoforged.neoforge.common.Tags\$Items "ORES|INGOTS|GEMS|SEEDS|FOODS|TOOLS|ARMORS|DUSTS|RAW_MATERIALS|MUSIC_DISCS|NUGGETS|CROPS|FOODS_RAW|FOODS_COOKED|ENDER_PEARLS|RODS|TOOLS_|MELEE"
g net.neoforged.neoforge.common.Tags\$Blocks "ORES|CHESTS|STORAGE|GLASS"
g net.minecraft.tags.ItemTags "PICKAXES|AXES|SWORDS|SHOVELS|HOES|LOGS|PLANKS|BOATS|SAPLINGS|FLOWERS|HEAD_ARMOR|TRIM|ARROWS|COALS|SAPLINGS|SMALL_FLOWERS|BEDS|WOOL"
g net.minecraft.tags.BlockTags "LOGS|LEAVES|BEDS|MINEABLE|INCORRECT_FOR|NEEDS_|DOORS|CAMPFIRES|CROPS|FLOWERS|BASE_STONE"
g net.minecraft.world.item.Item "getDescriptionId|getDefaultInstance|builtInRegistryHolder|getName"
g net.minecraft.world.item.Rarity "COMMON|EPIC|RARE|UNCOMMON"
g net.minecraft.core.component.DataComponents "RARITY|FOOD|TOOL|JUKEBOX|ENCHANTMENTS|POTION_CONTENTS|ATTRIBUTE_MODIFIERS|CUSTOM_NAME|STORED_ENCH"
g net.minecraft.world.level.block.entity.BaseContainerBlockEntity "public"
g net.minecraft.world.level.block.entity.ChestBlockEntity "public"
g net.minecraft.world.level.block.ChestBlock "getContainer|public static"
g net.minecraft.world.entity.ai.village.poi.PoiManager "public"
g net.minecraft.world.level.block.BedBlock "public static|PART|OCCUPIED"
g net.minecraft.server.level.ServerLevel "structureManager|getEntity\(|getPoiManager|findNearestMapStructure|getDragonFight|players"
g net.minecraft.world.entity.item.ItemEntity "public"
g net.minecraft.world.entity.boss.enderdragon.EnderDragon "public"
g net.minecraft.client.KeyMapping "public"
p net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent
g net.minecraft.world.entity.player.Inventory "public"
g net.minecraft.world.entity.projectile.Projectile "getOwner"
g net.minecraft.world.entity.ai.attributes.Attributes "SAFE_FALL|STEP|ARMOR|ATTACK_SPEED|BLOCK_BREAK|ENTITY_INTERACTION"
