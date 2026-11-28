package com.retuzik.entity;

import com.retuzik.brain.Brain;
import com.retuzik.brain.BrainGoal;
import com.retuzik.brain.activity.RestActivity;
import com.retuzik.dialogue.Speaker;
import com.retuzik.memory.Memory;
import com.retuzik.memory.MemoryEvent;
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
    /** Поточна репліка і її номер (номер змінюється з кожною новою фразою — так клієнт бачить «нову»). */
    private static final EntityDataAccessor<Component> DATA_SPEECH =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.COMPONENT);
    private static final EntityDataAccessor<Integer> DATA_SPEECH_ID =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.INT);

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
    private final Memory memory = new Memory();
    private final Brain brain = new Brain(this);
    private final Speaker speaker = new Speaker(this);
    /** Дублювати репліки в чат гравцям поруч (вмикається командою). */
    private boolean speechToChat;
    // що вже помічено, щоб реагувати на ЗМІНИ (почався дощ, настала ніч, …)
    private boolean wasRaining, wasThundering, wasNight;
    private boolean envInitialized;
    @Nullable
    private net.minecraft.world.entity.EntityType<?> lastScaryType;
    private float lastPlayerHealth = -1;

    /** Клієнт: яку репліку зараз показуємо й відколи. */
    public int clientSpeechId = -1;
    public long clientSpeechStart = -1;
    public Component clientSpeech = Component.empty();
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

    public Memory memory() {
        return this.memory;
    }

    public Speaker speaker() {
        return this.speaker;
    }

    // ------------------------------------------------------------ мовлення
    /** Сказати репліку (сервер). Показується внизу екрана гравців поруч. */
    public void speak(Component text) {
        Component t = text;
        String plain = t.getString();
        if (plain.length() > 160) t = Component.literal(plain.substring(0, 159) + "…");
        this.entityData.set(DATA_SPEECH, t);
        this.entityData.set(DATA_SPEECH_ID, this.entityData.get(DATA_SPEECH_ID) + 1);
        if (this.speechToChat && this.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            Component msg = Component.literal("<").append(this.getName()).append("> ").append(t);
            for (var pl : sl.players()) {
                if (pl.distanceToSqr(this) < 32 * 32) pl.sendSystemMessage(msg);
            }
        }
    }

    public void speak(String text) {
        this.speak(Component.literal(text));
    }

    public Component getSpeech() {
        return this.entityData.get(DATA_SPEECH);
    }

    public int getSpeechId() {
        return this.entityData.get(DATA_SPEECH_ID);
    }

    /** Клієнт: помітити нову репліку. Те, що кіт «сказав» до нашої появи поруч, не показуємо. */
    public void updateClientSpeech(long now) {
        int id = this.getSpeechId();
        if (id == this.clientSpeechId) return;
        boolean firstLook = this.clientSpeechId < 0;
        this.clientSpeechId = id;
        this.clientSpeech = this.getSpeech();
        this.clientSpeechStart = firstLook || id == 0 ? -1 : now;
    }

    public void setSpeechToChat(boolean on) {
        this.speechToChat = on;
    }

    public boolean speechToChat() {
        return this.speechToChat;
    }

    /** Мозок почав нове заняття — запамʼятати й, можливо, прокоментувати. */
    public void onActivityStarted(String id) {
        long now = this.level().getGameTime();
        var perc = this.brain.perception;
        switch (id) {
            case "flee" -> {
                String type = perc.scariest != null ? typeKey(perc.scariest.getType()) : "unknown";
                boolean first = this.memory.record(MemoryEvent.FLED, type, now);
                this.speaker.say(Speaker.Priority.URGENT, first ? "first.mob." + type : null, "mob." + type, "fear");
            }
            case "food" -> {
                if (perc.food == null) this.speaker.say(Speaker.Priority.NORMAL, "hungry");
                else this.speaker.say(Speaker.Priority.NORMAL, "food_found");
            }
            case "rest" -> {
                this.memory.record(MemoryEvent.SLEPT, "", now);
                this.speaker.say(Speaker.Priority.NORMAL, perc.night ? "sleepy_night" : null, "tired");
            }
            case "investigate" -> {
                if (perc.interesting != null) {
                    String type = typeKey(perc.interesting.getType());
                    boolean first = this.memory.record(MemoryEvent.SAW_ANIMAL, type, now);
                    this.speaker.say(Speaker.Priority.NORMAL, first ? "first.animal." + type : null, "animal." + type, "curious");
                }
            }
            case "explore" -> {
                this.memory.record(MemoryEvent.EXPLORED, "", now);
                this.speaker.say(Speaker.Priority.CHATTER, perc.night ? "explore_night" : null, "explore");
            }
            case "socialize" -> this.speaker.say(Speaker.Priority.CHATTER, "lonely", "social");
            default -> {}
        }
    }

    private static String typeKeyItem(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    public static String typeKey(net.minecraft.world.entity.EntityType<?> type) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return key.getNamespace().equals("minecraft") ? key.getPath() : key.getNamespace() + "." + key.getPath();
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
        builder.define(DATA_SPEECH, Component.empty());
        builder.define(DATA_SPEECH_ID, 0);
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
        long now = this.level().getGameTime();
        if (perc.player != null && !this.memory.hasFirst(MemoryEvent.MET_PLAYER, perc.player.getUUID().toString())) {
            this.memory.record(MemoryEvent.MET_PLAYER, perc.player.getUUID().toString(), now);
            this.speaker.say(Speaker.Priority.URGENT, "first_meeting");
        }
        if (perc.playerJustReturned && perc.player != null) {
            this.mind.onPlayerReturned(perc.player, perc.playerAbsentTicks);
            this.memory.record(MemoryEvent.PLAYER_RETURNED, "", now);
            this.speaker.say(Speaker.Priority.URGENT, perc.playerAbsentTicks > 12000 ? "long_absence" : null, "greeting");
            perc.playerJustReturned = false;
        }
        this.tickEnvironment(perc, now);
        // гравцю боляче поруч
        if (perc.player != null && perc.playerDist < 16) {
            float hp = perc.player.getHealth();
            if (this.lastPlayerHealth > 0 && hp < this.lastPlayerHealth - 1.5f) {
                this.memory.record(MemoryEvent.PLAYER_HURT, "", now);
                this.speaker.say(Speaker.Priority.URGENT, hp < 6 ? "player_low_health" : null, "player_hurt");
            }
            this.lastPlayerHealth = hp;
        }
        // небезпечна істота в полі зору (навіть якщо не тікає)
        if (perc.scariest != null && perc.scariest.getType() != this.lastScaryType) {
            this.lastScaryType = perc.scariest.getType();
            String type = typeKey(this.lastScaryType);
            if (this.memory.record(MemoryEvent.SAW_MOB, type, now)) {
                this.mind.onSawSomethingNew(0.4f);
                this.speaker.say(Speaker.Priority.URGENT, "first.mob." + type, "mob." + type, "danger");
            } else {
                this.speaker.say(Speaker.Priority.NORMAL, "mob." + type, "danger");
            }
        } else if (perc.scariest == null) {
            this.lastScaryType = null;
        }
        // балачки без приводу — коли спокійно й гравець поруч
        if (perc.player != null && perc.playerDist < 10 && perc.threat < 0.05f && this.getRandom().nextInt(45) == 0) {
            this.speaker.say(Speaker.Priority.CHATTER, "memory_talk", "observation", "chatter");
        }
        // як у гравця: ситий — потроху лікується, голодний — ні
        if (this.mind.needs.hunger < 0.6f && this.getHealth() < this.getMaxHealth() && ++this.regenTimer >= 4) {
            this.regenTimer = 0;
            this.heal(1.0f);
            this.mind.needs.hunger = Math.min(1f, this.mind.needs.hunger + 0.01f);
        }
    }

    /** Реакція на зміну погоди й часу доби. */
    private void tickEnvironment(com.retuzik.brain.Perception perc, long now) {
        if (!this.envInitialized) {
            this.envInitialized = true;
            this.wasRaining = perc.raining;
            this.wasThundering = perc.thundering;
            this.wasNight = perc.night;
            return;
        }
        if (perc.thundering && !this.wasThundering) {
            this.mind.onScaryEvent(0.35f);
            this.memory.record(MemoryEvent.THUNDER, "", now);
            this.speaker.say(Speaker.Priority.NORMAL, "weather.thunder");
        } else if (perc.raining && !this.wasRaining) {
            this.memory.record(MemoryEvent.RAIN, "", now);
            this.speaker.say(Speaker.Priority.NORMAL, "weather.rain");
        } else if (!perc.raining && this.wasRaining) {
            this.speaker.say(Speaker.Priority.CHATTER, "weather.clear");
        }
        if (perc.night && !this.wasNight) {
            this.memory.record(MemoryEvent.NIGHT, "", now);
            this.speaker.say(Speaker.Priority.NORMAL, "time.night");
        } else if (!perc.night && this.wasNight) {
            this.speaker.say(Speaker.Priority.NORMAL, "time.morning");
        }
        this.wasRaining = perc.raining;
        this.wasThundering = perc.thundering;
        this.wasNight = perc.night;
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
                boolean wasHungry = this.mind.needs.hunger > 0.6f;
                this.mind.onFed(player, food.nutrition());
                this.memory.record(MemoryEvent.FED, typeKeyItem(stack), this.level().getGameTime());
                this.speaker.say(Speaker.Priority.URGENT, wasHungry ? "thanks_food_hungry" : null, "thanks_food");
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
                this.memory.record(MemoryEvent.PETTED, "", this.level().getGameTime());
                boolean shy = this.mind.relationship(player).trust < 0.25f;
                this.speaker.say(Speaker.Priority.NORMAL, shy ? "petted_shy" : "petted");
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
            long now = this.level().getGameTime();
            if (byPlayer != null) {
                this.memory.record(MemoryEvent.HURT_BY_PLAYER, "", now);
                this.speaker.say(Speaker.Priority.URGENT, "hurt_by_player", "hurt");
            } else {
                this.memory.record(MemoryEvent.HURT, source.getMsgId(), now);
                this.speaker.say(Speaker.Priority.URGENT, "hurt." + source.getMsgId(), "hurt");
            }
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
        tag.put("Memory", this.memory.save());
        tag.putBoolean("SpeechToChat", this.speechToChat);
        if (this.expressionOverride != null) {
            tag.putString("ExpressionOverride", this.expressionOverride.key());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.navMemory.load(tag.getCompound("NavMemory"));
        if (tag.contains("Mind")) this.mind.load(tag.getCompound("Mind"));
        if (tag.contains("Memory")) this.memory.load(tag.getCompound("Memory"));
        this.speechToChat = tag.getBoolean("SpeechToChat");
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
