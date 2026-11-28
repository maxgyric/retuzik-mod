package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.mind.Emotion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/**
 * Утекти від небезпеки. Чим менша смілість і більший страх, тим раніше тікає.
 * Якщо гравець стоїть далі від загрози, ніж кіт, — ховається біля гравця.
 */
public class FleeActivity extends Activity {
    private int replanIn;
    private int minTicks;

    public FleeActivity() {
        super("flee", "тікає від небезпеки");
    }

    @Override
    public float score(Brain b) {
        float t = b.perception.threat;
        if (t < 0.12f) return 0;
        float fear = b.mind().emotions.get(Emotion.FEAR);
        float s = t * (1.25f - b.personality().courage) * 0.9f + fear * 0.3f;
        // досвідчений боєць тікає рідше (крім кріперів — від них тікають усі)
        boolean creeper = b.perception.scariest instanceof net.minecraft.world.entity.monster.Creeper;
        if (!creeper) s *= 1f - 0.06f * b.cat.skills().level(com.retuzik.skill.Skill.COMBAT);
        if (b.order().is(com.retuzik.order.Order.GUARD) && !creeper) s *= 0.7f;
        // Відвага: −5% за рівень
        s *= 1f - 0.05f * b.cat.skills().level(com.retuzik.skill.Skill.BRAVERY);
        if (b.cat.getHealth() < b.cat.getMaxHealth() * 0.4f) s += 0.2f;
        return clamp01(s);
    }

    private boolean hiding;

    @Override
    public void start(Brain b) {
        this.replanIn = 0;
        this.minTicks = 40;
        this.hiding = false;
    }

    @Override
    public boolean tick(Brain b) {
        this.minTicks--;
        if (b.perception.scariest != null) {
            b.cat.getLookControl().setLookAt(b.perception.scariest, 30f, 30f);
        }
        if (--this.replanIn <= 0) {
            this.replanIn = 20;
            Vec3 threat = b.perception.threatCenter;
            var p = b.perception.player;
            boolean creeperNearPlayer = b.perception.scariest instanceof net.minecraft.world.entity.monster.Creeper
                    && p != null && p.distanceToSqr(b.perception.scariest) < 16;
            if (p != null && b.perception.playerDist < 24 && !creeperNearPlayer && p.position().distanceToSqr(threat) > 4) {
                // ховається за спиною гравця: з того боку, де нема ворога
                Vec3 dir = p.position().subtract(threat).multiply(1, 0, 1);
                if (dir.lengthSqr() < 1e-4) dir = p.getLookAngle().multiply(-1, 0, -1);
                Vec3 behind = p.position().add(dir.normalize().scale(1.7));
                b.cat.movement().moveTo(BlockPos.containing(behind), b.speed(1.4), 0.8);
                if (!this.hiding) {
                    this.hiding = true;
                    b.cat.speaker().say(com.retuzik.dialogue.Speaker.Priority.URGENT, "hide.behind");
                }
            } else {
                Vec3 away = DefaultRandomPos.getPosAway(b.cat, 14, 6, threat);
                if (away != null) b.cat.movement().moveTo(BlockPos.containing(away), b.speed(1.4), 1.5);
            }
        }
        return this.minTicks > 0 || b.perception.threat > 0.08f;
    }
}
