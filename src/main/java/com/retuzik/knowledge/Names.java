package com.retuzik.knowledge;

import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * Назви для підстановок у репліки. Предмети, блоки, істоти й біоми мають переклад у самій грі
 * (показується мовою гравця); у споруд і вимірів перекладу в грі немає — для них свої назви.
 */
public final class Names {
    private static final Map<String, String> STRUCTURES = Map.ofEntries(
            Map.entry("village_plains", "деревня"), Map.entry("village_desert", "пустынная деревня"),
            Map.entry("village_savanna", "деревня в саванне"), Map.entry("village_snowy", "снежная деревня"),
            Map.entry("village_taiga", "таёжная деревня"), Map.entry("pillager_outpost", "аванпост разбойников"),
            Map.entry("mineshaft", "заброшенная шахта"), Map.entry("mineshaft_mesa", "заброшенная шахта"),
            Map.entry("mansion", "лесной особняк"), Map.entry("jungle_pyramid", "храм в джунглях"),
            Map.entry("desert_pyramid", "пустынный храм"), Map.entry("igloo", "иглу"),
            Map.entry("shipwreck", "затонувший корабль"), Map.entry("shipwreck_beached", "выброшенный на берег корабль"),
            Map.entry("swamp_hut", "хижина ведьмы"), Map.entry("stronghold", "крепость Края"),
            Map.entry("monument", "подводная крепость"), Map.entry("ocean_ruin_cold", "подводные руины"),
            Map.entry("ocean_ruin_warm", "подводные руины"), Map.entry("fortress", "адская крепость"),
            Map.entry("nether_fossil", "окаменелость"), Map.entry("end_city", "город Края"),
            Map.entry("buried_treasure", "зарытый клад"), Map.entry("bastion_remnant", "бастион"),
            Map.entry("ruined_portal", "разрушенный портал"), Map.entry("ruined_portal_desert", "разрушенный портал"),
            Map.entry("ruined_portal_jungle", "разрушенный портал"), Map.entry("ruined_portal_swamp", "разрушенный портал"),
            Map.entry("ruined_portal_mountain", "разрушенный портал"), Map.entry("ruined_portal_ocean", "разрушенный портал"),
            Map.entry("ruined_portal_nether", "разрушенный портал"), Map.entry("ancient_city", "древний город"),
            Map.entry("trail_ruins", "древние руины"), Map.entry("trial_chambers", "комнаты испытаний"));

    private Names() {}

    public static Component biome(ResourceLocation id) {
        return Component.translatable(Util.makeDescriptionId("biome", id));
    }

    public static Component structure(ResourceLocation id) {
        String n = STRUCTURES.get(id.getPath());
        return Component.literal(n != null ? n : id.getPath().replace('_', ' '));
    }

    public static Component dimension(ResourceLocation id) {
        return Component.literal(switch (id.getPath()) {
            case "overworld" -> "обычный мир";
            case "the_nether" -> "Незер";
            case "the_end" -> "Край";
            default -> id.getPath().replace('_', ' ');
        });
    }
}
