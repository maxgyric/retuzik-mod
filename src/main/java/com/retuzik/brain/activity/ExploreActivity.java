package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.mind.Emotion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Самостійно оглянути околиці: дійти до випадкової точки неподалік і роззирнутися.
 * Відходить від гравця не далі «повідця», який залежить від самостійності.
 */
public class ExploreActivity extends Activity {
    private int lookTicks;
    private int timeout;
    private long cooldownUntil;

    public ExploreActivity() {
        super("explore", "досліджує околиці");
    }

    @Override
    public float score(Brain b) {
        if (b.order().is(com.retuzik.order.Order.EXPLORE)) {
            if (b.order().expired(b.cat.level().getGameTime())) {
                b.cat.speaker().say(com.retuzik.dialogue.Speaker.Priority.NORMAL, "explore.done");
                b.cat.clearOrder();
                return 0;
            }
            return b.perception.threat > 0.4f ? 0.2f : 0.82f;
        }
        if (!b.order().is(com.retuzik.order.Order.FREE)) return 0;
        if (b.cat.level().getGameTime() < this.cooldownUntil) return 0;
        float s = 0.45f * b.personality().curiosity + 0.15f * b.personality().independence
                + 0.2f * b.mind().emotions.get(Emotion.CURIOSITY)
                - 0.5f * b.needs().fatigue - 0.5f * b.perception.threat;
        if (b.perception.night) s -= 0.15f;
        if (b.perception.raining) s -= 0.1f;
        if (b.perception.player != null && b.perception.playerDist > 20) s -= 0.3f;
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        this.lookTicks = 40 + b.cat.getRandom().nextInt(60);
        this.timeout = 400;
        Vec3 target = this.pickTarget(b);
        if (target != null) b.cat.movement().moveTo(BlockPos.containing(target), b.speed(0.85), 1.5);
    }

    private Vec3 pickTarget(Brain b) {
        Player p = b.perception.player;
        int expl = b.cat.skills().level(com.retuzik.skill.Skill.EXPLORATION);
        boolean ordered = b.order().is(com.retuzik.order.Order.EXPLORE);
        double leash = (ordered ? 30 : 8 + 10 * b.personality().independence) + 2 * expl;
        if (com.retuzik.skill.SkillEffects.has(b.cat, com.retuzik.skill.Skill.EXPLORATION, "far")) leash += 10;
        int range = (ordered ? 16 : 10) + expl;
        if (com.retuzik.skill.SkillEffects.has(b.cat, com.retuzik.skill.Skill.EXPLORATION, "caves")) range += 4;
        for (int i = 0; i < 6; i++) {
            Vec3 v = LandRandomPos.getPos(b.cat, range, 4);
            if (v == null) continue;
            if (p == null || v.distanceTo(p.position()) <= leash) return v;
        }
        return null;
    }

    @Override
    public boolean tick(Brain b) {
        if (--this.timeout <= 0) return false;
        if (!b.cat.movement().hasTarget() || b.cat.movement().hasArrived()) {
            if (this.lookTicks % 30 == 0) {
                double a = b.cat.getRandom().nextDouble() * Math.PI * 2;
                b.cat.getLookControl().setLookAt(b.cat.getX() + Math.cos(a) * 4, b.cat.getEyeY() - 0.5 + b.cat.getRandom().nextDouble(),
                        b.cat.getZ() + Math.sin(a) * 4);
            }
            if (this.lookTicks == 30) {
                b.mind().emotions.add(Emotion.CURIOSITY, 0.1f);
                b.cat.gainXp(com.retuzik.skill.Skill.EXPLORATION, 1);
            }
            return --this.lookTicks > 0;
        }
        return true;
    }

    @Override
    public void stop(Brain b) {
        this.cooldownUntil = b.cat.level().getGameTime() + 100 + b.cat.getRandom().nextInt(300);
    }
}
