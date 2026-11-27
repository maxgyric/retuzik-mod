package com.retuzik.entity;

import com.retuzik.entity.goal.FollowPlayerGoal;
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
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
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
    private int scaredTicks;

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
        // Тимчасовий набір цілей. Буде замінений системою рішень на етапі 4+.
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new MoveCommandGoal(this));
        this.goalSelector.addGoal(3, new FollowPlayerGoal(this, 8.0, 3.0));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData groupData) {
        if (!this.hasCustomName()) {
            this.setCustomName(Component.literal(NAME));
        }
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
        if (this.scaredTicks > 0) this.scaredTicks--;
        this.navMemory.decay(this.level().getGameTime());
        this.setExpression(this.computeExpression());
    }

    private Expression computeExpression() {
        if (this.expressionOverride != null) return this.expressionOverride;
        if (this.scaredTicks > 0) return Expression.SCARED;
        return Expression.NEUTRAL;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide) {
            this.scaredTicks = 100;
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
        if (this.expressionOverride != null) {
            tag.putString("ExpressionOverride", this.expressionOverride.key());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.navMemory.load(tag.getCompound("NavMemory"));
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
