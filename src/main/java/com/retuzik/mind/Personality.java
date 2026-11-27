package com.retuzik.mind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Риси характеру, 0..1. Генеруються один раз при першій появі й зберігаються.
 * Характер «помірний»: значення біля середини, лише цікавість і самостійність помітно вищі
 * (Ретузіку цікавий світ, і він не чекає команд). Риси напряму входять у формули рішень —
 * див. brain.activities.* та Mind.
 */
public final class Personality {
    public float courage;        // смілість: менше боїться мобів, рідше тікає
    public float curiosity;      // цікавість: частіше досліджує, підходить до нового
    public float sociability;    // товариськість: частіше шукає компанії гравця
    public float independence;   // самостійність: далі відходить, сам вибирає заняття
    public float caution;        // обережність: тримається далі від небезпек
    public float playfulness;    // грайливість: частіше радіє, бавиться
    public float stubbornness;   // упертість: частіше відмовляється (етап 6)
    public float patience;       // терпіння: повільніше дратується

    public static Personality generate(RandomSource rnd) {
        Personality p = new Personality();
        p.courage = around(rnd, 0.45f, 0.10f);
        p.curiosity = around(rnd, 0.72f, 0.08f);
        p.sociability = around(rnd, 0.50f, 0.10f);
        p.independence = around(rnd, 0.66f, 0.08f);
        p.caution = around(rnd, 0.50f, 0.10f);
        p.playfulness = around(rnd, 0.50f, 0.12f);
        p.stubbornness = around(rnd, 0.40f, 0.10f);
        p.patience = around(rnd, 0.50f, 0.10f);
        return p;
    }

    private static float around(RandomSource rnd, float mean, float spread) {
        return Mth.clamp(mean + (rnd.nextFloat() * 2 - 1) * spread, 0.05f, 0.95f);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putFloat("courage", courage);
        t.putFloat("curiosity", curiosity);
        t.putFloat("sociability", sociability);
        t.putFloat("independence", independence);
        t.putFloat("caution", caution);
        t.putFloat("playfulness", playfulness);
        t.putFloat("stubbornness", stubbornness);
        t.putFloat("patience", patience);
        return t;
    }

    public static Personality load(CompoundTag t) {
        Personality p = new Personality();
        p.courage = t.getFloat("courage");
        p.curiosity = t.getFloat("curiosity");
        p.sociability = t.getFloat("sociability");
        p.independence = t.getFloat("independence");
        p.caution = t.getFloat("caution");
        p.playfulness = t.getFloat("playfulness");
        p.stubbornness = t.getFloat("stubbornness");
        p.patience = t.getFloat("patience");
        return p;
    }

    public String describe() {
        return String.format(java.util.Locale.ROOT,
                "смілість %.2f, цікавість %.2f, товариськість %.2f, самостійність %.2f, обережність %.2f, "
                        + "грайливість %.2f, упертість %.2f, терпіння %.2f",
                courage, curiosity, sociability, independence, caution, playfulness, stubbornness, patience);
    }
}
