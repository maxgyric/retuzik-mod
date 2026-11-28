package com.retuzik.dialogue;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Підстановки для репліки: {item}, {block}, {mob}, {biome}, {material}, {structure}, {skill}, {count} …
 * Назви предметів/істот передаються як перекладні Component — гра покаже їх мовою гравця.
 */
public final class SpeechArgs {
    public static final SpeechArgs NONE = new SpeechArgs();

    private final Map<String, Component> parts = new HashMap<>();
    /** Ключ «предмета» репліки (id предмета/моба/біому) — для умов "subject". */
    @Nullable
    public String subject;
    /** Скільки (для «ого, скільки їх!»). */
    public int count;

    public static SpeechArgs of(String key, Component value) {
        return new SpeechArgs().with(key, value);
    }

    public SpeechArgs with(String key, Component value) {
        this.parts.put(key, value);
        return this;
    }

    public SpeechArgs subject(String id) {
        this.subject = id;
        return this;
    }

    public SpeechArgs count(int n) {
        this.count = n;
        this.parts.put("count", Component.literal(String.valueOf(n)));
        return this;
    }

    @Nullable
    public Component get(String key) {
        return this.parts.get(key);
    }

    public boolean isEmpty() {
        return this.parts.isEmpty() && this.subject == null;
    }
}
