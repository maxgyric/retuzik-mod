package com.retuzik.order;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.mind.Emotion;
import com.retuzik.mind.Needs;
import com.retuzik.mind.Personality;
import com.retuzik.mind.Relationship;
import com.retuzik.skill.Skill;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.PickaxeItem;

/**
 * Чи погодиться Ретузік на доручення (п. 13 ТЗ). Рахує «охоту» з характеру, втоми, страху, голоду,
 * навички, стосунків і небезпеки. Повертає рішення й головну причину (для доречної репліки).
 * Технічно передбачувано: однакова ситуація — однаковий результат, крім «сірої зони», де вирішує
 * кидок кубика, зважений на охоту (а настирливе повторне прохання її трохи піднімає).
 */
public final class Consent {
    public enum Verdict { ACCEPT, RELUCTANT, REFUSE }

    public record Decision(Verdict verdict, String reason, float willingness) {
        public boolean accepted() {
            return verdict != Verdict.REFUSE;
        }
    }

    private Consent() {}

    public static Decision evaluate(RetuzikEntity cat, Player player, Order order, int timesAsked) {
        Personality p = cat.mind().personality();
        Needs n = cat.mind().needs;
        Relationship r = cat.mind().relationship(player);
        float fear = cat.mind().emotions.get(Emotion.FEAR);
        float anger = cat.mind().emotions.get(Emotion.ANGER);
        float threat = cat.brain().perception.threat;
        float healthRatio = cat.getHealth() / cat.getMaxHealth();

        // прості речі (підійди, стій, відпочинь, роби що хочеш) — майже завжди так
        if (order == Order.FREE || order == Order.QUIET || order == Order.SPEAK || order == Order.SCOUT) {
            return new Decision(Verdict.ACCEPT, "ok", 1f);
        }
        if (order == Order.SLEEP) {
            if (cat.catBed() == null) return new Decision(Verdict.REFUSE, "no_bed", 0f);
            return new Decision(Verdict.ACCEPT, "ok", 1f);
        }
        if (order == Order.REST) {
            return n.fatigue < 0.15f && p.playfulness > 0.6f
                    ? new Decision(Verdict.RELUCTANT, "not_tired", 0.5f) : new Decision(Verdict.ACCEPT, "ok", 1f);
        }

        float w = 0.45f + 0.45f * r.trust + 0.25f * r.attachment
                - 0.25f * p.independence * p.stubbornness;
        // Дружба: «Довіра» й «Слухняний» — охочіше погоджується
        if (com.retuzik.skill.SkillEffects.has(cat, com.retuzik.skill.Skill.FRIENDSHIP, "trust")) w += 0.05f;
        if (com.retuzik.skill.SkillEffects.has(cat, com.retuzik.skill.Skill.FRIENDSHIP, "listens")) w += 0.1f;
        w += 0.02f * cat.skills().level(com.retuzik.skill.Skill.FRIENDSHIP);
        if (com.retuzik.skill.SkillEffects.has(cat, com.retuzik.skill.Skill.FRIENDSHIP, "best_friend")) w += 0.2f;
        if (cat.mind().isOffended()) w -= 0.25f;
        String reason = "mood";
        float worst = 0;

        // втома: важкі справи
        float tired = n.fatigue > Needs.EXHAUSTED ? 0.6f : n.fatigue > Needs.TIRED ? 0.25f : 0f;
        tired *= order.effort * 2f;
        if (tired > worst) { worst = tired; reason = "tired"; }
        // голод
        float hungry = n.hunger > 0.8f ? 0.45f * order.effort * 2f : n.hunger > 0.65f ? 0.15f * order.effort * 2f : 0f;
        if (hungry > worst) { worst = hungry; reason = "hungry"; }
        // небезпека: сама справа + те, що довкола, + страх і смілість
        float danger = (order.danger + threat * 0.6f) * (1.25f - p.courage) + fear * 0.3f;
        if (order == Order.GUARD) danger -= cat.skills().level(Skill.COMBAT) * 0.05f;
        if (order == Order.GATHER_ORE) danger -= cat.skills().level(Skill.GATHERING) * 0.03f;
        if (healthRatio < 0.4f) danger += 0.3f * (order.danger + 0.2f);
        danger = Math.max(0, danger);
        if (danger > worst) { worst = danger; reason = "scared"; }
        // образа
        float hurt = anger * 0.5f + (r.timesHurtByPlayer > 0 && cat.memory().recentlyHappened(
                com.retuzik.memory.MemoryEvent.HURT_BY_PLAYER, cat.level().getGameTime(), 6000) ? 0.4f : 0f);
        if (hurt > worst) { worst = hurt; reason = "offended"; }
        w -= tired + hungry + danger + hurt;

        // уміння: без потрібного інструмента чи навички — чесно каже, що не може
        String cant = cannot(cat, order);
        if (cant != null) return new Decision(Verdict.REFUSE, cant, 0f);

        // настирливість трохи допомагає, але не впертим
        w += Math.min(3, timesAsked) * 0.08f * (1.1f - p.stubbornness);
        // самостійному коту накази «за мною/стій» трохи менш до вподоби
        if (order == Order.STAY || order == Order.FOLLOW) w += 0.15f - 0.15f * p.independence;
        if (order == Order.COME) w += 0.3f;

        if (w >= 0.55f) return new Decision(Verdict.ACCEPT, "ok", w);
        if (w >= 0.3f) {
            boolean yes = cat.getRandom().nextFloat() < (w - 0.2f) * 2f;
            return new Decision(yes ? Verdict.RELUCTANT : Verdict.REFUSE, yes ? "reluctant" : reason, w);
        }
        return new Decision(Verdict.REFUSE, reason, w);
    }

    /** Причина, з якої фізично не може (а не не хоче). null — може. */
    public static String cannot(RetuzikEntity cat, Order order) {
        return switch (order) {
            case HOME, GUARD_HOME -> cat.places().home() == null ? "no_home" : null;
            case DEPOSIT -> cat.places().home() == null ? "no_home"
                    : cat.places().nearest(com.retuzik.memory.Places.Kind.CHEST, cat.places().home().dimension(),
                    cat.places().home().pos(), 12) == null ? "no_chest" : null;
            case GIVE_FOOD -> cat.inventory().pickFood(true) < 0 ? "no_food_to_give" : null;
            case GIVE_ALL -> cat.inventory().freeSlots() == com.retuzik.inventory.CatInventory.SIZE ? "nothing_to_give" : null;
            case GATHER_ORE -> {
                boolean hasPick = cat.inventory().count(s -> s.getItem() instanceof PickaxeItem) > 0;
                if (cat.skills().level(Skill.GATHERING) < 1) yield "no_skill_ore";
                yield hasPick ? null : "no_pickaxe";
            }
            case GATHER_WOOD -> null; // руками теж можна, просто повільно
            case GATHER_STONE -> !cat.settings().blocks() ? "blocks_off" : null; // без кірки — копає землю
            case BUILD_WALL -> !cat.settings().blocks() ? "blocks_off" : null;
            case BUILD_SHELTER -> !cat.settings().blocks() ? "blocks_off"
                    : cat.skills().level(Skill.BUILDING) < com.retuzik.build.BuildJob.Kind.SHELTER.minLevel ? "no_skill_build" : null;
            default -> null;
        };
    }

    /** Чи є сокира — для реплік «руками довго буде». */
    public static boolean hasAxe(RetuzikEntity cat) {
        return cat.inventory().count(s -> s.getItem() instanceof AxeItem) > 0;
    }
}
