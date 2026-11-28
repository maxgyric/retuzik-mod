package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.mind.Emotion;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Підійти й роздивитися тварину, якої давно не бачив. (Етап 8 розширить це до знань про світ.) */
public class InvestigateActivity extends Activity {
    @Nullable
    private LivingEntity target;
    private int watchTicks;
    private int timeout;

    public InvestigateActivity() {
        super("investigate", "роздивляється щось цікаве");
    }

    @Override
    public float score(Brain b) {
        if (b.perception.interesting == null) return 0;
        float s = 0.6f * b.personality().curiosity + 0.2f * b.mind().emotions.get(Emotion.CURIOSITY)
                - b.perception.threat - 0.3f * b.needs().fatigue;
        return clamp01(s);
    }

    @Override
    public void start(Brain b) {
        this.target = b.perception.interesting;
        this.watchTicks = 60;
        this.timeout = 300;
        if (this.target != null) {
            b.perception.markNoticed(this.target, b.cat.level().getGameTime());
            b.mind().onSawSomethingNew(0.5f);
            b.cat.movement().follow(this.target, b.speed(0.9), 2.5);
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (this.target == null || !this.target.isAlive() || --this.timeout <= 0) return false;
        b.cat.getLookControl().setLookAt(this.target, 20f, 20f);
        // обережна цікавість: ближче до незнайомого — пригнувшись
        if (b.cat.distanceTo(this.target) < 5) b.cat.crouchFor(6);
        if (b.cat.movement().hasArrived()) {
            return --this.watchTicks > 0;
        }
        return true;
    }

    @Override
    public void stop(Brain b) {
        this.target = null;
    }
}
