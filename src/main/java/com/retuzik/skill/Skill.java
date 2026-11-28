package com.retuzik.skill;

import java.util.Locale;

/**
 * Напрямки розвитку (п. 17 ТЗ). Кожен рівень відкриває справжні можливості — див. {@link Skills}.
 */
public enum Skill {
    NAVIGATION("Навігація", "Швидше ходить, рідше застрягає, сміливіше плаває"),
    GATHERING("Добування", "Рубає й добуває швидше, з рівнем — міцніші руди"),
    COMBAT("Бій", "Сміливіше бʼється, сильніше бʼє, вміє відступати й повертатися"),
    EXPLORATION("Дослідження", "Відходить далі, помічає більше, лазить у печери"),
    INDEPENDENCE("Самостійність", "Сам береться за корисні справи, складає речі в сундук"),
    SURVIVAL("Виживання", "Їсть із запасів, ховається від дощу, повертається додому вночі"),
    CRAFTING("Майстрування", "Робить речі за вивченими рецептами, швидше вчиться"),
    HUNTING("Полювання", "Полює, коли голодний, — спершу на дрібну дичину");

    public final String label;
    public final String description;

    Skill(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Skill byKey(String k) {
        for (Skill s : values()) if (s.key().equals(k)) return s;
        return null;
    }
}
