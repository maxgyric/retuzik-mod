package com.retuzik.mind;

import java.util.Locale;

/** Базові емоції. Кожна має «спокійний рівень», до якого поступово повертається. */
public enum Emotion {
    JOY("радість", 0.10f),
    FEAR("страх", 0f),
    ANGER("злість", 0f),
    SADNESS("сум", 0f),
    CURIOSITY("цікавість", 0.15f),
    SURPRISE("здивування", 0f),
    IRRITATION("роздратування", 0f),
    CONTENTMENT("задоволення", 0.20f),
    AFFECTION("ніжність", 0f);

    public final String label;
    public final float baseline;

    Emotion(String label, float baseline) {
        this.label = label;
        this.baseline = baseline;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
