package com.retuzik.mind;

import com.retuzik.entity.Expression;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * «Внутрішній світ» Ретузіка: характер, емоції, потреби, стосунки з гравцями.
 * Тут же — реакції на події (погодували, погладили, вдарили, злякався) і вибір виразу мордочки.
 * Одна й та сама подія дає різну реакцію залежно від характеру й стосунків.
 */
public final class Mind {
    private Personality personality;
    public final EmotionState emotions = new EmotionState();
    public final Needs needs = new Needs();
    private final Map<UUID, Relationship> relationships = new HashMap<>();

    /** Скільки ще тіків показувати «милоту» після ласки. */
    private int affectionTicks;
    /** Чи зараз дрімає (обирає мозок під час відпочинку). */
    public boolean dozing;

    public Personality personality(RandomSource rnd) {
        if (personality == null) personality = Personality.generate(rnd);
        return personality;
    }

    public Personality personality() {
        if (personality == null) personality = Personality.generate(RandomSource.create());
        return personality;
    }

    public Relationship relationship(Player p) {
        return relationships.computeIfAbsent(p.getUUID(), u -> new Relationship());
    }

    public Relationship relationshipOrNull(UUID id) {
        return relationships.get(id);
    }

    // ------------------------------------------------------------ час
    /** Викликається раз на секунду. */
    public void tickSecond(float moved, boolean resting, boolean night, boolean playerNear, float threat) {
        Personality p = personality();
        needs.tick(1f, moved, resting, night, playerNear);
        emotions.decay(1f, p);
        if (affectionTicks > 0) affectionTicks = Math.max(0, affectionTicks - 20);

        // постійні фонові впливи
        if (threat > 0.05f) emotions.add(Emotion.FEAR, threat * (1.15f - p.courage) * 0.35f);
        if (needs.hunger > 0.75f) emotions.add(Emotion.SADNESS, 0.02f);
        if (needs.hunger > 0.6f) emotions.add(Emotion.IRRITATION, 0.015f * (1.1f - p.patience));
        if (needs.loneliness > 0.6f) emotions.add(Emotion.SADNESS, 0.015f * (0.5f + p.sociability));
        if (playerNear && threat < 0.05f && needs.hunger < 0.5f) emotions.add(Emotion.CONTENTMENT, 0.01f);
    }

    // ------------------------------------------------------------ події
    public void onFed(Player by, int nutrition) {
        Personality p = personality();
        Relationship r = relationship(by);
        float hungerBefore = needs.hunger;
        needs.hunger = Math.max(0f, needs.hunger - nutrition * 0.08f);
        r.timesFed++;
        // голодному їжа важить більше
        float gratitude = 0.4f + hungerBefore;
        r.addTrust(0.02f * gratitude);
        r.addAttachment(0.012f * gratitude);
        emotions.add(Emotion.JOY, 0.25f + 0.2f * p.playfulness);
        emotions.add(Emotion.CONTENTMENT, 0.3f);
        emotions.set(Emotion.IRRITATION, emotions.get(Emotion.IRRITATION) * 0.5f);
    }

    public void onAteFoundFood(int nutrition) {
        needs.hunger = Math.max(0f, needs.hunger - nutrition * 0.08f);
        emotions.add(Emotion.CONTENTMENT, 0.2f);
        emotions.add(Emotion.JOY, 0.1f);
    }

    public void onPetted(Player by) {
        Personality p = personality();
        Relationship r = relationship(by);
        r.timesPetted++;
        // незнайомцю — обережна радість, другу — милота
        r.addAttachment(0.006f);
        r.addTrust(0.004f);
        if (r.trust < 0.25f) {
            emotions.add(Emotion.SURPRISE, 0.3f);
        } else {
            emotions.add(Emotion.AFFECTION, 0.35f + 0.4f * r.attachment);
            emotions.add(Emotion.JOY, 0.15f + 0.15f * p.playfulness);
            affectionTicks = 100 + (int) (r.attachment * 200);
        }
        needs.loneliness = Math.max(0f, needs.loneliness - 0.2f);
    }

