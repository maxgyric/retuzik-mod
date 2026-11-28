package com.retuzik.memory;

import java.util.Locale;

/**
 * Типи подій, які Ретузік запамʼятовує. importance — наскільки подія важлива для довгої памʼяті
 * (неважливі зливаються в лічильники, важливі «перші рази» потрапляють у журнал пригод).
 */
public enum MemoryEvent {
    MET_PLAYER("познайомився з гравцем", 10),
    FED("гравець погодував", 3),
    PETTED("гравець погладив", 2),
    HURT("отримав урон", 3),
    HURT_BY_PLAYER("гравець ударив", 8),
    FLED("тікав від небезпеки", 4),
    SAW_MOB("побачив небезпечну істоту", 4),
    SAW_ANIMAL("роздивлявся тварину", 3),
    ATE_FOUND_FOOD("знайшов і зʼїв їжу", 2),
    SLEPT("дрімав", 1),
    RAIN("потрапив під дощ", 1),
    THUNDER("пережив грозу", 3),
    NIGHT("зустрів ніч", 1),
    PLAYER_RETURNED("гравець повернувся", 2),
    PLAYER_HURT("гравцю зробили боляче", 4),
    EXPLORED("досліджував околиці", 1),
    TELEPORTED("наздогнав гравця здалеку", 2);

    public final String label;
    public final int importance;

    MemoryEvent(String label, int importance) {
        this.label = label;
        this.importance = importance;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static MemoryEvent byKey(String key) {
        for (MemoryEvent e : values()) {
            if (e.key().equals(key)) return e;
        }
        return null;
    }
}
