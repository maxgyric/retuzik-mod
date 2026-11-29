package com.retuzik.settings;

import com.retuzik.config.RetuzikConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Locale;

/**
 * Налаштування поведінки саме цього Ретузіка (зберігаються разом із ним, змінюються в меню).
 * Загальний конфіг (config/retuzik-common.toml) — «верхня межа»: вимкнене там вимкнене всюди.
 * Пріоритети — множники для груп занять у мозку (0 — ніколи, 1 — як є, 2 — удвічі важливіше).
 */
public final class CatSettings {
    public enum Group {
        SAFETY, NEEDS, HOME, WORK, EXPLORE, SOCIAL;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** До якої групи належить заняття мозку (null — завжди як є, напр. доручення «стій»). */
        public static Group of(String activityId) {
            return switch (activityId) {
                case "flee", "wary", "boss_evade", "fight", "shelter" -> SAFETY;
                case "food", "forage", "hunt", "sleep", "rest" -> NEEDS;
                case "home", "deposit" -> HOME;
                case "gather_wood", "gather_ore", "gather_stone", "craft", "collect", "build" -> WORK;
                case "explore", "plan", "investigate", "hobby", "walk" -> EXPLORE;
                case "follow", "socialize", "idle" -> SOCIAL;
                default -> null;
            };
        }
    }

    public float chattiness = 1f;
    public boolean autonomousWork = true;
    public boolean takeFoodFromChests = true;
    public boolean breakBlocks = true;
    public boolean followThroughPortals = true;
    public boolean sounds = true;
    /** Одразу кидати тобі здобуте за дорученням (вимкнено: усе лишається в його рюкзаку). */
    public boolean giveLoot = false;
    private final EnumMap<Group, Float> weights = new EnumMap<>(Group.class);

    public CatSettings() {
        for (Group g : Group.values()) this.weights.put(g, 1f);
    }

    public float weight(Group g) {
        return this.weights.getOrDefault(g, 1f);
    }

    public void setWeight(Group g, float v) {
        this.weights.put(g, Mth.clamp(Math.round(v * 4) / 4f, 0f, 2f));
    }

    // ---- з урахуванням загального конфігу
    public double chat() {
        return RetuzikConfig.num(RetuzikConfig.CHATTINESS, 1.0) * this.chattiness;
    }

    public boolean autonomous() {
        return this.autonomousWork && RetuzikConfig.flag(RetuzikConfig.AUTONOMOUS_WORK, true);
    }

    public boolean chestFood() {
        return this.takeFoodFromChests && RetuzikConfig.flag(RetuzikConfig.TAKE_FOOD_FROM_CHESTS, true);
    }

    public boolean blocks() {
        return this.breakBlocks && RetuzikConfig.flag(RetuzikConfig.BREAK_BLOCKS, true);
    }

    public boolean portals() {
        return this.followThroughPortals && RetuzikConfig.flag(RetuzikConfig.FOLLOW_THROUGH_PORTALS, true);
    }

    /** Змінити з меню: key = chat | auto | chest | blocks | portals | sounds | w.<group>. */
    public void apply(String key, String value) {
        try {
            switch (key) {
                case "chat" -> this.chattiness = Mth.clamp(Float.parseFloat(value), 0f, 2f);
                case "auto" -> this.autonomousWork = Boolean.parseBoolean(value);
                case "chest" -> this.takeFoodFromChests = Boolean.parseBoolean(value);
                case "blocks" -> this.breakBlocks = Boolean.parseBoolean(value);
                case "portals" -> this.followThroughPortals = Boolean.parseBoolean(value);
                case "sounds" -> this.sounds = Boolean.parseBoolean(value);
                case "give" -> this.giveLoot = Boolean.parseBoolean(value);
                default -> {
                    if (key.startsWith("w.")) this.setWeight(Group.valueOf(key.substring(2).toUpperCase(Locale.ROOT)), Float.parseFloat(value));
                }
            }
        } catch (IllegalArgumentException ignored) {
            // зіпсоване значення — нічого не міняємо
        }
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putFloat("chat", this.chattiness);
        t.putBoolean("auto", this.autonomousWork);
        t.putBoolean("chest", this.takeFoodFromChests);
        t.putBoolean("blocks", this.breakBlocks);
        t.putBoolean("portals", this.followThroughPortals);
        t.putBoolean("sounds", this.sounds);
        t.putBoolean("give", this.giveLoot);
        CompoundTag w = new CompoundTag();
        this.weights.forEach((g, v) -> w.putFloat(g.key(), v));
        t.put("weights", w);
        return t;
    }

    public void load(CompoundTag t) {
        if (t.contains("chat")) this.chattiness = Mth.clamp(t.getFloat("chat"), 0f, 2f);
        if (t.contains("auto")) this.autonomousWork = t.getBoolean("auto");
        if (t.contains("chest")) this.takeFoodFromChests = t.getBoolean("chest");
        if (t.contains("blocks")) this.breakBlocks = t.getBoolean("blocks");
        if (t.contains("portals")) this.followThroughPortals = t.getBoolean("portals");
        if (t.contains("sounds")) this.sounds = t.getBoolean("sounds");
        if (t.contains("give")) this.giveLoot = t.getBoolean("give");
        CompoundTag w = t.getCompound("weights");
        for (Group g : Group.values()) if (w.contains(g.key())) this.setWeight(g, w.getFloat(g.key()));
    }
}
