package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;

/**
 * Відпочити: стоїть на місці, а коли зовсім утомився й довкола безпечно — дрімає
 * (очі закриті). Вночі відновлюється швидше. Справжній сон у ліжку — етап 7.
 */
public class RestActivity extends Activity {
    public RestActivity() {
        super("rest", "відпочиває");
    }

    private int sitFor;

    @Override
    public float score(Brain b) {
        if (b.order().is(com.retuzik.order.Order.REST)) return b.perception.threat > 0.3f ? 0.2f : 0.9f;
        if (!b.order().is(com.retuzik.order.Order.FREE)) return 0;
        float f = b.needs().fatigue;
        // трішки втомився після довгої дороги — сяде перепочити
        if (f > 0.3f && b.cat.walkedSinceRest > 220 && b.perception.threat < 0.02f) return 0.5f;
        if (f < 0.55f) return 0;
        float s = (f - 0.4f) * 1.1f - 1.2f * b.perception.threat;
        return clamp01(Math.min(0.62f, s));
    }

    @Override
    public void start(Brain b) {
        b.cat.movement().stop();
        this.sitFor = 200 + b.cat.getRandom().nextInt(400);
    }

    @Override
    public boolean tick(Brain b) {
        b.cat.getNavigation().stop();
        boolean ordered = b.order().is(com.retuzik.order.Order.REST);
        // заснути без свого ліжка не може — лише сидить, перепочиває
        b.mind().dozing = false;
        if (b.cat.onGround() && !b.cat.isInWater()) b.cat.setPosture(com.retuzik.entity.RetuzikEntity.POSTURE_SIT);
        if (!ordered && --this.sitFor <= 0) return false;
        if (ordered && b.needs().fatigue < 0.08f) {
            b.cat.speaker().say(com.retuzik.dialogue.Speaker.Priority.NORMAL, "rest.done");
            b.cat.clearOrder();
            return false;
        }
        if (!b.mind().dozing && b.perception.player != null && b.cat.tickCount % 60 == 0) {
            b.cat.getLookControl().setLookAt(b.perception.player, 10f, 10f);
        }
        return (ordered || b.needs().fatigue > 0.2f || this.sitFor > 0) && b.perception.threat < 0.15f;
    }

    @Override
    public void stop(Brain b) {
        b.mind().dozing = false;
        b.cat.setPosture(com.retuzik.entity.RetuzikEntity.POSTURE_STAND);
    }

    public static boolean isResting(Brain b) {
        return "rest".equals(b.currentId()) || "stay".equals(b.currentId());
    }
}
