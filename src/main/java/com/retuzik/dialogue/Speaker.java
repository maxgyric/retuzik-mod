package com.retuzik.dialogue;

import com.retuzik.config.RetuzikConfig;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Relationship;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Вирішує, ЧИ і ЩО сказати. Правила:
 *  - одночасно лише одна репліка; між репліками — пауза (залежить від довжини фрази);
 *  - у кожної категорії свій кулдаун, щоб не повторювати одне й те саме;
 *  - останні ~800 реплік не повторюються (памʼять зберігається разом зі світом); якщо в
 *    категорії все вже звучало — звичайна репліка просто не прозвучить, а термінова візьме
 *    ту, що звучала найдавніше;
 *  - «балачки без приводу» часто пропускаються (мовчазність залежить від товариськості й налаштувань);
 *  - термінові реакції (біль, страх, великі відкриття) можуть перебити паузу.
 */
public final class Speaker {
    public enum Priority {
        /** Відповідь на твою дію (кнопка в меню, доручення): звучить одразу, без пауз. */
        REPLY(0, 0), URGENT(40, 300), NORMAL(140, 1800), CHATTER(300, 6000);

        final int minGap;
        final int categoryCooldown;

        Priority(int minGap, int categoryCooldown) {
            this.minGap = minGap;
            this.categoryCooldown = categoryCooldown;
        }
    }

    private static final int RECENT_CAP = 800;

    private final RetuzikEntity cat;
    private long lastSaid = -10000;
    private long quietUntil;
    private final Map<String, Long> cooldownUntil = new HashMap<>();
    /** Хеш тексту репліки → коли звучала (від найдавнішої до найсвіжішої). */
    private final java.util.LinkedHashMap<Integer, Long> recentLines = new java.util.LinkedHashMap<>(256, 0.75f, false);
    /** Остання сказана категорія (для тестів і /retuzik info). */
    @Nullable
    public String lastCategory;

    public Speaker(RetuzikEntity cat) {
        this.cat = cat;
    }

    public boolean say(Priority pr, String... categories) {
        return this.say(pr, SpeechArgs.NONE, categories);
    }

    /** Спробувати категорії по черзі (від найконкретнішої до загальної). */
    public boolean say(Priority pr, SpeechArgs args, String... categories) {
        long now = this.cat.level().getGameTime();
        // уві сні мовчить (будять його удар, ласка чи небезпека — вони спершу знімають сон)
        if (this.cat.mind().dozing) return false;
        // «помовч» — лише найважливіше
        boolean important = pr == Priority.URGENT || pr == Priority.REPLY;
        if (this.cat.isMuted() && !important) return false;
        double chat = this.cat.settings().chat();
        if (chat <= 0.001 && !important) return false;
        if (pr == Priority.REPLY) {
            // ні пауз, ні кулдаунів
        } else if (pr == Priority.URGENT) {
            if (now - this.lastSaid < pr.minGap) return false;
        } else if (now < this.quietUntil) {
            return false;
        }
        if (pr == Priority.CHATTER) {
            float soc = this.cat.mind().personality().sociability;
            float skip = (float) ((0.35f - 0.25f * soc) / Math.max(0.25, chat));
            if (this.cat.getRandom().nextFloat() < skip) {
                this.quietUntil = now + 400; // цього разу помовчить
                return false;
            }
        }
        DialogueContext ctx = this.context(args);
        for (String cat : categories) {
            if (cat == null) continue;
            if (pr != Priority.REPLY && this.cooldownUntil.getOrDefault(cat, 0L) > now) continue;
            DialogueLine line = this.pick(cat, ctx, args, important);
            if (line == null) continue;
            Component text = this.fill(line.text(), ctx, args);
            this.cat.speak(text);
            this.cat.playVoice(com.retuzik.registry.ModSounds.forCategory(cat));
            this.remember(line.text());
            this.cooldownUntil.put(cat, now + pr.categoryCooldown);
            this.lastSaid = now;
            this.lastCategory = cat;
            long gap = (long) ((pr.minGap + text.getString().length() * 2L) / Math.max(0.5, chat));
            this.quietUntil = now + gap;
            return true;
        }
        return false;
    }

    /** Чи може зараз сказати щось звичайне (щоб не планувати реакції, які все одно не прозвучать). */
    public boolean isQuiet() {
        return this.cat.level().getGameTime() < this.quietUntil;
    }

