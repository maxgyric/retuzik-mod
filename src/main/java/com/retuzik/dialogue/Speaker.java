package com.retuzik.dialogue;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Relationship;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Вирішує, ЧИ і ЩО сказати. Правила:
 *  - одночасно лише одна репліка; між репліками — пауза (залежить від довжини фрази);
 *  - у кожної категорії свій кулдаун, щоб не повторювати одне й те саме;
 *  - останні 60 реплік не повторюються;
 *  - «балачки без приводу» часто пропускаються (мовчазність залежить від товариськості);
 *  - термінові реакції (біль, страх) можуть перебити паузу.
 */
public final class Speaker {
    public enum Priority {
        URGENT(40, 200), NORMAL(160, 1200), CHATTER(400, 4800);

        final int minGap;
        final int categoryCooldown;

        Priority(int minGap, int categoryCooldown) {
            this.minGap = minGap;
            this.categoryCooldown = categoryCooldown;
        }
    }

    private static final int RECENT_CAP = 60;

    private final RetuzikEntity cat;
    private long lastSaid = -10000;
    private long quietUntil;
    private final Map<String, Long> cooldownUntil = new HashMap<>();
    private final Deque<String> recentLines = new ArrayDeque<>();

    public Speaker(RetuzikEntity cat) {
        this.cat = cat;
    }

    /** Спробувати категорії по черзі (від найконкретнішої до загальної). */
    public boolean say(Priority pr, String... categories) {
        long now = this.cat.level().getGameTime();
        if (pr == Priority.URGENT) {
            if (now - this.lastSaid < pr.minGap) return false;
        } else if (now < this.quietUntil) {
            return false;
        }
        if (pr == Priority.CHATTER) {
            float soc = this.cat.mind().personality().sociability;
            if (this.cat.getRandom().nextFloat() < 0.5f - 0.3f * soc) {
                this.quietUntil = now + 600; // цього разу помовчить
                return false;
            }
        }
        DialogueContext ctx = this.context();
        for (String cat : categories) {
            if (cat == null) continue;
            if (this.cooldownUntil.getOrDefault(cat, 0L) > now) continue;
            DialogueLine line = this.pick(cat, ctx);
            if (line == null) continue;
            String text = this.fill(line.text(), ctx);
            this.cat.speak(text);
            this.remember(line.text());
            this.cooldownUntil.put(cat, now + pr.categoryCooldown);
            this.lastSaid = now;
            this.quietUntil = now + pr.minGap + text.length() * 2L;
            return true;
        }
        return false;
    }

    @Nullable
    private DialogueLine pick(String category, DialogueContext ctx) {
        List<DialogueLine> all = DialogueLibrary.get(category);
        if (all.isEmpty()) return null;
        List<DialogueLine> ok = new ArrayList<>();
        float total = 0;
        for (DialogueLine l : all) {
            if (this.recentLines.contains(l.text()) || !l.when().test(ctx)) continue;
            ok.add(l);
            total += l.weight();
        }
        if (ok.isEmpty()) return null;
        RandomSource rnd = this.cat.getRandom();
        float r = rnd.nextFloat() * total;
        for (DialogueLine l : ok) {
            r -= l.weight();
            if (r <= 0) return l;
        }
        return ok.get(ok.size() - 1);
    }

    private void remember(String text) {
        this.recentLines.addFirst(text);
        while (this.recentLines.size() > RECENT_CAP) this.recentLines.removeLast();
    }

    private String fill(String text, DialogueContext ctx) {
        String s = text;
        if (s.indexOf('{') < 0) return s;
        s = s.replace("{player}", ctx.playerName() != null ? ctx.playerName() : "друг");
        s = s.replace("{fed}", String.valueOf(ctx.memory().count(MemoryEvent.FED)));
        s = s.replace("{petted}", String.valueOf(ctx.memory().count(MemoryEvent.PETTED)));
        s = s.replace("{days}", String.valueOf(Math.max(1, ctx.gameTime() / 24000)));
        return s;
    }

    public DialogueContext context() {
        var perc = this.cat.brain().perception;
        Player p = perc.player;
        Relationship rel = p != null ? this.cat.mind().relationship(p) : null;
        var level = this.cat.level();
        String biome = level.getBiome(this.cat.blockPosition()).unwrapKey().map(k -> k.location().getPath()).orElse("");
        return new DialogueContext(this.cat.mind(), this.cat.memory(), this.cat.getExpression(), rel,
                p != null ? p.getName().getString() : null, level.getGameTime(), level.getDayTime(),
                perc.night, perc.raining, perc.thundering, level.dimension().location().getPath(), biome);
    }
}
