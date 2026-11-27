package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;

/** Нічого особливого: стоїть, роззирається, поглядає на гравця. */
public class IdleActivity extends Activity {
    private int lookIn;

    public IdleActivity() {
        super("idle", "нічого не робить");
    }

    @Override
    public float score(Brain b) {
        return 0.08f;
    }

    @Override
    public boolean tick(Brain b) {
        if (--this.lookIn <= 0) {
            this.lookIn = 40 + b.cat.getRandom().nextInt(80);
            if (b.perception.player != null && b.perception.playerDist < 10 && b.cat.getRandom().nextFloat() < 0.6f) {
                b.cat.getLookControl().setLookAt(b.perception.player, 10f, b.cat.getMaxHeadXRot());
            } else {
                double a = b.cat.getRandom().nextDouble() * Math.PI * 2;
                b.cat.getLookControl().setLookAt(b.cat.getX() + Math.cos(a) * 5, b.cat.getEyeY(), b.cat.getZ() + Math.sin(a) * 5);
            }
        }
        return true;
    }
}
