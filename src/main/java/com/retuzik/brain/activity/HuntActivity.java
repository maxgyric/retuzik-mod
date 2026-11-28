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
import net.minecraft.world.entity.animal.Chicken;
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
    private final Melee melee = new Melee();
    private int timeout;
    private long cooldownUntil;

    public HuntActivity() {
        super("hunt", "полює");
    }

    private static boolean suitable(Brain b, Animal a, boolean starving) {
        int lvl = b.cat.skills().level(Skill.HUNTING);
        boolean small = a instanceof Chicken || a instanceof Rabbit;
        boolean big = (a instanceof Pig || a instanceof Sheep || a instanceof Cow) && !(a instanceof MushroomCow);
        if (!small && !big) return false;
        if (big && lvl < 3) return false;
        if (small && lvl < 1 && !starving) return false;
        if (a.isBaby() || a.isLeashed() || a.hasCustomName()) return false;
        if (a instanceof TamableAnimal t && t.isTame()) return false;
        return !inPen(b, a.blockPosition()) && !nearHome(b, a.blockPosition());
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

    @Nullable
    private Animal find(Brain b, boolean starving) {
        Animal best = null;
        double bd = Double.MAX_VALUE;
        for (Animal a : b.cat.level().getEntitiesOfClass(Animal.class, b.cat.getBoundingBox().inflate(16, 4, 16),
                x -> x.isAlive() && suitable(b, x, starving))) {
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
        boolean ordered = b.order().is(Order.HUNT);
        float h = b.needs().hunger;
        if (!ordered && (h < 0.6f || b.cat.inventory().hasFood() || b.perception.food != null)) return 0;
        if (!ordered && !b.order().is(Order.FREE)) return 0;
        Animal a = this.find(b, h > 0.8f);
        if (a == null) return 0;
        return ordered ? 0.84f : clamp01(0.45f + h * 0.35f);
    }

    @Override
    public void start(Brain b) {
        this.prey = this.find(b, b.needs().hunger > 0.8f);
        this.melee.reset();
        this.timeout = 600;
        b.cat.inventory().equipBestWeapon();
        if (this.prey != null) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("mob", this.prey.getType().getDescription()), "hunt.start");
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (this.prey == null || --this.timeout <= 0) return false;
        if (!this.prey.isAlive()) {
            b.cat.gainXp(Skill.HUNTING, 10);
            b.cat.memory().record(MemoryEvent.HUNTED, com.retuzik.entity.RetuzikEntity.typeKey(this.prey.getType()),
                    b.cat.level().getGameTime(), true);
            b.cat.speaker().say(Speaker.Priority.NORMAL, "hunt.success");
            b.cat.rememberWorkSpot(this.prey.blockPosition());
            if (b.order().is(Order.HUNT)) b.cat.clearOrder();
            return false;
        }
        this.melee.tick(b.cat, this.prey, b.speed(1.3));
        return true;
    }

    @Override
    public void stop(Brain b) {
        this.prey = null;
        this.cooldownUntil = b.cat.level().getGameTime() + 400;
    }
}
