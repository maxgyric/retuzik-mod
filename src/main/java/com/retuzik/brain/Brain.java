package com.retuzik.brain;

import com.retuzik.brain.activity.ExploreActivity;
import com.retuzik.brain.activity.FleeActivity;
import com.retuzik.brain.activity.FollowPlayerActivity;
import com.retuzik.brain.activity.IdleActivity;
import com.retuzik.brain.activity.InvestigateActivity;
import com.retuzik.brain.activity.RestActivity;
import com.retuzik.brain.activity.SeekFoodActivity;
import com.retuzik.brain.activity.SocializeActivity;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.mind.Mind;
import com.retuzik.mind.Needs;
import com.retuzik.mind.Personality;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * «Мозок»: Utility AI. Кожні 10 тіків оцінює всі заняття й вибирає найдоречніше.
 * Поточне заняття має невеликий бонус (гістерезис), щоб Ретузік не смикався між двома схожими
 * варіантами. Рішення технічно передбачувані (ті самі умови — той самий вибір), але в грі
 * різноманітні, бо залежать від багатьох змінних: потреб, емоцій, характеру, стосунків, оточення.
 */
public final class Brain {
    private static final float STICKINESS = 0.08f;

    public final RetuzikEntity cat;
    public final Perception perception = new Perception();
    private final List<Activity> activities;
    @Nullable
    private Activity current;
    private float currentScore;
    private int thinkIn;

    public Brain(RetuzikEntity cat) {
        this.cat = cat;
        this.activities = List.of(
                new FleeActivity(), new SeekFoodActivity(), new FollowPlayerActivity(), new RestActivity(),
                new SocializeActivity(), new InvestigateActivity(), new ExploreActivity(), new IdleActivity());
    }

    public Mind mind() {
        return this.cat.mind();
    }

    public Personality personality() {
        return this.cat.mind().personality();
    }

    public Needs needs() {
        return this.cat.mind().needs;
    }

    /** Швидкість з урахуванням утоми. */
    public double speed(double base) {
        float f = needs().fatigue;
        if (f > Needs.EXHAUSTED) return base * 0.75;
        if (f > Needs.TIRED) return base * 0.9;
        return base;
    }

    public void tick() {
        if (--this.thinkIn <= 0) {
            this.thinkIn = 10;
            this.perception.update(this.cat);
            this.think();
        }
        if (this.current != null && !this.current.tick(this)) {
            this.switchTo(null, 0);
            this.thinkIn = 0;
        }
        if (this.cat.movement().hasTarget()) {
            this.cat.movement().tick();
        }
    }

    private void think() {
        Activity best = null;
        float bestScore = 0;
        for (Activity a : this.activities) {
            float s = a.score(this);
            if (a == this.current) s += STICKINESS;
            if (s > bestScore) {
                bestScore = s;
                best = a;
            }
        }
        if (best != this.current) {
            this.switchTo(best, bestScore);
        } else {
            this.currentScore = bestScore;
        }
    }

    private void switchTo(@Nullable Activity next, float score) {
        if (this.current != null) {
            this.current.stop(this);
            this.cat.movement().stop();
        }
        this.current = next;
        this.currentScore = score;
        this.mind().dozing = false;
        if (next != null) {
            next.start(this);
            this.cat.onActivityStarted(next.id);
        }
    }

    public void stopAll() {
        this.switchTo(null, 0);
    }

    public String currentLabel() {
        return this.current == null ? "нічого" : this.current.label;
    }

    @Nullable
    public String currentId() {
        return this.current == null ? null : this.current.id;
    }

    public float currentScore() {
        return this.currentScore;
    }
}
