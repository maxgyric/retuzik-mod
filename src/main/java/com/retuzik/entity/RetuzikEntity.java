package com.retuzik.entity;

import com.retuzik.brain.Brain;
import com.retuzik.brain.BrainGoal;
import com.retuzik.brain.activity.RestActivity;
import com.retuzik.mind.Mind;
import com.retuzik.entity.goal.MoveCommandGoal;
import com.retuzik.navigation.MovementController;
import com.retuzik.navigation.NavigationMemory;
import com.retuzik.navigation.RetuzikNavigation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * Ретузік — кіт-компаньйон у тілі гравця.
 *
 * Рухається як звичайний гравець: ходьба й біг рахуються процедурно за формулами ванільної
 * моделі гравця (client.render.FaceAnimator#applyBody), одноразові дії — swing / dig / eat.
 * Емоції показує мордочка (очі, вуха, хвіст), а не пози тіла.
 *
 * Поведінка поки тимчасова (тримається поруч, гуляє, роззирається). Справжній «мозок»
 * (характер, емоції, памʼять, рішення) приходить на етапах 4–7.
 */
public class RetuzikEntity extends PathfinderMob implements GeoEntity {
    public static final String NAME = "Ретузік";

    private static final EntityDataAccessor<Byte> DATA_EXPRESSION =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.BYTE);

    /** Спокій: лише хвіст повільно похитується. Руки й ноги рухає процедурна частина. */
    public static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.retuzik.idle");

    /** Одноразові дії, як у гравця. Сервер запускає їх через triggerAction(name). */
    public static final List<String> ACTIONS = List.of("swing", "dig", "eat");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    /** Клієнтський стан міміки (згладжені значення). На сервері не використовується. */
    public final FaceState face = new FaceState();

    @Nullable
    private Expression expressionOverride;

    private final Mind mind = new Mind();
    private final Brain brain = new Brain(this);
    private Vec3 lastSecondPos = Vec3.ZERO;
    private int regenTimer;
    private int petCooldown;

    private final NavigationMemory navMemory = new NavigationMemory();
    private final MovementController movement = new MovementController(this);

    public RetuzikEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        // ціни небезпек для пошуку шляху (−1 = ніколи не ступати)
        this.setPathfindingMalus(PathType.WATER, 4.0f);         // плавати можна, але неохоче
        this.setPathfindingMalus(PathType.WATER_BORDER, 1.0f);
        this.setPathfindingMalus(PathType.DANGER_FIRE, 16.0f);   // поруч із вогнем/лавою — дуже неохоче
        this.setPathfindingMalus(PathType.DAMAGE_FIRE, -1.0f);
        this.setPathfindingMalus(PathType.LAVA, -1.0f);
        this.setPathfindingMalus(PathType.DANGER_OTHER, 8.0f);
        this.setPathfindingMalus(PathType.DAMAGE_OTHER, -1.0f);
        this.setPathfindingMalus(PathType.DAMAGE_CAUTIOUS, 8.0f);  // кактуси, ягідні кущі
        this.setPathfindingMalus(PathType.POWDER_SNOW, -1.0f);
        this.setPathfindingMalus(PathType.DANGER_POWDER_SNOW, 6.0f);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new RetuzikNavigation(this, level);
    }

    /** Не стрибає з висоти, що забере багато здоровʼя; коли поранений — ще обережніший. */
    @Override
    public int getMaxFallDistance() {
        return this.getHealth() < this.getMaxHealth() * 0.4f ? 1 : 3;
    }

    public NavigationMemory getNavMemory() {
        return this.navMemory;
    }

    public MovementController movement() {
        return this.movement;
    }

    public Mind mind() {
        return this.mind;
    }

    public Brain brain() {
        return this.brain;
    }

    @Nullable
    private net.minecraft.core.BlockPos commandedPos;

    /** Попросити дійти до точки (команда, автотест, пізніше — доручення). */
    public void commandMoveTo(net.minecraft.core.BlockPos pos) {
        this.commandedPos = pos.immutable();
    }

    @Nullable
    public net.minecraft.core.BlockPos getCommandedPos() {
        return this.commandedPos;
    }

    public void clearCommandedPos() {
        this.commandedPos = null;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_EXPRESSION, (byte) Expression.NEUTRAL.ordinal());
    }

    @Override
    protected void registerGoals() {
        // Плавання й двері — завжди; пряма команда важливіша за власні рішення;
        // усе інше вирішує мозок (brain.Brain — Utility AI).
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new MoveCommandGoal(this));
        this.goalSelector.addGoal(3, new BrainGoal(this));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData groupData) {
        if (!this.hasCustomName()) {
            this.setCustomName(Component.literal(NAME));
        }
        this.mind.personality(this.getRandom());
        return super.finalizeSpawn(level, difficulty, spawnType, groupData);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) return;
        this.navMemory.decay(this.level().getGameTime());
        if (this.petCooldown > 0) this.petCooldown--;

        if (this.tickCount % 20 == 0) {
            this.tickMindSecond();
        }
        this.setExpression(this.computeExpression());
    }

    /** Раз на секунду: потреби, емоції, стосунки, відновлення здоровʼя. */
    private void tickMindSecond() {
        Vec3 pos = this.position();
        float moved = this.lastSecondPos == Vec3.ZERO ? 0f : (float) Math.min(10, pos.distanceTo(this.lastSecondPos));
        this.lastSecondPos = pos;
        var perc = this.brain.perception;
        boolean playerNear = perc.player != null && perc.playerDist < 16;
        boolean resting = RestActivity.isResting(this.brain);
        this.mind.tickSecond(moved, resting, perc.night, playerNear, perc.threat);
        if (playerNear) {
            this.mind.relationship(perc.player).tickTogether(20);
            this.mind.relationship(perc.player).lastSeenGameTime = this.level().getGameTime();
        }
        if (perc.playerJustReturned && perc.player != null) {
            this.mind.onPlayerReturned(perc.player, perc.playerAbsentTicks);
            perc.playerJustReturned = false;
        }
        if (perc.thundering && this.getRandom().nextInt(30) == 0) {
            this.mind.onScaryEvent(0.3f);
        }
        // як у гравця: ситий — потроху лікується, голодний — ні
        if (this.mind.needs.hunger < 0.6f && this.getHealth() < this.getMaxHealth() && ++this.regenTimer >= 4) {
            this.regenTimer = 0;
            this.heal(1.0f);
            this.mind.needs.hunger = Math.min(1f, this.mind.needs.hunger + 0.01f);
        }
    }

    private Expression computeExpression() {
        if (this.expressionOverride != null) return this.expressionOverride;
        var perc = this.brain.perception;
        return this.mind.chooseExpression(perc.player != null && perc.playerDist < 8);
    }

    // ------------------------------------------------------------ взаємодія з гравцем
    /** ПКМ: їжею — погодувати, порожньою рукою — погладити. */
    @Override
    protected InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null) {
            if (this.mind.needs.hunger < 0.08f) {
                return InteractionResult.PASS; // ситий — не бере
            }
            if (!this.level().isClientSide) {
                this.mind.onFed(player, food.nutrition());
                if (!player.getAbilities().instabuild) stack.shrink(1);
                this.triggerAction("eat");
                this.getLookControl().setLookAt(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (stack.isEmpty() && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
            if (!this.level().isClientSide && this.petCooldown <= 0) {
                this.petCooldown = 20;
                this.mind.onPetted(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide) {
            Player byPlayer = source.getEntity() instanceof Player p ? p : null;
            this.mind.onHurt(amount, byPlayer);
        }
        return result;
    }

    // ------------------------------------------------------------ стан
    public Expression getExpression() {
        return Expression.byId(this.entityData.get(DATA_EXPRESSION));
    }

    private void setExpression(Expression expression) {
        if (this.getExpression() != expression) {
            this.entityData.set(DATA_EXPRESSION, (byte) expression.ordinal());
        }
    }

    /** null — повернути автоматичний вибір виразу. */
    public void setExpressionOverride(@Nullable Expression expression) {
        this.expressionOverride = expression;
    }

    @Nullable
    public Expression getExpressionOverride() {
        return this.expressionOverride;
    }

    /** Ванільний помах рукою (атака, взаємодія) — програємо нашу анімацію удару. */
    @Override
    public void swing(InteractionHand hand, boolean updateSelf) {
        super.swing(hand, updateSelf);
        this.triggerAction("swing");
    }

    public void triggerAction(String name) {
        if (!this.level().isClientSide) {
            this.triggerAnim("action", name);
        }
    }

    // ------------------------------------------------------------ збереження
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("NavMemory", this.navMemory.save());
        tag.put("Mind", this.mind.save());
        if (this.expressionOverride != null) {
            tag.putString("ExpressionOverride", this.expressionOverride.key());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.navMemory.load(tag.getCompound("NavMemory"));
        if (tag.contains("Mind")) this.mind.load(tag.getCompound("Mind"));
        this.expressionOverride = tag.contains("ExpressionOverride")
                ? Expression.byKey(tag.getString("ExpressionOverride")) : null;
    }

    // ------------------------------------------------------------ GeckoLib
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "base", 0, state -> state.setAndContinue(IDLE)));

        AnimationController<RetuzikEntity> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        for (String name : ACTIONS) {
            RawAnimation anim = "dig".equals(name)
                    ? RawAnimation.begin().thenPlayXTimes("animation.retuzik.dig", 8)
                    : RawAnimation.begin().thenPlay("animation.retuzik." + name);
            action.triggerableAnim(name, anim);
        }
        controllers.add(action);
    }

    @Override
    public double getBoneResetTime() {
        return 3;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
