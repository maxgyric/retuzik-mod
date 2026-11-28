package com.retuzik.knowledge;

/** Категорії знань з ТЗ (п. 31). Для журналу/екрана знань і для підрахунку «що вже вивчено». */
public enum KnowledgeCategory {
    ITEMS("Предмети"),
    BLOCKS("Блоки"),
    MOBS("Істоти"),
    BIOMES("Біоми"),
    DIMENSIONS("Виміри"),
    STRUCTURES("Споруди"),
    RECIPES("Рецепти"),
    TOOLS("Інструменти"),
    WEAPONS("Зброя"),
    ARMOR("Броня"),
    FOOD("Їжа"),
    POTIONS("Зілля"),
    ENCHANTMENTS("Зачарування"),
    RESOURCES("Ресурси"),
    MECHANICS("Механіки гри"),
    DANGERS("Небезпеки"),
    BOSSES("Боси"),
    TRANSPORT("Транспорт"),
    FARMING("Фермерство"),
    TRADE("Торгівля"),
    EXPLORATION("Дослідження світу");

    public final String label;

    KnowledgeCategory(String label) {
        this.label = label;
    }

    public String langKey() {
        return "retuzik.knowledge." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
