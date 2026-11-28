package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.Speaker;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Сховатися від дощу чи грози під дах (п. 9). Уміє з Виживання 2 або якщо обережний за вдачею. */
public class ShelterActivity extends Activity {
    @Nullable
    private BlockPos spot;
    private int ticks;
    private long cooldownUntil;

    public ShelterActivity() {
        super("shelter", "ховається від дощу");
    }

    private static boolean exposed(Brain b) {
        return b.cat.level().isRainingAt(b.cat.blockPosition().above());
    }

    @Override
    public float score(Brain b) {
        if (!b.perception.raining || !exposed(b) || b.cat.level().getGameTime() < this.cooldownUntil) return 0;
        if (!b.order().is(Order.FREE)) return 0;
        boolean knows = b.cat.skills().level(Skill.SURVIVAL) >= 2 || b.personality().caution > 0.6f;
        if (!knows) return 0;
        float s = 0.45f + (b.perception.thundering ? 0.2f : 0f) - 0.2f * b.personality().courage;
        if (b.perception.player != null && b.perception.playerDist > 20) s -= 0.2f;
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        this.spot = this.find(b);
        this.ticks = 0;
        if (this.spot != null) {
            b.cat.movement().moveTo(this.spot, b.speed(1.1), 0.6);
            b.cat.speaker().say(Speaker.Priority.NORMAL, "shelter.go");
        } else {
            b.cat.speaker().say(Speaker.Priority.CHATTER, "shelter.none");
            this.cooldownUntil = b.cat.level().getGameTime() + 1200;
        }
    }

    @Nullable
    private BlockPos find(Brain b) {
        var level = b.cat.level();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int i = 0; i < 24; i++) {
            Vec3 v = LandRandomPos.getPos(b.cat, 12, 4);
            if (v == null) continue;
            BlockPos p = BlockPos.containing(v);
            if (level.canSeeSky(p.above()) || level.isRainingAt(p.above())) continue;
            double d = p.distSqr(b.cat.blockPosition());
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    @Override
    public boolean tick(Brain b) {
        if (this.spot == null) return false;
        if (++this.ticks > 20 * 180 || !b.perception.raining) {
            this.cooldownUntil = b.cat.level().getGameTime() + 600;
            return false;
        }
        if (!exposed(b) && b.cat.movement().hasArrived()) {
            b.cat.movement().stop();
            if (b.perception.player != null && b.cat.tickCount % 60 == 0) {
                b.cat.getLookControl().setLookAt(b.perception.player, 10f, 10f);
            }
        }
        return true;
    }
}
