package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.order.Order;
import net.minecraft.core.BlockPos;

/** Доручення «стій тут»: тримається своєї точки, лише роззирається й поглядає на гравця. */
public class StayActivity extends Activity {
    public StayActivity() {
        super("stay", "чекає на місці");
    }

    @Override
    public float score(Brain b) {
        return b.order().is(Order.STAY) ? 0.93f : 0f;
    }

    @Override
    public boolean tick(Brain b) {
        BlockPos anchor = b.order().anchor;
        if (anchor == null) {
            b.order().anchor = b.cat.blockPosition();
            anchor = b.order().anchor;
        }
        if (b.cat.blockPosition().distSqr(anchor) > 2.5 * 2.5) {
            b.cat.movement().moveTo(anchor, b.speed(1.0), 0.6);
        } else if (b.cat.movement().hasTarget()) {
            b.cat.movement().stop();
        }
        if (b.perception.player != null && b.cat.tickCount % 50 == 0) {
            b.cat.getLookControl().setLookAt(b.perception.player, 10f, b.cat.getMaxHeadXRot());
        }
        return b.order().is(Order.STAY);
    }
}
