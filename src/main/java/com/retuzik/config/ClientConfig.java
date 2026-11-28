package com.retuzik.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Налаштування, що стосуються лише відображення (файл config/retuzik-client.toml).
 * Їх можна міняти, не виходячи з гри: Моди → Ретузік → Налаштування.
 */
public final class ClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SPEECH_HUD;
    public static final ModConfigSpec.IntValue SPEECH_OFFSET;
    public static final ModConfigSpec.DoubleValue SPEECH_DURATION;
    public static final ModConfigSpec.IntValue SPEECH_RADIUS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("speech");
        SPEECH_HUD = b.comment("Показувати репліки Ретузіка внизу екрана над панеллю предметів")
                .define("show", true);
        SPEECH_OFFSET = b.comment("Наскільки підняти репліки вище (пікселі інтерфейсу)")
                .defineInRange("offset", 0, -60, 200);
        SPEECH_DURATION = b.comment("Множник часу, скільки репліка висить на екрані")
                .defineInRange("duration", 1.0, 0.3, 4.0);
        SPEECH_RADIUS = b.comment("З якої відстані (блоків) чути Ретузіка")
                .defineInRange("radius", 32, 4, 128);
        b.pop();
        SPEC = b.build();
    }

    private ClientConfig() {}
}
