package com.retuzik.dialogue;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Одна репліка: текст (можна з підстановками {player}, {item}, {mob}, …), вага для випадкового
 * вибору, умови. slots — які «назви» потрібні тексту: репліку з {item} не скажуть, якщо предмета немає.
 */
public record DialogueLine(String text, float weight, Condition when, Set<String> slots) {
    /** Підстановки, які заповнюються назвами з гри (перекладні). */
    public static final Set<String> COMPONENT_SLOTS =
            Set.of("item", "block", "mob", "biome", "material", "structure", "skill", "dim", "count", "need", "thing", "reason");
    private static final Pattern SLOT = Pattern.compile("\\{([a-z_]+)}");

    public static DialogueLine of(String text, float weight, Condition when) {
        Set<String> s = new HashSet<>();
        Matcher m = SLOT.matcher(text);
        while (m.find()) {
            if (COMPONENT_SLOTS.contains(m.group(1))) s.add(m.group(1));
        }
        return new DialogueLine(text, weight, when, Set.copyOf(s));
    }
}
