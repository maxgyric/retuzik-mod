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

    /** Подивитися довкола й сказати про щось справжнє: вода, квіти, тварина, зорі, печера, висота. */
    private void observeSurroundings() {
        var level = this.cat.level();
        var c = this.cat.blockPosition();
        java.util.List<Runnable> opts = new java.util.ArrayList<>();
        int water = 0, flowers = 0, lava = 0, snow = 0, leaves = 0, fire = 0, bed = 0, table = 0, chest = 0;
        net.minecraft.core.BlockPos.MutableBlockPos m = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dx = -7; dx <= 7; dx += 1) {
            for (int dz = -7; dz <= 7; dz += 1) {
                for (int dy = -2; dy <= 2; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    var st = level.getBlockState(m);
                    if (st.isAir()) continue;
                    if (level.getFluidState(m).is(net.minecraft.tags.FluidTags.WATER)) water++;
                    else if (level.getFluidState(m).is(net.minecraft.tags.FluidTags.LAVA)) lava++;
                    else if (st.is(net.minecraft.tags.BlockTags.FLOWERS)) flowers++;
                    else if (st.is(net.minecraft.world.level.block.Blocks.SNOW) || st.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK)) snow++;
                    else if (st.is(net.minecraft.tags.BlockTags.LEAVES)) leaves++;
                    else if (st.is(net.minecraft.tags.BlockTags.FIRE) || st.is(net.minecraft.tags.BlockTags.CAMPFIRES)) fire++;
                    else if (st.is(net.minecraft.tags.BlockTags.BEDS)) bed++;
                    else if (st.is(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE)) table++;
                    else if (st.is(net.neoforged.neoforge.common.Tags.Blocks.CHESTS)) chest++;
                }
            }
        }
        if (water > 6) opts.add(() -> this.say(SpeechArgs.NONE, "obs.water"));
        final int fl = flowers;
        if (fl > 2) opts.add(() -> this.say(new SpeechArgs().count(fl), "obs.flowers"));
        if (lava > 0) opts.add(() -> this.say(SpeechArgs.NONE, "obs.lava"));
        if (snow > 8) opts.add(() -> this.say(SpeechArgs.NONE, "obs.snow"));
        if (leaves > 30) opts.add(() -> this.say(SpeechArgs.NONE, "obs.trees"));
        if (fire > 0) opts.add(() -> this.say(SpeechArgs.NONE, "obs.fire"));
        if (bed > 0) opts.add(() -> this.say(SpeechArgs.NONE, "obs.bed"));
        if (table > 0) opts.add(() -> this.say(SpeechArgs.NONE, "obs.crafting_table"));
        if (chest > 0) opts.add(() -> this.say(SpeechArgs.NONE, "obs.chest"));
        var animal = level.getNearestEntity(net.minecraft.world.entity.animal.Animal.class,
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(12), this.cat,
                this.cat.getX(), this.cat.getY(), this.cat.getZ(), this.cat.getBoundingBox().inflate(12, 4, 12));
        if (animal != null && this.cat.hasLineOfSight(animal)) {
            opts.add(() -> this.say(SpeechArgs.of("mob", animal.getType().getDescription()), "obs.animal"));
        }
        var villager = level.getNearestEntity(net.minecraft.world.entity.npc.AbstractVillager.class,
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(16), this.cat,
                this.cat.getX(), this.cat.getY(), this.cat.getZ(), this.cat.getBoundingBox().inflate(16, 6, 16));
        if (villager != null) opts.add(() -> this.say(SpeechArgs.NONE, "obs.villager"));
        boolean sky = level.canSeeSky(c.above());
        boolean night = this.cat.brain().perception.night;
        if (sky && night && !level.isRaining()) {
            opts.add(() -> this.say(SpeechArgs.NONE, level.getMoonPhase() == 0 ? "obs.moon_full" : null, "obs.stars"));
        }
        if (sky && c.getY() > 110) opts.add(() -> this.say(SpeechArgs.NONE, "obs.high"));
        if (!sky && c.getY() < 50 && level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            opts.add(() -> this.say(SpeechArgs.NONE, "obs.cave"));
        }
        if (sky && !night && !level.isRaining()) opts.add(() -> this.say(SpeechArgs.NONE, "obs.sunny"));
        if (opts.isEmpty()) {
            this.say(SpeechArgs.NONE, "chatter");
            return;
        }
        opts.get(this.cat.getRandom().nextInt(opts.size())).run();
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
        // спостереження — лише про те, що справді є поруч
        out.add(new Topic(1.4f, this::observeSurroundings));
        // що ти робиш (будуєш, копаєш…)
        var doing = this.cat.playerWatch().doing();
        if (doing != com.retuzik.knowledge.PlayerWatch.Doing.NONE) {
            String wk = "watch." + doing.name().toLowerCase(java.util.Locale.ROOT);
            out.add(new Topic(2.2f, () -> this.say(SpeechArgs.NONE, wk + ".chat", wk + ".progress")));
        }
        // жарти — грайливі частіше
        out.add(new Topic(0.4f + this.cat.mind().personality().playfulness, () -> this.say(SpeechArgs.NONE, "joke")));
        // настрій словами
        var em = this.cat.mind().emotions;
        if (em.get(com.retuzik.mind.Emotion.IRRITATION) > 0.45f) out.add(new Topic(1.5f, () -> this.say(SpeechArgs.NONE, "mood.irritated")));
        if (em.get(com.retuzik.mind.Emotion.JOY) > 0.65f) out.add(new Topic(1.2f, () -> this.say(SpeechArgs.NONE, "mood.joy")));
        // у дорозі / на відпочинку
        boolean moving = p.getDeltaMovement().horizontalDistanceSqr() > 0.004 || p.walkDist - p.walkDistO > 0.05f;
        if (moving && this.cat.walkedSinceRest > 60) out.add(new Topic(1.3f, () -> this.say(SpeechArgs.NONE, "travel.talk")));
        if (this.cat.getPosture() == com.retuzik.entity.RetuzikEntity.POSTURE_SIT || "rest".equals(this.cat.brain().currentId())) {
            out.add(new Topic(2f, () -> this.say(SpeechArgs.NONE, "rest.talk")));
        }
        // пропозиції: відпочити після довгої дороги, дослідити щось
        if (this.cat.walkedSinceRest > 300 && this.cat.mind().needs.fatigue > 0.35f) out.add(new Topic(1.2f, () -> this.say(SpeechArgs.NONE, "suggest.rest")));
        if (!moving && !this.cat.brain().perception.night && em.get(com.retuzik.mind.Emotion.CURIOSITY) > 0.3f
                && this.cat.mind().personality().curiosity > 0.5f) out.add(new Topic(0.7f, () -> this.say(SpeechArgs.NONE, "suggest.explore")));
        if (this.cat.catBed() == null && this.cat.mind().needs.fatigue > 0.4f) {
            out.add(new Topic(0.8f, () -> this.say(SpeechArgs.NONE, "about.no_bed")));
        }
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
