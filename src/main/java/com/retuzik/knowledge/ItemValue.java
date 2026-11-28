package com.retuzik.knowledge;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;

import java.util.Map;

/**
 * Оцінка цінності предмета (п. 32 ТЗ): рідкість, корисність, складність отримання,
 * доречність на поточному етапі гри і власний інтерес Ретузіка. Не статична:
 * деревʼяна кирка цінна на початку і майже марна, коли вже є залізо.
 */
public final class ItemValue {
    private static final Map<String, Float> OVERRIDES = Map.ofEntries(
            Map.entry("dragon_egg", 1.0f), Map.entry("nether_star", 0.97f), Map.entry("elytra", 0.97f),
            Map.entry("totem_of_undying", 0.95f), Map.entry("enchanted_golden_apple", 0.95f),
            Map.entry("netherite_ingot", 0.95f), Map.entry("netherite_upgrade_smithing_template", 0.9f),
            Map.entry("ancient_debris", 0.9f), Map.entry("netherite_scrap", 0.88f), Map.entry("heart_of_the_sea", 0.88f),
            Map.entry("trident", 0.88f), Map.entry("mace", 0.9f), Map.entry("heavy_core", 0.88f), Map.entry("beacon", 0.95f),
            Map.entry("dragon_head", 0.92f), Map.entry("diamond", 0.75f), Map.entry("diamond_block", 0.85f),
            Map.entry("emerald", 0.6f), Map.entry("echo_shard", 0.75f), Map.entry("golden_apple", 0.7f),
            Map.entry("shulker_shell", 0.75f), Map.entry("shulker_box", 0.8f), Map.entry("ender_pearl", 0.5f),
            Map.entry("blaze_rod", 0.55f), Map.entry("ghast_tear", 0.6f), Map.entry("music_disc_pigstep", 0.8f),
            Map.entry("music_disc_otherside", 0.8f), Map.entry("music_disc_5", 0.8f), Map.entry("music_disc_relic", 0.8f),
            Map.entry("music_disc_creator", 0.8f), Map.entry("music_disc_precipice", 0.75f), Map.entry("lapis_lazuli", 0.35f),
            Map.entry("redstone", 0.35f), Map.entry("iron_ingot", 0.45f), Map.entry("gold_ingot", 0.45f),
            Map.entry("copper_ingot", 0.2f), Map.entry("coal", 0.2f), Map.entry("amethyst_shard", 0.35f),
            Map.entry("obsidian", 0.4f), Map.entry("crying_obsidian", 0.45f), Map.entry("wither_skeleton_skull", 0.85f),
            Map.entry("end_crystal", 0.7f), Map.entry("recovery_compass", 0.7f), Map.entry("nautilus_shell", 0.55f),
            Map.entry("saddle", 0.55f), Map.entry("name_tag", 0.55f), Map.entry("experience_bottle", 0.5f),
            Map.entry("dirt", 0.02f), Map.entry("cobblestone", 0.03f), Map.entry("rotten_flesh", 0.04f));

    private ItemValue() {}

    /** Етап гравця 0..6 (див. PlayerProgress). Повертає 0..1. */
    public static float of(ItemStack stack, int stage) {
        if (stack.isEmpty()) return 0;
        String path = ContentClassifier.id(stack.getItem()).getPath();
        Float o = OVERRIDES.get(path);
        float v;
        if (o != null) {
            v = o;
        } else {
            Rarity r = stack.getRarity();
            v = r == Rarity.EPIC ? 0.85f : r == Rarity.RARE ? 0.65f : r == Rarity.UNCOMMON ? 0.42f : 0.12f;
            ContentKind k = ContentClassifier.kind(stack);
            v = Math.max(v, switch (k) {
                case TROPHY -> 0.85f;
                case DISC, TEMPLATE -> 0.6f;
                case GEM, ENCHANTED -> 0.5f;
                case POTION, WEAPON, ARMOR, TOOL -> 0.3f;
                case INGOT, ORE, PRECIOUS_BLOCK, SPAWN_EGG -> 0.3f;
                case FOOD, TRANSPORT, MECHANISM, WORKSTATION, MOB_DROP, UTILITY -> 0.18f;
                default -> 0.06f;
            });
        }
        // інструменти й зброя: цінність залежить від того, чи це крок уперед для поточного етапу
        if (stack.getItem() instanceof TieredItem ti) {
            int tier = tierIndex(ti.getTier());
            int expected = Math.min(5, stage);   // 0 дерево … 5 незерит
            if (tier < expected - 1) v *= 0.35f;  // застаріле
            else if (tier > expected) v = Math.min(1f, v + 0.2f); // краще, ніж маємо
        }
        if (stack.isEnchanted()) v = Math.min(1f, v + 0.15f);
        if (stack.has(DataComponents.CUSTOM_NAME)) v = Math.min(1f, v + 0.05f);
        return Math.max(0f, Math.min(1f, v));
    }

    public static int tierIndex(Tier t) {
        if (t == Tiers.WOOD) return 0;
        if (t == Tiers.GOLD) return 1;
        if (t == Tiers.STONE) return 1;
        if (t == Tiers.IRON) return 2;
        if (t == Tiers.DIAMOND) return 3;
        if (t == Tiers.NETHERITE) return 5;
        return 2;
    }
}
