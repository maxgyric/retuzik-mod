package com.retuzik.knowledge;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.SaddleItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Автоматичне розпізнавання вмісту гри (п. 44 ТЗ): спершу за класами й компонентами предметів,
 * потім за тегами, і лише потім — за назвою. Результат кешується.
 * Окремо — «звідки родом» річ (звичайний світ / Незер / Край), без змішування вимірів.
 */
public final class ContentClassifier {
    public enum Origin { OVERWORLD, NETHER, END }

    private static final Map<Item, ContentKind> ITEM_CACHE = new IdentityHashMap<>();
    private static final Map<Block, ContentKind> BLOCK_CACHE = new IdentityHashMap<>();

    private static final Set<String> TROPHIES = Set.of(
            "dragon_egg", "dragon_head", "nether_star", "elytra", "totem_of_undying", "heart_of_the_sea",
            "wither_skeleton_skull", "trident", "mace", "heavy_core", "enchanted_golden_apple", "beacon",
            "echo_shard", "recovery_compass", "conduit", "nautilus_shell");
    private static final Set<String> MOB_DROPS = Set.of(
            "string", "bone", "gunpowder", "slime_ball", "ender_pearl", "blaze_rod", "blaze_powder", "ghast_tear",
            "magma_cream", "spider_eye", "fermented_spider_eye", "leather", "feather", "rabbit_hide", "rabbit_foot",
            "ink_sac", "glow_ink_sac", "phantom_membrane", "shulker_shell", "turtle_scute", "armadillo_scute",
            "prismarine_shard", "prismarine_crystals", "breeze_rod", "wind_charge", "honeycomb", "egg",
            "bone_meal", "arrow", "dragon_breath", "experience_bottle");
    private static final Set<String> UTILITY = Set.of(
            "compass", "clock", "map", "filled_map", "spyglass", "lead", "name_tag", "book", "writable_book",
            "written_book", "bundle", "ender_eye", "firework_rocket", "goat_horn", "brush", "carrot_on_a_stick",
            "warped_fungus_on_a_stick", "flint", "stick", "paper", "sugar", "glass_bottle", "bowl", "item_frame",
            "glow_item_frame", "painting", "armor_stand", "end_crystal", "fire_charge", "snowball", "wolf_armor",
            "ominous_bottle", "trial_key", "ominous_trial_key", "knowledge_book", "debug_stick");
    private static final Set<String> WORKSTATIONS = Set.of(
            "crafting_table", "furnace", "blast_furnace", "smoker", "chest", "trapped_chest", "barrel", "anvil",
            "chipped_anvil", "damaged_anvil", "enchanting_table", "brewing_stand", "smithing_table", "grindstone",
            "loom", "cartography_table", "fletching_table", "stonecutter", "lectern", "composter", "bell", "beacon",
            "conduit", "respawn_anchor", "lodestone", "ender_chest", "jukebox", "campfire", "soul_campfire",
            "crafter", "decorated_pot", "chiseled_bookshelf", "bookshelf", "cauldron", "water_cauldron",
            "lava_cauldron", "beehive", "bee_nest", "spawner", "trial_spawner", "vault", "end_portal_frame");
    private static final Set<String> DANGER_BLOCKS = Set.of(
            "magma_block", "cactus", "campfire", "soul_campfire", "sweet_berry_bush", "powder_snow", "wither_rose",
            "pointed_dripstone", "sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker", "fire", "soul_fire",
            "tnt", "spawner", "trial_spawner", "cobweb", "lava");