    public void onHurt(float amount, Player byPlayer) {
        Personality p = personality();
        emotions.add(Emotion.FEAR, 0.3f + 0.35f * (1.2f - p.courage) + amount * 0.04f);
        emotions.add(Emotion.SURPRISE, 0.3f);
        if (byPlayer != null) {
            Relationship r = relationship(byPlayer);
            r.timesHurtByPlayer++;
            r.addTrust(-0.08f);
            r.addAttachment(-0.03f);
            // сміливий і упертий — злиться, решта — ображається
            if (p.courage + p.stubbornness > 1.0f) emotions.add(Emotion.ANGER, 0.45f);
            else emotions.add(Emotion.SADNESS, 0.45f);
        } else {
            emotions.add(Emotion.IRRITATION, 0.1f);
        }
    }

    public void onScaryEvent(float strength) {
        Personality p = personality();
        emotions.add(Emotion.FEAR, strength * (1.2f - p.courage));
        emotions.add(Emotion.SURPRISE, strength * 0.6f);
    }

    public void onSawSomethingNew(float strength) {
        Personality p = personality();
        emotions.add(Emotion.CURIOSITY, strength * (0.5f + p.curiosity));
        emotions.add(Emotion.SURPRISE, strength * 0.3f);
    }

    public void onPlayerReturned(Player player, long absentTicks) {
        Relationship r = relationship(player);
        float miss = Math.min(1f, absentTicks / 6000f) * (0.3f + r.attachment);
        emotions.add(Emotion.JOY, 0.2f + miss * 0.5f);
        if (r.attachment > 0.35f) emotions.add(Emotion.AFFECTION, miss * 0.4f);
    }

    // ------------------------------------------------------------ вираз мордочки
    public Expression chooseExpression(boolean playerNear) {
        if (dozing) return Expression.SLEEPING;
        EmotionState e = emotions;
        if (e.get(Emotion.FEAR) > 0.45f) return Expression.SCARED;
        if (e.get(Emotion.ANGER) > 0.5f) return Expression.ANGRY;
        if (e.get(Emotion.SURPRISE) > 0.45f) return Expression.SURPRISED;
        if (affectionTicks > 0 || e.get(Emotion.AFFECTION) > 0.45f) return Expression.CUTE;
        if (e.get(Emotion.SADNESS) > 0.45f) return Expression.SAD;
        if (e.get(Emotion.JOY) > 0.5f) return Expression.HAPPY;
        if (e.get(Emotion.CURIOSITY) > 0.45f) return Expression.CURIOUS;
        if (needs.fatigue > 0.7f) return Expression.TIRED;
        if (e.get(Emotion.IRRITATION) > 0.4f) return Expression.ANNOYED;
        if (needs.hunger > 0.75f) return Expression.SAD;
        if (playerNear && e.get(Emotion.CONTENTMENT) > 0.45f) return Expression.CALM;
        return Expression.NEUTRAL;
    }

    // ------------------------------------------------------------ збереження
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Version", 1);
        if (personality != null) t.put("Personality", personality.save());
        t.put("Emotions", emotions.save());
        t.put("Needs", needs.save());
        ListTag rel = new ListTag();
        for (Map.Entry<UUID, Relationship> en : relationships.entrySet()) {
            CompoundTag r = en.getValue().save();
            r.putUUID("Player", en.getKey());
            rel.add(r);
        }
        t.put("Relationships", rel);
        return t;
    }

    public void load(CompoundTag t) {
        if (t.contains("Personality")) personality = Personality.load(t.getCompound("Personality"));
        emotions.load(t.getCompound("Emotions"));
        needs.load(t.getCompound("Needs"));
        relationships.clear();
        ListTag rel = t.getList("Relationships", Tag.TAG_COMPOUND);
        for (int i = 0; i < rel.size(); i++) {
            CompoundTag r = rel.getCompound(i);
            if (r.hasUUID("Player")) relationships.put(r.getUUID("Player"), Relationship.load(r));
        }
    }
}
