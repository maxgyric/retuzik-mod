package com.retuzik.brain;

import com.retuzik.brain.activity.BossEvadeActivity;
import com.retuzik.brain.activity.CollectItemsActivity;
import com.retuzik.brain.activity.CraftActivity;
import com.retuzik.brain.activity.DepositActivity;
import com.retuzik.brain.activity.ExploreActivity;
import com.retuzik.brain.activity.FightActivity;
import com.retuzik.brain.activity.GatherActivity;
import com.retuzik.brain.activity.GoHomeActivity;
import com.retuzik.brain.activity.HuntActivity;
import com.retuzik.brain.activity.ShelterActivity;
import com.retuzik.brain.activity.StayActivity;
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
        // порядок не важливий — вирішують оцінки; тут лише перелік усього, що він уміє
        this.activities = List.of(
                new BossEvadeActivity(), new FleeActivity(), new com.retuzik.brain.activity.WaryActivity(), new FightActivity(), new SeekFoodActivity(),
                new HuntActivity(), new com.retuzik.brain.activity.FoodGatherActivity(), new StayActivity(), new FollowPlayerActivity(), new GoHomeActivity(),
                new ShelterActivity(), new RestActivity(), new com.retuzik.brain.activity.SleepActivity(), new GatherActivity(GatherActivity.Mode.WOOD),
                new GatherActivity(GatherActivity.Mode.ORE), new GatherActivity(GatherActivity.Mode.STONE), new CraftActivity(), new CollectItemsActivity(),
                new com.retuzik.brain.activity.SearchActivity(), new com.retuzik.brain.activity.HobbyActivity(),
                new com.retuzik.brain.activity.WalkActivity(), new com.retuzik.brain.activity.BuildActivity(),
                new DepositActivity(), new SocializeActivity(), new InvestigateActivity(), new com.retuzik.brain.activity.PlanActivity(), new ExploreActivity(),
                new IdleActivity());
    }

    /** Спить (удома біля ліжка) — для потреб це відпочинок. */
    public boolean sleeping;
    /** Скільки тіків доручення «простоює»: погодився, а робить інше (тоді — іде шукати). */
    public int orderStall;

    /** Пішов гуляти сам — не тягнутися за гравцем. */
    public boolean outOnWalk() {
        for (Activity a : this.activities) if (a instanceof com.retuzik.brain.activity.WalkActivity w) return w.isOut();
        return false;
    }

    /** Чим займається в улюбленій справі (для меню), або null. */
    @Nullable
    public com.retuzik.hobby.Hobbies.Hobby currentHobby() {
        return this.current instanceof com.retuzik.brain.activity.HobbyActivity h ? h.current() : null;
    }

    public Mind mind() {
        return this.cat.mind();
    }

    public com.retuzik.order.OrderState order() {
        return this.cat.orderState();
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
        // Навігація: +2% за рівень; Скрытність 1: у глибокій темряві йде обережно
        double s = base * (1 + 0.02 * this.cat.skills().level(com.retuzik.skill.Skill.NAVIGATION));
        if (com.retuzik.skill.SkillEffects.has(this.cat, com.retuzik.skill.Skill.STEALTH, "soft_paws")
                && this.cat.level().getBiome(this.cat.blockPosition()).is(net.minecraft.world.level.biome.Biomes.DEEP_DARK)) s *= 0.7;
        if (f > Needs.EXHAUSTED) return s * 0.75;
        if (f > Needs.TIRED) return s * 0.9;
        return s;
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
            // пріоритети з налаштувань кота (доручення від гравця не зменшуємо)
            var grp = com.retuzik.settings.CatSettings.Group.of(a.id);
            if (grp != null && s > 0 && !(this.order().order != com.retuzik.order.Order.FREE && s >= 0.8f)) {
                s = Math.min(1.5f, s * this.cat.settings().weight(grp));
            }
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
        // погодився на справу, а займається чимось іншим? — рахуємо простій
        var o = this.order().order;
        String id = this.current == null ? null : this.current.id;
        if (!com.retuzik.brain.activity.SearchActivity.searchable(o) || com.retuzik.brain.activity.SearchActivity.fulfils(id, o)) {
            this.orderStall = 0;
        } else if (!com.retuzik.brain.activity.SearchActivity.pause(id) || "search".equals(id)) {
            this.orderStall += 10;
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
        this.sleeping = false;
        if (next != null) {
            next.start(this);
            this.cat.onActivityStarted(next.id);
        }
    }

    public void stopAll() {
        this.switchTo(null, 0);
    }

    public String currentDebug() {
        return this.current instanceof GatherActivity g ? g.debug(this) : this.currentLabel();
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
