package com.retuzik.knowledge;

import com.retuzik.craft.CraftingHelper;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.mind.Emotion;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * «Очі» системи пізнання світу (пп. 31–44 ТЗ). Раз на секунду (і частинами — рідше) дивиться,
 * що довкола: що гравець тримає в руках, що лежить на землі, які блоки в полі зору, в якому біомі,
 * вимірі й споруді вони зараз, які істоти поруч. Кожна зустріч записується в {@link Knowledge};
 * уголос Ретузік реагує лише на одну найцікавішу річ за раз, і лише якщо досі цього не робив.
 * Реакція залежить від досвіду: уперше — здивування й питання; потім — упізнавання, звʼязок
 * із уже відомим («це ж з алмазів!»), а на багато однакового — «ого, скільки».
 */
public final class WorldObserver {
    private final RetuzikEntity cat;
    private int tick;
    private Item lastMain;
    private Item lastOff;
    @Nullable
    private ResourceKey<Biome> lastBiome;
    private long biomeLeftAt;
    @Nullable
    private ResourceKey<Level> lastDim;
    public long dimEnteredAt;
    private boolean saidLongStay, saidFarFromPortal;
    @Nullable
    private ResourceLocation lastStructure;
    private final Map<String, Long> cooldown = new HashMap<>();
    private static final Map<Item, List<Item>> MATERIALS = new IdentityHashMap<>();
    /** Найцікавіша реакція цього циклу. */
    @Nullable
    private Candidate best;
    private Vec3 lastPlayerPos = Vec3.ZERO;
    private int playerIdleSeconds;
    private int playerBlocksBroken;
    private long playerBrokenWindowStart;
    private int playerBlocksPlaced;
    private double travelledSinceRest;
    private Vec3 lastCatPos = Vec3.ZERO;
    private final Map<Integer, Integer> stagesSeen = new HashMap<>();
    private long nextProgressCheck;
    private long nextPrepCheck;

    /** Реакція-кандидат: action повертає true, якщо репліка прозвучала; інакше спробуємо ще раз пізніше. */
    private record Candidate(float interest, java.util.function.BooleanSupplier action, long expires) {}

    public WorldObserver(RetuzikEntity cat) {
        this.cat = cat;
    }

    private long now() {
        return this.cat.level().getGameTime();
    }

    private float learning() {
        return this.cat.learning();
    }

    private boolean ready(String key, long ticks) {
        long t = this.cooldown.getOrDefault(key, -1000000L);
        if (now() - t < ticks) return false;
        this.cooldown.put(key, now());
        return true;
    }

    private void offer(float interest, java.util.function.BooleanSupplier action) {
        if (this.best == null || interest > this.best.interest) this.best = new Candidate(interest, action, now() + 200);
    }

    /** Раз на секунду (сервер). */
    public void tickSecond() {
        if (!(this.cat.level() instanceof ServerLevel level)) return;
        this.tick++;
        // (кандидат, запропонований подією між тіками, тут не губиться — виконається нижче)
        Player player = this.cat.brain().perception.player;
        boolean seesPlayer = player != null && this.cat.distanceTo(player) < 10 && this.cat.hasLineOfSight(player);

        this.observeDimension(level);
        if (seesPlayer) this.observeHeld(player);
        if (this.tick % 2 == 0) this.observeBiome(level);
        if (this.tick % 2 == 1) this.observeGround(level);
        if (this.tick % 3 == 0) this.observeBlocks(level);
        if (this.tick % 5 == 0) this.observeStructure(level);
        if (this.tick % 5 == 2) this.lookFarForStructures(level);
        this.senseDanger(level, player);
        if (this.tick % 2 == 0) this.observeCreatures(level);
        if (player != null) this.observePlayerBehaviour(player);
        if (player instanceof ServerPlayer sp && now() >= this.nextProgressCheck) {
            this.nextProgressCheck = now() + 1200;
            this.checkProgress(sp);
        }
        if (player instanceof ServerPlayer sp && now() >= this.nextPrepCheck && this.tick % 2 == 0) {
            this.checkPreparation(level, sp);
        }
        this.observeTravel();

        if (this.best != null && this.cat.brain().perception.threat < 0.25f) {
            // не вдалося сказати (щойно говорив) — спробує трохи згодом, поки реакція ще доречна
            if (this.best.action.getAsBoolean() || now() > this.best.expires) this.best = null;
        } else if (this.best != null && now() > this.best.expires) {
            this.best = null;
        }
    }

