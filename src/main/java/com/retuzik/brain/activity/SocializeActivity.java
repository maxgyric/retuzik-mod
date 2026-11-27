package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.mind.Emotion;
import com.retuzik.mind.Relationship;
import net.minecraft.world.entity.player.Player;

/** Підійти до гравця й побути поруч — коли самотньо або коли він дорогий. */
public class SocializeActivity extends Activity {
    private int ticksLeft;
    private long cooldownUntil;

    public SocializeActivity() {
        super("socialize", "шукає компанії");
    }

    @Override
    public float score(Brain b) {
        Player p = b.perception.player;
        if (p == null || b.perception.threat > 0.1f) return 0;
        if (b.cat.level().getGameTime() < this.cooldownUntil) return 0;
        double d = b.perception.playerDist;
        if (d < 2.5 || d > 16) return 0;
        Relationship r = b.mind().relationship(p);
        float s = 0.1f + 0.45f * b.needs().loneliness + 0.25f * r.attachment * (0.5f + b.personality().sociability)
                + 0.1f * b.mind().emotions.get(Emotion.AFFECTION);
        if (r.trust < 0.15f) s *= 0.4f; // не довіряє — тримається осторонь
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        this.ticksLeft = 200 + b.cat.getRandom().nextInt(200);
        Player p = b.perception.player;
        if (p != null) b.cat.movement().follow(p, b.speed(0.9), 2.2);
    }

    @Override
    public boolean tick(Brain b) {
        Player p = b.perception.player;
        if (p == null) return false;
        b.cat.getLookControl().setLookAt(p, 10f, b.cat.getMaxHeadXRot());
        if (b.cat.movement().hasArrived() && b.cat.tickCount % 40 == 0) {
            b.mind().emotions.add(Emotion.CONTENTMENT, 0.05f);
        }
        return --this.ticksLeft > 0;
    }

    @Override
    public void stop(Brain b) {
        this.cooldownUntil = b.cat.level().getGameTime() + 600 + b.cat.getRandom().nextInt(600);
    }
}
