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

    @Override
    public float score(Brain b) {
        float f = b.needs().fatigue;
        if (f < 0.55f) return 0;
        float s = (f - 0.4f) * 1.2f + (b.perception.night ? 0.15f : 0f) - 1.2f * b.perception.threat;
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        b.cat.movement().stop();
    }

    @Override
    public boolean tick(Brain b) {
        b.cat.getNavigation().stop();
        boolean safe = b.perception.threat < 0.05f;
        b.mind().dozing = safe && b.needs().fatigue > 0.7f;
        if (!b.mind().dozing && b.perception.player != null && b.cat.tickCount % 60 == 0) {
            b.cat.getLookControl().setLookAt(b.perception.player, 10f, 10f);
        }
        return b.needs().fatigue > 0.2f && b.perception.threat < 0.15f;
    }

    @Override
    public void stop(Brain b) {
        b.mind().dozing = false;
    }

    public static boolean isResting(Brain b) {
        return "rest".equals(b.currentId());
    }
}
