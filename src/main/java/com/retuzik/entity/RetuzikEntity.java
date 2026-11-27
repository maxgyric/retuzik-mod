package com.retuzik.entity;

import com.retuzik.entity.goal.IdleActionsGoal;
import com.retuzik.entity.goal.RestPoseGoal;
import com.retuzik.entity.goal.StayNearPlayerGoal;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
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
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;

/**
 * Ретузік — кіт-компаньйон.
 *
 * Етап 2: тіло, модель, анімації, міміка й проста тимчасова поведінка (походити, посидіти,
 * полежати, поспати, не загубити гравця). Справжній «мозок» (характер, емоції, памʼять, рішення)
 * приходить на етапах 4–7 і замінить тимчасові цілі з пакета goal.
 */
public class RetuzikEntity extends PathfinderMob implements GeoEntity {
    public static final String NAME = "Ретузік";

    private static final EntityDataAccessor<Byte> DATA_EXPRESSION =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_POSE =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.BYTE);

    // ---- анімації (назви збігаються з animation.retuzik.* у retuzik.animation.json)
    public static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.retuzik.idle");
    public static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.retuzik.walk");
    public static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.retuzik.run");
    public static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.retuzik.sit");
    public static final RawAnimation LIE = RawAnimation.begin().thenLoop("animation.retuzik.lie");
    public static final RawAnimation SLEEP = RawAnimation.begin().thenLoop("animation.retuzik.sleep");
    public static final RawAnimation SWIM = RawAnimation.begin().thenLoop("animation.retuzik.swim");
    public static final RawAnimation JUMP = RawAnimation.begin().thenLoop("animation.retuzik.jump");
    public static final RawAnimation FALL = RawAnimation.begin().thenLoop("animation.retuzik.fall");

    /** Одноразові дії, які сервер запускає через triggerAnim("action", name). */
    public static final List<String> ACTIONS = List.of(
            "yawn", "stretch", "startle", "happy_hop", "shake", "sniff", "paw_swipe",
            "eat", "meow", "nuzzle", "hurt", "look_around", "dig", "wave");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    /** Клієнтський стан міміки (згладжені значення). На сервері не використовується. */
    public final FaceState face = new FaceState();
    /** Клієнт: згладжена горизонтальна швидкість, блоків/тік. */
    private float clientSpeed;

    // ---- серверний стан
    @Nullable
    private Expression expressionOverride;
    private int scaredTicks;
    private boolean wasInWater;
    @Nullable
    private BodyPose requestedPose;

    public RetuzikEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 2.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_EXPRESSION, (byte) Expression.NEUTRAL.ordinal());
        builder.define(DATA_POSE, (byte) BodyPose.STAND.ordinal());
    }

    @Override
    protected void registerGoals() {
        // Тимчасовий набір цілей (етап 2). Буде замінений системою рішень на етапі 4+.
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new StayNearPlayerGoal(this, 1.15, 10.0, 4.0));
        this.goalSelector.addGoal(4, new RestPoseGoal(this));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.goalSelector.addGoal(9, new IdleActionsGoal(this));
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

    // ------------------------------------------------------------ тік
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            double dx = this.getX() - this.xo;
            double dz = this.getZ() - this.zo;
            float v = (float) Math.sqrt(dx * dx + dz * dz);
            this.clientSpeed = Mth.lerp(0.35f, this.clientSpeed, v);
            return;
        }

        if (this.scaredTicks > 0) this.scaredTicks--;

        // мокрий кіт струшується, щойно виходить з води
        boolean inWater = this.isInWater();
        if (this.wasInWater && !inWater && this.onGround()) {
            this.triggerAction("shake");
        }
        this.wasInWater = inWater;

        // рух переводить у стоячу позу
        if (this.getBodyPose() != BodyPose.STAND && (this.isInWater() || !this.getNavigation().isDone())) {
            this.setBodyPose(BodyPose.STAND);
        }

        this.setExpression(this.computeExpression());
    }

    private Expression computeExpression() {
        if (this.expressionOverride != null) return this.expressionOverride;
        if (this.getBodyPose() == BodyPose.SLEEP) return Expression.SLEEPING;
        if (this.scaredTicks > 0) return Expression.SCARED;
        if (this.getBodyPose() == BodyPose.LIE) return Expression.CALM;
        return Expression.NEUTRAL;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean result = super.hurt(source, amount);
        if (result && !this.level().isClientSide) {
            this.setBodyPose(BodyPose.STAND);
            this.scaredTicks = 100;
            this.triggerAction("hurt");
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

    public BodyPose getBodyPose() {
        return BodyPose.byId(this.entityData.get(DATA_POSE));
    }

    public void setBodyPose(BodyPose pose) {
        if (this.getBodyPose() != pose) {
            this.entityData.set(DATA_POSE, (byte) pose.ordinal());
        }
    }

    /** Попросити прийняти позу (команда налагодження; пізніше — рішення мозку). */
    public void requestPose(BodyPose pose) {
        if (pose == BodyPose.STAND) {
            this.requestedPose = null;
            this.setBodyPose(BodyPose.STAND);
        } else {
            this.requestedPose = pose;
        }
    }

    @Nullable
    public BodyPose takeRequestedPose() {
        BodyPose p = this.requestedPose;
        this.requestedPose = null;
        return p;
    }

    public float getClientSpeed() {
        return this.clientSpeed;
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
        tag.putByte("BodyPose", (byte) this.getBodyPose().ordinal());
        if (this.expressionOverride != null) {
            tag.putString("ExpressionOverride", this.expressionOverride.key());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.setBodyPose(BodyPose.byId(tag.getByte("BodyPose")));
        this.expressionOverride = tag.contains("ExpressionOverride")
                ? Expression.byKey(tag.getString("ExpressionOverride")) : null;
    }

    // ------------------------------------------------------------ GeckoLib
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "pose", 6, this::poseAnimation)
                .setAnimationSpeedHandler(RetuzikEntity::poseAnimationSpeed));

        AnimationController<RetuzikEntity> action = new AnimationController<>(this, "action", 4, state -> PlayState.STOP);
        for (String name : ACTIONS) {
            RawAnimation anim = "dig".equals(name)
                    ? RawAnimation.begin().thenPlayXTimes("animation.retuzik.dig", 6)
                    : RawAnimation.begin().thenPlay("animation.retuzik." + name);
            action.triggerableAnim(name, anim);
        }
        controllers.add(action);
    }

    private PlayState poseAnimation(AnimationState<RetuzikEntity> state) {
        if (this.isInWater() && !this.onGround()) {
            return state.setAndContinue(SWIM);
        }
        if (!this.onGround() && !this.isPassenger()) {
            double vy = this.getY() - this.yo;
            if (vy > 0.04) return state.setAndContinue(JUMP);
            if (vy < -0.08) return state.setAndContinue(FALL);
        }
        if (this.clientSpeed > 0.015f) {
            return state.setAndContinue(this.clientSpeed > 0.17f ? RUN : WALK);
        }
        return switch (this.getBodyPose()) {
            case SIT -> state.setAndContinue(SIT);
            case LIE -> state.setAndContinue(LIE);
            case SLEEP -> state.setAndContinue(SLEEP);
            default -> state.setAndContinue(IDLE);
        };
    }

    private static double poseAnimationSpeed(RetuzikEntity e) {
        float v = e.clientSpeed;
        if (v <= 0.015f) return 1.0;
        // крок анімації відповідає реальній швидкості, щоб лапи не «ковзали»
        double base = v > 0.17f ? 0.24 : 0.11;
        return Mth.clamp(v / base, 0.6, 2.2);
    }

    @Override
    public double getBoneResetTime() {
        return 5;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
