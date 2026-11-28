package com.retuzik.dialogue;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.knowledge.Names;
import com.retuzik.skill.Skill;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Розмова «з приводу» (п. 10 і 43 ТЗ): кілька разів на хвилину, коли спокійно й гравець поруч,
 * Ретузік обирає тему з того, що справді знає й бачить: питає про речі, які бачив, але не зрозумів;
 * коментує, що ти носиш; хвалиться навичками й знахідками; згадує пригоди; каже про дім, погоду,
 * біом, твій голод. Жодна тема не береться з повітря — лише з памʼяті, знань і оточення.
 */
public final class ContextTalk {
    private final RetuzikEntity cat;
    private Item lastHeld;
    private int heldSeconds;
    private int cooldown = 40;

    public ContextTalk(RetuzikEntity cat) {
        this.cat = cat;
    }

    private record Topic(float weight, Runnable say) {}

    public void tickSecond() {
        var perc = this.cat.brain().perception;
        Player p = perc.player;
        if (p != null) {
            Item held = p.getMainHandItem().getItem();
            if (held == this.lastHeld) this.heldSeconds++;
            else {
                this.lastHeld = held;
                this.heldSeconds = 0;
            }
        }
        if (--this.cooldown > 0) return;
        if (p == null || perc.playerDist > 12 || perc.threat > 0.05f || this.cat.mind().dozing || this.cat.isMuted()) return;
        if (this.cat.speaker().isQuiet()) return;
        // 1 тема приблизно раз на 25–45 с (балакучі частіше)
        float soc = this.cat.mind().personality().sociability;
        if (this.cat.getRandom().nextFloat() > 0.035f + 0.03f * soc) return;
        List<Topic> topics = this.topics(p);
        if (topics.isEmpty()) return;
        float total = 0;
        for (Topic t : topics) total += t.weight;
        float r = this.cat.getRandom().nextFloat() * total;
        for (Topic t : topics) {
            r -= t.weight;
            if (r <= 0) {
                t.say.run();
                break;
            }
        }
        this.cooldown = 20 + this.cat.getRandom().nextInt(25);
    }

    private boolean say(SpeechArgs a, String... cats) {
        return this.cat.speaker().say(Speaker.Priority.CHATTER, a, cats);
    }

    private List<Topic> topics(Player p) {
        List<Topic> out = new ArrayList<>();
        Knowledge k = this.cat.knowledge();

        // питання про річ, яку бачив, але не зрозумів (не частіше одного разу на річ)
        List<String> unclear = new ArrayList<>();
        k.forEach((key, e) -> {
            if (key.startsWith("item:") && e.commented && e.level.ordinal() <= KnowledgeLevel.SURFACE.ordinal()
                    && !k.commented("asked:" + key)) unclear.add(key);
        });
        if (!unclear.isEmpty()) {
            String key = unclear.get(this.cat.getRandom().nextInt(unclear.size()));
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(key.substring(5)));
            if (item != Items.AIR) {
                out.add(new Topic(3f, () -> {
                    if (this.say(SpeechArgs.of("item", item.getDescription()), "question.item")) k.markCommented("asked:" + key);
                }));
            }
        }
        // що ти носиш у руці давно
        ItemStack held = p.getMainHandItem();
        if (!held.isEmpty() && this.heldSeconds > 120) {
            out.add(new Topic(1.5f, () -> this.say(SpeechArgs.of("item", held.getHoverName()), "about.held")));
        }
        // свої речі
        int idx = this.cat.inventory().find(s -> true);
        if (idx >= 0) {
            ItemStack own = this.cat.inventory().storage.getItem(idx);
            out.add(new Topic(1f, () -> this.say(SpeechArgs.of("item", own.getHoverName()).count(own.getCount()), "about.own")));
        }
        // найкраща навичка
        Skill best = null;
        for (Skill s : Skill.values()) if (best == null || this.cat.skills().level(s) > this.cat.skills().level(best)) best = s;
        if (best != null && this.cat.skills().level(best) >= 2) {
            Skill b = best;
            out.add(new Topic(1f, () -> this.say(SpeechArgs.of("skill", Component.translatable(b.langKey()))
                    .count(this.cat.skills().level(b)), "about.skill")));
        }
        // скільки всього знає
        int known = k.count("item:", KnowledgeLevel.NOTICED) + k.count("block:", KnowledgeLevel.NOTICED)
                + k.count("mob:", KnowledgeLevel.NOTICED);
        if (known >= 20) out.add(new Topic(0.7f, () -> this.say(new SpeechArgs().count(known), "about.knowledge")));
        // місцевість
        var biome = this.cat.level().getBiome(this.cat.blockPosition()).unwrapKey().orElse(null);
        if (biome != null) {
            out.add(new Topic(1.2f, () -> this.say(SpeechArgs.of("biome", Names.biome(biome.location())),
                    "about.biome." + biome.location().getPath(), "about.biome")));
        }
        // дім
        var home = this.cat.places().home();
        if (home != null && home.dimension().equals(this.cat.level().dimension())) {
            int d = (int) Math.sqrt(home.pos().distSqr(this.cat.blockPosition()));
            if (d > 200) out.add(new Topic(1f, () -> this.say(new SpeechArgs().count(d), "about.home_far")));
            else if (d < 12) out.add(new Topic(0.8f, () -> this.say(SpeechArgs.NONE, "about.home_near")));
        } else if (home == null) {
            out.add(new Topic(0.5f, () -> this.say(SpeechArgs.NONE, "about.no_home")));
        }
        // ти голодний
        if (p.getFoodData().getFoodLevel() <= 10) out.add(new Topic(2f, () -> this.say(SpeechArgs.NONE, "about.player_hungry")));
        // спогади, звичайні балачки, спостереження, дружба
        out.add(new Topic(1.2f, () -> this.say(SpeechArgs.NONE, "recall", "memory_talk")));
        out.add(new Topic(1.5f, () -> this.say(SpeechArgs.NONE, "chatter")));
        out.add(new Topic(1.2f, () -> this.say(SpeechArgs.NONE, "observation")));
        float att = this.cat.mind().relationship(p).attachment;
        if (att > 0.3f) out.add(new Topic(0.6f + att, () -> this.say(SpeechArgs.NONE, "about.friend")));
        // настрій
        out.add(new Topic(0.8f, () -> this.say(SpeechArgs.NONE, "talk." + this.cat.getExpression().key())));
        // час доби
        long t = this.cat.level().getDayTime() % 24000;
        if (t > 11000 && t < 13000) out.add(new Topic(1.5f, () -> this.say(SpeechArgs.NONE, "about.sunset")));
        return out;
    }
}
