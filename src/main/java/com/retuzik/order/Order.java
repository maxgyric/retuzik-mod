package com.retuzik.order;

import java.util.Locale;

/**
 * Доручення від гравця (п. 13 ТЗ). Кожне справді запускає відповідне заняття мозку.
 * danger — наскільки воно ризиковане сама по собі; effort — наскільки виснажливе.
 */
public enum Order {
    FREE(0f, 0f, 0),           // «роби, що хочеш» — скасувати доручення
    COME(0f, 0.05f, 0),        // підійди
    FOLLOW(0.05f, 0.15f, 0),   // іди за мною
    STAY(0f, 0f, 0),           // стій тут
    HOME(0.05f, 0.15f, 0),     // іди додому
    EXPLORE(0.25f, 0.35f, 3 * 60 * 20),
    GATHER_WOOD(0.1f, 0.5f, 5 * 60 * 20),
    GATHER_ORE(0.35f, 0.6f, 5 * 60 * 20),
    GATHER_STONE(0.1f, 0.45f, 5 * 60 * 20),  // добудь каменю (без кірки — землі/піску)
    WALK(0.3f, 0.3f, 8 * 60 * 20),           // погуляй сам: іде далеко й приносить цікаве
    BUILD_WALL(0.05f, 0.35f, 0),             // збудуй стіну перед тобою
    BUILD_SHELTER(0.05f, 0.5f, 0),           // збудуй хатинку перед тобою
    GUARD(0.6f, 0.45f, 3 * 60 * 20),   // допоможи в бою
    HUNT(0.25f, 0.4f, 3 * 60 * 20),
    CRAFT(0f, 0.1f, 60 * 20),          // зроби собі інструмент
    REST(0f, 0f, 0),
    SLEEP(0f, 0f, 0),                        // іди спати й виспись повністю
    GATHER_FOOD(0.1f, 0.35f, 4 * 60 * 20),   // збери їжі (ягоди, дичина, риба)
    FISH(0.15f, 0.35f, 3 * 60 * 20),         // налови риби
    DEPOSIT(0f, 0.1f, 2 * 60 * 20),          // склади речі в сундук удома
    GUARD_HOME(0.5f, 0.3f, 0),               // охороняй дім
    // миттєві: виконуються одразу, станом не стають
    GIVE_FOOD(0f, 0f, 0),                    // дай мені їжі
    GIVE_ALL(0f, 0f, 0),                     // віддай мені все з рюкзака
    SCOUT(0f, 0f, 0),                        // роззирнися й розкажи, що бачиш
    QUIET(0f, 0f, 0),                        // помовч
    SPEAK(0f, 0f, 0);                        // можеш говорити

    public final float danger;
    public final float effort;
    /** Скільки тіків доручення діє (0 — доки не скасують). */
    public final int duration;

    Order(float danger, float effort, int duration) {
        this.danger = danger;
        this.effort = effort;
        this.duration = duration;
    }

    /** Миттєве доручення (не стає станом). */
    public boolean instant() {
        return this == GIVE_FOOD || this == GIVE_ALL || this == SCOUT || this == QUIET || this == SPEAK;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String langKey() {
        return "retuzik.order." + key();
    }

    public static Order byKey(String k) {
        for (Order o : values()) if (o.key().equals(k)) return o;
        return null;
    }
}
