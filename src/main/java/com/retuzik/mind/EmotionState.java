package com.retuzik.mind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;

/**
 * Інтенсивність кожної емоції (0..1). Події дають «поштовх», а з часом емоції згасають до
 * спокійного рівня. Швидкість згасання залежить від характеру (терплячий швидше заспокоюється
 * після роздратування, сміливий — після страху).
 */
public final class EmotionState {
    private final EnumMap<Emotion, Float> values = new EnumMap<>(Emotion.class);

    public EmotionState() {
        for (Emotion e : Emotion.values()) values.put(e, e.baseline);
    }

    public float get(Emotion e) {
        return values.get(e);
    }

    public void add(Emotion e, float amount) {
        values.put(e, Mth.clamp(get(e) + amount, 0f, 1f));
    }

    public void set(Emotion e, float value) {
        values.put(e, Mth.clamp(value, 0f, 1f));
    }

    /** dt — у секундах. */
    public void decay(float dt, Personality p) {
        for (Emotion e : Emotion.values()) {
            float rate = switch (e) {
                case FEAR -> 0.05f + 0.06f * p.courage;
                case IRRITATION, ANGER -> 0.03f + 0.05f * p.patience;
                case SURPRISE -> 0.20f;
                case SADNESS -> 0.02f;
                default -> 0.04f;
            };
            float v = get(e);
            float b = e.baseline;
            float nv = v + (b - v) * Math.min(1f, rate * dt);
            values.put(e, nv);
        }
    }

    public Emotion dominant() {
        Emotion best = Emotion.CONTENTMENT;
        float bv = -1;
        for (Map.Entry<Emotion, Float> en : values.entrySet()) {
            float v = en.getValue() - en.getKey().baseline;
            if (v > bv) {
                bv = v;
                best = en.getKey();
            }
        }
        return best;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (Emotion e : Emotion.values()) t.putFloat(e.key(), get(e));
        return t;
    }

    public void load(CompoundTag t) {
        for (Emotion e : Emotion.values()) {
            if (t.contains(e.key())) set(e, t.getFloat(e.key()));
        }
    }
}
