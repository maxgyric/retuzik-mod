package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.order.Order;
import com.retuzik.plan.Plans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Займатися своїм планом (п. «плани на кілька днів»).
 *  - Вільний час: іде шукати (обраним напрямком, на «повідку» від гравця), дивиться на зорі чи
 *    захід сонця, збирає квіти/гриби, пробує зайти у воду.
 *  - Під час доручення: план чекає. Лише якщо ціль просто поруч (тварина, яку він хотів побачити,
 *    квітка, яку хотів зібрати) — на кілька секунд «відволічеться» й повернеться до тебе.
 */
public class PlanActivity extends Activity {
    @Nullable
    private Plans.Plan plan;
    private Vec3 heading = Vec3.ZERO;
    private int ticks;
    private int repath;
    @Nullable
    private BlockPos block;
    @Nullable
    private Entity entity;
    private boolean detour;
    private long detourCooldown;

    public PlanActivity() {
        super("plan", "займається своїм планом");
    }

    @Override
    public float score(Brain b) {
        Plans.Plan p = b.cat.plans().current();
        if (p == null || b.perception.threat > 0.05f) return 0;
        long now = b.cat.level().getGameTime();
        if (b.order().is(Order.FOLLOW) || b.order().is(Order.COME) || b.order().is(Order.EXPLORE)) {
            // поєднує: лише ціль просто поруч і ти теж поруч
            if (now < this.detourCooldown || b.perception.player == null || b.perception.playerDist > 8) return 0;
            return this.nearbyTarget(b, p, 10) != null ? 0.93f : 0;
        }
        if (!b.order().is(Order.FREE)) return 0;
        if (b.needs().fatigue > 0.6f || b.needs().hunger > 0.6f) return 0;
        if (p.type == Plans.Type.STARS) return b.perception.night ? 0.45f : 0;
        if (p.type == Plans.Type.SUNSET) {
            long t = b.cat.level().getDayTime() % 24000;
            return t > 11500 && t < 12900 ? 0.5f : 0;
        }
        if (p.type == Plans.Type.CATCH_FISH) return 0;
        if (b.perception.night && p.type != Plans.Type.COLLECT) return 0;
        if (b.perception.player != null && b.perception.playerDist > 30) return 0;
        return 0.28f + 0.2f * b.personality().curiosity + 0.1f * b.personality().independence;
    }

