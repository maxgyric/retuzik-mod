package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.mind.Relationship;
import net.minecraft.world.entity.player.Player;

/** Іти за гравцем. Самостійний кіт відпускає гравця далі, привʼязаний — тримається ближче. */
public class FollowPlayerActivity extends Activity {
    public FollowPlayerActivity() {
        super("follow", "іде за гравцем");
    }

    @Override
    public float score(Brain b) {
        Player p = b.perception.player;
        if (p == null) return 0;
        double d = b.perception.playerDist;
        Relationship r = b.mind().relationship(p);
        float indep = b.personality().independence;
        // наскільки далеко «нормально» відійти: 7..13 блоків залежно від самостійності й привʼязаності
        double comfort = 7 + 8 * indep - 5 * r.attachment;
        if (d < comfort) return 0;
        float s = 0.3f + 0.5f * clamp01((d - comfort) / 16.0) + 0.2f * r.attachment + 0.15f * b.needs().loneliness;
        if (d > 24) s = Math.max(s, 0.85f);
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        Player p = b.perception.player;
        if (p != null) b.cat.movement().follow(p, b.speed(1.0), 3.0);
    }

    @Override
    public boolean tick(Brain b) {
        Player p = b.perception.player;
        if (p == null) return false;
        b.cat.getLookControl().setLookAt(p, 10f, b.cat.getMaxHeadXRot());
        return !b.cat.movement().hasArrived();
    }
}