    private static final Set<String> NETHER = Set.of(
            "netherrack", "nether_bricks", "nether_brick", "nether_brick_fence", "nether_brick_stairs",
            "nether_brick_slab", "nether_brick_wall", "cracked_nether_bricks", "chiseled_nether_bricks",
            "red_nether_bricks", "red_nether_brick_stairs", "red_nether_brick_slab", "red_nether_brick_wall",
            "nether_wart", "nether_wart_block", "warped_wart_block", "soul_sand", "soul_soil", "basalt",
            "polished_basalt", "glowstone", "glowstone_dust", "quartz", "nether_quartz_ore", "nether_gold_ore",
            "ancient_debris", "magma_cream", "blaze_rod", "blaze_powder", "ghast_tear", "shroomlight",
            "crying_obsidian", "respawn_anchor", "lodestone", "piglin_head", "wither_skeleton_skull", "wither_rose",
            "music_disc_pigstep", "piglin_banner_pattern", "warped_fungus_on_a_stick", "twisting_vines",
            "weeping_vines", "nether_sprouts", "quartz_block", "quartz_bricks", "quartz_pillar", "chiseled_quartz_block",
            "smooth_quartz", "quartz_stairs", "quartz_slab", "smooth_quartz_stairs", "smooth_quartz_slab",
            "gilded_blackstone", "nether_star", "netherite_upgrade_smithing_template", "magma_block");
    private static final Set<String> END = Set.of(
            "end_stone", "end_stone_bricks", "end_stone_brick_stairs", "end_stone_brick_slab", "end_stone_brick_wall",
            "end_rod", "chorus_fruit", "popped_chorus_fruit", "chorus_flower", "chorus_plant", "shulker_shell",
            "elytra", "dragon_egg", "dragon_head", "dragon_breath", "end_crystal", "purpur_block", "purpur_pillar",
            "purpur_stairs", "purpur_slab", "music_disc_otherside_never");

    private ContentClassifier() {}