    // ------------------------------------------------------------ предмети
    private void observeHeld(Player player) {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (!main.isEmpty() && main.getItem() != this.lastMain) {
            this.lastMain = main.getItem();
            this.seeItem(main, Knowledge.Contact.EXAMINED, "held");
        }
        if (!off.isEmpty() && off.getItem() != this.lastOff) {
            this.lastOff = off.getItem();
            this.seeItem(off, Knowledge.Contact.EXAMINED, "held");
        }
    }

    private void observeGround(ServerLevel level) {
        for (ItemEntity ie : level.getEntitiesOfClass(ItemEntity.class, this.cat.getBoundingBox().inflate(6, 3, 6),
                e -> e.isAlive() && !e.getItem().isEmpty())) {
            String key = ContentClassifier.itemKey(ie.getItem().getItem());
            if (this.cat.knowledge().level(key) == KnowledgeLevel.UNKNOWN && this.cat.hasLineOfSight(ie)) {
                this.seeItem(ie.getItem(), Knowledge.Contact.SAW, "ground");
                break; // по одному за раз
            }
        }
    }

    /**
     * Ретузік зустрів предмет. source: held (гравець показав), ground, pickup (гравець підібрав),
     * given (дали в лапи), crafted, mined.
     */
    public void seeItem(ItemStack stack, Knowledge.Contact contact, String source) {
        if (stack.isEmpty()) return;
        Knowledge k = this.cat.knowledge();
        Item item = stack.getItem();
        String key = ContentClassifier.itemKey(item);
        KnowledgeLevel before = k.touch(key, contact, learning());
        String path = ContentClassifier.id(item).getPath();
        ContentKind kind = ContentClassifier.kind(stack);
        int stage = this.cat.progressStage();
        float value = ItemValue.of(stack, stage);
        SpeechArgs args = SpeechArgs.of("item", stack.getHoverName()).subject(key).count(stack.getCount());

        if (!k.commented(key)) {
            if (contact == Knowledge.Contact.SAW && value < 0.5f && this.cat.getRandom().nextFloat() > 0.35f) return;
            float interest = 0.3f + value * 0.5f + ContentClassifier.curiosityOf(kind) * 0.3f * (0.5f + this.cat.mind().personality().curiosity);
            Item material = this.knownMaterial(item);
            if (material != null) args.with("material", material.getDescription());
            boolean special = com.retuzik.dialogue.DialogueLibrary.has("item.first." + path);
            Speaker.Priority pr = value >= 0.75f || special ? Speaker.Priority.URGENT : Speaker.Priority.NORMAL;
            this.offer(interest + (special ? 0.3f : 0f), () -> {
                if (k.commented(key)) return true;
                String origin = ContentClassifier.origin(ContentClassifier.id(item)).name().toLowerCase(java.util.Locale.ROOT);
                boolean said = this.cat.speaker().say(pr, args,
                        "item.first." + path,
                        material != null ? "item.link." + kind.key : null,
                        material != null ? "item.link" : null,
                        "item.first." + kind.key + "." + origin,
                        "item.first." + kind.key,
                        "item.first");
                if (said) {
                    k.markCommented(key);
                    this.cat.mind().onSawSomethingNew(0.25f + value * 0.5f);
                    if (value >= 0.8f) this.cat.mind().emotions.add(Emotion.JOY, 0.3f);
                    boolean notable = value >= 0.6f || special;
                    this.cat.memory().record(notable ? MemoryEvent.FOUND_RARE : MemoryEvent.NEW_ITEM, key, now(), notable);
                    this.cat.gainXp(Skill.EXPLORATION, notable ? 4 : 1);
                    if ("held".equals(source) || "pickup".equals(source)) {
                        var p = this.cat.brain().perception.player;
                        if (p != null) this.cat.getLookControl().setLookAt(p, 30f, 30f);
                    }
                }
                return said;
            });
            return;
        }
        if (stack.getCount() >= 16 && value >= 0.3f && ready("many:" + key, 12000)) {
            this.offer(0.4f + value * 0.4f, () -> this.cat.speaker().say(Speaker.Priority.NORMAL, args,
                    "item.many." + path, "item.many." + kind.key, "item.many"));
            return;
        }
        if (stack.getItem() instanceof TieredItem && value < 0.12f && stage >= 3 && ready("outdated:" + key, 24000)) {
            this.offer(0.25f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, args, "item.outdated"); return true; });
            return;
        }
        if (value >= 0.5f && before.atLeast(KnowledgeLevel.INTERESTED) && ready("again:" + key, 9000)
                && this.cat.getRandom().nextFloat() < 0.35f) {
            this.offer(0.2f + value * 0.3f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, args,
                    "item.again." + path, "item.again." + kind.key, "item.again"); return true; });
        }
    }

    /** Відомий матеріал, з якого роблять цю річ («це ж з алмазів!»). Із справжніх рецептів. */
    @Nullable
    private Item knownMaterial(Item item) {
        List<Item> mats;
        synchronized (MATERIALS) {
            mats = MATERIALS.get(item);
        }
        if (mats == null) {
            mats = new ArrayList<>();
            String path = ContentClassifier.id(item).getPath();
            if (path.startsWith("netherite_") && !path.equals("netherite_ingot") && !path.equals("netherite_scrap")
                    && !path.equals("netherite_block")) {
                mats.add(net.minecraft.world.item.Items.NETHERITE_INGOT);
            }
            var recipes = CraftingHelper.recipesFor(this.cat.level(), item);
            if (!recipes.isEmpty()) {
                for (Ingredient ing : recipes.get(0).value().getIngredients()) {
                    ItemStack ex = CraftingHelper.example(ing);
                    if (!ex.isEmpty() && ex.getItem() != net.minecraft.world.item.Items.STICK && !mats.contains(ex.getItem())) {
                        mats.add(ex.getItem());
                    }
                }
            }
            synchronized (MATERIALS) {
                MATERIALS.put(item, mats);
            }
        }
        for (Item m : mats) {
            if (m != item && this.cat.knowledge().knows(ContentClassifier.itemKey(m), KnowledgeLevel.INTERESTED)) return m;
        }
        return null;
    }

    // ------------------------------------------------------------ блоки
    private void observeBlocks(ServerLevel level) {
        Vec3 eye = this.cat.getEyePosition();
        var rnd = this.cat.getRandom();
        for (int i = 0; i < 5; i++) {
            float yaw = this.cat.getYHeadRot() + (rnd.nextFloat() - 0.5f) * 200f;
            float pitch = -50f + rnd.nextFloat() * 80f;
            Vec3 dir = Vec3.directionFromRotation(pitch, yaw);
            // «Орлине око» (Уважність 8) — бачить удвічі далі
            Vec3 end = eye.add(dir.scale(com.retuzik.skill.SkillEffects.has(this.cat, Skill.PERCEPTION, "eagle_eye") ? 18 : 10));
            BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, this.cat));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            this.seeBlock(level, hit.getBlockPos(), level.getBlockState(hit.getBlockPos()));
        }
        BlockPos below = this.cat.blockPosition().below();
        this.seeBlock(level, below, level.getBlockState(below));
    }

    public void seeBlock(Level level, BlockPos pos, BlockState state) {
        if (state.isAir()) return;
        Knowledge k = this.cat.knowledge();
        String key = ContentClassifier.blockKey(state.getBlock());
        k.touch(key, Knowledge.Contact.SAW, learning());
        ContentKind kind = ContentClassifier.kind(state.getBlock());
        if (kind == ContentKind.ORE) this.cat.places().remember(Places.Kind.ORE, level.dimension(), pos);
        if (kind == ContentKind.WORKSTATION) this.rememberWorkstation(level, pos, state);
        if (k.commented(key)) {
            boolean oreEye = com.retuzik.skill.SkillEffects.has(this.cat, Skill.PERCEPTION, "ore_eye");
            if (kind == ContentKind.ORE && ready("ore_notice", oreEye ? 700 : 1800) && this.cat.getRandom().nextFloat() < (oreEye ? 0.95f : 0.5f)) {
                this.cat.gainXp(Skill.PERCEPTION, 2);
                SpeechArgs a = SpeechArgs.of("block", state.getBlock().getName()).subject(key);
                this.offer(0.35f, () -> this.cat.speaker().say(Speaker.Priority.NORMAL, a,
                        "ore.notice." + ContentClassifier.id(state.getBlock()).getPath(), "ore.notice"));
            }
            return;
        }
        float cur = ContentClassifier.curiosityOf(kind);
        boolean special = com.retuzik.dialogue.DialogueLibrary.has("block.first." + ContentClassifier.id(state.getBlock()).getPath());
        if (!special && cur < 0.5f && this.cat.getRandom().nextFloat() > this.cat.mind().personality().curiosity * 0.12f) return;
        if (!ready("block_comment", special ? 300 : 900)) return;
        String path = ContentClassifier.id(state.getBlock()).getPath();
        SpeechArgs a = SpeechArgs.of("block", state.getBlock().getName()).subject(key);
        String origin = ContentClassifier.origin(ContentClassifier.id(state.getBlock())).name().toLowerCase(java.util.Locale.ROOT);
        this.offer(0.2f + cur * 0.4f + (special ? 0.25f : 0), () -> {
            if (this.cat.speaker().say(special && cur > 0.6f ? Speaker.Priority.URGENT : Speaker.Priority.NORMAL, a,
                    "block.first." + path, "block.first." + kind.key + "." + origin, "block.first." + kind.key, "block.first")) {
                k.markCommented(key);
                this.cat.getLookControl().setLookAt(Vec3.atCenterOf(pos));
                this.cat.mind().onSawSomethingNew(0.2f + cur * 0.3f);
                if (special || cur >= 0.8f) this.cat.memory().record(MemoryEvent.NEW_BLOCK, key, now(), special);
                return true;
            }
            return false;
        });
    }

    private void rememberWorkstation(Level level, BlockPos pos, BlockState state) {
        String p = ContentClassifier.id(state.getBlock()).getPath();
        if (p.equals("crafting_table")) this.cat.places().remember(Places.Kind.CRAFTING_TABLE, level.dimension(), pos);
        else if (p.endsWith("furnace") || p.equals("smoker")) this.cat.places().remember(Places.Kind.FURNACE, level.dimension(), pos);
        else if (p.endsWith("chest") || p.equals("barrel")) this.cat.places().remember(Places.Kind.CHEST, level.dimension(), pos);
        else if (p.endsWith("_bed")) this.cat.places().remember(Places.Kind.BED, level.dimension(), pos);
    }

    // ------------------------------------------------------------ біоми, виміри, споруди
    private void observeBiome(ServerLevel level) {
        Holder<Biome> h = level.getBiome(this.cat.blockPosition());
        ResourceKey<Biome> key = h.unwrapKey().orElse(null);
        if (key == null || key.equals(this.lastBiome)) return;
        boolean firstObservation = this.lastBiome == null;
        this.lastBiome = key;
        ResourceLocation id = key.location();
        String kkey = "biome:" + id;
        Knowledge k = this.cat.knowledge();
        KnowledgeLevel before = k.touch(kkey, Knowledge.Contact.SAW, learning());
        SpeechArgs a = SpeechArgs.of("biome", Names.biome(id)).subject(kkey);
        if (!k.commented(kkey)) {
            boolean special = com.retuzik.dialogue.DialogueLibrary.has("biome.first." + id.getPath());
            this.offer(0.6f + (special ? 0.3f : 0), () -> {
                if (this.cat.speaker().say(special ? Speaker.Priority.URGENT : Speaker.Priority.NORMAL, a,
                        "biome.first." + id.getPath(), "biome.first")) {
                    k.markCommented(kkey);
                    this.cat.memory().record(MemoryEvent.VISITED_BIOME, id.toString(), now(), true);
                    this.cat.gainXp(Skill.EXPLORATION, 12);
                    this.cat.mind().onSawSomethingNew(0.5f);
                    if (id.getPath().equals("deep_dark")) this.cat.mind().onScaryEvent(0.5f);
                    return true;
                }
                return false;
            });
        } else if (!firstObservation && before.atLeast(KnowledgeLevel.NOTICED) && now() - this.biomeLeftAt > 6000
                && this.cat.getRandom().nextFloat() < 0.3f && ready("biome_back", 6000)) {
            this.offer(0.3f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, a, "biome.back." + id.getPath(), "biome.back"); return true; });
        }
        this.biomeLeftAt = now();
        // клімат
        float temp = h.value().getBaseTemperature();
        if (temp < 0.15f && ready("climate_cold", 24000)) {
            this.offer(0.3f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, "climate.cold"); return true; });
        } else if (temp > 1.5f && ready("climate_hot", 24000)) {
            this.offer(0.3f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, "climate.hot"); return true; });
        }
    }

    private void observeDimension(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        if (dim.equals(this.lastDim)) {
            this.observeDimensionStay(level);
            return;
        }
        boolean wasKnown = this.lastDim != null;
        this.lastDim = dim;
        this.dimEnteredAt = now();
        this.saidLongStay = false;
        this.saidFarFromPortal = false;
        ResourceLocation id = dim.location();
        String key = "dim:" + id;
        Knowledge k = this.cat.knowledge();
        KnowledgeLevel before = k.touch(key, Knowledge.Contact.USED, learning());
        if (wasKnown && !Level.OVERWORLD.equals(dim)) {
            // прийшли крізь портал: запамʼятати, де він
            this.cat.places().remember(Places.Kind.PORTAL, dim, this.cat.blockPosition());
        }
        if (!wasKnown && before != KnowledgeLevel.UNKNOWN) return; // просто завантажився світ
        SpeechArgs a = SpeechArgs.of("dim", Names.dimension(id)).subject(key);
        if (before == KnowledgeLevel.UNKNOWN && !Level.OVERWORLD.equals(dim)) {
            this.cat.memory().record(MemoryEvent.ENTERED_DIMENSION, id.toString(), now(), true);
            this.cat.gainXp(Skill.EXPLORATION, 40);
            this.cat.mind().onScaryEvent(Level.NETHER.equals(dim) ? 0.6f : 0.4f);
            this.cat.mind().onSawSomethingNew(1.0f);
            this.cat.speaker().say(Speaker.Priority.URGENT, a, "dim.first." + id.getPath(), "dim.first");
            k.markCommented(key);
        } else if (wasKnown) {
            this.cat.speaker().say(Speaker.Priority.URGENT, a, "dim.again." + id.getPath(), "dim.again");
        }
    }

    private void observeDimensionStay(ServerLevel level) {
        if (!Level.NETHER.equals(level.dimension())) return;
        long stay = now() - this.dimEnteredAt;
        if (!this.saidLongStay && stay > 20 * 60 * 15) {
            this.saidLongStay = true;
            this.cat.speaker().say(Speaker.Priority.NORMAL, "nether.long_stay");
        }
        BlockPos portal = this.cat.places().nearest(Places.Kind.PORTAL, level.dimension(), this.cat.blockPosition(), 100000);
        if (portal != null && !this.saidFarFromPortal && portal.distSqr(this.cat.blockPosition()) > 150 * 150) {
            this.saidFarFromPortal = true;
            this.cat.speaker().say(Speaker.Priority.NORMAL, "nether.far_from_portal");
        }
    }

    private void observeStructure(ServerLevel level) {
        StructureStart st = level.structureManager().getStructureWithPieceAt(this.cat.blockPosition(), h -> true);
        if (st == null || !st.isValid()) {
            this.lastStructure = null;
            return;
        }
        ResourceLocation id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(st.getStructure());
        if (id == null || id.equals(this.lastStructure)) return;
        this.lastStructure = id;
        String key = "structure:" + id;
        Knowledge k = this.cat.knowledge();
        k.touch(key, Knowledge.Contact.SAW, learning());
        SpeechArgs a = SpeechArgs.of("structure", Names.structure(id)).subject(key);
        if (!k.commented(key)) {
            this.offer(0.85f, () -> {
                if (this.cat.speaker().say(Speaker.Priority.URGENT, a, "structure.first." + id.getPath(), "structure.first")) {
                    k.markCommented(key);
                    this.cat.memory().record(MemoryEvent.FOUND_STRUCTURE, id.toString(), now(), true);
                    this.cat.gainXp(Skill.EXPLORATION, 20);
                    this.cat.mind().onSawSomethingNew(0.8f);
                    return true;
                }
                return false;
            });
        } else if (ready("structure_again:" + id, 12000)) {
            this.offer(0.3f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, a, "structure.again." + id.getPath(), "structure.again"); return true; });
        }
    }

    /** «Дослідник» (Дослідження 8): помічає споруди вдалині — за 24 блоки попереду. */
    private void lookFarForStructures(ServerLevel level) {
        if (!com.retuzik.skill.SkillEffects.has(this.cat, Skill.EXPLORATION, "explorer")) return;
        Vec3 ahead = this.cat.position().add(Vec3.directionFromRotation(0, this.cat.getYHeadRot()).scale(24));
        StructureStart st = level.structureManager().getStructureWithPieceAt(BlockPos.containing(ahead), h -> true);
        if (st == null || !st.isValid()) return;
        ResourceLocation id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(st.getStructure());
        if (id == null || this.cat.knowledge().commented("far:" + id) || this.cat.knowledge().commented("structure:" + id)) return;
        this.cat.knowledge().markCommented("far:" + id);
        SpeechArgs a = SpeechArgs.of("structure", Names.structure(id));
        this.offer(0.75f, () -> this.cat.speaker().say(Speaker.Priority.NORMAL, a, "structure.far"));
    }

    /** Уважність: «Насторожі» — попереджає про ворога; «Чуття небезпеки» — про лаву біля тебе. */
    private void senseDanger(ServerLevel level, @Nullable Player player) {
        if (com.retuzik.skill.SkillEffects.has(this.cat, Skill.PERCEPTION, "alert")) {
            LivingEntity foe = this.cat.brain().perception.scariest;
            if (foe != null && foe.isAlive() && ready("warn:" + foe.getId(), 1200) && ready("warn_any", 300)) {
                SpeechArgs a = SpeechArgs.of("mob", foe.getType().getDescription());
                this.cat.speaker().say(Speaker.Priority.URGENT, a, "danger.warn");
                this.cat.gainXp(Skill.PERCEPTION, 1);
            }
        }
        if (player != null && com.retuzik.skill.SkillEffects.has(this.cat, Skill.PERCEPTION, "danger_sense")
                && this.tick % 2 == 0 && ready("lava_check", 40)) {
            BlockPos c = player.blockPosition();
            for (BlockPos q : BlockPos.betweenClosed(c.offset(-3, -2, -3), c.offset(3, 1, 3))) {
                if (level.getFluidState(q).is(net.minecraft.tags.FluidTags.LAVA)) {
                    if (ready("lava_warn", 1200)) {
                        this.cat.speaker().say(Speaker.Priority.URGENT, "danger.lava");
                        this.cat.gainXp(Skill.PERCEPTION, 2);
                    }
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------ істоти
    private void observeCreatures(ServerLevel level) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.cat.getBoundingBox().inflate(14, 6, 14),
                x -> x != this.cat && x.isAlive() && !(x instanceof Player))) {
            EntityType<?> type = e.getType();
            String key = "mob:" + BuiltInRegistries.ENTITY_TYPE.getKey(type);
            Knowledge k = this.cat.knowledge();
            if (k.commented(key)) {
                k.touch(key, Knowledge.Contact.SAW, learning());
                continue;
            }
            if (!this.cat.hasLineOfSight(e)) continue;
            k.touch(key, Knowledge.Contact.SAW, learning());
            String t = RetuzikEntity.typeKey(type);
            boolean hostile = e instanceof Enemy || e.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
            SpeechArgs a = SpeechArgs.of("mob", type.getDescription()).subject(key);
            this.offer(hostile ? 0.9f : 0.55f, () -> {
                boolean said = this.cat.speaker().say(hostile ? Speaker.Priority.URGENT : Speaker.Priority.NORMAL, a,
                        hostile ? "first.mob." + t : "first.animal." + t,
                        hostile ? "first.creature.hostile" : (e instanceof Animal ? "first.creature.animal" : null),
                        "first.creature");
                if (said) {
                    k.markCommented(key);
                    this.cat.memory().record(MemoryEvent.NEW_CREATURE, key, now(), hostile);
                    this.cat.mind().onSawSomethingNew(0.4f);
                    this.cat.getLookControl().setLookAt(e, 30f, 30f);
                    if (hostile) this.cat.mind().onScaryEvent(0.25f);
                }
                return said;
            });
            break;
        }
    }

    /** Побачив, як поводиться істота (вона вдарила його чи гравця) — запамʼятав. */
    public void learnMobBehaviour(EntityType<?> type, String how) {
        String key = "mob:" + BuiltInRegistries.ENTITY_TYPE.getKey(type);
        Knowledge k = this.cat.knowledge();
        KnowledgeLevel before = k.touch(key, Knowledge.Contact.OBSERVED_USE, learning());
        String flag = "mobhow:" + BuiltInRegistries.ENTITY_TYPE.getKey(type) + ":" + how;
        if (!k.commented(flag)) {
            k.markCommented(flag);
            String t = RetuzikEntity.typeKey(type);
            SpeechArgs a = SpeechArgs.of("mob", type.getDescription()).subject(key);
            if (this.cat.speaker().say(Speaker.Priority.URGENT, a, "learn.mob." + t, "learn.mob." + how, "learn.mob")) {
                this.cat.memory().record(MemoryEvent.LEARNED_MOB, flag, now(), before.ordinal() < KnowledgeLevel.PURPOSE.ordinal());
            }
        }
    }

    // ------------------------------------------------------------ механіки (з подій гравця)
    /** Ретузік побачив, як гравець робить щось певне. @return рівень ДО цього. */
    public KnowledgeLevel observeMechanic(String mech) {
        Knowledge k = this.cat.knowledge();
        String key = "mech:" + mech;
        KnowledgeLevel before = k.touch(key, Knowledge.Contact.OBSERVED_USE, learning());
        if (!k.commented(key)) {
            if (this.cat.speaker().say(Speaker.Priority.NORMAL, "mech.first." + mech, "mech.first")) {
                k.markCommented(key);
                this.cat.mind().onSawSomethingNew(0.35f);
            }
        } else if (before == KnowledgeLevel.SURFACE && k.level(key) == KnowledgeLevel.PURPOSE) {
            if (this.cat.speaker().say(Speaker.Priority.NORMAL, "mech.understood." + mech, "mech.understood")) {
                this.cat.memory().record(MemoryEvent.LEARNED_MECHANIC, mech, now(), true);
            }
        }
        return before;
    }

    public void onPlayerCrafted(Player player, ItemStack result, net.minecraft.world.Container grid) {
        boolean table = grid.getContainerSize() >= 9;
        this.observeMechanic(table ? "crafting_table" : "crafting");
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack ing = grid.getItem(i);
            if (!ing.isEmpty()) this.cat.knowledge().touch(ContentClassifier.itemKey(ing.getItem()), Knowledge.Contact.OBSERVED_USE, learning());
        }
        this.cat.knowledge().touch(ContentClassifier.itemKey(result.getItem()), Knowledge.Contact.OBSERVED_USE, learning());
        // рецепт засвоюється поступово: кілька разів подивитися (менше — з навичкою майстрування)
        String rkey = CraftingHelper.recipeKey(result.getItem());
        Knowledge.Entry e = this.cat.knowledge().get(rkey);
        int need = Math.max(1, 3 - this.cat.skills().level(Skill.CRAFTING) / 3 - (learning() >= 2 ? 1 : 0));
        this.cat.knowledge().touch(rkey, Knowledge.Contact.OBSERVED_USE, learning());
        this.cat.gainXp(Skill.CRAFTING, 2);
        if (!this.cat.knowsRecipe(result.getItem()) && e.seen + 1 >= need) {
            this.cat.knowledge().raise(rkey, KnowledgeLevel.PURPOSE);
            this.cat.memory().record(MemoryEvent.LEARNED_RECIPE, rkey, now(), true);
            this.cat.speaker().say(Speaker.Priority.URGENT, SpeechArgs.of("item", result.getHoverName()), "learn.recipe");
        } else if (e.seen == 0) {
            this.seeItem(result, Knowledge.Contact.EXAMINED, "crafted");
        }
    }

    public void onPlayerSmelted(ItemStack result) {
        this.observeMechanic("smelting");
        this.cat.knowledge().touch(ContentClassifier.itemKey(result.getItem()), Knowledge.Contact.OBSERVED_USE, learning());
    }

    public void onPlayerBrokeBlock(Player player, BlockState state) {
        ItemStack tool = player.getMainHandItem();
        ContentKind kind = ContentClassifier.kind(state.getBlock());
        this.cat.knowledge().touch(ContentClassifier.blockKey(state.getBlock()), Knowledge.Contact.OBSERVED_USE, learning());
        if (!tool.isEmpty()) this.cat.knowledge().touch(ContentClassifier.itemKey(tool.getItem()), Knowledge.Contact.OBSERVED_USE, learning());
        if (kind == ContentKind.ORE) this.observeMechanic("mining");
        else if (kind == ContentKind.WOOD) this.observeMechanic("chopping");
        if (state.requiresCorrectToolForDrops()) this.observeMechanic("tool_tiers");
        // «ти давно вже копаєш»
        if (now() - this.playerBrokenWindowStart > 6000) {
            this.playerBrokenWindowStart = now();
            this.playerBlocksBroken = 0;
        }
        if (++this.playerBlocksBroken == 80) {
            this.cat.speaker().say(Speaker.Priority.NORMAL, "player.digging_long");
        }
    }

    public void onPlayerPlaced(BlockState state) {
        ContentKind kind = ContentClassifier.kind(state.getBlock());
        if (kind == ContentKind.MECHANISM) this.observeMechanic("redstone");
        if (state.getBlock() instanceof net.minecraft.world.level.block.CropBlock) this.observeMechanic("farming");
        if (++this.playerBlocksPlaced % 60 == 0) {
            this.cat.speaker().say(Speaker.Priority.NORMAL, "player.building");
        }
    }

    private void observePlayerBehaviour(Player player) {
        Vec3 p = player.position();
        if (p.distanceToSqr(this.lastPlayerPos) < 0.05) this.playerIdleSeconds++;
        else this.playerIdleSeconds = 0;
        this.lastPlayerPos = p;
        if (this.playerIdleSeconds == 90 && this.cat.distanceTo(player) < 16) {
            this.offer(0.4f, () -> { this.cat.speaker().say(Speaker.Priority.CHATTER, "player.idle"); return true; });
        }
        if (player.isFallFlying()) this.mechOnce("elytra_flight");
        if (player.isBlocking()) this.mechOnce("shield");
        if (player.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat) this.mechOnce("boat");
        if (player.getVehicle() instanceof net.minecraft.world.entity.vehicle.AbstractMinecart) this.mechOnce("minecart");
        if (player.getVehicle() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse) this.mechOnce("riding");
        if (player.getArmorValue() > 0) this.mechOnce("armor");
    }

    private void mechOnce(String mech) {
        if (ready("mech_seen:" + mech, 600)) this.observeMechanic(mech);
    }

    private void observeTravel() {
        Vec3 p = this.cat.position();
        if (this.lastCatPos != Vec3.ZERO) this.travelledSinceRest += Math.min(20, p.distanceTo(this.lastCatPos));
        this.lastCatPos = p;
        if ("rest".equals(this.cat.brain().currentId())) this.travelledSinceRest = 0;
        if (this.travelledSinceRest > 1500 && ready("long_trip", 12000)) {
            this.offer(0.35f, () -> this.cat.speaker().say(Speaker.Priority.NORMAL, "trip.long"));
        }
    }

    public void resetTravel() {
        this.travelledSinceRest = 0;
    }

    // ------------------------------------------------------------ прогрес і підготовка
    private void checkProgress(ServerPlayer sp) {
        int stage = PlayerProgress.stage(sp);
        int known = this.cat.progressStage(sp);
        if (stage > known) {
            this.cat.setProgressStage(sp, stage);
            if (known >= 0) {
                this.cat.memory().record(MemoryEvent.PROGRESS, String.valueOf(stage), now(), true);
                this.offer(0.7f, () -> this.cat.speaker().say(Speaker.Priority.NORMAL, "progress." + stage));

            }
        }
    }

    private void checkPreparation(ServerLevel level, ServerPlayer sp) {
        if (this.cat.distanceTo(sp) > 10) return;
        BlockPos c = sp.blockPosition();
        boolean netherPortal = false, endFrame = false;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3 && !netherPortal && !endFrame; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    BlockState s = level.getBlockState(m);
                    if (s.is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL)) netherPortal = true;
                    else if (s.is(net.minecraft.world.level.block.Blocks.END_PORTAL_FRAME)
                            || s.is(net.minecraft.world.level.block.Blocks.END_PORTAL)) endFrame = true;
                }
            }
        }
        if (!netherPortal && !endFrame) return;
        this.nextPrepCheck = now() + 12000;
        boolean toNether = netherPortal && Level.OVERWORLD.equals(level.dimension());
        String where = toNether ? "nether" : endFrame ? "end" : "back";
        if (where.equals("back")) {
            this.cat.speaker().say(Speaker.Priority.NORMAL, "prep.back_home");
            return;
        }
        boolean firstTime = !this.cat.knowledge().knows("dim:minecraft:the_" + where, KnowledgeLevel.NOTICED);
        int food = 0;
        for (int i = 0; i < sp.getInventory().getContainerSize(); i++) {
            ItemStack s = sp.getInventory().getItem(i);
            if (s.has(net.minecraft.core.component.DataComponents.FOOD)) food += s.getCount();
        }
        int armor = sp.getArmorValue();
        float hp = this.cat.getHealth() / this.cat.getMaxHealth();
        String problem = armor < 8 ? "no_armor" : food < 6 ? "no_food" : hp < 0.6f ? "cat_hurt"
                : this.cat.getMainHandItem().isEmpty() && where.equals("end") ? "no_weapon" : null;
        this.cat.speaker().say(Speaker.Priority.URGENT,
                firstTime ? "prep." + where + ".first" : null,
                problem != null ? "prep." + problem : null,
                problem != null ? null : "prep." + where + ".ready",
                "prep." + where);
    }
}
