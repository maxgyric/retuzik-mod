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
    /** Предмет, який він щойно взяв і тримає в лапі (показ на клієнті). */
    private static final EntityDataAccessor<ItemStack> DATA_CARRY =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.ITEM_STACK);
    private int carryTicks;
    /** Зараз предмет показуємо в правій лапі (їсть), а не в лівій (роздивляється). */
    private static final EntityDataAccessor<Boolean> DATA_CARRY_MAIN =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.BOOLEAN);
    /** Поза: 0 стоїть, 1 сидить, 2 спить у ліжку, 3 непритомний. */
    private static final EntityDataAccessor<Byte> DATA_POSTURE =
            SynchedEntityData.defineId(RetuzikEntity.class, EntityDataSerializers.BYTE);
    public static final byte POSTURE_STAND = 0, POSTURE_SIT = 1, POSTURE_SLEEP = 2, POSTURE_FAINT = 3;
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

    // етапи 6–11 і пізнання світу
    private final com.retuzik.inventory.CatInventory inventory = new com.retuzik.inventory.CatInventory(this);
    private final com.retuzik.knowledge.Knowledge knowledge = new com.retuzik.knowledge.Knowledge();
    private final com.retuzik.skill.Skills skills = new com.retuzik.skill.Skills();
    private final com.retuzik.memory.Places places = new com.retuzik.memory.Places();
    private final com.retuzik.order.OrderState orderState = new com.retuzik.order.OrderState();
    private final com.retuzik.combat.CombatStats combatStats = new com.retuzik.combat.CombatStats();
    private final com.retuzik.knowledge.WorldObserver observer = new com.retuzik.knowledge.WorldObserver(this);
    private final com.retuzik.knowledge.BossTracker bosses = new com.retuzik.knowledge.BossTracker(this);
    private final com.retuzik.work.BlockBreaker breaker = new com.retuzik.work.BlockBreaker(this);
    private final java.util.Map<java.util.UUID, Integer> progressStages = new java.util.HashMap<>();
    private final java.util.ArrayDeque<long[]> workSpots = new java.util.ArrayDeque<>();
    private float homeScore;
    private final com.retuzik.dialogue.ContextTalk talk = new com.retuzik.dialogue.ContextTalk(this);
    private final com.retuzik.knowledge.PlayerWatch playerWatch = new com.retuzik.knowledge.PlayerWatch(this);
    private final com.retuzik.plan.Plans plans = new com.retuzik.plan.Plans(this);
    private final com.retuzik.hobby.Hobbies hobbies = new com.retuzik.hobby.Hobbies(this);
    @Nullable
    private com.retuzik.build.BuildJob buildJob;
    private final com.retuzik.settings.CatSettings settings = new com.retuzik.settings.CatSettings();
    /** Гравець, якого він «загубив» (загинув) і чекає. */
    @Nullable
    private java.util.UUID lostPlayer;
    /** «Помовч»: говорить лише найважливіше. */
    private boolean muted;
    private int homeCheckIn = 200;
    /** Непритомний від недосипу (тіків до опритомнення). */
    private int faintTicks;
    /** Скільки секунд поспіль він на межі сил. */
    private int sleeplessSeconds;
    private long lastFaintWarn = -100000;
    private long lastNoBedSay = -100000;
    /** «Помер»: лежить, як звичайний моб, і за 2 с відроджується. */
    private int reviveIn;
    /** Присідання: від подиву, радості, на воді, коли насторожі. */
    private int crouchTicks;
    private int crouchBounce;
    /** Заняття тримає присід (задкує від небезпеки). */
    public boolean crouchHold;
    /** Скільки пройшов від останнього відпочинку (блоків). */
    public float walkedSinceRest;
    private int bedScanIn = 60;
    private float walkedForXp;
    private Expression lastComputedExpr = Expression.NEUTRAL;
    /** Що лежало в інвентарі, коли гравець його відкрив (щоб помітити подарунки й узяте). */
    @Nullable
    private java.util.List<ItemStack> invSnapshot;

    /** Клієнт: відкрити меню взаємодії (встановлює клієнтська частина мода). */
    public static java.util.function.Consumer<RetuzikEntity> clientOpenMenu = e -> {};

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
        // своє спорядження Ретузік не «губить» випадково: якщо все ж загине — випаде все
        for (net.minecraft.world.entity.EquipmentSlot es : net.minecraft.world.entity.EquipmentSlot.values()) {
            this.setDropChance(es, 2.0f);
        }
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new RetuzikNavigation(this, level);
    }

    /** Не стрибає з висоти, що забере багато здоровʼя; коли поранений — ще обережніший. */
    @Override
    public int getMaxFallDistance() {
        int base = this.getHealth() < this.getMaxHealth() * 0.4f ? 1 : 3;
        return base + (com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.NAVIGATION, "unstuck") ? 1 : 0);
    }

    /** Скрытність 6 «Непомітний»: вороги помічають його з удвічі меншої відстані. */
    @Override
    public double getVisibilityPercent(@Nullable net.minecraft.world.entity.Entity looker) {
        double v = super.getVisibilityPercent(looker);
        v *= 1 - 0.04 * this.skills.level(com.retuzik.skill.Skill.STEALTH);
        return com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.STEALTH, "unseen") ? v * 0.5 : v;
    }

    /** Плавання 5: довго не задихається під водою. */
    @Override
    public int getMaxAirSupply() {
        return com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.SWIMMING, "fish_like") ? 900 : 300;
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

    public void setLostPlayer(@Nullable java.util.UUID id) {
        this.lostPlayer = id;
    }

    public boolean isMuted() {
        return this.muted;
    }

    public void setMuted(boolean m) {
        this.muted = m;
    }

    public com.retuzik.inventory.CatInventory inventory() {
        return this.inventory;
    }

    public com.retuzik.knowledge.Knowledge knowledge() {
        return this.knowledge;
    }

    public com.retuzik.skill.Skills skills() {
        return this.skills;
    }

    public com.retuzik.memory.Places places() {
        return this.places;
    }

    public com.retuzik.order.OrderState orderState() {
        return this.orderState;
    }

    public com.retuzik.combat.CombatStats combatStats() {
        return this.combatStats;
    }

    public com.retuzik.knowledge.WorldObserver observer() {
        return this.observer;
    }

    public com.retuzik.settings.CatSettings settings() {
        return this.settings;
    }

    public com.retuzik.hobby.Hobbies hobbies() {
        return this.hobbies;
    }

    @Nullable
    public com.retuzik.build.BuildJob buildJob() {
        return this.buildJob;
    }

    public void setBuildJob(@Nullable com.retuzik.build.BuildJob job) {
        this.buildJob = job;
    }

    public com.retuzik.plan.Plans plans() {
        return this.plans;
    }

    public com.retuzik.knowledge.PlayerWatch playerWatch() {
        return this.playerWatch;
    }

    public com.retuzik.knowledge.BossTracker bosses() {
        return this.bosses;
    }

    public com.retuzik.work.BlockBreaker breaker() {
        return this.breaker;
    }

    /** Швидкість навчання: налаштування × допитливість. */
    public float learning() {
        double cfg = com.retuzik.config.RetuzikConfig.num(com.retuzik.config.RetuzikConfig.LEARNING_SPEED, 1.0);
        return (float) (cfg * (0.8 + 0.4 * this.mind.personality().curiosity));
    }

    /** Досвід у навичку; на новому рівні — радіє вголос і записує в журнал. */
    public void gainXp(com.retuzik.skill.Skill skill, float amount) {
        double cfg = com.retuzik.config.RetuzikConfig.num(com.retuzik.config.RetuzikConfig.LEARNING_SPEED, 1.0);
        int lvl = this.skills.addXp(skill, (float) (amount * cfg));
        if (lvl > 0) {
            this.memory.record(MemoryEvent.SKILL_UP, skill.key() + ":" + lvl, this.level().getGameTime(), true);
            this.speaker.say(Speaker.Priority.URGENT,
                    com.retuzik.dialogue.SpeechArgs.of("skill", Component.translatable(skill.langKey())).count(lvl),
                    "skill.up." + skill.key(), "skill.up");
            this.mind.emotions.add(com.retuzik.mind.Emotion.JOY, 0.3f);
        }
    }

    /** Етап проходження найближчого гравця (0..6), який Ретузік уже помітив. */
    public int progressStage() {
        var p = this.brain.perception.player;
        if (p == null) return 0;
        return Math.max(0, this.progressStages.getOrDefault(p.getUUID(), 0));
    }

    public int progressStage(net.minecraft.server.level.ServerPlayer p) {
        return this.progressStages.getOrDefault(p.getUUID(), -1);
    }

    public void setProgressStage(net.minecraft.server.level.ServerPlayer p, int stage) {
        this.progressStages.put(p.getUUID(), stage);
    }

    /** Чи знає рецепт цієї речі (бачив, як роблять, або здогадався сам). Дошки — будь-які. */
    public boolean knowsRecipe(net.minecraft.world.item.Item item) {
        var lvl = com.retuzik.knowledge.KnowledgeLevel.PURPOSE;
        if (item.getDefaultInstance().is(net.minecraft.tags.ItemTags.PLANKS)) {
            for (var e : this.knowledge.view().entrySet()) {
                if (e.getKey().startsWith("recipe:") && e.getKey().endsWith("_planks") && e.getValue().level.atLeast(lvl)) return true;
            }
            return false;
        }
        return this.knowledge.knows(com.retuzik.craft.CraftingHelper.recipeKey(item), lvl);
    }

    /** Де нещодавно працював (щоб підібрати те, що там випало). */
    public void rememberWorkSpot(net.minecraft.core.BlockPos pos) {
        this.workSpots.addFirst(new long[]{pos.asLong(), this.level().getGameTime()});
        while (this.workSpots.size() > 12) this.workSpots.removeLast();
    }

    public boolean isNearWorkSpot(net.minecraft.core.BlockPos pos) {
        long now = this.level().getGameTime();
        for (long[] w : this.workSpots) {
            if (now - w[1] > 1200) continue;
            if (net.minecraft.core.BlockPos.of(w[0]).distSqr(pos) < 6 * 6) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ доручення
    /** Гравець дав доручення через меню. Ретузік вирішує, погодитися чи ні, і каже про це. */
    public void receiveOrder(Player player, com.retuzik.order.Order order) {
        long now = this.level().getGameTime();
        int asked = this.orderState.noteAsked(order, now);
        var d = com.retuzik.order.Consent.evaluate(this, player, order, asked);
        var rel = this.mind.relationship(player);
        if (!d.accepted()) {
            this.memory.record(MemoryEvent.REFUSED, order.key(), now, false);
            this.speaker.say(Speaker.Priority.REPLY, "refuse." + d.reason() + "." + order.key(), "refuse." + d.reason(), "refuse");
            return;
        }
        if (order.instant()) {
            this.doInstantOrder(player, order);
            return;
        }
        if (order == com.retuzik.order.Order.FREE) {
            this.orderState.clear();
            this.speaker.say(Speaker.Priority.REPLY, "order.accept.free");
            return;
        }
        net.minecraft.core.BlockPos anchor = order == com.retuzik.order.Order.STAY ? this.blockPosition() : null;
        if (order == com.retuzik.order.Order.BUILD_WALL || order == com.retuzik.order.Order.BUILD_SHELTER) {
            // будує перед тобою, у той бік, куди ти дивишся
            this.buildJob = new com.retuzik.build.BuildJob(order == com.retuzik.order.Order.BUILD_WALL
                    ? com.retuzik.build.BuildJob.Kind.WALL : com.retuzik.build.BuildJob.Kind.SHELTER, player.blockPosition(), player.getDirection());
        } else if (this.buildJob != null && this.buildJob.kind != com.retuzik.build.BuildJob.Kind.HUT) {
            this.buildJob = null; // інше доручення — будову покинуто
        }
        this.orderState.set(order, player.getUUID(), now, anchor);
        this.brain.stopAll();
        rel.addTrust(0.002f);
        if (d.verdict() == com.retuzik.order.Consent.Verdict.RELUCTANT) {
            this.speaker.say(Speaker.Priority.REPLY, "order.reluctant." + order.key(), "order.reluctant");
        } else {
            this.speaker.say(Speaker.Priority.REPLY, "order.accept." + order.key(), "order.accept");
        }
        if (order == com.retuzik.order.Order.GATHER_WOOD && !com.retuzik.order.Consent.hasAxe(this)) {
            this.speaker.say(Speaker.Priority.NORMAL, "gather.no_axe");
        }
    }

    /** Миттєві доручення: дати їжі, віддати все, роззирнутися, помовчати / говорити. */
    private void doInstantOrder(Player player, com.retuzik.order.Order order) {
        switch (order) {
            case GIVE_FOOD -> {
                int idx = this.inventory.pickFood(true);
                if (idx < 0) return;
                ItemStack food = this.inventory.storage.getItem(idx).split(Math.min(4, this.inventory.storage.getItem(idx).getCount()));
                this.inventory.storage.setChanged();
                com.retuzik.skill.SkillEffects.throwTo(this, player, food);
                this.speaker.say(Speaker.Priority.REPLY, com.retuzik.dialogue.SpeechArgs.of("item", food.getHoverName()), "order.accept.give_food");
            }
            case GIVE_ALL -> {
                int n = 0;
                for (int i = 0; i < com.retuzik.inventory.CatInventory.SIZE; i++) {
                    ItemStack st = this.inventory.storage.removeItemNoUpdate(i);
                    if (!st.isEmpty()) {
                        com.retuzik.skill.SkillEffects.throwTo(this, player, st);
                        n++;
                    }
                }
                this.inventory.storage.setChanged();
                this.speaker.say(Speaker.Priority.REPLY, new com.retuzik.dialogue.SpeechArgs().count(n), "order.accept.give_all");
            }
            case SCOUT -> this.speak(this.scoutReport());
            case QUIET -> {
                this.speaker.say(Speaker.Priority.REPLY, "order.accept.quiet");
                this.muted = true;
            }
            case SPEAK -> {
                this.muted = false;
                this.speaker.say(Speaker.Priority.REPLY, "order.accept.speak");
            }
            default -> {}
        }
    }

    /** «Роззирнися»: короткий звіт про те, що довкола, — лише з того, що він справді бачить і памʼятає. */
    private Component scoutReport() {
        var out = Component.literal("Осмотрелся! ");
        var level = this.level();
        var enemies = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, this.getBoundingBox().inflate(24, 8, 24),
                e -> e.isAlive() && e instanceof net.minecraft.world.entity.monster.Enemy);
        if (enemies.isEmpty()) {
            out.append("Врагов рядом не вижу. ");
        } else {
            var nearest = enemies.stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).get();
            out.append("Врагов вокруг: " + enemies.size() + ", ближе всех — ").append(nearest.getType().getDescription()).append(". ");
        }
        var ore = this.places.nearest(com.retuzik.memory.Places.Kind.ORE, level.dimension(), this.blockPosition(), 24);
        if (ore != null && level.getBlockState(ore).is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
            out.append("Неподалёку руда: ").append(level.getBlockState(ore).getBlock().getName()).append(". ");
        }
        boolean lava = false;
        for (var q : net.minecraft.core.BlockPos.betweenClosed(this.blockPosition().offset(-6, -3, -6), this.blockPosition().offset(6, 2, 6))) {
            if (level.getFluidState(q).is(net.minecraft.tags.FluidTags.LAVA)) {
                lava = true;
                break;
            }
        }
        if (lava) out.append("Осторожно, рядом лава! ");
        long t = level.getDayTime() % 24000;
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            if (t > 9000 && t < 12500) out.append("Скоро стемнеет. ");
            else if (t >= 12500 && t < 23000) out.append("Сейчас ночь — держись рядом. ");
        }
        var home = this.places.home();
        if (home != null && home.dimension().equals(level.dimension())) {
            out.append("До дома " + (int) Math.sqrt(home.pos().distSqr(this.blockPosition())) + " блоков.");
        } else if (home == null) {
            out.append("Дома у нас пока нет.");
        }
        return out;
    }

    public void clearOrder() {
        if (!this.orderState.is(com.retuzik.order.Order.FREE)) {
            this.memory.record(MemoryEvent.ORDER_DONE, this.orderState.order.key(), this.level().getGameTime(), false);
            this.gainXp(com.retuzik.skill.Skill.INDEPENDENCE, 1);
        }
        this.orderState.clear();
    }

    /** Відкрити гравцю інвентар Ретузіка (якщо той не проти). */
    public void openInventoryFor(net.minecraft.server.level.ServerPlayer player) {
        var rel = this.mind.relationship(player);
        if (rel.trust < 0.12f) {
            this.speaker.say(Speaker.Priority.URGENT, "refuse.inventory");
            return;
        }
        this.invSnapshot = new java.util.ArrayList<>();
        for (int i = 0; i < com.retuzik.inventory.CatInventory.SIZE; i++) this.invSnapshot.add(this.inventory.storage.getItem(i).copy());
        for (var es : com.retuzik.inventory.CatInventory.EQUIPMENT) this.invSnapshot.add(this.getItemBySlot(es).copy());
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id, inv, p) -> new com.retuzik.inventory.RetuzikMenu(id, inv, this), this.getName()),
                buf -> buf.writeVarInt(this.getId()));
        this.speaker.say(Speaker.Priority.NORMAL, "inv.open");
    }

    /** Гравець закрив інвентар: що поклав (подарунок) і що взяв. */
    public void onInventoryClosed(Player player) {
        if (this.invSnapshot == null) return;
        java.util.Map<net.minecraft.world.item.Item, Integer> before = new java.util.HashMap<>();
        java.util.Map<net.minecraft.world.item.Item, Integer> after = new java.util.HashMap<>();
        for (ItemStack s : this.invSnapshot) if (!s.isEmpty()) before.merge(s.getItem(), s.getCount(), Integer::sum);
        for (int i = 0; i < com.retuzik.inventory.CatInventory.SIZE; i++) {
            ItemStack s = this.inventory.storage.getItem(i);
            if (!s.isEmpty()) after.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        for (var es : com.retuzik.inventory.CatInventory.EQUIPMENT) {
            ItemStack s = this.getItemBySlot(es);
            if (!s.isEmpty()) after.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        this.invSnapshot = null;
        ItemStack bestGift = ItemStack.EMPTY;
        float bestVal = -1;
        boolean took = false;
        for (var e : after.entrySet()) {
            int added = e.getValue() - before.getOrDefault(e.getKey(), 0);
            if (added > 0) {
                ItemStack st = new ItemStack(e.getKey(), added);
                this.observer.seeItem(st, com.retuzik.knowledge.Knowledge.Contact.EXAMINED, "given");
                float v = com.retuzik.knowledge.ItemValue.of(st, this.progressStage());
                if (v > bestVal) {
                    bestVal = v;
                    bestGift = st;
                }
            }
        }
        for (var e : before.entrySet()) {
            if (after.getOrDefault(e.getKey(), 0) < e.getValue()) took = true;
        }
        if (!bestGift.isEmpty()) this.onGift(player, bestGift);
        else if (took) this.speaker.say(Speaker.Priority.NORMAL, "inv.taken");
        this.inventory.equipBetterArmor();
    }

    /** Подарунок від гравця. */
    public void onGift(Player player, ItemStack stack) {
        var rel = this.mind.relationship(player);
        float v = com.retuzik.knowledge.ItemValue.of(stack, this.progressStage());
        rel.addTrust(0.01f + 0.03f * v);
        rel.addAttachment(0.004f + 0.01f * v);
        this.mind.emotions.add(com.retuzik.mind.Emotion.JOY, 0.15f + 0.4f * v);
        this.memory.record(MemoryEvent.GOT_GIFT, com.retuzik.knowledge.ContentClassifier.itemKey(stack.getItem()),
                this.level().getGameTime(), v >= 0.6f);
        var args = com.retuzik.dialogue.SpeechArgs.of("item", stack.getHoverName()).count(stack.getCount());
        String kind = com.retuzik.knowledge.ContentClassifier.kind(stack).key;
        this.speaker.say(Speaker.Priority.URGENT, args, v >= 0.7f ? "gift.precious" : null, "gift." + kind, "gift.thanks");
    }

    /**
     * «Розкажи свої плани». Розповідає чи ні — залежно від настрою, довіри, привʼязаності;
     * ображений чи наляканий відмовчиться, сором'язливий — скаже лише частину.
     */
    public void tellPlans(Player player) {
        if (this.mind.dozing || this.isIncapacitated()) return;
        var rel = this.mind.relationship(player);
        var em = this.mind.emotions;
        var pers = this.mind.personality();
        float will = 0.45f * rel.trust + 0.4f * rel.attachment + 0.2f * em.get(com.retuzik.mind.Emotion.JOY)
                + 0.15f * pers.sociability - 0.3f * em.get(com.retuzik.mind.Emotion.IRRITATION) - 0.4f * em.get(com.retuzik.mind.Emotion.FEAR);
        this.getLookControl().setLookAt(player);
        if (this.mind.isOffended()) {
            this.speaker.say(Speaker.Priority.REPLY, "plans.refuse.offended", "plans.refuse");
            return;
        }
        if (will < 0.12f) {
            this.speaker.say(Speaker.Priority.REPLY, em.get(com.retuzik.mind.Emotion.FEAR) > 0.4f ? "plans.refuse.scared" : null,
                    rel.trust < 0.2f ? "plans.refuse.shy" : null, "plans.refuse");
            return;
        }
        var list = this.plans.active();
        if (list.isEmpty()) {
            this.speaker.say(Speaker.Priority.REPLY, "plans.none");
            return;
        }
        int n = will < 0.3f ? 1 : Math.min(3, list.size());
        net.minecraft.network.chat.MutableComponent things = net.minecraft.network.chat.Component.empty();
        for (int i = 0; i < n; i++) {
            if (i > 0) things.append(i == n - 1 ? net.minecraft.network.chat.Component.translatable("retuzik.plan.and")
                    : net.minecraft.network.chat.Component.literal(", "));
            things.append(list.get(i).describe());
        }
        this.plans.toldAt = this.level().getGameTime();
        rel.addAttachment(0.003f);
        this.speaker.say(Speaker.Priority.REPLY, com.retuzik.dialogue.SpeechArgs.of("thing", things),
                n < list.size() ? "plans.tell.partial" : null, "plans.tell");
    }

    /** «Вибач»: ображений поступово пробачає (упертий — довше), не ображений — дивується. */
    public void apologize(Player player) {
        if (this.mind.dozing || this.isIncapacitated()) return;
        var rel = this.mind.relationship(player);
        this.getLookControl().setLookAt(player);
        if (!this.mind.isOffended()) {
            this.speaker.say(Speaker.Priority.REPLY, "apology.nothing");
            return;
        }
        long now = this.level().getGameTime();
        if (now - this.lastApology < 200) {
            this.speaker.say(Speaker.Priority.REPLY, "apology.too_often");
            return;
        }
        this.lastApology = now;
        float stub = this.mind.personality().stubbornness;
        boolean full = this.getRandom().nextFloat() > stub * 0.8f || this.apologies >= 2;
        if (full) {
            this.mind.soften(0f);
            this.apologies = 0;
            rel.addTrust(0.03f);
            this.mind.emotions.add(com.retuzik.mind.Emotion.AFFECTION, 0.3f);
            this.speaker.say(Speaker.Priority.REPLY, "apology.accepted");
        } else {
            this.apologies++;
            this.mind.soften(0.5f);
            this.speaker.say(Speaker.Priority.REPLY, "apology.partial");
        }
    }

    private long lastApology = -1000;
    private int apologies;

    /** Гравець натиснув «поговорити». */
    public void onTalkedTo(Player player) {
        this.mind.needs.loneliness = Math.max(0f, this.mind.needs.loneliness - 0.15f);
        this.mind.relationship(player).addAttachment(0.002f);
        this.getLookControl().setLookAt(player);
        var e = this.getExpression();
        this.speaker.say(Speaker.Priority.REPLY, "talk." + e.key(), "recall", "memory_talk", "talk", "chatter");
    }

    /** Знімок стану для екранів (надсилається гравцю, що відкрив меню). */
    public CompoundTag buildStatus(net.minecraft.server.level.ServerPlayer viewer) {
        return com.retuzik.network.StatusBuilder.build(this, viewer);
    }

    // ------------------------------------------------------------ мовлення
    /** Сказати репліку (сервер). Показується внизу екрана гравців поруч. */
    public void speak(Component text) {
        Component t = text;
        String plain = t.getString();
        if (plain.length() > 260) t = Component.literal(plain.substring(0, 259) + "…");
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

    /** Узяв предмет — тримає його в лапі ~2 с і роздивляється (лише показ, сам предмет уже в рюкзаку). */
    public void showCarry(ItemStack stack) {
        this.showCarry(stack, false);
    }

    /** mainHand — у правій лапі (так він їсть: та сама лапа піднімається до рота). */
    public void showCarry(ItemStack stack, boolean mainHand) {
        if (stack.isEmpty()) return;
        this.entityData.set(DATA_CARRY, stack.copyWithCount(1));
        this.entityData.set(DATA_CARRY_MAIN, mainHand);
        this.carryTicks = mainHand ? 40 : 45;
        if (!mainHand) this.swing(net.minecraft.world.InteractionHand.OFF_HAND);
    }

    /** Показати їжу в правій лапі й зіграти «їсть». */
    public void eatVisual(ItemStack food) {
        this.showCarry(food, true);
        this.triggerAction("eat");
        this.playVoice(com.retuzik.registry.ModSounds.Kind.EAT);
    }

    /** Звук настрою (поки без аудіофайлів — тихо; див. ModSounds). */
    public void playVoice(@Nullable com.retuzik.registry.ModSounds.Kind kind) {
        if (kind == null || this.level().isClientSide || !this.settings.sounds) return;
        long now = this.level().getGameTime();
        // нявкає не на кожне слово: спокійні звуки — не частіше ніж раз на ~8 с
        boolean calm = kind == com.retuzik.registry.ModSounds.Kind.MEOW || kind == com.retuzik.registry.ModSounds.Kind.CONTENT;
        // гладять — мурчить завжди (якщо не мурчав щойно)
        int gap = kind == com.retuzik.registry.ModSounds.Kind.PET ? 50 : calm ? 160 : 30;
        if (now - this.lastVoiceAt < gap) return;
        this.lastVoiceAt = now;
        // тон від настрою: радість — вище, сум і втома — нижче, страх — тонше
        var em = this.mind.emotions;
        float pitch = 1f + 0.14f * em.get(com.retuzik.mind.Emotion.JOY) - 0.14f * em.get(com.retuzik.mind.Emotion.SADNESS)
                + 0.1f * em.get(com.retuzik.mind.Emotion.FEAR) - 0.08f * this.mind.needs.fatigue
                + (this.getRandom().nextFloat() - 0.5f) * 0.08f;
        this.playSound(com.retuzik.registry.ModSounds.get(kind), kind == com.retuzik.registry.ModSounds.Kind.SLEEP ? 0.5f : 0.85f,
                net.minecraft.util.Mth.clamp(pitch, 0.75f, 1.3f));
    }

    private long lastVoiceAt = -1000;

    /** Дзвіночок: прибігти до гравця (поруч) або зʼявитися біля нього (далеко / інший вимір). */
    public void callByBell(Player player) {
        if (this.isDeadOrDying()) return;
        if (this.faintTicks > 0) {
            this.faintTicks = 1;
        }
        this.brain.stopAll();
        if (this.isPassenger()) this.stopRiding();
        boolean far = this.level() != player.level() || this.distanceToSqr(player) > 48 * 48;
        if (far) {
            var to = player.position().add(player.getLookAngle().multiply(-1.5, 0, -1.5));
            if (this.level() == player.level()) {
                this.teleportTo(to.x, player.getY(), to.z);
            } else {
                this.changeDimension(new net.minecraft.world.level.portal.DimensionTransition((net.minecraft.server.level.ServerLevel) player.level(), new net.minecraft.world.phys.Vec3(to.x, player.getY(), to.z),
                        net.minecraft.world.phys.Vec3.ZERO, this.getYRot(), 0f, net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING));
                return;
            }
        }
        this.orderState.set(com.retuzik.order.Order.COME, player.getUUID(), this.level().getGameTime(), null);
        this.mind.relationship(player).addAttachment(0.002f);
        this.speaker.say(Speaker.Priority.REPLY, this.mind.isOffended() ? "bell.offended" : null, far ? "bell.far" : null, "bell.come");
    }

    /** У човен — лише до гравця (порожній човен не «ловить» Ретузіка). */
    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        if (vehicle instanceof net.minecraft.world.entity.vehicle.Boat b) {
            return b.getPassengers().stream().anyMatch(p -> p instanceof Player) && super.canRide(vehicle);
        }
        return super.canRide(vehicle);
    }

    /** Сісти в човен до гравця / вийти, коли гравець вийшов. */
    private void tickBoat() {
        if (this.isNoAi()) return;
        var perc = this.brain.perception;
        if (this.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat boat) {
            boolean withPlayer = boat.getPassengers().stream().anyMatch(p -> p instanceof Player);
            if (!withPlayer || this.orderState.is(com.retuzik.order.Order.STAY) || this.isIncapacitated()) {
                this.stopRiding();
                this.speaker.say(Speaker.Priority.CHATTER, "boat.leave");
            }
            return;
        }
        Player p = perc.player;
        if (p == null || !(p.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat boat) || this.isIncapacitated()) return;
        if (this.distanceToSqr(boat) > 7 * 7) return;
        if (this.orderState.is(com.retuzik.order.Order.STAY) || this.orderState.is(com.retuzik.order.Order.HOME)
                || this.orderState.is(com.retuzik.order.Order.GUARD_HOME)) return;
        int max = boat instanceof net.minecraft.world.entity.vehicle.ChestBoat ? 1 : 2;
        if (boat.getPassengers().size() >= max) return;
        if (this.startRiding(boat)) {
            this.brain.stopAll();
            this.getNavigation().stop();
            boolean first = this.memory.record(MemoryEvent.TELEPORTED, "boat", this.level().getGameTime(), true);
            this.speaker.say(Speaker.Priority.NORMAL, first ? "boat.first" : null, "boat.board");
        }
    }

    public ItemStack getCarried() {
        return this.entityData.get(DATA_CARRY);
    }

    public boolean isCarriedInMainHand() {
        return this.entityData.get(DATA_CARRY_MAIN);
    }

    public byte getPosture() {
        return this.entityData.get(DATA_POSTURE);
    }

    public void setPosture(byte p) {
        if (this.getPosture() != p) this.entityData.set(DATA_POSTURE, p);
    }

    /** Непритомний або «помер» — нічого не робить. */
    public boolean isIncapacitated() {
        return this.faintTicks > 0 || this.reviveIn > 0 || this.isDeadOrDying();
    }

    public boolean isFainted() {
        return this.faintTicks > 0;
    }

    /** Упасти непритомним від недосипу на seconds секунд. */
    public void faintFromExhaustion(int seconds) {
        this.faintTicks = seconds * 20;
        this.brain.stopAll();
        this.getNavigation().stop();
        this.breaker.cancel();
        this.mind.dozing = true;
        this.setPosture(POSTURE_FAINT);
        this.setPose(net.minecraft.world.entity.Pose.STANDING);
        this.speaker.say(Speaker.Priority.URGENT, "faint.fall");
        this.mind.dozing = true;
        this.memory.record(MemoryEvent.NEAR_DEATH, "exhaustion", this.level().getGameTime(), false);
    }

    // ------------------------------------------------------------ ставити блоки (як гравець)
    /** Поставити непотрібний блок з рюкзака в pos (стовп, місток). */
    public boolean placeJunkBlock(net.minecraft.core.BlockPos pos) {
        int slot = this.inventory.junkBlockSlot();
        if (slot < 0) return false;
        ItemStack st = this.inventory.storage.getItem(slot);
        if (!(st.getItem() instanceof net.minecraft.world.item.BlockItem bi)) return false;
        return this.placeBlock(pos, bi.getBlock().defaultBlockState(), slot);
    }

    /** Поставити блок зі слота рюкзака, якщо місце вільне (не на інших істотах). */
    public boolean placeBlock(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int slot) {
        var level = this.level();
        if (!this.settings.blocks()) return false;
        if (!level.getBlockState(pos).canBeReplaced() || !state.canSurvive(level, pos)) return false;
        var box = new net.minecraft.world.phys.AABB(pos);
        if (!level.getEntities(this, box, e -> !(e instanceof net.minecraft.world.entity.item.ItemEntity) && e.blocksBuilding).isEmpty()) return false;
        if (this.getBoundingBox().intersects(box)) return false;
        level.setBlock(pos, state, 3);
        var snd = state.getSoundType(level, pos, this);
        level.playSound(null, pos, snd.getPlaceSound(), net.minecraft.sounds.SoundSource.NEUTRAL, (snd.getVolume() + 1) / 2f, snd.getPitch() * 0.8f);
        this.inventory.storage.getItem(slot).shrink(1);
        this.inventory.storage.setChanged();
        this.swing(InteractionHand.MAIN_HAND);
        return true;
    }

    /** Скільки разів стрибнув (для автотестів: «стрибає на місці»). */
    public int jumpsDebug;

    @Override
    public void jumpFromGround() {
        this.jumpsDebug++;
        super.jumpFromGround();
    }

    /** Стрибнути (від радості чи щоб кудись дістати). */
    public void hop() {
        if (this.onGround()) this.jumpFromGround();
    }

    /** Спритність 7: мʼякше приземлення. */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (distance > 3 && !this.level().isClientSide) this.gainXp(com.retuzik.skill.Skill.ACROBATICS, 1);
        float m = multiplier * (1 - 0.05f * this.skills.level(com.retuzik.skill.Skill.ACROBATICS));
        if (com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.ACROBATICS, "soft_landing")) m *= 0.5f;
        return super.causeFallDamage(distance, m, source);
    }

    // ------------------------------------------------------------ віддати здобуте
    private long lastDeliverSay = -100000;

    /**
     * Те, що гравець просив добути, одразу кидає йому (якщо він не далі ~10 блоків).
     * @return скільки штук кинув
     */
    public int deliverToIssuer(java.util.function.Predicate<ItemStack> what) {
        // за замовчуванням здобуте лишається в його рюкзаку (забереш сама або «Віддай усе»)
        if (this.orderState.issuer == null || !this.settings.giveLoot) return 0;
        Player p = this.level().getPlayerByUUID(this.orderState.issuer);
        if (p == null || !p.isAlive() || p.distanceToSqr(this) > 10 * 10) return 0;
        int n = 0;
        var st = this.inventory.storage;
        for (int i = 0; i < st.getContainerSize(); i++) {
            ItemStack s = st.getItem(i);
            if (s.isEmpty() || !what.test(s)) continue;
            n += s.getCount();
            com.retuzik.skill.SkillEffects.throwTo(this, p, s.copy());
            st.setItem(i, ItemStack.EMPTY);
        }
        if (n > 0) {
            st.setChanged();
            long now = this.level().getGameTime();
            if (now - this.lastDeliverSay > 400) {
                this.lastDeliverSay = now;
                this.speaker.say(Speaker.Priority.NORMAL, new com.retuzik.dialogue.SpeechArgs().count(n), "deliver");
            }
        }
        return n;
    }

    // ------------------------------------------------------------ чому не виходить
    @Nullable
    private String lastFailure;
    private long lastFailureAt = -100000;
    private final java.util.Map<String, Long> failSaid = new java.util.HashMap<>();

    /**
     * Щось не вдається (дерево недосяжне, нема інструмента, шлях заблоковано) — запамʼятати причину
     * (показується в меню) і сказати про неї вголос, але не частіше ніж раз на хвилину на причину.
     */
    public void failReason(String key) {
        this.failReason(key, com.retuzik.dialogue.SpeechArgs.NONE);
    }

    public void failReason(String key, com.retuzik.dialogue.SpeechArgs args) {
        long now = this.level().getGameTime();
        this.lastFailure = key;
        this.lastFailureAt = now;
        Long said = this.failSaid.get(key);
        if (said == null || now - said > 1200) {
            this.failSaid.put(key, now);
            this.speaker.say(Speaker.Priority.NORMAL, args, "fail." + key, "fail");
        }
    }

    /** Остання причина невдачі за останні 2 хвилини (або null). */
    @Nullable
    public String recentFailure() {
        return this.level().getGameTime() - this.lastFailureAt < 2400 ? this.lastFailure : null;
    }

    /**
     * Плавання як у гравця: на поверхні тримається, гребе й рухається з нормальною швидкістю
     * (а не «на шифті»); під водою — пливе вперед-униз до цілі. Коли боїться води (Плавання 0),
     * лише випливає на поверхню й прямує до берега.
     */
    private void tickSwim() {
        if (!this.isInWater() || this.isPassenger() || this.isIncapacitated()) return;
        var nav = this.getNavigation();
        var path = nav.getPath();
        if (path == null || path.isDone()) return;
        var next = path.getNextEntityPos(this);
        var dir = next.subtract(this.position());
        double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        if (horiz < 0.2) return;
        double speed = 0.018 + 0.004 * this.skills.level(com.retuzik.skill.Skill.SWIMMING);
        var v = this.getDeltaMovement();
        double up = dir.y > 0.3 ? 0.03 : (dir.y < -0.6 && com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.SWIMMING, "swimmer") ? -0.02 : 0);
        this.setDeltaMovement(v.add(dir.x / horiz * speed, up, dir.z / horiz * speed));
    }

    /** Присісти на мить (подив) або «попружинити» (радість, як гравці на Shift). */
    public void crouchFor(int ticks) {
        this.crouchTicks = Math.max(this.crouchTicks, ticks);
    }

    private int mimicDelay = -1;

    public void crouchBounce() {
        this.crouchBounce = 24;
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
                // побитий і тікає — поразка
                boolean beaten = this.getHealth() < this.getMaxHealth() * 0.5f && this.getLastHurtByMob() != null;
                this.speaker.say(Speaker.Priority.URGENT, beaten ? "defeat" : null, first ? "first.mob." + type : null, "mob." + type, "fear");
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

    /** Як саме вдарили — для висновків про поведінку істот. */
    public static String howHurt(DamageSource source) {
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return "explosion";
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) return "fire";
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) return "ranged";
        if (source.getDirectEntity() != source.getEntity()) return "ranged";
        return "melee";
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
        builder.define(DATA_CARRY, ItemStack.EMPTY);
        builder.define(DATA_CARRY_MAIN, false);
        builder.define(DATA_POSTURE, POSTURE_STAND);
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
        if (this.reviveIn > 0 || this.isDeadOrDying()) return;
        this.navMemory.decay(this.level().getGameTime());
        if (this.petCooldown > 0) this.petCooldown--;

        if (this.carryTicks > 0 && --this.carryTicks == 0) {
            this.entityData.set(DATA_CARRY, ItemStack.EMPTY);
            this.entityData.set(DATA_CARRY_MAIN, false);
        }
        if (this.faintTicks > 0) {
            this.getNavigation().stop();
            this.mind.dozing = true;
            this.setPosture(POSTURE_FAINT);
            if (--this.faintTicks == 0) {
                this.mind.dozing = false;
                this.mind.needs.fatigue = Math.min(this.mind.needs.fatigue, 0.55f);
                this.sleeplessSeconds = 0;
                this.setPosture(POSTURE_STAND);
                this.speaker.say(Speaker.Priority.URGENT, "faint.wake");
            }
        } else if (this.getPosture() == POSTURE_FAINT) {
            this.setPosture(POSTURE_STAND);
        }
        // спить лише заняттям «sleep»; сидить — лише відпочиваючи
        String act = this.brain.currentId();
        if (!this.isNoAi()) {
            if (this.getPosture() == POSTURE_SLEEP && !"sleep".equals(act)) this.setPosture(POSTURE_STAND);
            if (this.getPosture() == POSTURE_SIT && !"rest".equals(act)) this.setPosture(POSTURE_STAND);
        }
        if (this.mind.dozing && this.faintTicks == 0 && !"sleep".equals(act)) this.mind.dozing = false;
        if (this.mind.dozing && this.tickCount % 90 == 0) this.playVoice(com.retuzik.registry.ModSounds.Kind.SLEEP);
        this.tickCrouch();
        if (this.tickCount % 10 == 3) this.tickBoat();
        if (this.tickCount % 200 == 11 && this.brain.perception.player != null && this.brain.perception.playerDist < 32
                && this.mind.relationshipOrNull(this.brain.perception.player.getUUID()) != null) {
            com.retuzik.event.LostPlayerTracker.rememberCat(this.brain.perception.player, this);
        }
        this.tickSwim();
        if (--this.bedScanIn <= 0) {
            this.bedScanIn = 200;
            this.scanForCatBed();
        }
        // гравець, якого він чекав після смерті, знову поруч — радісна зустріч
        if (this.lostPlayer != null && this.tickCount % 10 == 0) {
            Player lp = this.level().getPlayerByUUID(this.lostPlayer);
            if (lp != null && lp.isAlive() && lp.distanceToSqr(this) < 14 * 14) {
                this.lostPlayer = null;
                this.mind.emotions.add(com.retuzik.mind.Emotion.JOY, 0.8f);
                this.mind.emotions.set(com.retuzik.mind.Emotion.SADNESS, 0f);
                this.speaker.say(Speaker.Priority.URGENT, "player.reunion");
            }
        }
        switch (this.mind.tickEpisode()) {
            case com.retuzik.mind.Mind.EP_ANGRY -> this.speaker.say(Speaker.Priority.URGENT, "hurt.angry");
            case com.retuzik.mind.Mind.EP_OFFENDED -> {
                if (com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.FRIENDSHIP, "forgiving")) this.mind.soften(0.5f);
                if (com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.FRIENDSHIP, "best_friend")) this.mind.soften(0.6f);
                this.speaker.say(Speaker.Priority.URGENT, "hurt.offended");
            }
            case com.retuzik.mind.Mind.EP_FORGIVEN -> this.speaker.say(Speaker.Priority.NORMAL, "offended.forgive");
            default -> {}
        }
        if (this.tickCount % 20 == 0) {
            this.tickMindSecond();
            this.observer.tickSecond();
            com.retuzik.skill.SkillEffects.tickSecond(this);
            this.talk.tickSecond();
            if (this.orderState.expired(this.level().getGameTime())) {
                this.speaker.say(Speaker.Priority.NORMAL, "order.expired." + this.orderState.order.key(), "order.expired");
                this.clearOrder();
            }
        }
        if (this.tickCount % 40 == 7 && this.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            this.bosses.tick2s(sl);
            var wp = this.brain.perception.player;
            this.playerWatch.tick2s(wp != null && this.brain.perception.playerDist < 24 ? wp : null);
            this.plans.tick2s();
        }
        if (--this.homeCheckIn <= 0) {
            this.homeCheckIn = 600;
            this.checkHome();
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
        boolean resting = RestActivity.isResting(this.brain) || this.getPosture() == POSTURE_SIT;
        boolean sleeping = this.brain.sleeping && this.getPosture() == POSTURE_SLEEP;
        this.mind.tickSecond(moved, resting && !sleeping, sleeping || this.faintTicks > 0, perc.night, playerNear, perc.threat);
        // щасливий і ти поруч, а він сидить/стоїть — тихенько мурчить сам собі
        if (!sleeping && moved < 0.3f && perc.threat < 0.02f && perc.player != null && perc.playerDist < 5
                && (this.mind.emotions.get(com.retuzik.mind.Emotion.JOY) > 0.45f || this.mind.emotions.get(com.retuzik.mind.Emotion.AFFECTION) > 0.45f)
                && this.getRandom().nextInt(25) == 0) {
            this.playVoice(com.retuzik.registry.ModSounds.Kind.CONTENT);
        }
        if (resting || sleeping) this.walkedSinceRest = Math.max(0, this.walkedSinceRest - 20);
        else this.walkedSinceRest += moved;
        // навігація росте від пройденої дороги
        this.walkedForXp += moved;
        if (this.walkedForXp >= 150) {
            this.walkedForXp -= 150;
            this.gainXp(com.retuzik.skill.Skill.NAVIGATION, 2);
        }
        this.tickExhaustion(now0());
        // Виживання: що вищий рівень, то повільніше голодніє (−3% за рівень)
        this.mind.needs.hunger = Math.max(0, this.mind.needs.hunger - (1f / 1400f) * 0.03f * this.skills.level(com.retuzik.skill.Skill.SURVIVAL));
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
        // прощання: ти йдеш далеко, а він лишається (стоїть, удома, спить, сидить)
        double pd = perc.player != null ? perc.playerDist : 999;
        boolean staying = this.orderState.is(com.retuzik.order.Order.STAY) || this.orderState.is(com.retuzik.order.Order.HOME)
                || this.orderState.is(com.retuzik.order.Order.GUARD_HOME) || "rest".equals(this.brain.currentId());
        if (staying && this.lastPlayerDistSec < 18 && pd >= 18 && pd < 64) this.speaker.say(Speaker.Priority.NORMAL, "farewell");
        this.lastPlayerDistSec = pd;
        if (this.level().dimension() == net.minecraft.world.level.Level.END && now % 80 < 20) this.observeEnd(now);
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
            this.memory.record(MemoryEvent.SAW_MOB, type, now);
            this.gainXp(com.retuzik.skill.Skill.PERCEPTION, 0.5f);
            // перша зустріч — окрема реакція з системи пізнання (WorldObserver); тут — «знову він»
            if (this.knowledge.commented("mob:" + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(this.lastScaryType))) {
                this.speaker.say(Speaker.Priority.NORMAL, "mob." + type, "danger");
            }
        } else if (perc.scariest == null) {
            this.lastScaryType = null;
        }
        // балачки без приводу — коли спокійно й гравець поруч
        // балачки без приводу — тепер у ContextTalk (говорить про те, що бачить і знає)
        // як у гравця: ситий — потроху лікується, голодний — ні
        int regenEvery = com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.SURVIVAL, "quick_heal") ? 2 : 4;
        if (this.mind.needs.hunger < 0.6f && this.getHealth() < this.getMaxHealth() && ++this.regenTimer >= regenEvery) {
            this.regenTimer = 0;
            this.heal(1.0f);
            this.mind.needs.hunger = Math.min(1f, this.mind.needs.hunger + 0.01f);
        }
    }

    private double lastPlayerDistSec = 999;

    /** Край: обсидіанові стовпи з кристалами, вихідний портал, шлюзи, корабель Краю — кожне вперше. */
    private void observeEnd(long now) {
        var level = this.level();
        if (!level.getEntitiesOfClass(net.minecraft.world.entity.boss.enderdragon.EndCrystal.class, this.getBoundingBox().inflate(64)).isEmpty()
                && this.memory.record(MemoryEvent.FOUND_STRUCTURE, "end_pillars", now, true)) {
            this.speaker.say(Speaker.Priority.URGENT, "end.pillars");
            return;
        }
        var c = this.blockPosition();
        var m = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dx = -20; dx <= 20; dx += 2) {
            for (int dz = -20; dz <= 20; dz += 2) {
                for (int dy = -8; dy <= 8; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    var st = level.getBlockState(m);
                    String what = st.is(net.minecraft.world.level.block.Blocks.END_GATEWAY) ? "end_gateway"
                            : st.is(net.minecraft.world.level.block.Blocks.END_PORTAL) || (st.is(net.minecraft.world.level.block.Blocks.BEDROCK)
                                && Math.abs(m.getX()) < 8 && Math.abs(m.getZ()) < 8) ? "end_exit_portal"
                            : st.is(net.minecraft.world.level.block.Blocks.DRAGON_HEAD) || st.is(net.minecraft.world.level.block.Blocks.DRAGON_WALL_HEAD) ? "end_ship"
                            : null;
                    if (what != null && this.memory.record(MemoryEvent.FOUND_STRUCTURE, what, now, true)) {
                        this.mind.emotions.add(com.retuzik.mind.Emotion.SURPRISE, 0.6f);
                        this.speaker.say(Speaker.Priority.URGENT, "end." + what.substring(4));
                        return;
                    }
                }
            }
        }
    }

    private long now0() {
        return this.level().getGameTime();
    }

    /** Без ліжка не виспиться: на межі сил попереджає, а потім падає непритомний. */
    private void tickExhaustion(long now) {
        float f = this.mind.needs.fatigue;
        if (this.faintTicks > 0 || this.brain.sleeping) {
            this.sleeplessSeconds = 0;
            return;
        }
        if (f > 0.75f && now - this.lastNoBedSay > 3600 && this.catBed() == null) {
            this.lastNoBedSay = now;
            this.speaker.say(Speaker.Priority.NORMAL, "sleep.no_bed");
        }
        if (f >= 0.97f) {
            this.sleeplessSeconds++;
            if (now - this.lastFaintWarn > 900) {
                this.lastFaintWarn = now;
                this.speaker.say(Speaker.Priority.URGENT, "faint.warn");
            }
            if (this.sleeplessSeconds >= 45) this.faintFromExhaustion(40);
        } else {
            this.sleeplessSeconds = Math.max(0, this.sleeplessSeconds - 2);
        }
    }

    /** Його ліжко (у цьому вимірі), якщо воно ще стоїть. */
    @Nullable
    public net.minecraft.core.BlockPos catBed() {
        var pos = this.places.nearest(com.retuzik.memory.Places.Kind.CAT_BED, this.level().dimension(), this.blockPosition(), 256);
        if (pos == null) return null;
        if (this.level().isLoaded(pos) && !this.level().getBlockState(pos).is(com.retuzik.registry.ModBlocks.CAT_BED.get())) {
            this.places.forget(com.retuzik.memory.Places.Kind.CAT_BED, this.level().dimension(), pos);
            return null;
        }
        return pos;
    }

    /** Помітити котяче ліжко поблизу (раз на 10 с). */
    public void scanForCatBed() {
        var level = this.level();
        var center = this.blockPosition();
        var m = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dy = -3; dy <= 3; dy++) {
            for (int dx = -14; dx <= 14; dx++) {
                for (int dz = -14; dz <= 14; dz++) {
                    m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (level.getBlockState(m).is(com.retuzik.registry.ModBlocks.CAT_BED.get())) {
                        this.noticeCatBed(m.immutable(), false);
                        return;
                    }
                }
            }
        }
    }

    /** Знайшов (або гравець поставив) котяче ліжко. */
    public void noticeCatBed(net.minecraft.core.BlockPos pos, boolean placedByPlayer) {
        boolean known = this.places.nearest(com.retuzik.memory.Places.Kind.CAT_BED, this.level().dimension(), pos, 1.5) != null;
        this.places.remember(com.retuzik.memory.Places.Kind.CAT_BED, this.level().dimension(), pos);
        if (!known) {
            boolean first = this.memory.record(MemoryEvent.HOME_FOUND, "cat_bed", this.level().getGameTime(), true);
            this.mind.emotions.add(com.retuzik.mind.Emotion.JOY, 0.6f);
            this.mind.emotions.add(com.retuzik.mind.Emotion.AFFECTION, placedByPlayer ? 0.5f : 0.2f);
            this.crouchBounce();
            this.speaker.say(Speaker.Priority.URGENT, first ? "bed.first" : null, placedByPlayer ? "bed.gift" : null, "bed.found");
            if (this.places.home() == null) {
                this.places.remember(com.retuzik.memory.Places.Kind.HOME, this.level().dimension(), pos);
            }
        }
    }

    /** Присідання: подив — коротко, радість — «пружинить», у воді — пливе пригнувшись, обережність — тримає. */
    private void tickCrouch() {
        Expression e = this.getExpression();
        if (e != this.lastComputedExpr) {
            if (e == Expression.SURPRISED) this.crouchFor(12);
            if (e == Expression.EXCITED || (e == Expression.HAPPY && this.mind.emotions.get(com.retuzik.mind.Emotion.JOY) > 0.75f)) this.crouchBounce();
            this.lastComputedExpr = e;
        }
        // ти присіла поруч — він присідає у відповідь (як гравці вітаються на Shift)
        var pl = this.brain.perception.player;
        if (pl != null && pl.isCrouching() && this.brain.perception.playerDist < 5 && this.getPosture() == POSTURE_STAND) {
            if (this.mimicDelay < 0) this.mimicDelay = 3 + this.getRandom().nextInt(6);
            else if (this.mimicDelay > 0 && --this.mimicDelay == 0) this.crouchFor(10);
            else if (this.mimicDelay == 0) this.crouchFor(4);
        } else {
            this.mimicDelay = -1;
        }
        // на краю урвища — пригинається, як гравець, щоб не впасти
        if (this.tickCount % 5 == 0 && this.onGround() && !this.isInWater() && this.getDeltaMovement().horizontalDistanceSqr() > 0.0004) {
            var v = this.getDeltaMovement();
            var ahead = net.minecraft.core.BlockPos.containing(this.getX() + Math.signum(v.x) * 0.8, this.getY() - 0.5, this.getZ() + Math.signum(v.z) * 0.8);
            if (this.level().getBlockState(ahead).getCollisionShape(this.level(), ahead).isEmpty()
                    && this.level().getBlockState(ahead.below()).getCollisionShape(this.level(), ahead.below()).isEmpty()
                    && this.level().getBlockState(ahead.below(2)).getCollisionShape(this.level(), ahead.below(2)).isEmpty()
                    && this.level().getFluidState(ahead.below(2)).isEmpty()) this.crouchFor(12);
        }
        boolean crouch = false;
        if (this.crouchBounce > 0) {
            this.crouchBounce--;
            crouch = (this.crouchBounce / 3) % 2 == 0;
        }
        if (this.crouchTicks > 0) {
            this.crouchTicks--;
            crouch = true;
        }
        if (this.crouchHold) crouch = true;
        if (this.getPosture() != POSTURE_STAND || this.isIncapacitated()) crouch = false;
        var want = crouch ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING;
        if (this.getPose() != want && (this.getPose() == net.minecraft.world.entity.Pose.STANDING
                || this.getPose() == net.minecraft.world.entity.Pose.CROUCHING)) this.setPose(want);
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
            if (!com.retuzik.skill.SkillEffects.has(this, com.retuzik.skill.Skill.BRAVERY, "thunder")) this.mind.onScaryEvent(0.35f);
            this.gainXp(com.retuzik.skill.Skill.BRAVERY, 3);
            this.memory.record(MemoryEvent.THUNDER, "", now);
            this.speaker.say(Speaker.Priority.NORMAL, "weather.thunder");
        } else if (perc.raining && !this.wasRaining) {
            this.memory.record(MemoryEvent.RAIN, "", now);
            boolean snow = this.level().getBiome(this.blockPosition()).value().getPrecipitationAt(this.blockPosition())
                    == net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
            this.speaker.say(Speaker.Priority.NORMAL, snow ? "weather.snow" : "weather.rain");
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

    // ------------------------------------------------------------ дім (етап 7)
    /**
     * Раз на 30 с, коли спокійно: перевірити кандидатів у «дім» — точку відродження гравця (його ліжко)
     * і відомі ліжка поблизу. Найкращий за оцінкою стає домом; Ретузік каже, що про нього думає.
     */
    /** Перевірити кандидатів у дім зараз (також для автотестів). */
    public void checkHome() {
        if (!(this.level() instanceof net.minecraft.server.level.ServerLevel sl) || this.brain.perception.threat > 0.05f) return;
        java.util.List<net.minecraft.core.BlockPos> cands = new java.util.ArrayList<>();
        if (this.brain.perception.player instanceof net.minecraft.server.level.ServerPlayer sp
                && sl.dimension().equals(sp.getRespawnDimension()) && sp.getRespawnPosition() != null
                && sp.getRespawnPosition().distSqr(this.blockPosition()) < 64 * 64) {
            cands.add(sp.getRespawnPosition());
        }
        var bed = this.places.nearest(com.retuzik.memory.Places.Kind.BED, sl.dimension(), this.blockPosition(), 48);
        if (bed != null) cands.add(bed);
        if (cands.isEmpty()) return;
        var home = this.places.home();
        for (var c : cands) {
            var r = com.retuzik.home.HomeEvaluator.evaluate(sl, c);
            if (!r.isHome()) continue;
            boolean same = home != null && home.dimension().equals(sl.dimension()) && home.pos().distSqr(c) < 10 * 10;
            if (same) {
                this.homeScore = r.score;
                if (r.chest != null) this.places.remember(com.retuzik.memory.Places.Kind.CHEST, sl.dimension(), r.chest);
                continue;
            }
            if (home != null && r.score < this.homeScore * 1.25f) continue;
            boolean firstHome = home == null;
            this.places.remember(com.retuzik.memory.Places.Kind.HOME, sl.dimension(), c);
            if (r.bed != null) this.places.remember(com.retuzik.memory.Places.Kind.BED, sl.dimension(), r.bed);
            if (r.chest != null) this.places.remember(com.retuzik.memory.Places.Kind.CHEST, sl.dimension(), r.chest);
            this.homeScore = r.score;
            this.memory.record(MemoryEvent.HOME_FOUND, c.toShortString(), this.level().getGameTime(), true);
            this.mind.emotions.add(com.retuzik.mind.Emotion.CONTENTMENT, 0.4f);
            this.speaker.say(Speaker.Priority.URGENT, firstHome ? "home.found" : "home.moved");
            this.speaker.say(Speaker.Priority.URGENT, "home.trait." + r.trait());
            return;
        }
    }

    // ------------------------------------------------------------ захист від загибелі
    @Override
    public void die(DamageSource source) {
        if (!this.level().isClientSide && com.retuzik.config.RetuzikConfig.flag(com.retuzik.config.RetuzikConfig.DEATH_PROTECTION, true)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            // як звичайний моб: падає (анімація смерті), а за 2 с відроджується
            if (this.reviveIn <= 0) {
                com.retuzik.RetuzikMod.LOGGER.info("[Retuzik] упав ({}), відродиться за 2 с", source.getMsgId());
                this.reviveIn = 40;
                this.deathTime = 0;
                this.pendingDeath = source;
                this.brain.stopAll();
                this.breaker.cancel();
                this.getNavigation().stop();
                this.setPosture(POSTURE_STAND);
                this.speaker.say(Speaker.Priority.URGENT, "death.fall");
            }
            return;
        }
        if (!this.level().isClientSide) {
            for (int i = 0; i < com.retuzik.inventory.CatInventory.SIZE; i++) {
                ItemStack st = this.inventory.storage.removeItemNoUpdate(i);
                if (!st.isEmpty()) this.spawnAtLocation(st);
            }
        }
        super.die(source);
    }

    @Nullable
    private DamageSource pendingDeath;

    /** Поки «мертвий» — лежить на боці (deathTime), не зникає; за 2 с — відродження. */
    @Override
    protected void tickDeath() {
        if (this.level().isClientSide) {
            if (this.deathTime < 20) this.deathTime++;
            return;
        }
        if (this.reviveIn <= 0) {
            super.tickDeath();
            return;
        }
        if (this.deathTime < 20) this.deathTime++;
        if (--this.reviveIn <= 0) {
            com.retuzik.RetuzikMod.LOGGER.info("[Retuzik] відроджується");
            this.deathTime = 0;
            DamageSource src = this.pendingDeath != null ? this.pendingDeath : this.damageSources().generic();
            this.pendingDeath = null;
            this.faint(src);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // на клієнті — після відродження прибрати нахил смерті
        if (this.level().isClientSide && this.getHealth() > 0 && this.deathTime > 0) this.deathTime = 0;
    }

    /** Відродитися (після 2 с «смерті»): удома / біля свого ліжка / біля гравця. */
    private void faint(DamageSource source) {
        this.setHealth(this.getMaxHealth() * 0.5f);
        this.clearFire();
        this.removeAllEffects();
        this.fallDistance = 0;
        this.setDeltaMovement(Vec3.ZERO);
        this.invulnerableTime = 60;
        this.brain.stopAll();
        this.breaker.cancel();
        long now = this.level().getGameTime();
        this.memory.record(MemoryEvent.NEAR_DEATH, source.getMsgId(), now, true);
        this.places.remember(com.retuzik.memory.Places.Kind.DANGER, this.level().dimension(), this.blockPosition());
        this.mind.emotions.add(com.retuzik.mind.Emotion.FEAR, 0.8f);
        this.mind.emotions.add(com.retuzik.mind.Emotion.SADNESS, 0.4f);
        // куди: додому (у цьому вимірі) → до гравця → до точки появи світу
        net.minecraft.core.BlockPos to = this.catBed();
        var home = this.places.home();
        if (to == null && home != null && home.dimension().equals(this.level().dimension())) to = home.pos();
        var p = this.level().getNearestPlayer(this, 128);
        if (to == null && p != null) to = p.blockPosition();
        boolean unsafe = this.getY() < this.level().getMinBuildHeight() || this.isInLava() || this.isOnFire()
                || source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE);
        if (to == null && unsafe) to = this.level().getSharedSpawnPos();
        if (to != null) {
            this.teleportTo(to.getX() + 0.5, to.getY() + 0.1, to.getZ() + 0.5);
        }
        this.speaker.say(Speaker.Priority.URGENT, "death.respawn", "near_death");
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
        // Shift + ПКМ — меню взаємодії (із будь-чим у руці). Дати предмет — викинути його поруч (Q).
        if (player.isShiftKeyDown()) {
            if (hand == net.minecraft.world.InteractionHand.MAIN_HAND && this.level().isClientSide) clientOpenMenu.accept(this);
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food != null && (this.isIncapacitated() || this.mind.dozing)) {
            // уві сні й непритомний не їсть: сплячого можна лише розбудити
            if (!this.level().isClientSide && this.mind.dozing && !this.isFainted()) {
                this.brain.stopAll();
                this.speaker.say(Speaker.Priority.URGENT, "woken_food");
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (food != null) {
            if (this.mind.needs.hunger < 0.08f) {
                return InteractionResult.PASS; // ситий — не бере
            }
            if (!this.level().isClientSide) {
                boolean wasHungry = this.mind.needs.hunger > 0.6f;
                boolean offended = this.mind.isOffended();
                this.mind.onFed(player, food.nutrition());
                this.memory.record(MemoryEvent.FED, typeKeyItem(stack), this.level().getGameTime());
                this.eatVisual(stack.copyWithCount(1));
                if (offended) {
                    this.mind.soften(0.4f);
                    this.speaker.say(Speaker.Priority.URGENT, "offended.food");
                } else {
                    this.speaker.say(Speaker.Priority.URGENT, wasHungry ? "thanks_food_hungry" : null, "thanks_food");
                }
                if (!player.getAbilities().instabuild) stack.shrink(1);
                this.getLookControl().setLookAt(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (stack.isEmpty() && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
            if (!this.level().isClientSide && this.petCooldown <= 0) {
                this.petCooldown = 20;
                if (this.mind.isOffended()) {
                    // ображений відвертається; але ласка потроху розтоплює
                    this.mind.soften(0.75f);
                    this.speaker.say(Speaker.Priority.NORMAL, "offended.pet");
                    return InteractionResult.sidedSuccess(false);
                }
                boolean wasAsleep = this.mind.dozing;
                this.mind.dozing = false; // погладили — прокинувся (і, може, знову задрімає)
                this.mind.onPetted(player);
                this.playVoice(com.retuzik.registry.ModSounds.Kind.PET);
                this.memory.record(MemoryEvent.PETTED, "", this.level().getGameTime());
                this.gainXp(com.retuzik.skill.Skill.FRIENDSHIP, 1);
                boolean shy = this.mind.relationship(player).trust < 0.25f;
                this.speaker.say(Speaker.Priority.NORMAL, wasAsleep ? "petted_asleep" : null, shy ? "petted_shy" : "petted");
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
            boolean wasAsleep = this.mind.dozing;
            this.mind.onHurt(amount, byPlayer);
            if (wasAsleep) this.brain.stopAll();
            long now = this.level().getGameTime();
            if (byPlayer != null) {
                this.memory.record(MemoryEvent.HURT_BY_PLAYER, "", now);
                this.speaker.say(Speaker.Priority.URGENT, "hurt_by_player", "hurt");
            } else {
                this.memory.record(MemoryEvent.HURT, source.getMsgId(), now);
                this.speaker.say(Speaker.Priority.URGENT, "hurt." + source.getMsgId(), "hurt");
                if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker && !(attacker instanceof Player)) {
                    this.observer.learnMobBehaviour(attacker.getType(), howHurt(source));
                }
                if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) || this.isInLava()) {
                    // обпікся — тепер оминає вогонь і лаву ще старанніше
                    this.setPathfindingMalus(PathType.DANGER_FIRE, 24.0f);
                    this.places.remember(com.retuzik.memory.Places.Kind.DANGER, this.level().dimension(), this.blockPosition());
                    if (this.memory.record(MemoryEvent.HURT, "learned_fire", now, false)) {
                        this.speaker.say(Speaker.Priority.URGENT, "learn.fire");
                    }
                }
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
        tag.put("Inventory", this.inventory.save(this.registryAccess()));
        tag.put("Knowledge", this.knowledge.save());
        tag.put("Skills", this.skills.save());
        tag.put("Places", this.places.save());
        tag.put("Order", this.orderState.save());
        tag.put("Combat", this.combatStats.save());
        tag.putFloat("HomeScore", this.homeScore);
        tag.putBoolean("Muted", this.muted);
        tag.put("SaidLines", this.speaker.saveRecent());
        tag.put("Plans", this.plans.save());
        tag.put("Hobbies", this.hobbies.save());
        if (this.buildJob != null) tag.put("BuildJob", this.buildJob.save());
        tag.put("Settings", this.settings.save());
        CompoundTag prog = new CompoundTag();
        this.progressStages.forEach((u, v) -> prog.putInt(u.toString(), v));
        tag.put("Progress", prog);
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
        if (tag.contains("Inventory")) this.inventory.load(tag.getList("Inventory", net.minecraft.nbt.Tag.TAG_COMPOUND), this.registryAccess());
        if (tag.contains("Knowledge")) this.knowledge.load(tag.getCompound("Knowledge"));
        if (tag.contains("Skills")) this.skills.load(tag.getCompound("Skills"));
        if (tag.contains("Places")) this.places.load(tag.getCompound("Places"));
        if (tag.contains("Order")) this.orderState.load(tag.getCompound("Order"));
        if (tag.contains("Combat")) this.combatStats.load(tag.getCompound("Combat"));
        this.homeScore = tag.getFloat("HomeScore");
        this.muted = tag.getBoolean("Muted");
        if (tag.contains("SaidLines")) this.speaker.loadRecent(tag.getIntArray("SaidLines"));
        if (tag.contains("Plans")) this.plans.load(tag.getCompound("Plans"));
        if (tag.contains("Hobbies")) this.hobbies.load(tag.getCompound("Hobbies"));
        this.buildJob = tag.contains("BuildJob") ? com.retuzik.build.BuildJob.load(tag.getCompound("BuildJob")) : null;
        if (tag.contains("Settings")) this.settings.load(tag.getCompound("Settings"));
        this.progressStages.clear();
        CompoundTag prog = tag.getCompound("Progress");
        for (String k : prog.getAllKeys()) {
            try {
                this.progressStages.put(java.util.UUID.fromString(k), prog.getInt(k));
            } catch (IllegalArgumentException ignored) {
                // зіпсований запис — пропускаємо
            }
        }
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