    @Nullable
    private DialogueLine pick(String category, DialogueContext ctx, SpeechArgs args, boolean mustSay) {
        List<DialogueLine> all = DialogueLibrary.get(category);
        if (all.isEmpty()) return null;
        List<DialogueLine> ok = new ArrayList<>();
        DialogueLine oldest = null;
        long oldestAt = Long.MAX_VALUE;
        float total = 0;
        for (DialogueLine l : all) {
            if (!l.when().test(ctx) || !hasSlots(l, args)) continue;
            Long at = this.recentLines.get(l.text().hashCode());
            if (at != null) {
                if (at < oldestAt) {
                    oldestAt = at;
                    oldest = l;
                }
                continue;
            }
            ok.add(l);
            total += l.weight();
        }
        if (ok.isEmpty()) return mustSay ? oldest : null;
        RandomSource rnd = this.cat.getRandom();
        float r = rnd.nextFloat() * total;
        for (DialogueLine l : ok) {
            r -= l.weight();
            if (r <= 0) return l;
        }
        return ok.get(ok.size() - 1);
    }

    private static boolean hasSlots(DialogueLine l, SpeechArgs args) {
        for (String s : l.slots()) {
            if (args.get(s) == null) return false;
        }
        return true;
    }

    private void remember(String text) {
        int h = text.hashCode();
        this.recentLines.remove(h);
        this.recentLines.put(h, this.cat.level().getGameTime());
        while (this.recentLines.size() > RECENT_CAP) {
            Integer first = this.recentLines.keySet().iterator().next();
            this.recentLines.remove(first);
        }
    }

    /** Памʼять уже сказаного — зберігається, щоб і після перезаходу не повторювався. */
    public net.minecraft.nbt.IntArrayTag saveRecent() {
        int[] a = new int[this.recentLines.size()];
        int i = 0;
        for (int h : this.recentLines.keySet()) a[i++] = h;
        return new net.minecraft.nbt.IntArrayTag(a);
    }

    public void loadRecent(int[] hashes) {
        this.recentLines.clear();
        long t = -hashes.length;
        for (int h : hashes) this.recentLines.put(h, t++);
    }

    /** Текст репліки → Component: прості підстановки — текстом, назви з гри — перекладними частинами. */
    private Component fill(String text, DialogueContext ctx, SpeechArgs args) {
        String s = text;
        if (s.indexOf('{') < 0) return Component.literal(s);
        s = s.replace("{player}", ctx.playerName() != null ? ctx.playerName() : "друг");
        s = s.replace("{fed}", String.valueOf(ctx.memory().count(MemoryEvent.FED)));
        s = s.replace("{petted}", String.valueOf(ctx.memory().count(MemoryEvent.PETTED)));
        s = s.replace("{days}", String.valueOf(Math.max(1, ctx.gameTime() / 24000)));
        MutableComponent out = Component.empty();
        int i = 0;
        while (i < s.length()) {
            int open = s.indexOf('{', i);
            int close = open < 0 ? -1 : s.indexOf('}', open);
            if (open < 0 || close < 0) {
                out.append(s.substring(i));
                break;
            }
            String key = s.substring(open + 1, close);
            Component part = DialogueLine.COMPONENT_SLOTS.contains(key) ? args.get(key) : null;
            if (part == null) {
                out.append(s.substring(i, close + 1));
            } else {
                if (open > i) out.append(s.substring(i, open));
                out.append(part);
            }
            i = close + 1;
        }
        return out;
    }

    public DialogueContext context() {
        return this.context(SpeechArgs.NONE);
    }

    public DialogueContext context(SpeechArgs args) {
        var perc = this.cat.brain().perception;
        Player p = perc.player;
        Relationship rel = p != null ? this.cat.mind().relationship(p) : null;
        var level = this.cat.level();
        String biome = level.getBiome(this.cat.blockPosition()).unwrapKey().map(k -> k.location().getPath()).orElse("");
        return new DialogueContext(this.cat, this.cat.mind(), this.cat.memory(), this.cat.getExpression(), rel,
                p != null ? p.getName().getString() : null, level.getGameTime(), level.getDayTime(),
                perc.night, perc.raining, perc.thundering, level.dimension().location().getPath(), biome, args);
    }
}
