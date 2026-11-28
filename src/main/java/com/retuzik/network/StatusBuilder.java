package com.retuzik.network;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.ContentClassifier;
import com.retuzik.knowledge.ContentKind;
import com.retuzik.knowledge.KnowledgeCategory;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.memory.Memory;
import com.retuzik.mind.Emotion;
import com.retuzik.mind.Personality;
import com.retuzik.mind.Relationship;
import com.retuzik.skill.Skill;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.List;

/** Збирає знімок стану Ретузіка для екранів меню (стан, навички, знання, журнал). */
public final class StatusBuilder {
    private StatusBuilder() {}

    public static CompoundTag build(RetuzikEntity cat, ServerPlayer viewer) {
        CompoundTag t = new CompoundTag();
        t.putFloat("hp", cat.getHealth());
        t.putFloat("maxHp", cat.getMaxHealth());
        t.putFloat("hunger", cat.mind().needs.hunger);
        t.putFloat("fatigue", cat.mind().needs.fatigue);
        t.putFloat("lonely", cat.mind().needs.loneliness);
        t.putString("expr", cat.getExpression().key());
        t.putString("activity", cat.brain().currentLabel());
        var hob = cat.brain().currentHobby();
        t.putString("act", hob != null ? "hobby_" + hob.key() : cat.brain().currentId() == null ? "none" : cat.brain().currentId());
        // улюблені справи
        net.minecraft.nbt.ListTag hl = new net.minecraft.nbt.ListTag();
        for (var h : cat.hobbies().favourites(3)) hl.add(net.minecraft.nbt.StringTag.valueOf(h.key()));
        t.put("hobbies", hl);
        t.putString("order", cat.orderState().order.key());
        Relationship r = cat.mind().relationship(viewer);
        t.putFloat("trust", r.trust);
        t.putFloat("attach", r.attachment);
        t.putInt("fed", r.timesFed);
        t.putInt("petted", r.timesPetted);
        t.putInt("armor", cat.getArmorValue());
        t.putInt("kills", cat.combatStats().totalKills());
        t.putInt("stage", Math.max(0, cat.progressStage(viewer)));
        t.putLong("day", cat.level().getDayTime() / 24000L + 1);

        CompoundTag emo = new CompoundTag();
        for (Emotion e : Emotion.values()) emo.putFloat(e.key(), cat.mind().emotions.get(e));
        t.put("emo", emo);

        Personality p = cat.mind().personality();
        CompoundTag tr = new CompoundTag();
        tr.putFloat("courage", p.courage);
        tr.putFloat("curiosity", p.curiosity);
        tr.putFloat("sociability", p.sociability);
        tr.putFloat("independence", p.independence);
        tr.putFloat("caution", p.caution);
        tr.putFloat("playfulness", p.playfulness);
        tr.putFloat("stubbornness", p.stubbornness);
        tr.putFloat("patience", p.patience);
        t.put("traits", tr);

        ListTag sk = new ListTag();
        for (Skill s : Skill.values()) {
            CompoundTag x = new CompoundTag();
            x.putString("k", s.key());
            x.putInt("lvl", cat.skills().level(s));
            x.putFloat("prog", cat.skills().progress(s));
            sk.add(x);
        }
        t.put("skills", sk);

        EnumMap<KnowledgeCategory, Integer> counts = new EnumMap<>(KnowledgeCategory.class);
        ListTag recipes = new ListTag();
        int[] total = {0};
        cat.knowledge().forEach((key, e) -> {
            if (!e.level.atLeast(KnowledgeLevel.NOTICED)) return;
            KnowledgeCategory c = category(key);
            if (c == null) return;
            total[0]++;
            counts.merge(c, 1, Integer::sum);
            if (c == KnowledgeCategory.BIOMES || c == KnowledgeCategory.STRUCTURES) counts.merge(KnowledgeCategory.EXPLORATION, 1, Integer::sum);
            if (key.startsWith("recipe:") && e.level.atLeast(KnowledgeLevel.PURPOSE) && recipes.size() < 60) {
                recipes.add(StringTag.valueOf(key.substring(7)));
            }
        });
        CompoundTag kn = new CompoundTag();
        counts.forEach((c, n) -> kn.putInt(c.name(), n));
        t.put("know", kn);
        t.putInt("knowTotal", total[0]);
        t.put("recipes", recipes);

        ListTag j = new ListTag();
        List<Memory.JournalEntry> journal = cat.memory().journal();
        for (int i = Math.max(0, journal.size() - 60); i < journal.size(); i++) {
            Memory.JournalEntry e = journal.get(i);
            CompoundTag x = new CompoundTag();
            x.putString("t", e.type().key());
            x.putString("s", e.subject());
            x.putLong("d", e.time() / 24000L + 1);
            j.add(x);
        }
        t.put("journal", j);

        // рюкзак і спорядження — щоб показати їх у вкладці «Інвентар»
        var regs = cat.registryAccess();
        ListTag inv = new ListTag();
        for (int i = 0; i < cat.inventory().storage.getContainerSize(); i++) {
            var st = cat.inventory().storage.getItem(i);
            if (st.isEmpty()) continue;
            CompoundTag x = new CompoundTag();
            x.putInt("i", i);
            x.put("s", st.save(regs));
            inv.add(x);
        }
        t.put("inv", inv);
        CompoundTag eq = new CompoundTag();
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.ANIMAL_ARMOR) continue;
            var st = cat.getItemBySlot(slot);
            if (!st.isEmpty()) eq.put(slot.getName(), st.save(regs));
        }
        t.put("equip", eq);
        t.putBoolean("muted", cat.isMuted());
        t.putInt("posture", cat.getPosture());
        t.put("settings", cat.settings().save());
        t.putBoolean("hasCatBed", cat.catBed() != null);
        String fail = cat.recentFailure();
        if (fail != null) t.putString("fail", fail);
        // плани — лише ті, про які він сам розповів (за останню добу)
        if (cat.level().getGameTime() - cat.plans().toldAt < 24000) {
            ListTag pl = new ListTag();
            for (var pln : cat.plans().active()) {
                CompoundTag x = new CompoundTag();
                x.putString("type", pln.type.name().toLowerCase(java.util.Locale.ROOT));
                x.putString("target", pln.target);
                x.putInt("amount", pln.amount);
                x.putInt("progress", pln.progress);
                x.putLong("deadline", pln.deadlineDay - cat.level().getDayTime() / 24000L);
                pl.add(x);
            }
            t.put("plans", pl);
        }
        t.putBoolean("offended", cat.mind().isOffended());

        var home = cat.places().home();
        t.putBoolean("home", home != null);
        if (home != null && home.dimension().equals(cat.level().dimension())) {
            t.putInt("homeDist", (int) Math.sqrt(home.pos().distSqr(cat.blockPosition())));
        }
        return t;
    }

    /** До якої з 21 категорій знань (п. 31) належить ключ. */
    public static KnowledgeCategory category(String key) {
        int c = key.indexOf(':');
        if (c < 0) return null;
        String prefix = key.substring(0, c);
        String rest = key.substring(c + 1);
        return switch (prefix) {
            case "item" -> {
                Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(rest));
                if (item == Items.AIR) yield KnowledgeCategory.ITEMS;
                yield ContentClassifier.kind(item).category;
            }
            case "block" -> {
                var b = BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse(rest));
                ContentKind k = ContentClassifier.kind(b);
                yield k == ContentKind.ORE || k == ContentKind.PRECIOUS_BLOCK ? KnowledgeCategory.RESOURCES
                        : k == ContentKind.DANGER || k == ContentKind.FLUID ? KnowledgeCategory.DANGERS : KnowledgeCategory.BLOCKS;
            }
            case "mob" -> {
                var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.tryParse(rest));
                yield type.getCategory() == MobCategory.MONSTER ? KnowledgeCategory.DANGERS : KnowledgeCategory.MOBS;
            }
            case "boss" -> KnowledgeCategory.BOSSES;
            case "biome" -> KnowledgeCategory.BIOMES;
            case "dim" -> KnowledgeCategory.DIMENSIONS;
            case "structure" -> KnowledgeCategory.STRUCTURES;
            case "recipe" -> KnowledgeCategory.RECIPES;
            case "mech" -> switch (rest) {
                case "trading" -> KnowledgeCategory.TRADE;
                case "farming", "breeding", "fishing", "taming" -> KnowledgeCategory.FARMING;
                case "boat", "minecart", "riding", "elytra_flight" -> KnowledgeCategory.TRANSPORT;
                case "enchanting", "anvil" -> KnowledgeCategory.ENCHANTMENTS;
                default -> KnowledgeCategory.MECHANICS;
            };
            default -> null;
        };
    }
}
