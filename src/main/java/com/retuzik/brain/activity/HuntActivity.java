package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.combat.Melee;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Salmon;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import org.jetbrains.annotations.Nullable;

/**
 * Полювання (п. 19): лише коли голодний і їжі немає (або за дорученням), лише на придатну дичину,
 * не на дитинчат, не на тварин із загону, з повідцем, з імʼям чи приручених, і не біля дому.
 */
public class HuntActivity extends Activity {
    @Nullable
    private LivingEntity prey;

    /** Пороги голоду з урахуванням вузлів дерева. */
    private static final class SkillEffectsHolder {
        static float threshold(Brain b) {
            if (com.retuzik.skill.SkillEffects.has(b.cat, Skill.HUNTING, "stalker")) return 0.45f;
            if (com.retuzik.skill.SkillEffects.has(b.cat, Skill.FISHING, "master_fisher")) return 0.5f;
            return 0.55f;
        }
    }
    private final Melee melee = new Melee();
    private int timeout;
    private long cooldownUntil;

    public HuntActivity() {
        super("hunt", "полює");
    }

    /** Чому дичина поруч не годиться (для пояснення, коли просили полювати). */
    @Nullable
    private String rejectReason;

    private boolean suitable(Brain b, Animal a, boolean starving, boolean ordered) {
        int lvl = b.cat.skills().level(Skill.HUNTING);
        boolean small = a instanceof Chicken || a instanceof Rabbit;
        boolean big = (a instanceof Pig || a instanceof Sheep || a instanceof Cow) && !(a instanceof MushroomCow);
        if (!small && !big) return false;
        // сам по собі — лише те, що вже вміє; коли ти просиш — пробує будь-кого (і вчиться)
        if (!ordered) {
            if (big && lvl < 3) return false;
            if (small && lvl < 1 && !starving) return false;
        }
        if (a.isBaby() || a.isLeashed() || a.hasCustomName() || (a instanceof TamableAnimal t && t.isTame())) {
            this.rejectReason = "hunt_baby";
            return false;
        }
        if (inPen(b, a.blockPosition()) || nearHome(b, a.blockPosition())) {
            this.rejectReason = "hunt_farm";
            return false;
        }
        return true;
    }

