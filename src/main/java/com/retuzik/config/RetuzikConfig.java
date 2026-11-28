package com.retuzik.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Ігрові налаштування поведінки (config/retuzik-common.toml).
 * Значення читаються щоразу, коли потрібні, тож зміни діють одразу.
 */
public final class RetuzikConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue CHATTINESS;
    public static final ModConfigSpec.BooleanValue DEATH_PROTECTION;
    public static final ModConfigSpec.BooleanValue TAKE_FOOD_FROM_CHESTS;
    public static final ModConfigSpec.BooleanValue BREAK_BLOCKS;
    public static final ModConfigSpec.BooleanValue FOLLOW_THROUGH_PORTALS;
    public static final ModConfigSpec.BooleanValue AUTONOMOUS_WORK;
    public static final ModConfigSpec.DoubleValue LEARNING_SPEED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("behaviour");
        CHATTINESS = b.comment("Наскільки балакучий Ретузік: 0 — мовчить, 1 — звичайно, 2 — удвічі частіше")
                .defineInRange("chattiness", 1.0, 0.0, 2.0);
        DEATH_PROTECTION = b.comment("Захист від випадкової загибелі: замість смерті Ретузік непритомніє",
                        "і приходить до тями вдома або біля гравця (прогрес не втрачається)")
                .define("deathProtection", true);
        TAKE_FOOD_FROM_CHESTS = b.comment("Може брати їжу із сундуків біля дому, коли голодний")
                .define("takeFoodFromChests", true);
        BREAK_BLOCKS = b.comment("Може ламати блоки (рубати дерева, добувати руду)")
                .define("breakBlocks", true);
        FOLLOW_THROUGH_PORTALS = b.comment("Іде за гравцем крізь портали, якщо був поруч")
                .define("followThroughPortals", true);
        AUTONOMOUS_WORK = b.comment("Сам, без доручення, береться за корисну роботу (коли досить самостійний)")
                .define("autonomousWork", true);
        LEARNING_SPEED = b.comment("Швидкість навчання: навички, рецепти, знання про світ")
                .defineInRange("learningSpeed", 1.0, 0.25, 5.0);
        b.pop();
        SPEC = b.build();
    }

    private RetuzikConfig() {}

    /** Безпечне читання: у тестах конфіг може бути ще не завантажений. */
    public static boolean flag(ModConfigSpec.BooleanValue v, boolean fallback) {
        try {
            return v.get();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public static double num(ModConfigSpec.DoubleValue v, double fallback) {
        try {
            return v.get();
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
