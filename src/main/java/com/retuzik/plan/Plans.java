package com.retuzik.plan;

import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.knowledge.Names;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Emotion;
import com.retuzik.skill.Skill;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Власні плани Ретузіка на кілька днів: «знайти…», «глянути на…», «пошукати…», «зібрати…».
 * Виникають із цікавості й того, чого він ще не знає (характер теж важить). Виконуються
 * у вільний час (заняття «plan»), а побачене по дорозі зараховується завжди — навіть коли він
 * виконує твоє доручення. Доручення завжди важливіші: план чекає, а якщо ціль просто поруч —
 * він на хвилинку відволічеться й одразу повернеться (див. PlanActivity).
 * Розповісти про плани може, а може й ні — залежно від настрою, довіри й привʼязаності.
 */
public final class Plans {
    public enum Type { SEE_BIOME, FIND_STRUCTURE, FIND_BLOCK, SEE_MOB, COLLECT, STARS, SUNSET, SWIM, VISIT_DIM, CATCH_FISH }

    public static final class Plan {
        public final Type type;
        public final String target;   // id (біом, споруда, блок, моб, предмет, вимір) або ""
        public final int amount;
        public final long createdDay;
        public final long deadlineDay;
        public int progress;
        public boolean done;

        Plan(Type type, String target, int amount, long createdDay, long deadlineDay) {
            this.type = type;
            this.target = target;
            this.amount = amount;
            this.createdDay = createdDay;
            this.deadlineDay = deadlineDay;
        }

        public String key() {
            return this.type.name().toLowerCase(Locale.ROOT);
        }

        /** Назва цілі мовою гравця. */
        public Component targetName() {
            ResourceLocation id = ResourceLocation.tryParse(this.target);
            if (id == null) return Component.literal(this.target);
            return switch (this.type) {
                case SEE_BIOME -> Names.biome(id);
                case FIND_STRUCTURE -> Names.structure(id);
                case VISIT_DIM -> Names.dimension(id);
                case FIND_BLOCK -> BuiltInRegistries.BLOCK.get(id).getName();
                case SEE_MOB, CATCH_FISH -> BuiltInRegistries.ENTITY_TYPE.get(id).getDescription();
                case COLLECT -> BuiltInRegistries.ITEM.get(id).getDescription();
                default -> Component.empty();
            };
        }

        /** «знайти село», «зібрати 12 × солодкі ягоди» — мовою гравця. */
        public MutableComponent describe() {
            return Component.translatable("retuzik.plan." + this.key(), this.targetName(), this.amount);
        }
    }

    private final RetuzikEntity cat;
    private final List<Plan> plans = new ArrayList<>();
    private long lastThinkDay = -1;
    /** Що вже розповідав (щоб не повторювати той самий список). */
    public long toldAt = -100000;

    public Plans(RetuzikEntity cat) {
        this.cat = cat;
    }

    public List<Plan> active() {
        List<Plan> out = new ArrayList<>();
        for (Plan p : this.plans) if (!p.done) out.add(p);
        return out;
    }

    public List<Plan> all() {
        return this.plans;
    }

    @Nullable
    public Plan current() {
        for (Plan p : this.plans) if (!p.done) return p;
        return null;
    }

    private long day() {
        return this.cat.level().getDayTime() / 24000L;
    }

    // ------------------------------------------------------------ раз на 2 с
    public void tick2s() {
        long d = day();
        // старі й прострочені — прибрати (прострочені — з легким сумом)
        this.plans.removeIf(p -> {
            if (p.done && d - p.deadlineDay > 3) return true;
            if (!p.done && d > p.deadlineDay) {
                this.cat.speaker().say(Speaker.Priority.CHATTER, SpeechArgs.of("thing", p.describe()), "plan.gave_up");
                return true;
            }
            return false;
        });
        for (Plan p : this.plans) if (!p.done && this.check(p)) this.complete(p);
        // нові плани — раз на день (і одразу, якщо планів нема)
        if (d != this.lastThinkDay || this.active().isEmpty() && this.cat.tickCount % 600 == 0) {
            this.lastThinkDay = d;
            int want = 1 + (this.cat.mind().personality().curiosity > 0.6f ? 2 : 1);
            int tries = 0;
            while (this.active().size() < want && tries++ < 6) {
                Plan np = this.invent();
                if (np == null) break;
                this.plans.add(np);
                if (this.cat.getRandom().nextInt(3) == 0) {
                    this.cat.speaker().say(Speaker.Priority.CHATTER, SpeechArgs.of("thing", np.describe()), "plan.new");
                }
            }
        }
    }