    /** Поруч огорожа — це чиясь ферма. */
    public static boolean inPen(Brain b, BlockPos p) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-3, -1, -3), p.offset(3, 1, 3))) {
            var s = b.cat.level().getBlockState(q);
            if (s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WALLS)) return true;
        }
        return false;
    }

    private static boolean nearHome(Brain b, BlockPos p) {
        return b.cat.places().isNear(Places.Kind.HOME, b.cat.level().dimension(), p, 24);
    }

    /** Риба (Рибалка): тріска завжди «лапами», лосось — з рівня 2; дуже голодний — будь-коли. */
    private static boolean suitableFish(Brain b, AbstractFish f, boolean starving, boolean ordered) {
        if (!f.isInWater() || f.hasCustomName() || f.isPersistenceRequired()) return false;
        int lvl = b.cat.skills().level(Skill.FISHING);
        if (f instanceof Salmon) return lvl >= 2 && (ordered || starving || b.needs().hunger > 0.55f);
        if (f instanceof Cod) return ordered || starving || (lvl >= 2 && b.needs().hunger > 0.55f);
        return false;
    }

    @Nullable
    private LivingEntity find(Brain b, boolean starving) {
        boolean fishOnly = b.order().is(Order.FISH);
        boolean ordered = b.order().is(Order.HUNT);
        this.rejectReason = null;
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        int r = ordered || fishOnly ? 24 : 16;
        for (LivingEntity a : b.cat.level().getEntitiesOfClass(LivingEntity.class, b.cat.getBoundingBox().inflate(r, 6, r),
                x -> x.isAlive() && (x instanceof AbstractFish f ? suitableFish(b, f, starving, fishOnly)
                        : !fishOnly && x instanceof Animal an && this.suitable(b, an, starving, ordered)))) {
            double d = b.cat.distanceToSqr(a);
            if (d < bd) {
                bd = d;
                best = a;
            }
        }
        return best;
    }

    @Override
    public float score(Brain b) {
        if (b.cat.level().getGameTime() < this.cooldownUntil || b.perception.threat > 0.15f) return 0;
        boolean ordered = b.order().is(Order.HUNT) || b.order().is(Order.FISH);
        float h = b.needs().hunger;
        // «Ловець» (Полювання 5) і «Майстер-рибалка» полюють уже з помірного голоду
        float need = SkillEffectsHolder.threshold(b);
        if (!ordered && (h < need || b.cat.inventory().hasFood() || b.perception.food != null)) return 0;
        if (!ordered && !b.order().is(Order.FREE)) return 0;
        LivingEntity a = this.find(b, h > 0.8f);
        if (a == null) {
            if (ordered && this.rejectReason != null) b.cat.failReason(this.rejectReason);
            return 0;
        }
        return ordered ? 0.84f : clamp01(0.45f + h * 0.35f);
    }

    @Override
    public void start(Brain b) {
        this.prey = this.find(b, b.needs().hunger > 0.8f);
        this.loot = null;
        this.melee.reset();
        this.timeout = 600;
        b.cat.inventory().equipBestWeapon();
        if (this.prey != null) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("mob", this.prey.getType().getDescription()), "hunt.start");
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (this.loot != null) {
            // підібрати те, що випало, і (якщо просила ти) одразу віддати
            if (--this.lootTicks <= 0 || b.cat.position().distanceTo(this.loot) < 0.8) {
                if (b.order().is(Order.HUNT) || b.order().is(Order.FISH)) {
                    b.cat.deliverToIssuer(s -> s.has(net.minecraft.core.component.DataComponents.FOOD)
                            || s.is(net.minecraft.world.item.Items.LEATHER) || s.is(net.minecraft.world.item.Items.FEATHER)
                            || s.is(net.minecraft.world.item.Items.RABBIT_HIDE) || s.is(net.minecraft.tags.ItemTags.WOOL));
                }
                if (b.order().is(Order.HUNT) && ++this.kills >= 3) {
                    b.cat.speaker().say(Speaker.Priority.NORMAL, "hunt.enough");
                    b.cat.clearOrder();
                    this.kills = 0;
                }
                return false;
            }
            b.cat.movement().moveTo(BlockPos.containing(this.loot), b.speed(1.0), 0.3);
            return true;
        }
        if (this.prey == null || --this.timeout <= 0) return false;
        if (!this.prey.isAlive()) {
            b.cat.gainXp(this.prey instanceof AbstractFish ? Skill.FISHING : Skill.HUNTING, 10);
            b.cat.memory().record(MemoryEvent.HUNTED, com.retuzik.entity.RetuzikEntity.typeKey(this.prey.getType()),
                    b.cat.level().getGameTime(), true);
            b.cat.speaker().say(Speaker.Priority.NORMAL, "hunt.success");
            b.cat.rememberWorkSpot(this.prey.blockPosition());
            if (this.prey instanceof AbstractFish) b.cat.plans().onFishCaught();
            if (b.order().is(Order.FISH)) b.cat.speaker().say(Speaker.Priority.NORMAL, "fish.caught");
            this.loot = this.prey.position();
            this.lootTicks = 60;
            return true;
        }
        boolean quick = this.prey instanceof AbstractFish && com.retuzik.skill.SkillEffects.has(b.cat, Skill.FISHING, "quick_paws");
        // підкрадається пригнувшись, перш ніж кинутися
        double pd = b.cat.distanceTo(this.prey);
        if (!(this.prey instanceof AbstractFish) && pd < 7 && pd > 3 && this.prey.getLastHurtByMob() == null) b.cat.crouchFor(4);
        this.melee.tick(b.cat, this.prey, b.speed(quick ? 1.6 : 1.3));
        return true;
    }

    @Nullable
    private net.minecraft.world.phys.Vec3 loot;
    private int lootTicks;
    private int kills;

    @Override
    public void stop(Brain b) {
        this.prey = null;
        this.loot = null;
        if (!b.order().is(Order.HUNT) && !b.order().is(Order.FISH)) {
            this.kills = 0;
            this.cooldownUntil = b.cat.level().getGameTime() + 400;
        }
    }
}
