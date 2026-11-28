package com.retuzik.event;

import com.retuzik.config.RetuzikConfig;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Emotion;
import com.retuzik.order.Order;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEnchantItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Події гри, за якими Ретузік спостерігає (пп. 34, 37–39, 41): що гравець скрафтив, переплавив,
 * підібрав, добув, поставив, з ким торгував; смерть босів; вибухи; перехід гравця в інший вимір
 * (кіт поруч іде слідом). Усе — лише якщо кіт поруч і бачить.
 */
public final class RetuzikEvents {
    /** Коти, що мають піти за гравцем у новий вимір. */
    private static final Map<UUID, List<UUID>> FOLLOWERS = new HashMap<>();

    private RetuzikEvents() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(RetuzikEvents::onCrafted);
        bus.addListener(RetuzikEvents::onSmelted);
        bus.addListener(RetuzikEvents::onPickup);
        bus.addListener(RetuzikEvents::onBreak);
        bus.addListener(RetuzikEvents::onPlace);
        bus.addListener(RetuzikEvents::onTrade);
        bus.addListener(RetuzikEvents::onFish);
        bus.addListener(RetuzikEvents::onBreed);
        bus.addListener(RetuzikEvents::onSleep);
        bus.addListener(RetuzikEvents::onEnchant);
        bus.addListener(RetuzikEvents::onAnvil);
        bus.addListener(RetuzikEvents::onTame);
        bus.addListener(RetuzikEvents::onDeath);
        bus.addListener(RetuzikEvents::onDamage);
        bus.addListener(RetuzikEvents::onExplosion);
        bus.addListener(RetuzikEvents::onJoin);
        bus.addListener(RetuzikEvents::onTravel);
        bus.addListener(RetuzikEvents::onChangedDimension);
        bus.addListener(LostPlayerTracker::tick);
        bus.addListener(RetuzikEvents::onJoinLevel);
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> giveBellOnce(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) LostPlayerTracker.onRespawn(sp);
        });
    }

    /** Коти поруч із гравцем, які його бачать. */
    public static List<RetuzikEntity> watchers(Entity near, double radius) {
        if (!(near.level() instanceof ServerLevel sl)) return List.of();
        List<RetuzikEntity> out = new ArrayList<>();
        for (RetuzikEntity c : sl.getEntitiesOfClass(RetuzikEntity.class, near.getBoundingBox().inflate(radius))) {
            if (c.isAlive() && c.hasLineOfSight(near)) out.add(c);
        }
        return out;
    }

    private static void onCrafted(PlayerEvent.ItemCraftedEvent e) {
        if (e.getEntity().level().isClientSide || e.getCrafting().isEmpty()) return;
        for (RetuzikEntity c : watchers(e.getEntity(), 10)) c.observer().onPlayerCrafted(e.getEntity(), e.getCrafting(), e.getInventory());
    }

    private static void onSmelted(PlayerEvent.ItemSmeltedEvent e) {
        if (e.getEntity().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getEntity(), 10)) c.observer().onPlayerSmelted(e.getSmelting());
    }

    private static void onPickup(ItemEntityPickupEvent.Post e) {
        if (e.getPlayer().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getPlayer(), 8)) c.observer().seeItem(e.getOriginalStack(), Knowledge.Contact.EXAMINED, "pickup");
    }

    private static void onBreak(BlockEvent.BreakEvent e) {
        Player p = e.getPlayer();
        if (p == null || p.level().isClientSide) return;
        for (RetuzikEntity c : watchers(p, 16)) {
            c.observer().onPlayerBrokeBlock(p, e.getState());
            c.playerWatch().onBroken(p, e.getState(), e.getPos());
        }
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof Player p) || p.level().isClientSide) return;
        if (e.getPlacedBlock().is(com.retuzik.registry.ModBlocks.CAT_BED.get()) && p.level() instanceof ServerLevel sl) {
            // котяче ліжко помічає кожен Ретузік поблизу, навіть якщо не бачив, як ставили
            for (RetuzikEntity c : sl.getEntitiesOfClass(RetuzikEntity.class, p.getBoundingBox().inflate(48))) {
                c.noticeCatBed(e.getPos(), true);
            }
        }
        for (RetuzikEntity c : watchers(p, 16)) {
            c.observer().onPlayerPlaced(e.getPlacedBlock());
            c.playerWatch().onPlaced(p, e.getPlacedBlock(), e.getPos());
        }
    }

    private static void onTrade(TradeWithVillagerEvent e) {
        if (e.getEntity().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getEntity(), 10)) {
            c.observer().observeMechanic("trading");
            c.observer().seeItem(e.getMerchantOffer().getResult(), Knowledge.Contact.EXAMINED, "trade");
        }
    }

    private static void onFish(ItemFishedEvent e) {
        if (e.getEntity().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getEntity(), 12)) c.observer().observeMechanic("fishing");
    }

    private static void onBreed(BabyEntitySpawnEvent e) {
        Player p = e.getCausedByPlayer();
        if (p == null || p.level().isClientSide) return;
        for (RetuzikEntity c : watchers(p, 12)) c.observer().observeMechanic("breeding");
    }

    private static void onSleep(CanPlayerSleepEvent e) {
        for (RetuzikEntity c : watchers(e.getEntity(), 12)) c.observer().observeMechanic("bed");
    }

    private static void onEnchant(PlayerEnchantItemEvent e) {
        if (e.getEntity().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getEntity(), 10)) c.observer().observeMechanic("enchanting");
    }

    private static void onAnvil(AnvilRepairEvent e) {
        if (e.getEntity().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getEntity(), 10)) c.observer().observeMechanic("anvil");
    }

    private static void onTame(AnimalTameEvent e) {
        if (e.getTamer() == null || e.getTamer().level().isClientSide) return;
        for (RetuzikEntity c : watchers(e.getTamer(), 12)) c.observer().observeMechanic("taming");
    }

    /**
     * Вороги помічають Ретузіка й нападають на нього, як на гравця. Працює й для мобів з інших модів,
     * якщо вони ворожі (Enemy або категорія MONSTER) і користуються звичайними цілями (goals).
     * Нейтральних (ендермен, зомбі-піглін) не чіпаємо — вони нападають лише коли їх розізлити.
     */
    /** Дзвіночок — одразу при першому вході у світ. */
    private static void giveBellOnce(Player p) {
        if (p.level().isClientSide) return;
        var root = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (root.getBoolean("RetuzikBellGiven")) return;
        root.putBoolean("RetuzikBellGiven", true);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, root);
        var bell = new net.minecraft.world.item.ItemStack(com.retuzik.registry.ModBlocks.BELL.get());
        if (!p.getInventory().add(bell)) p.drop(bell, false);
    }

    private static void onJoinLevel(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof net.minecraft.world.entity.PathfinderMob mob)) return;
        if (mob instanceof net.minecraft.world.entity.boss.wither.WitherBoss && e.getLevel() instanceof ServerLevel sl) {
            // візера щойно створили — страшно
            for (RetuzikEntity c : sl.getEntitiesOfClass(RetuzikEntity.class, mob.getBoundingBox().inflate(48))) {
                c.mind().emotions.add(Emotion.FEAR, 0.6f);
                c.speaker().say(Speaker.Priority.URGENT, "boss.wither.summoned", "boss.wither.first");
            }
        }
        if (mob instanceof RetuzikEntity || mob instanceof net.minecraft.world.entity.NeutralMob) return;
        boolean hostile = mob instanceof net.minecraft.world.entity.monster.Enemy
                || mob.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
        if (!hostile) return;
        try {
            mob.targetSelector.addGoal(3, new net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<>(
                    mob, RetuzikEntity.class, 10, true, false, c -> c instanceof RetuzikEntity r && !r.isIncapacitated()));
        } catch (RuntimeException ex) {
            // якийсь мод має власний ШІ без цілей — пропускаємо
        }
    }

    private static void onDeath(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.level().isClientSide) return;
        if (dead instanceof EnderDragon || dead instanceof WitherBoss) {
            for (RetuzikEntity c : dead.level().getEntitiesOfClass(RetuzikEntity.class, dead.getBoundingBox().inflate(200))) {
                c.bosses().onBossDied(dead);
            }
            return;
        }
        if (dead instanceof ServerPlayer p) {
            List<RetuzikEntity> cats = new ArrayList<>();
            for (RetuzikEntity c : dead.level().getEntitiesOfClass(RetuzikEntity.class, p.getBoundingBox().inflate(64))) {
                if (c.mind().relationshipOrNull(p.getUUID()) == null) continue;
                c.memory().record(MemoryEvent.PLAYER_HURT, "died", c.level().getGameTime(), true);
                c.mind().emotions.add(Emotion.SADNESS, 0.7f);
                c.mind().emotions.add(Emotion.FEAR, 0.35f);
                c.mind().dozing = false;
                c.speaker().say(Speaker.Priority.URGENT, "player.died");
                cats.add(c);
            }
            LostPlayerTracker.onPlayerDied(p, cats);
            return;
        }
        // бачив, як ти перемагаєш ворога чи полюєш — вчиться
        if (e.getSource().getEntity() instanceof Player killer) {
            boolean monster = dead instanceof net.minecraft.world.entity.monster.Enemy
                    || dead.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
            boolean animal = dead instanceof net.minecraft.world.entity.animal.Animal || dead instanceof net.minecraft.world.entity.animal.AbstractFish;
            for (RetuzikEntity c : watchers(killer, 16)) {
                if (monster) {
                    c.gainXp(com.retuzik.skill.Skill.COMBAT, 3);
                    c.gainXp(com.retuzik.skill.Skill.BRAVERY, 1);
                    if (c.getRandom().nextInt(3) == 0) c.speaker().say(Speaker.Priority.NORMAL,
                            com.retuzik.dialogue.SpeechArgs.of("mob", dead.getType().getDescription()), "watch.player_won");
                } else if (animal) {
                    c.gainXp(dead instanceof net.minecraft.world.entity.animal.AbstractFish ? com.retuzik.skill.Skill.FISHING
                            : com.retuzik.skill.Skill.HUNTING, 2);
                }
            }
        }
    }

    private static void onDamage(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof Player p) || p.level().isClientSide) return;
        if (!(e.getSource().getEntity() instanceof LivingEntity attacker) || attacker instanceof Player) return;
        for (RetuzikEntity c : watchers(p, 16)) {
            c.observer().learnMobBehaviour(attacker.getType(), RetuzikEntity.howHurt(e.getSource()));
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate e) {
        if (e.getLevel().isClientSide) return;
        Vec3 c = e.getExplosion().center();
        Entity src = e.getExplosion().getDirectSourceEntity();
        for (RetuzikEntity cat : e.getLevel().getEntitiesOfClass(RetuzikEntity.class, new net.minecraft.world.phys.AABB(c, c).inflate(24))) {
            cat.mind().onScaryEvent(0.6f);
            if (src instanceof net.minecraft.world.entity.monster.Creeper) {
                cat.observer().learnMobBehaviour(src.getType(), "explosion");
            } else if (src instanceof net.minecraft.world.entity.item.PrimedTnt) {
                cat.speaker().say(Speaker.Priority.URGENT, "explosion.tnt", "explosion");
            } else {
                cat.speaker().say(Speaker.Priority.URGENT, "explosion");
            }
        }
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || e.loadedFromDisk()) return;
        if (e.getEntity() instanceof net.minecraft.world.entity.LightningBolt bolt) {
            for (RetuzikEntity c : e.getLevel().getEntitiesOfClass(RetuzikEntity.class, bolt.getBoundingBox().inflate(32))) {
                c.mind().onScaryEvent(0.5f);
                c.speaker().say(Speaker.Priority.URGENT, "weather.lightning");
            }
        }
    }

    // ------------------------------------------------------------ іти за гравцем крізь портал
    private static void onTravel(EntityTravelToDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !RetuzikConfig.flag(RetuzikConfig.FOLLOW_THROUGH_PORTALS, true)) return; // і далі — налаштування кожного кота
        List<UUID> list = new ArrayList<>();
        for (RetuzikEntity c : p.serverLevel().getEntitiesOfClass(RetuzikEntity.class, p.getBoundingBox().inflate(16))) {
            if (!c.isAlive() || !c.settings().portals() || c.orderState().is(Order.STAY) || c.orderState().is(Order.HOME)) continue;
            if (c.mind().relationshipOrNull(p.getUUID()) == null) continue;
            list.add(c.getUUID());
        }
        if (!list.isEmpty()) FOLLOWERS.put(p.getUUID(), list);
    }

    private static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        List<UUID> list = FOLLOWERS.remove(p.getUUID());
        if (list == null) return;
        ServerLevel from = p.server.getLevel(e.getFrom());
        if (from == null) return;
        for (UUID id : list) {
            if (from.getEntity(id) instanceof RetuzikEntity c && c.isAlive()) {
                c.brain().stopAll();
                Entity moved = c.changeDimension(new DimensionTransition(p.serverLevel(), p.position().add(0.6, 0, 0.6),
                        Vec3.ZERO, p.getYRot(), 0f, DimensionTransition.DO_NOTHING));
                if (moved instanceof RetuzikEntity nc) {
                    nc.observer().dimEnteredAt = nc.level().getGameTime();
                }
            }
        }
    }
}