    public static ResourceLocation id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    public static ResourceLocation id(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block);
    }

    public static String itemKey(Item item) {
        return "item:" + id(item);
    }

    public static String blockKey(Block block) {
        return "block:" + id(block);
    }

    /** Вид предмета (з урахуванням компонентів конкретного стека: зачаровано, зілля, їжа). */
    public static ContentKind kind(ItemStack stack) {
        if (stack.has(DataComponents.STORED_ENCHANTMENTS)) return ContentKind.ENCHANTED;
        ContentKind k = kind(stack.getItem());
        if (k == ContentKind.MISC && stack.has(DataComponents.FOOD)) return ContentKind.FOOD;
        return k;
    }

    public static synchronized ContentKind kind(Item item) {
        return ITEM_CACHE.computeIfAbsent(item, ContentClassifier::classifyItem);
    }

    private static ContentKind classifyItem(Item item) {
        String path = id(item).getPath();
        ItemStack st = item.getDefaultInstance();
        if (TROPHIES.contains(path)) return ContentKind.TROPHY;
        if (st.has(DataComponents.JUKEBOX_PLAYABLE)) return ContentKind.DISC;
        if (item instanceof SwordItem || item instanceof BowItem || item instanceof CrossbowItem
                || item instanceof TridentItem || item instanceof MaceItem) return ContentKind.WEAPON;
        if (item instanceof DiggerItem || item instanceof ShearsItem || item instanceof FishingRodItem
                || item instanceof FlintAndSteelItem) return ContentKind.TOOL;
        if (item instanceof ArmorItem || item instanceof ShieldItem || item instanceof ElytraItem) return ContentKind.ARMOR;
        if (item instanceof PotionItem || st.has(DataComponents.POTION_CONTENTS)) return ContentKind.POTION;
        if (item instanceof SmithingTemplateItem) return ContentKind.TEMPLATE;
        if (st.has(DataComponents.FOOD)) return ContentKind.FOOD;
        if (item instanceof BoatItem || item instanceof MinecartItem || item instanceof SaddleItem
                || st.is(ItemTags.BOATS) || st.is(ItemTags.CHEST_BOATS)) return ContentKind.TRANSPORT;
        if (item instanceof SpawnEggItem) return ContentKind.SPAWN_EGG;
        if (item instanceof DyeItem) return ContentKind.DYE;
        if (path.equals("bucket") || path.endsWith("_bucket")) return ContentKind.BUCKET;
        if (st.is(Tags.Items.ORES)) return ContentKind.ORE;
        if (st.is(Tags.Items.GEMS)) return ContentKind.GEM;
        if (st.is(Tags.Items.INGOTS)) return ContentKind.INGOT;
        if (st.is(Tags.Items.NUGGETS)) return ContentKind.NUGGET;
        if (st.is(Tags.Items.DUSTS)) return ContentKind.DUST;
        if (path.startsWith("raw_") && !(item instanceof BlockItem)) return ContentKind.RAW;
        if (MOB_DROPS.contains(path)) return ContentKind.MOB_DROP;
        if (UTILITY.contains(path)) return ContentKind.UTILITY;
        if (path.endsWith("_seeds") || path.equals("cocoa_beans") || path.equals("nether_wart")) return ContentKind.SEEDS;
        if (st.is(ItemTags.SAPLINGS) || st.is(ItemTags.FLOWERS)) return ContentKind.PLANT;
        if (item instanceof BlockItem bi) return kind(bi.getBlock());
        return ContentKind.MISC;
    }

    public static synchronized ContentKind kind(Block block) {
        return BLOCK_CACHE.computeIfAbsent(block, ContentClassifier::classifyBlock);
    }

    private static ContentKind classifyBlock(Block block) {
        String path = id(block).getPath();
        BlockState s = block.defaultBlockState();
        if (block instanceof LiquidBlock) return path.contains("lava") ? ContentKind.DANGER : ContentKind.FLUID;
        if (block instanceof BaseFireBlock || DANGER_BLOCKS.contains(path) || block instanceof CactusBlock) return ContentKind.DANGER;
        if (s.is(Tags.Blocks.ORES)) return ContentKind.ORE;
        if (s.is(Tags.Blocks.STORAGE_BLOCKS)) return ContentKind.PRECIOUS_BLOCK;
        if (WORKSTATIONS.contains(path) || path.endsWith("_bed") || path.endsWith("shulker_box")) return ContentKind.WORKSTATION;
        if (block instanceof DiodeBlock || block instanceof RedStoneWireBlock || block instanceof PistonBaseBlock
                || block instanceof LeverBlock || block instanceof ButtonBlock || block instanceof DispenserBlock
                || block instanceof HopperBlock || block instanceof ObserverBlock || block instanceof TntBlock
                || block instanceof NoteBlock || block instanceof RedstoneLampBlock || block instanceof BasePressurePlateBlock
                || block instanceof BaseRailBlock || path.startsWith("redstone") || path.equals("target")
                || path.equals("daylight_detector") || path.equals("tripwire_hook") || path.equals("sculk_sensor"))
            return ContentKind.MECHANISM;
        if (s.is(BlockTags.LOGS) || s.is(BlockTags.PLANKS)) return ContentKind.WOOD;
        if (s.is(BlockTags.LEAVES)) return ContentKind.LEAVES;
        if (block instanceof BushBlock || block instanceof SugarCaneBlock || path.contains("vine")
                || path.contains("bamboo") || path.contains("mushroom") || path.contains("kelp")) return ContentKind.PLANT;
        if (s.is(Tags.Blocks.GLASS_BLOCKS) || s.is(Tags.Blocks.GLASS_PANES)) return ContentKind.GLASS;
        if (s.getLightEmission() >= 10) return ContentKind.LIGHT;
        if (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || path.equals("gravel") || path.equals("clay")
                || path.contains("snow") || path.equals("mud")) return ContentKind.SOIL;
        if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || path.contains("stone")
                || path.contains("cobble") || path.contains("deepslate") || path.contains("granite")
                || path.contains("diorite") || path.contains("andesite") || path.contains("tuff")
                || path.contains("basalt") || path.contains("obsidian")) return ContentKind.STONE;
        return ContentKind.BUILDING;
    }

    public static Origin origin(ResourceLocation id) {
        String p = id.getPath();
        if (END.contains(p) || p.startsWith("purpur") || p.endsWith("shulker_box")) return Origin.END;
        if (NETHER.contains(p) || p.startsWith("netherite") || p.startsWith("crimson") || p.startsWith("warped")
                || p.startsWith("blackstone") || p.startsWith("polished_blackstone") || p.startsWith("soul_")) {
            return Origin.NETHER;
        }
        return Origin.OVERWORLD;
    }

    /** Наскільки річ «цікава» сама по собі (для вирішення, чи варто коментувати). 0..1 */
    public static float curiosityOf(ContentKind k) {
        return switch (k) {
            case TROPHY, DISC, TEMPLATE, ENCHANTED -> 1.0f;
            case GEM, POTION, WEAPON, ARMOR, ORE, PRECIOUS_BLOCK, SPAWN_EGG -> 0.85f;
            case TOOL, INGOT, TRANSPORT, MECHANISM, WORKSTATION, DANGER, MOB_DROP, UTILITY -> 0.7f;
            case FOOD, RAW, DUST, NUGGET, BUCKET, LIGHT, FLUID, SEEDS, PLANT -> 0.55f;
            case GLASS, DYE, MISC -> 0.4f;
            case WOOD, LEAVES, STONE, SOIL, BUILDING -> 0.25f;
        };
    }
}