    /** Ціль плану, видима поруч (для «відволіктися на хвилинку»). */
    @Nullable
    private Object nearbyTarget(Brain b, Plans.Plan p, int r) {
        switch (p.type) {
            case SEE_MOB -> {
                var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(p.target));
                for (LivingEntity e : b.cat.level().getEntitiesOfClass(LivingEntity.class, b.cat.getBoundingBox().inflate(r), x -> x.getType() == type)) {
                    if (b.cat.hasLineOfSight(e)) return e;
                }
                return null;
            }
            case COLLECT -> {
                return this.findBlockFor(b, p, r);
            }
            default -> {
                return null;
            }
        }
    }

    @Nullable
    private BlockPos findBlockFor(Brain b, Plans.Plan p, int r) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(p.target));
        BlockPos c = b.cat.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -3, -r), c.offset(r, 3, r))) {
            BlockState s = b.cat.level().getBlockState(q);
            boolean match = s.getBlock().asItem() == item
                    || (item == net.minecraft.world.item.Items.SWEET_BERRIES && s.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                        && s.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE) >= 2);
            if (!match) continue;
            double d = q.distSqr(c);
            if (d < bd) {
                bd = d;
                best = q.immutable();
            }
        }
        return best;
    }

    @Override
    public void start(Brain b) {
        this.plan = b.cat.plans().current();
        this.ticks = 0;
        this.repath = 0;
        this.block = null;
        this.entity = null;
        this.detour = !b.order().is(Order.FREE);
        if (this.plan == null) return;
        double a = b.cat.getRandom().nextDouble() * Math.PI * 2;
        this.heading = new Vec3(Math.cos(a), 0, Math.sin(a));
        Object t = this.nearbyTarget(b, this.plan, this.detour ? 10 : 14);
        if (t instanceof BlockPos bp) this.block = bp;
        if (t instanceof Entity e) this.entity = e;
        SpeechArgs args = SpeechArgs.of("thing", this.plan.describe());
        b.cat.speaker().say(Speaker.Priority.NORMAL, args, this.detour ? "plan.detour" : null, "plan.pursue." + this.plan.key(), "plan.pursue");
    }

    @Override
    public boolean tick(Brain b) {
        if (this.plan == null || this.plan.done) return false;
        this.ticks++;
        if (this.detour && this.ticks > 90) {
            this.detourCooldown = b.cat.level().getGameTime() + 1200;
            return false;
        }
        if (this.ticks > 1200) return false;
        switch (this.plan.type) {
            case STARS -> {
                b.cat.getNavigation().stop();
                b.cat.getLookControl().setLookAt(b.cat.getX() + 1, b.cat.getEyeY() + 8, b.cat.getZ());
                return b.perception.night && this.ticks < 400;
            }
            case SUNSET -> {
                b.cat.getNavigation().stop();
                b.cat.getLookControl().setLookAt(b.cat.getX() + 10, b.cat.getEyeY() + 1, b.cat.getZ());
                return this.ticks < 400;
            }
            case SWIM -> {
                if (b.cat.isInWater()) return this.ticks < 200;
                if (this.block == null) this.block = this.findWater(b);
                if (this.block == null) return this.wander(b);
                if (--this.repath <= 0) {
                    this.repath = 40;
                    b.cat.movement().moveTo(this.block, b.speed(0.9), 0.5);
                }
                return true;
            }
            case COLLECT -> {
                if (this.block == null) {
                    if (this.ticks % 40 == 1) this.block = this.findBlockFor(b, this.plan, 14);
                    if (this.block == null) return this.wander(b);
                }
                BlockState s = b.cat.level().getBlockState(this.block);
                if (s.isAir()) {
                    this.block = null;
                    return true;
                }
                if (b.cat.getEyePosition().distanceTo(Vec3.atCenterOf(this.block)) > 3.5) {
                    if (--this.repath <= 0) {
                        this.repath = 30;
                        b.cat.movement().moveTo(this.block, b.speed(0.9), 1.2);
                    }
                    return true;
                }
                b.cat.movement().stop();
                this.pick(b, this.block, s);
                this.block = null;
                return !this.detour;
            }
            default -> {
                if (this.entity != null && this.entity.isAlive()) {
                    b.cat.getLookControl().setLookAt(this.entity);
                    if (b.cat.distanceTo(this.entity) > 4 && --this.repath <= 0) {
                        this.repath = 20;
                        b.cat.movement().follow(this.entity, b.speed(0.9), 3.5);
                    }
                    return true;
                }
                return this.wander(b);
            }
        }
    }

    /** Іде обраним напрямком (не далі ~28 блоків від гравця), час від часу трохи змінюючи курс. */
    private boolean wander(Brain b) {
        if (--this.repath > 0) return true;
        this.repath = 60;
        var p = b.perception.player;
        Vec3 base = b.cat.position();
        if (p != null && p.distanceTo(b.cat) > 24) {
            this.heading = p.position().subtract(base).multiply(1, 0, 1).normalize();
        } else if (b.cat.getRandom().nextInt(3) == 0) {
            this.heading = this.heading.yRot((b.cat.getRandom().nextFloat() - 0.5f) * 1.2f);
        }
        Vec3 to = base.add(this.heading.scale(12));
        BlockPos tp = b.cat.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(to));
        b.cat.movement().moveTo(tp, b.speed(0.85), 2);
        b.cat.gainXp(com.retuzik.skill.Skill.EXPLORATION, 0.3f);
        return true;
    }

    @Nullable
    private BlockPos findWater(Brain b) {
        BlockPos c = b.cat.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-14, -3, -14), c.offset(14, 3, 14))) {
            if (b.cat.level().getFluidState(q).is(net.minecraft.tags.FluidTags.WATER)
                    && !b.cat.level().getFluidState(q.below()).is(net.minecraft.tags.FluidTags.WATER)) return q.immutable();
        }
        return null;
    }

    private void pick(Brain b, BlockPos pos, BlockState s) {
        var level = b.cat.level();
        b.cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (s.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)) {
            int age = s.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE);
            int n = age == 3 ? 2 : 1;
            b.cat.inventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SWEET_BERRIES, n));
            level.setBlock(pos, s.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 1), 2);
        } else {
            var item = s.getBlock().asItem();
            level.destroyBlock(pos, false, b.cat);
            b.cat.inventory().add(new net.minecraft.world.item.ItemStack(item));
            b.cat.showCarry(new net.minecraft.world.item.ItemStack(item));
        }
    }

    @Override
    public void stop(Brain b) {
        b.cat.movement().stop();
        this.plan = null;
    }
}