    private boolean known(String key) {
        return this.cat.knowledge().knows(key, KnowledgeLevel.NOTICED);
    }

    private boolean check(Plan p) {
        var k = this.cat.knowledge();
        Level lvl = this.cat.level();
        switch (p.type) {
            case SEE_BIOME -> {
                return known("biome:" + p.target);
            }
            case FIND_STRUCTURE -> {
                return known("structure:" + p.target);
            }
            case FIND_BLOCK -> {
                return known("block:" + p.target);
            }
            case SEE_MOB -> {
                return known("mob:" + p.target);
            }
            case VISIT_DIM -> {
                return lvl.dimension().location().toString().equals(p.target);
            }
            case COLLECT -> {
                Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(p.target));
                p.progress = this.cat.inventory().count(s -> s.is(it));
                return p.progress >= p.amount;
            }
            case CATCH_FISH -> {
                return p.progress >= p.amount;
            }
            case STARS -> {
                return this.cat.brain().perception.night && lvl.canSeeSky(this.cat.blockPosition().above()) && !lvl.isRaining()
                        && this.cat.brain().perception.threat < 0.05f && "plan".equals(this.cat.brain().currentId());
            }
            case SUNSET -> {
                long t = lvl.getDayTime() % 24000;
                return t > 11800 && t < 12900 && lvl.canSeeSky(this.cat.blockPosition().above()) && !lvl.isRaining();
            }
            case SWIM -> {
                return this.cat.isInWater() && this.cat.skills().level(Skill.SWIMMING) >= 1;
            }
            default -> {
                return false;
            }
        }
    }

    /** Упіймав рибу (із HuntActivity). */
    public void onFishCaught() {
        for (Plan p : this.plans) if (!p.done && p.type == Type.CATCH_FISH) p.progress++;
    }

    private void complete(Plan p) {
        p.done = true;
        this.cat.mind().emotions.add(Emotion.JOY, 0.45f);
        this.cat.mind().emotions.add(Emotion.CONTENTMENT, 0.3f);
        this.cat.crouchBounce();
        this.cat.memory().record(MemoryEvent.PLAN_DONE, p.key() + ":" + p.target, this.cat.level().getGameTime(), true);
        this.cat.gainXp(switch (p.type) {
            case SEE_BIOME, FIND_STRUCTURE, VISIT_DIM -> Skill.EXPLORATION;
            case FIND_BLOCK, SEE_MOB, STARS, SUNSET -> Skill.PERCEPTION;
            case COLLECT -> Skill.FORAGING;
            case CATCH_FISH -> Skill.FISHING;
            case SWIM -> Skill.SWIMMING;
        }, 10);
        this.cat.speaker().say(Speaker.Priority.URGENT, SpeechArgs.of("thing", p.describe()), "plan.done." + p.key(), "plan.done");
    }

    // ------------------------------------------------------------ придумати план
    private static final String[] BIOMES = {"minecraft:ocean", "minecraft:desert", "minecraft:snowy_plains", "minecraft:jungle",
            "minecraft:cherry_grove", "minecraft:mushroom_fields", "minecraft:savanna", "minecraft:badlands", "minecraft:swamp",
            "minecraft:taiga", "minecraft:flower_forest", "minecraft:meadow", "minecraft:beach", "minecraft:dark_forest"};
    private static final String[] STRUCTURES = {"minecraft:village_plains", "minecraft:village_desert", "minecraft:village_taiga",
            "minecraft:village_snowy", "minecraft:village_savanna", "minecraft:pillager_outpost", "minecraft:ruined_portal",
            "minecraft:desert_pyramid", "minecraft:shipwreck", "minecraft:igloo", "minecraft:mineshaft"};
    private static final String[] BLOCKS = {"minecraft:diamond_ore", "minecraft:deepslate_diamond_ore", "minecraft:iron_ore",
            "minecraft:gold_ore", "minecraft:emerald_ore", "minecraft:amethyst_block", "minecraft:lapis_ore", "minecraft:copper_ore"};
    private static final String[] MOBS = {"minecraft:fox", "minecraft:rabbit", "minecraft:turtle", "minecraft:panda", "minecraft:parrot",
            "minecraft:axolotl", "minecraft:frog", "minecraft:bee", "minecraft:wolf", "minecraft:horse", "minecraft:dolphin",
            "minecraft:goat", "minecraft:camel", "minecraft:sniffer", "minecraft:armadillo", "minecraft:llama", "minecraft:cat"};
    private static final String[] COLLECT = {"minecraft:sweet_berries", "minecraft:poppy", "minecraft:dandelion", "minecraft:cornflower",
            "minecraft:oxeye_daisy", "minecraft:red_mushroom", "minecraft:brown_mushroom"};

    @Nullable
    private Plan invent() {
        var rnd = this.cat.getRandom();
        var pers = this.cat.mind().personality();
        long d = day();
        List<Plan> cands = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        int stage = this.cat.progressStage();
        for (String b : BIOMES) if (!known("biome:" + b) && !this.has(Type.SEE_BIOME, b)) add(cands, weights,
                new Plan(Type.SEE_BIOME, b, 1, d, d + 3 + rnd.nextInt(3)), 0.6f + pers.curiosity);
        for (String s : STRUCTURES) if (!known("structure:" + s) && !this.has(Type.FIND_STRUCTURE, s)) add(cands, weights,
                new Plan(Type.FIND_STRUCTURE, s, 1, d, d + 4 + rnd.nextInt(3)), 0.4f + pers.curiosity * 0.8f);
        for (String b : BLOCKS) {
            boolean deep = b.contains("diamond") || b.contains("emerald") || b.contains("gold");
            if (deep && stage < 1) continue;
            if (!known("block:" + b) && !this.has(Type.FIND_BLOCK, b)) add(cands, weights,
                    new Plan(Type.FIND_BLOCK, b, 1, d, d + 3 + rnd.nextInt(3)), 0.4f + pers.independence * 0.6f);
        }
        for (String m : MOBS) if (!known("mob:" + m) && !this.has(Type.SEE_MOB, m)) add(cands, weights,
                new Plan(Type.SEE_MOB, m, 1, d, d + 2 + rnd.nextInt(3)), 0.5f + pers.playfulness);
        String c = COLLECT[rnd.nextInt(COLLECT.length)];
        if (!this.has(Type.COLLECT, c)) add(cands, weights, new Plan(Type.COLLECT, c, 4 + rnd.nextInt(9), d, d + 2), 0.5f);
        if (!this.has(Type.STARS, "")) add(cands, weights, new Plan(Type.STARS, "", 1, d, d + 2), 0.3f + pers.curiosity * 0.4f);
        if (!this.has(Type.SUNSET, "")) add(cands, weights, new Plan(Type.SUNSET, "", 1, d, d + 2), 0.3f);
        if (this.cat.skills().level(Skill.SWIMMING) == 0 && !this.has(Type.SWIM, "")) add(cands, weights,
                new Plan(Type.SWIM, "", 1, d, d + 4), 0.5f + pers.courage * 0.5f);
        if (!this.has(Type.CATCH_FISH, "minecraft:cod")) add(cands, weights, new Plan(Type.CATCH_FISH, "minecraft:cod", 2 + rnd.nextInt(3), d, d + 3), 0.35f);
        if (stage >= 3 && !known("dim:minecraft:the_nether") && !this.has(Type.VISIT_DIM, "minecraft:the_nether"))
            add(cands, weights, new Plan(Type.VISIT_DIM, "minecraft:the_nether", 1, d, d + 5), 0.4f + pers.courage * 0.4f);
        if (cands.isEmpty()) return null;
        float total = 0;
        for (float w : weights) total += w;
        float r = rnd.nextFloat() * total;
        for (int i = 0; i < cands.size(); i++) {
            r -= weights.get(i);
            if (r <= 0) return cands.get(i);
        }
        return cands.get(cands.size() - 1);
    }

    private static void add(List<Plan> c, List<Float> w, Plan p, float weight) {
        c.add(p);
        w.add(weight);
    }

    private boolean has(Type t, String target) {
        for (Plan p : this.plans) if (p.type == t && p.target.equals(target)) return true;
        return false;
    }

    // ------------------------------------------------------------ збереження
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (Plan p : this.plans) {
            CompoundTag x = new CompoundTag();
            x.putString("type", p.type.name());
            x.putString("target", p.target);
            x.putInt("amount", p.amount);
            x.putLong("created", p.createdDay);
            x.putLong("deadline", p.deadlineDay);
            x.putInt("progress", p.progress);
            x.putBoolean("done", p.done);
            l.add(x);
        }
        t.put("list", l);
        t.putLong("thinkDay", this.lastThinkDay);
        return t;
    }

    public void load(CompoundTag t) {
        this.plans.clear();
        ListTag l = t.getList("list", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag x = l.getCompound(i);
            try {
                Plan p = new Plan(Type.valueOf(x.getString("type")), x.getString("target"), x.getInt("amount"),
                        x.getLong("created"), x.getLong("deadline"));
                p.progress = x.getInt("progress");
                p.done = x.getBoolean("done");
                this.plans.add(p);
            } catch (IllegalArgumentException ignored) {
            }
        }
        this.lastThinkDay = t.getLong("thinkDay");
    }
}
