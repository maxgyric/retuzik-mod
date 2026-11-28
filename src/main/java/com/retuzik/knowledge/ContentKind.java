package com.retuzik.knowledge;

/**
 * Загальний «вид» предмета чи блока. Визначається автоматично з реєстрів, тегів і компонентів гри,
 * тож нові (і модові) предмети теж отримують доречну реакцію без ручного опису.
 */
public enum ContentKind {
    // предмети
    TROPHY("trophy", KnowledgeCategory.BOSSES),
    DISC("disc", KnowledgeCategory.ITEMS),
    WEAPON("weapon", KnowledgeCategory.WEAPONS),
    TOOL("tool", KnowledgeCategory.TOOLS),
    ARMOR("armor", KnowledgeCategory.ARMOR),
    POTION("potion", KnowledgeCategory.POTIONS),
    ENCHANTED("enchanted", KnowledgeCategory.ENCHANTMENTS),
    FOOD("food", KnowledgeCategory.FOOD),
    TRANSPORT("transport", KnowledgeCategory.TRANSPORT),
    SEEDS("seeds", KnowledgeCategory.FARMING),
    PLANT("plant", KnowledgeCategory.FARMING),
    ORE("ore", KnowledgeCategory.RESOURCES),
    RAW("raw", KnowledgeCategory.RESOURCES),
    INGOT("ingot", KnowledgeCategory.RESOURCES),
    GEM("gem", KnowledgeCategory.RESOURCES),
    DUST("dust", KnowledgeCategory.RESOURCES),
    NUGGET("nugget", KnowledgeCategory.RESOURCES),
    MOB_DROP("mob_drop", KnowledgeCategory.RESOURCES),
    SPAWN_EGG("spawn_egg", KnowledgeCategory.ITEMS),
    UTILITY("utility", KnowledgeCategory.ITEMS),
    BUCKET("bucket", KnowledgeCategory.ITEMS),
    DYE("dye", KnowledgeCategory.ITEMS),
    TEMPLATE("template", KnowledgeCategory.ITEMS),
    // блоки (і їхні предмети)
    MECHANISM("mechanism", KnowledgeCategory.MECHANICS),
    WORKSTATION("workstation", KnowledgeCategory.MECHANICS),
    WOOD("wood", KnowledgeCategory.BLOCKS),
    STONE("stone", KnowledgeCategory.BLOCKS),
    GLASS("glass", KnowledgeCategory.BLOCKS),
    LIGHT("light", KnowledgeCategory.BLOCKS),
    LEAVES("leaves", KnowledgeCategory.BLOCKS),
    SOIL("soil", KnowledgeCategory.BLOCKS),
    FLUID("fluid", KnowledgeCategory.DANGERS),
    DANGER("danger_block", KnowledgeCategory.DANGERS),
    PRECIOUS_BLOCK("precious_block", KnowledgeCategory.RESOURCES),
    BUILDING("building", KnowledgeCategory.BLOCKS),
    MISC("misc", KnowledgeCategory.ITEMS);

    public final String key;
    public final KnowledgeCategory category;

    ContentKind(String key, KnowledgeCategory category) {
        this.key = key;
        this.category = category;
    }
}
