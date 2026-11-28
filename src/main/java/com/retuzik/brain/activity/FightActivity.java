package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.combat.Melee;
import com.retuzik.combat.ThreatAssessment;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Emotion;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Бій (етап 9). Вибір цілі: хто напав на гравця → хто цілиться в нас → (якщо сміливий і вмілий)
 * найближчий ворог. Перед боєм — оцінка загрози; під час — відступ, якщо здоровʼя мало;
 * після перемоги — радість, досвід, памʼять. На мирних тварин, жителів і гравців не нападає ніколи.
 */
public class FightActivity extends Activity {
    @Nullable
    private LivingEntity target;
    private final Melee melee = new Melee();
    private int giveUp;

    public FightActivity() {
        super("fight", "бʼється");
    }

    @Nullable
    private LivingEntity pickTarget(Brain b) {
        Player p = b.perception.player;
        boolean guard = b.order().is(Order.GUARD) || b.order().is(Order.GUARD_HOME);
        List<LivingEntity> near = b.cat.level().getEntitiesOfClass(LivingEntity.class,
                b.cat.getBoundingBox().inflate(guard ? 16 : 10, 5, guard ? 16 : 10),
                e -> ThreatAssessment.isHostileTarget(e, b.cat));
        LivingEntity best = null;
        float bestScore = 0;
        for (LivingEntity e : near) {
            float s = 0;
            if (p != null && p.getLastHurtByMob() == e && p.tickCount - p.getLastHurtByMobTimestamp() < 200) s += 3;
            if (e instanceof Mob m && (m.getTarget() == b.cat || (p != null && m.getTarget() == p))) s += 2;
            if (b.cat.getLastHurtByMob() == e) s += 2.5f;
            // охорона дому: усе вороже біля дому — ціль
            if (b.order().is(Order.GUARD_HOME) && b.cat.places().home() != null
                    && b.cat.places().home().pos().distSqr(e.blockPosition()) < 20 * 20) s += 2f;
            s += 1f - (float) (b.cat.distanceTo(e) / 16.0);
            if (s > bestScore) {
                bestScore = s;
                best = e;
            }
        }
        // сам по собі першим не нападає, доки не досвідчений
        if (best != null && bestScore < 2 && !guard && b.cat.skills().level(Skill.COMBAT) < 5) return null;
        return best;
    }

    @Override
    public float score(Brain b) {
        LivingEntity t = this.pickTarget(b);
        if (t == null) return 0;
        var near = b.cat.level().getEntitiesOfClass(LivingEntity.class, b.cat.getBoundingBox().inflate(10, 4, 10),
                e -> ThreatAssessment.isHostileTarget(e, b.cat));
        boolean playerNear = b.perception.player != null && b.perception.playerDist < 12;
        ThreatAssessment.Decision d = ThreatAssessment.decide(b.cat, t, near, playerNear);
        if (d != ThreatAssessment.Decision.FIGHT) return 0;
        float s = 0.62f + 0.2f * b.personality().courage + 0.02f * b.cat.skills().level(Skill.COMBAT);
        if (b.order().is(Order.GUARD)) s += 0.2f;
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        this.target = this.pickTarget(b);
        this.melee.reset();
        this.giveUp = 400;
        b.cat.inventory().equipBestWeapon();
        b.cat.combatStats().fights++;
        if (this.target != null) {
            b.cat.speaker().say(Speaker.Priority.URGENT, SpeechArgs.of("mob", this.target.getType().getDescription()),
                    "fight.start." + com.retuzik.entity.RetuzikEntity.typeKey(this.target.getType()), "fight.start");
            b.mind().emotions.add(Emotion.ANGER, 0.2f);
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (this.target == null || --this.giveUp <= 0) return false;
        if (!this.target.isAlive()) {
            this.onWin(b, this.target);
            return false;
        }
        // «Відступ» (Бій 4): відходить вчасно; без нього — тягне до останнього
        float retreatAt = com.retuzik.skill.SkillEffects.has(b.cat, Skill.COMBAT, "retreat") ? 0.35f : 0.2f;
        if (b.cat.getHealth() < b.cat.getMaxHealth() * retreatAt) {
            b.cat.combatStats().retreats++;
            b.cat.speaker().say(Speaker.Priority.URGENT, "fight.retreat");
            b.mind().emotions.add(Emotion.FEAR, 0.3f);
            return false;
        }
        if (b.cat.distanceTo(this.target) > 20) return false;
        this.melee.tick(b.cat, this.target, b.speed(1.25));
        if (b.cat.tickCount % 120 == 0) b.cat.speaker().say(Speaker.Priority.CHATTER, "fight.chatter");
        return true;
    }

    private void onWin(Brain b, LivingEntity dead) {
        b.cat.combatStats().addKill(dead.getType());
        b.cat.gainXp(Skill.COMBAT, 12);
        long now = b.cat.level().getGameTime();
        String key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString();
        boolean first = b.cat.memory().record(MemoryEvent.KILLED_MOB, key, now, true);
        b.mind().emotions.add(Emotion.JOY, 0.35f);
        b.mind().emotions.set(Emotion.FEAR, b.mind().emotions.get(Emotion.FEAR) * 0.4f);
        b.cat.knowledge().touch("mob:" + key, com.retuzik.knowledge.Knowledge.Contact.USED, b.cat.learning());
        b.cat.speaker().say(Speaker.Priority.URGENT, SpeechArgs.of("mob", dead.getType().getDescription()),
                first ? "fight.first_win" : null, "fight.win");
    }

    @Override
    public void stop(Brain b) {
        this.target = null;
    }

    public static boolean isFighting(Brain b) {
        return "fight".equals(b.currentId());
    }
}
