package com.retuzik.dialogue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Emotion;
import com.retuzik.mind.Personality;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Умови репліки з JSON-поля "when". Усі вказані умови мають виконатися.
 * Підтримується:
 *   "mood": "happy" або ["happy","calm"]       — поточний вираз мордочки
 *   "emotion": {"fear": 0.4}                   — емоція не менша за значення
 *   "minTrust"/"maxTrust"/"minAttachment"/"maxAttachment"
 *   "hunger"/"fatigue"/"loneliness": 0.6        — потреба не менша за значення
 *   "time": "day"|"night"|"morning"|"evening"
 *   "weather": "clear"|"rain"|"thunder"
 *   "dimension": "overworld"|"the_nether"|"the_end"
 *   "biome": "plains" (частина назви біому)
 *   "trait": {"courage": ">0.6"} або {"curiosity": "<0.4"}
 *   "memory": {"fed": 10}                       — подія траплялась щонайменше N разів
 *   "memoryMax": {"fed": 2}                     — і не більше N разів
 *   "recent": "hurt_by_player"                  — подія була за останні ~5 хв
 */
public final class Condition {
    public static final Condition ALWAYS = new Condition(List.of());

    private final List<Predicate<DialogueContext>> checks;

    private Condition(List<Predicate<DialogueContext>> checks) {
        this.checks = checks;
    }

    public boolean test(DialogueContext c) {
        for (Predicate<DialogueContext> p : checks) {
            if (!p.test(c)) return false;
        }
        return true;
    }

    public static Condition parse(JsonObject o) {
        List<Predicate<DialogueContext>> l = new ArrayList<>();
        if (o.has("mood")) {
            List<String> moods = strings(o.get("mood"));
            l.add(c -> moods.contains(c.expression().key()));
        }
        if (o.has("emotion")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("emotion").entrySet()) {
                Emotion em = emotion(e.getKey());
                float v = e.getValue().getAsFloat();
                if (em != null) l.add(c -> c.mind().emotions.get(em) >= v);
            }
        }
        num(o, "minTrust", v -> c -> c.trust() >= v, l);
        num(o, "maxTrust", v -> c -> c.trust() <= v, l);
        num(o, "minAttachment", v -> c -> c.attachment() >= v, l);
        num(o, "maxAttachment", v -> c -> c.attachment() <= v, l);
        num(o, "hunger", v -> c -> c.mind().needs.hunger >= v, l);
        num(o, "fatigue", v -> c -> c.mind().needs.fatigue >= v, l);
        num(o, "loneliness", v -> c -> c.mind().needs.loneliness >= v, l);
        if (o.has("time")) {
            String t = o.get("time").getAsString();
            l.add(c -> switch (t) {
                case "night" -> c.night();
                case "day" -> !c.night();
                case "morning" -> c.dayTime() % 24000 < 3000 || c.dayTime() % 24000 > 23000;
                case "evening" -> c.dayTime() % 24000 > 11000 && c.dayTime() % 24000 < 13500;
                default -> true;
            });
        }
        if (o.has("weather")) {
            String w = o.get("weather").getAsString();
            l.add(c -> switch (w) {
                case "thunder" -> c.thundering();
                case "rain" -> c.raining();
                case "clear" -> !c.raining();
                default -> true;
            });
        }
        if (o.has("dimension")) {
            String d = o.get("dimension").getAsString();
            l.add(c -> c.dimension().endsWith(d));
        }
        if (o.has("biome")) {
            List<String> b = strings(o.get("biome"));
            l.add(c -> b.stream().anyMatch(x -> c.biome().contains(x)));
        }
        if (o.has("trait")) {
            for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("trait").entrySet()) {
                String rule = e.getValue().getAsString().trim();
                boolean greater = rule.startsWith(">");
                float v = Float.parseFloat(rule.substring(1));
                String trait = e.getKey();
                l.add(c -> {
                    float tv = trait(c.mind().personality(), trait);
                    return greater ? tv > v : tv < v;
                });
            }
        }
        if (o.has("memory")) {
            Map<MemoryEvent, Integer> m = counts(o.getAsJsonObject("memory"));
            l.add(c -> m.entrySet().stream().allMatch(e -> c.memory().count(e.getKey()) >= e.getValue()));
        }
        if (o.has("memoryMax")) {
            Map<MemoryEvent, Integer> m = counts(o.getAsJsonObject("memoryMax"));
            l.add(c -> m.entrySet().stream().allMatch(e -> c.memory().count(e.getKey()) <= e.getValue()));
        }
        if (o.has("recent")) {
            for (String k : strings(o.get("recent"))) {
                MemoryEvent ev = MemoryEvent.byKey(k);
                if (ev != null) l.add(c -> c.memory().recentlyHappened(ev, c.gameTime(), 6000));
            }
        }
        return l.isEmpty() ? ALWAYS : new Condition(l);
    }

    private interface NumRule {
        Predicate<DialogueContext> make(float v);
    }

    private static void num(JsonObject o, String key, NumRule rule, List<Predicate<DialogueContext>> l) {
        if (o.has(key)) l.add(rule.make(o.get(key).getAsFloat()));
    }

    private static List<String> strings(JsonElement e) {
        List<String> r = new ArrayList<>();
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (JsonElement x : a) r.add(x.getAsString());
        } else {
            r.add(e.getAsString());
        }
        return r;
    }

    private static Map<MemoryEvent, Integer> counts(JsonObject o) {
        Map<MemoryEvent, Integer> m = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            MemoryEvent ev = MemoryEvent.byKey(e.getKey());
            if (ev != null) m.put(ev, e.getValue().getAsInt());
        }
        return m;
    }

    private static Emotion emotion(String key) {
        for (Emotion e : Emotion.values()) if (e.key().equals(key)) return e;
        return null;
    }

    private static float trait(Personality p, String name) {
        return switch (name) {
            case "courage" -> p.courage;
            case "curiosity" -> p.curiosity;
            case "sociability" -> p.sociability;
            case "independence" -> p.independence;
            case "caution" -> p.caution;
            case "playfulness" -> p.playfulness;
            case "stubbornness" -> p.stubbornness;
            case "patience" -> p.patience;
            default -> 0.5f;
        };
    }
}
