package com.retuzik.mind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/**
 * Потреби, 0..1 (0 — усе добре, 1 — критично).
 *  hunger     — голод: росте з часом і від активності, падає від їжі;
 *  fatigue    — втома: росте від руху й неспання, падає під час відпочинку (вночі швидше);
 *  loneliness — самотність: росте, коли гравця немає поруч, падає в його компанії.
 */
public final class Needs {
    public float hunger = 0.15f;
    public float fatigue = 0.10f;
    public float loneliness = 0.10f;

    /** Голодний рівень, з якого починає шукати їжу. */
    public static final float HUNGRY = 0.5f;
    /** Утома, з якої хоче відпочити. */
    public static final float TIRED = 0.6f;
    /** Критична втома: важку роботу не робить, повільніший. */
    public static final float EXHAUSTED = 0.85f;

    /**
     * dt — секунди; moved — пройдено блоків за цей час; resting — відпочиває;
     * night — ніч; playerNear — гравець поруч (до 16 блоків).
     */
    public void tick(float dt, float moved, boolean resting, boolean sleeping, boolean night, boolean playerNear) {
        // голод: ~0.85 за повну добу (20 хв) без їжі + рух
        hunger += dt * (1f / 1400f) + moved * 0.0008f * (sleeping ? 0 : 1);
        if (sleeping) {
            // справжній сон — лише у своєму ліжку: відновлюється швидко
            fatigue -= dt * (night ? 1f / 45f : 1f / 90f);
        } else if (resting) {
            // посидіти, перепочити — допомагає, але слабко; виспатися так не вийде
            fatigue -= dt * (fatigue > 0.5f ? 1f / 900f : 1f / 300f);
        } else {
            // бадьорості вистачає на цілий ігровий день активної ходи (раніше сідала за кілька хвилин бігу)
            fatigue += dt * (night ? 1f / 1500f : 1f / 2600f) + moved * 0.00035f;
        }
        loneliness += playerNear ? -dt / 40f : dt / 600f;
        hunger = Mth.clamp(hunger, 0f, 1f);
        fatigue = Mth.clamp(fatigue, 0f, 1f);
        loneliness = Mth.clamp(loneliness, 0f, 1f);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putFloat("hunger", hunger);
        t.putFloat("fatigue", fatigue);
        t.putFloat("loneliness", loneliness);
        return t;
    }

    public void load(CompoundTag t) {
        if (t.contains("hunger")) hunger = Mth.clamp(t.getFloat("hunger"), 0, 1);
        if (t.contains("fatigue")) fatigue = Mth.clamp(t.getFloat("fatigue"), 0, 1);
        if (t.contains("loneliness")) loneliness = Mth.clamp(t.getFloat("loneliness"), 0, 1);
    }
}
