package com.retuzik.dialogue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.retuzik.RetuzikMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

/**
 * Бібліотека реплік. Читається з data/&lt;мод&gt;/retuzik_dialogue/*.json (можна доповнювати датапаками).
 * Формат файлу: { "категорія": [ "текст", {"text": "...", "weight": 2, "when": {...}} ] }.
 * Категорії з однаковою назвою з різних файлів зливаються.
 */
public final class DialogueLibrary extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new Gson();
    private static volatile Map<String, List<DialogueLine>> lines = Map.of();

    public DialogueLibrary() {
        super(GSON, "retuzik_dialogue");
    }

    public static List<DialogueLine> get(String category) {
        return lines.getOrDefault(category, List.of());
    }

    public static boolean has(String category) {
        return lines.containsKey(category);
    }

    public static int totalLines() {
        return lines.values().stream().mapToInt(List::size).sum();
    }

    public static int categories() {
        return lines.size();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        lines = parse(files.values());
        RetuzikMod.LOGGER.info("[Retuzik] діалоги: {} реплік у {} категоріях", totalLines(), categories());
    }

    /** Також використовується автотестами для перевірки вбудованих файлів. */
    public static Map<String, List<DialogueLine>> parse(Iterable<JsonElement> files) {
        Map<String, List<DialogueLine>> out = new HashMap<>();
        for (JsonElement f : files) {
            if (!f.isJsonObject()) continue;
            for (Map.Entry<String, JsonElement> cat : f.getAsJsonObject().entrySet()) {
                if (cat.getKey().startsWith("_") || !cat.getValue().isJsonArray()) continue; // _коментарі
                List<DialogueLine> list = out.computeIfAbsent(cat.getKey(), k -> new ArrayList<>());
                for (JsonElement e : cat.getValue().getAsJsonArray()) {
                    try {
                        if (e.isJsonPrimitive()) {
                            list.add(new DialogueLine(e.getAsString(), 1f, Condition.ALWAYS));
                        } else {
                            JsonObject o = e.getAsJsonObject();
                            float w = o.has("weight") ? o.get("weight").getAsFloat() : 1f;
                            Condition c = o.has("when") ? Condition.parse(o.getAsJsonObject("when")) : Condition.ALWAYS;
                            list.add(new DialogueLine(o.get("text").getAsString(), w, c));
                        }
                    } catch (RuntimeException ex) {
                        RetuzikMod.LOGGER.warn("[Retuzik] пропускаю зіпсовану репліку в категорії {}: {}", cat.getKey(), ex.toString());
                    }
                }
            }
        }
        Map<String, List<DialogueLine>> frozen = new HashMap<>();
        out.forEach((k, v) -> frozen.put(k, Collections.unmodifiableList(v)));
        return frozen;
    }

    /** Для тестів: підмінити бібліотеку. */
    public static void setForTests(Map<String, List<DialogueLine>> l) {
        lines = l;
    }
}
