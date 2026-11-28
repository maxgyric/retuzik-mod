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
    TELEPORTED("наздогнав гравця здалеку", 2),
    // пізнання світу
    FOUND_RARE("уперше побачив цінну річ", 6),
    NEW_ITEM("познайомився з новим предметом", 1),
    NEW_BLOCK("помітив новий блок", 1),
    NEW_CREATURE("уперше побачив істоту", 3),
    VISITED_BIOME("уперше побував у новій місцевості", 4),
    ENTERED_DIMENSION("уперше потрапив в інший вимір", 10),
    FOUND_STRUCTURE("знайшов незвичайну споруду", 7),
    LEARNED_MECHANIC("зрозумів, як щось працює", 4),
    LEARNED_RECIPE("навчився робити річ", 5),
    LEARNED_MOB("зрозумів, як поводиться істота", 4),
    PROGRESS("ми просунулися в пригодах", 6),
    MET_BOSS("зустрів боса", 9),
    BOSS_DEFEATED("переміг боса", 10),
    RAID("пережив набіг", 7),
    // справи
    HOME_FOUND("знайшов дім", 7),
    SLEPT_IN_BED("спав біля ліжка вдома", 2),
    KILLED_MOB("переміг ворога", 3),
    CHOPPED_TREE("зрубав дерево", 2),
    MINED_ORE("добув руду", 3),
    CRAFTED("зробив річ сам", 4),
    HUNTED("вполював здобич", 3),
    SKILL_UP("став умілішим", 5),
    NEAR_DEATH("ледь не загинув", 8),
    GOT_GIFT("отримав подарунок", 3),
    ORDER_DONE("виконав доручення", 1),
    REFUSED("відмовився від доручення", 1),
    ATE_FROM_CHEST("взяв поїсти із сундука", 2),
    PLAN_DONE("здійснив свій план", 5);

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
