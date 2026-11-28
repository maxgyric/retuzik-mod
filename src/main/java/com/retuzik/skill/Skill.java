package com.retuzik.skill;

import java.util.List;
import java.util.Locale;

/**
 * Напрямки розвитку (п. 17 ТЗ), згруповані у розділи. У кожної навички — колір, значок і власне
 * дерево вмінь ({@link Perk}): вузли відкриваються з рівнем навички, і кожен вузол описує те,
 * що Ретузік справді починає вміти в коді (див. відповідні заняття мозку).
 * Назви й описи — у мовних файлах: retuzik.skill.&lt;key&gt; / retuzik.perk.&lt;key&gt;.&lt;perk&gt;.
 */
public enum Skill {
    // ---- Виживання
    SURVIVAL(Section.SURVIVAL, 0x5DBB63, "golden_apple", List.of(
            new Perk("own_food", 1, -1, "bread"),
            new Perk("shelter", 2, 0, "oak_leaves"),
            new Perk("chest_food", 3, 1, "chest"),
            new Perk("home_night", 4, 2, "red_bed"),
            new Perk("armor_self", 6, 3, "iron_chestplate"),
            new Perk("tough", 8, 4, "totem_of_undying"),
            new Perk("quick_heal", 10, 5, "glistering_melon_slice"))),
    FORAGING(Section.SURVIVAL, 0xD9534F, "sweet_berries", List.of(
            new Perk("berries", 0, -1, "sweet_berries"),
            new Perk("stock", 2, 0, "bundle"),
            new Perk("cave_berries", 3, 1, "glow_berries"),
            new Perk("mushrooms", 5, 2, "red_mushroom"),
            new Perk("generous", 7, 3, "cake"))),
    HUNTING(Section.SURVIVAL, 0xB5653A, "porkchop", List.of(
            new Perk("small_game", 1, -1, "chicken"),
            new Perk("big_game", 3, 0, "beef"),
            new Perk("stalker", 5, 1, "rabbit_foot"),
            new Perk("predator", 8, 2, "leather"))),
    FISHING(Section.SURVIVAL, 0x3FA9D6, "cod", List.of(
            new Perk("paws", 0, -1, "cod"),
            new Perk("salmon", 2, 0, "salmon"),
            new Perk("quick_paws", 4, 1, "tropical_fish"),
            new Perk("master_fisher", 7, 2, "fishing_rod"))),
    // ---- Робота
    GATHERING(Section.WORK, 0x9C7A52, "iron_pickaxe", List.of(
            new Perk("wood", 0, -1, "oak_log"),
            new Perk("stone", 1, 0, "coal"),
            new Perk("iron", 3, 1, "raw_iron"),
            new Perk("whole_tree", 4, 0, "iron_axe"),
            new Perk("diamond", 5, 2, "diamond"),
            new Perk("emerald", 7, 4, "emerald"),
            new Perk("swift", 9, 5, "golden_pickaxe"))),
    CRAFTING(Section.WORK, 0xE0A93B, "crafting_table", List.of(
            new Perk("small", 0, -1, "stick"),
            new Perk("table", 2, 0, "crafting_table"),
            new Perk("quick_learn", 3, 1, "book"),
            new Perk("figure_out", 4, 2, "writable_book"),
            new Perk("master", 7, 3, "anvil"))),
    INDEPENDENCE(Section.WORK, 0x8E6CCF, "compass", List.of(
            new Perk("own_work", 2, -1, "wooden_axe"),
            new Perk("own_craft", 3, 0, "stone_pickaxe"),
            new Perk("tidy", 4, 1, "barrel"),
            new Perk("trusted", 6, 2, "name_tag"))),
    BUILDING(Section.WORK, 0x8D6E63, "bricks", List.of(
            new Perk("scaffold", 1, -1, "dirt"),
            new Perk("bridge", 2, 0, "oak_planks"),
            new Perk("hut", 2, 0, "white_bed"),
            new Perk("house", 3, 2, "oak_door"),
            new Perk("pillar", 4, 0, "scaffolding"),
            new Perk("torch", 6, 1, "torch"),
            new Perk("builder_pro", 8, 4, "bricks"))),
    // ---- Бій
    COMBAT(Section.COMBAT, 0xE04848, "iron_sword", List.of(
            new Perk("first_blow", 1, -1, "wooden_sword"),
            new Perk("archers", 3, 0, "bow"),
            new Perk("retreat", 4, 1, "shield"),
            new Perk("alone", 5, 1, "iron_sword"),
            new Perk("nether_foes", 7, 3, "blaze_rod"),
            new Perk("blade_master", 10, 4, "netherite_sword"))),
    STEALTH(Section.COMBAT, 0x4A5A7A, "sculk_sensor", List.of(
            new Perk("soft_paws", 1, -1, "white_wool"),
            new Perk("sneak_sculk", 3, 0, "sculk_sensor"),
            new Perk("unseen", 6, 1, "carved_pumpkin"))),
    // ---- Мандри
    NAVIGATION(Section.TRAVEL, 0x45B7A8, "map", List.of(
            new Perk("steady", 1, -1, "leather_boots"),
            new Perk("unstuck", 2, 0, "ladder"),
            new Perk("pathfinder", 5, 1, "filled_map"),
            new Perk("runner", 8, 2, "feather"))),
    SWIMMING(Section.TRAVEL, 0x2F7FE0, "water_bucket", List.of(
            new Perk("floats", 1, -1, "oak_boat"),
            new Perk("swimmer", 3, 0, "kelp"),
            new Perk("fish_like", 5, 1, "heart_of_the_sea"),
            new Perk("dolphin", 8, 2, "nautilus_shell"))),
    ACROBATICS(Section.TRAVEL, 0x4FC3F7, "rabbit_foot", List.of(
            new Perk("hop", 0, -1, "slime_ball"),
            new Perk("gap", 2, 0, "rabbit_foot"),
            new Perk("long_jump", 5, 1, "feather"),
            new Perk("soft_landing", 7, 2, "hay_block"))),
    EXPLORATION(Section.TRAVEL, 0x6EC24A, "spyglass", List.of(
            new Perk("wander", 1, -1, "grass_block"),
            new Perk("caves", 3, 0, "torch"),
            new Perk("far", 5, 1, "compass"),
            new Perk("explorer", 8, 2, "elytra"))),
    PERCEPTION(Section.TRAVEL, 0xF2C14E, "ender_eye", List.of(
            new Perk("alert", 1, -1, "bell"),
            new Perk("ore_eye", 3, 0, "iron_ore"),
            new Perk("danger_sense", 5, 1, "creeper_head"),
            new Perk("eagle_eye", 8, 2, "spyglass"))),
    // ---- Характер
    FRIENDSHIP(Section.HEART, 0xF07AB8, "poppy", List.of(
            new Perk("trust", 1, -1, "poppy"),
            new Perk("listens", 3, 0, "lead"),
            new Perk("presents", 4, 1, "chest"),
            new Perk("devoted", 6, 2, "golden_apple"),
            new Perk("forgiving", 7, 2, "cake"),
            new Perk("best_friend", 9, 3, "enchanted_golden_apple"))),
    BRAVERY(Section.HEART, 0xFF8A65, "shield", List.of(
            new Perk("steady", 1, -1, "iron_nugget"),
            new Perk("thunder", 3, 0, "lightning_rod"),
            new Perk("dark_ok", 4, 0, "lantern"),
            new Perk("hero", 7, 2, "totem_of_undying")));

    /** Розділ меню навичок. */
    public enum Section {
        SURVIVAL(0x5DBB63), WORK(0xE0A93B), COMBAT(0xE04848), TRAVEL(0x45B7A8), HEART(0xF07AB8);

        public final int color;

        Section(int color) {
            this.color = color;
        }

        public String langKey() {
            return "retuzik.section." + name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Вузол дерева. level — з якого рівня навички відкривається; parent — індекс батьківського
     * вузла в списку (−1 — корінь); icon — id предмета-значка.
     */
    public record Perk(String key, int level, int parent, String icon) {}

    public final Section section;
    public final int color;
    public final String icon;
    public final List<Perk> perks;

    Skill(Section section, int color, String icon, List<Perk> perks) {
        this.section = section;
        this.color = color;
        this.icon = icon;
        this.perks = perks;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String langKey() {
        return "retuzik.skill." + key();
    }

    /** Українська назва (для логів і команд). */
    public String label() {
        return key();
    }

    public static Skill byKey(String k) {
        for (Skill s : values()) if (s.key().equals(k)) return s;
        return null;
    }
}
