package com.retuzik.knowledge;

/**
 * Наскільки добре Ретузік знає річ. Росте лише від справжніх подій:
 * побачив → зацікавився → роздивився → зрозумів, навіщо → сам користувався → добре знає.
 */
public enum KnowledgeLevel {
    UNKNOWN("невідомо"),
    NOTICED("помітив"),
    INTERESTED("зацікавився"),
    SURFACE("роздивився"),
    PURPOSE("розуміє, навіщо"),
    USED("користувався сам"),
    MASTERED("добре знає");

    public final String label;

    KnowledgeLevel(String label) {
        this.label = label;
    }

    public boolean atLeast(KnowledgeLevel other) {
        return this.ordinal() >= other.ordinal();
    }

    public static KnowledgeLevel byId(int id) {
        KnowledgeLevel[] v = values();
        return id < 0 ? UNKNOWN : v[Math.min(id, v.length - 1)];
    }
}
