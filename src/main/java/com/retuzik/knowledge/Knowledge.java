package com.retuzik.knowledge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Знання Ретузіка про світ Minecraft. Ключі з префіксом категорії:
 *   item:minecraft:diamond, block:minecraft:obsidian, mob:minecraft:ghast, biome:minecraft:lush_caves,
 *   dim:minecraft:the_nether, structure:minecraft:fortress, mech:smelting, recipe:minecraft:stick, boss:ender_dragon.
 * Для кожного ключа — рівень знання, скільки разів бачив, скільки разів користувався сам і чи вже коментував.
 * Усе зберігається між сесіями компактно (одне число на ключ).
 */
public final class Knowledge {
    /** Скільки ключів максимум (у ванільній грі різних речей ~3000 — із запасом). */
    private static final int CAP = 6000;

    public static final class Entry {
        public KnowledgeLevel level = KnowledgeLevel.UNKNOWN;
        public int seen;
        public int used;
        /** Уже реагував уголос на першу зустріч. */
        public boolean commented;

        int pack() {
            return (level.ordinal() & 7) | (Math.min(seen, 4095) << 3) | (Math.min(used, 4095) << 15) | (commented ? 1 << 27 : 0);
        }

        static Entry unpack(int v) {
            Entry e = new Entry();
            e.level = KnowledgeLevel.byId(v & 7);
            e.seen = (v >>> 3) & 4095;
            e.used = (v >>> 15) & 4095;
            e.commented = (v & (1 << 27)) != 0;
            return e;
        }
    }

    /** Як саме зустрівся з річчю. */
    public enum Contact {
        /** побачив здалеку / на землі / у світі */
        SAW,
        /** роздивився зблизька (гравець показав, тримав у руці, підібрав) */
        EXAMINED,
        /** бачив, як нею користуються, або дізнався призначення */
        OBSERVED_USE,
        /** скористався сам (зʼїв, добув, скрафтив, вдягнув) */
        USED
    }

    private final Map<String, Entry> entries = new HashMap<>();

    public Entry get(String key) {
        Entry e = entries.get(key);
        return e != null ? e : EMPTY;
    }

    private static final Entry EMPTY = new Entry();

    public KnowledgeLevel level(String key) {
        return get(key).level;
    }

    public boolean knows(String key, KnowledgeLevel atLeast) {
        return level(key).atLeast(atLeast);
    }

    /**
     * Записати зустріч. Рівень росте поступово: за один погляд усього не дізнаєшся.
     * learning — множник швидкості навчання (налаштування × навички).
     * @return рівень ДО цієї зустрічі.
     */
    public KnowledgeLevel touch(String key, Contact contact, float learning) {
        Entry e = entries.get(key);
        if (e == null) {
            if (entries.size() >= CAP) return KnowledgeLevel.MASTERED; // захист від переповнення
            e = new Entry();
            entries.put(key, e);
        }
        KnowledgeLevel before = e.level;
        int bonus = learning >= 2f ? 1 : 0;
        switch (contact) {
            case SAW -> {
                e.seen++;
                if (e.level == KnowledgeLevel.UNKNOWN) e.level = KnowledgeLevel.NOTICED;
                else if (e.level == KnowledgeLevel.NOTICED && e.seen >= Math.max(2, 6 - bonus * 3)) e.level = KnowledgeLevel.INTERESTED;
            }
            case EXAMINED -> {
                e.seen++;
                if (e.level.ordinal() < KnowledgeLevel.INTERESTED.ordinal()) e.level = KnowledgeLevel.INTERESTED;
                else if (e.level == KnowledgeLevel.INTERESTED && e.seen >= Math.max(2, 3 - bonus)) e.level = KnowledgeLevel.SURFACE;
            }
            case OBSERVED_USE -> {
                e.seen++;
                if (e.level.ordinal() < KnowledgeLevel.SURFACE.ordinal()) e.level = KnowledgeLevel.SURFACE;
                else if (e.level == KnowledgeLevel.SURFACE) e.level = KnowledgeLevel.PURPOSE;
            }
            case USED -> {
                e.used++;
                if (e.level.ordinal() < KnowledgeLevel.USED.ordinal()) e.level = KnowledgeLevel.USED;
                else if (e.level == KnowledgeLevel.USED && e.used >= Math.max(3, Mth.floor(10 / Math.max(0.5f, learning)))) {
                    e.level = KnowledgeLevel.MASTERED;
                }
            }
        }
        return before;
    }

    /** Одразу підняти рівень (напр. «зрозумів рецепт»). */
    public void raise(String key, KnowledgeLevel to) {
        Entry e = entries.computeIfAbsent(key, k -> new Entry());
        if (!e.level.atLeast(to)) e.level = to;
    }

    public void markCommented(String key) {
        Entry e = entries.computeIfAbsent(key, k -> new Entry());
        e.commented = true;
    }

    public boolean commented(String key) {
        return get(key).commented;
    }

    public int count(String prefix, KnowledgeLevel atLeast) {
        int n = 0;
        for (Map.Entry<String, Entry> en : entries.entrySet()) {
            if (en.getKey().startsWith(prefix) && en.getValue().level.atLeast(atLeast)) n++;
        }
        return n;
    }

    public int size() {
        return entries.size();
    }

    public void forEach(BiConsumer<String, Entry> action) {
        entries.forEach(action);
    }

    public Map<String, Entry> view() {
        return Collections.unmodifiableMap(entries);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Version", 1);
        CompoundTag k = new CompoundTag();
        entries.forEach((key, e) -> k.putInt(key, e.pack()));
        t.put("K", k);
        return t;
    }

    public void load(CompoundTag t) {
        entries.clear();
        CompoundTag k = t.getCompound("K");
        for (String key : k.getAllKeys()) {
            if (entries.size() >= CAP) break;
            entries.put(key, Entry.unpack(k.getInt(key)));
        }
    }
}
