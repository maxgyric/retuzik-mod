package com.retuzik.hobby;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Захоплення Ретузіка — те, чим він займається сам, коли ти нічого не просиш. Початкові вподобання
 * залежать від характеру; що частіше він чимось займається й що більше йому це вдається, то
 * сильніше любить. Так у кожного кота зʼявляються свої улюблені справи.
 */
public final class Hobbies {
    public enum Hobby {
        FLOWERS,     // збирає квіти в рюкзак
        MUSHROOMS,   // шукає гриби
        SUNBATHE,    // гріється на сонечку
        STALK,       // «полює» на тварин без шкоди: підкрадається пригнувшись і стрибає
        DECORATE,    // садить зібрані квіти біля свого ліжка
        BUILD,       // будує (навіс над ліжком, а з досвідом — що попросиш)
        WALKS;       // ходить гуляти сам і приносить цікаве

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final RetuzikEntity cat;
    private final Map<Hobby, Float> love = new EnumMap<>(Hobby.class);
    private boolean initialized;

    public Hobbies(RetuzikEntity cat) {
        this.cat = cat;
    }

    private void init() {
        if (this.initialized) return;
        this.initialized = true;
        var p = this.cat.mind().personality();
        var r = this.cat.getRandom();
        this.love.put(Hobby.FLOWERS, 0.3f + 0.4f * p.curiosity + 0.2f * r.nextFloat());
        this.love.put(Hobby.MUSHROOMS, 0.2f + 0.3f * p.curiosity + 0.2f * r.nextFloat());
        this.love.put(Hobby.SUNBATHE, 0.3f + 0.3f * (1 - p.playfulness) + 0.2f * r.nextFloat());
        this.love.put(Hobby.STALK, 0.25f + 0.5f * p.playfulness + 0.2f * r.nextFloat());
        this.love.put(Hobby.DECORATE, 0.2f + 0.3f * p.sociability + 0.2f * r.nextFloat());
        this.love.put(Hobby.BUILD, 0.15f + 0.3f * p.independence + 0.2f * r.nextFloat());
        this.love.put(Hobby.WALKS, 0.2f + 0.3f * p.independence + 0.3f * p.curiosity + 0.1f * r.nextFloat());
    }

    public float love(Hobby h) {
        this.init();
        return this.love.getOrDefault(h, 0.3f);
    }

    /** Позаймався — сподобалось (або ні). */
    public void enjoyed(Hobby h, float amount) {
        this.init();
        this.love.put(h, Mth.clamp(this.love(h) + amount, 0.05f, 1f));
    }

    public void set(Hobby h, float v) {
        this.init();
        this.love.put(h, Mth.clamp(v, 0.05f, 1f));
    }

    /** Найулюбленіші (для меню й розмов). */
    public java.util.List<Hobby> favourites(int n) {
        this.init();
        return this.love.entrySet().stream().sorted((a, b) -> Float.compare(b.getValue(), a.getValue()))
                .limit(n).map(Map.Entry::getKey).toList();
    }

    public CompoundTag save() {
        this.init();
        CompoundTag t = new CompoundTag();
        this.love.forEach((h, v) -> t.putFloat(h.key(), v));
        return t;
    }

    public void load(CompoundTag t) {
        if (t.isEmpty()) return;
        this.initialized = true;
        for (Hobby h : Hobby.values()) this.love.put(h, t.contains(h.key()) ? t.getFloat(h.key()) : 0.3f);
    }
}
