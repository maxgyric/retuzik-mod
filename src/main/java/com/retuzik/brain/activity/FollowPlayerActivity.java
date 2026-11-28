package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.Speaker;
import com.retuzik.mind.Relationship;
import com.retuzik.order.Order;
import net.minecraft.world.entity.player.Player;

/**
 * Іти за гравцем. Сам по собі самостійний кіт відпускає гравця далі, привʼязаний — тримається ближче.
 * За дорученням «за мною» — тримається поруч; «підійди» — підходить і на цьому доручення виконане.
 */
public class FollowPlayerActivity extends Activity {
    public FollowPlayerActivity() {
        super("follow", "іде за гравцем");
    }

    @Override
    public float score(Brain b) {
        Player p = b.perception.player;
        if (p == null) return 0;
        double d = b.perception.playerDist;
        if (b.order().is(Order.COME)) return 0.92f;
        if (b.order().is(Order.FOLLOW)) return d > 3.5 ? 0.9f : 0f;
        if (!b.order().is(Order.FREE) && !b.order().is(Order.GUARD)) return 0;
        // пішов гуляти сам — повернеться, коли нагуляється
        if (b.order().is(Order.FREE) && b.outOnWalk()) return 0;
        Relationship r = b.mind().relationship(p);
        float indep = b.personality().independence;
        // наскільки далеко «нормально» відійти: 7..13 блоків залежно від самостійності й привʼязаності
        double comfort = 7 + 8 * indep - 5 * r.attachment;
        // ображений тримається на відстані
        if (b.mind().isOffended()) comfort += 6;
        if (b.order().is(Order.GUARD)) comfort = 5;
        if (d < comfort) return 0;
        float s = 0.3f + 0.5f * clamp01((d - comfort) / 16.0) + 0.2f * r.attachment + 0.15f * b.needs().loneliness;
        if (d > 24) s = Math.max(s, 0.85f);
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        Player p = b.perception.player;
        double stop = b.order().is(Order.FOLLOW) || b.order().is(Order.COME) ? 2.2 : 3.0;
        if (p != null) b.cat.movement().follow(p, b.speed(b.order().is(Order.COME) ? 1.2 : 1.0), stop);
    }

    @Override
    public boolean tick(Brain b) {
        Player p = b.perception.player;
        if (p == null) return false;
        b.cat.getLookControl().setLookAt(p, 10f, b.cat.getMaxHeadXRot());
        if (b.cat.movement().hasArrived()) {
            if (b.order().is(Order.COME)) {
                b.cat.speaker().say(Speaker.Priority.NORMAL, "order.come.arrived");
                b.cat.clearOrder();
            }
            return false;
        }
        return true;
    }
}
