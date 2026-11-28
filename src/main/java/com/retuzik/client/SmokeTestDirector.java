package com.retuzik.client;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;

/**
 * Лише для CI (властивість retuzik.smokeTest=true): створює плаский світ, ставить Ретузіка перед
 * камерою і робить скриншоти виразів, поз і дій у run/screenshots/. Потім закриває гру.
 * У звичайній грі цей клас нічого не робить.
 */
public final class SmokeTestDirector {
    /** camAngle — звідки дивиться камера навколо кота (0 — спереду, 90 — збоку), dist — відстань, aim — висота точки погляду. */
    /**
     * camAngle — звідки дивиться камера навколо кота (0 — спереду, 90 — збоку), dist — відстань,
     * aim — висота точки погляду, walk — кіт іде вперед під час кадру.
     */
    private record Shot(String name, Expression expr, float camAngle, float dist, float aim,
                        String action, boolean walk, int delay) {}

    private static final List<Shot> SHOTS = List.of(
            new Shot("01_front", Expression.NEUTRAL, 0, 2.6f, 0.8f, null, false, 40),
            new Shot("02_three_quarter", Expression.NEUTRAL, 35, 2.6f, 0.8f, null, false, 30),
            new Shot("03_side", Expression.NEUTRAL, 90, 2.6f, 0.8f, null, false, 30),
            new Shot("04_back", Expression.NEUTRAL, 180, 2.6f, 0.8f, null, false, 30),
            new Shot("05_face_neutral", Expression.NEUTRAL, 0, 1.25f, 1.3f, null, false, 30),
            new Shot("06_face_angry", Expression.ANGRY, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("07_face_cute", Expression.CUTE, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("08_face_happy", Expression.HAPPY, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("09_face_sad", Expression.SAD, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("10_face_scared", Expression.SCARED, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("11_face_surprised", Expression.SURPRISED, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("12_face_tired", Expression.TIRED, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("13_face_curious", Expression.CURIOUS, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("14_face_annoyed", Expression.ANNOYED, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("15_face_sleeping", Expression.SLEEPING, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("15b_face_hurt", Expression.HURT, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("15c_face_love", Expression.LOVE, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("15d_face_offended", Expression.OFFENDED, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("15e_face_excited", Expression.EXCITED, 0, 1.25f, 1.3f, null, false, 40),
            new Shot("16_walk", Expression.NEUTRAL, 70, 3.2f, 0.8f, null, true, 16),
            new Shot("17_swing", Expression.ANGRY, 35, 2.6f, 0.9f, "swing", false, 2),
            new Shot("18_dig", Expression.NEUTRAL, 60, 2.6f, 0.8f, "dig", false, 5),
            new Shot("19_eat", Expression.HAPPY, 25, 2.2f, 1.0f, "eat", false, 14),
            new Shot("20_speech", Expression.HAPPY, 0, 3.0f, 1.3f, "speak", false, 20),
            new Shot("21_equipment", Expression.CURIOUS, 35, 2.6f, 0.9f, "equip", false, 20),
            new Shot("22_equipment_side", Expression.NEUTRAL, 100, 2.6f, 0.9f, null, false, 20),
            new Shot("22b_held_side", Expression.NEUTRAL, -90, 2.6f, 0.9f, null, false, 20),
            new Shot("23_menu_orders", Expression.HAPPY, 0, 3.0f, 1.0f, "menu:0", false, 30),
            new Shot("24_menu_status", Expression.CALM, 0, 3.0f, 1.0f, "menu:1", false, 30),
            new Shot("25_menu_skills", Expression.NEUTRAL, 0, 3.0f, 1.0f, "menu:2", false, 30),
            new Shot("26_menu_knowledge", Expression.CURIOUS, 0, 3.0f, 1.0f, "menu:3", false, 30),
            new Shot("27_menu_journal", Expression.NEUTRAL, 0, 3.0f, 1.0f, "menu:4", false, 30),
            new Shot("27b_menu_inventory", Expression.HAPPY, 0, 3.0f, 1.0f, "menu:5", false, 30),
            new Shot("27c_menu_settings", Expression.CALM, 0, 3.0f, 1.0f, "menu:6", false, 30),
            new Shot("28_inventory", Expression.CUTE, 0, 3.0f, 1.0f, "inventory", false, 30),
            new Shot("29_guide_skills", Expression.NEUTRAL, 0, 3.0f, 1.0f, "guide:6", false, 30),
            new Shot("30_guide_sleep", Expression.NEUTRAL, 0, 3.0f, 1.0f, "guide:3", false, 30),
            new Shot("31_sit", Expression.TIRED, 60, 2.8f, 0.5f, "posture:1", false, 25),
            new Shot("32_sleep_bed", Expression.SLEEPING, 35, 2.8f, 0.3f, "posture:2", false, 25),
            new Shot("33_crouch", Expression.SURPRISED, 70, 2.6f, 0.8f, "crouch", false, 15),
            new Shot("33b_swim", Expression.HAPPY, 60, 2.8f, 0.9f, "swim", false, 20),
            new Shot("33c_boat", Expression.HAPPY, 60, 3.2f, 1.2f, "boat", false, 20),
            new Shot("34_faint", Expression.SLEEPING, 35, 2.8f, 0.3f, "posture:3", false, 25),
            new Shot("35_death", Expression.HURT, 70, 2.8f, 0.6f, "die", false, 6),
            new Shot("36_death_late", Expression.HURT, 70, 2.8f, 0.6f, null, false, 12));

    private static boolean active;
    private static boolean worldRequested;
    private static int ticksInWorld;
    private static int shotIndex = -1;
    private static int waitLeft;
    private static int catId = -1;
    private static Vec3 catPos = Vec3.ZERO;
    /** Скільки тіків камера «осідає» на новому місці, перш ніж запускати дію. */
    private static final int SETTLE = 20;
    private static int settleLeft;
    private static boolean quitting;

    private SmokeTestDirector() {}

    public static boolean enabled() {
        return Boolean.getBoolean("retuzik.smokeTest");
    }

    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!enabled() || worldRequested) return;
        worldRequested = true;
        active = true;
        Minecraft mc = Minecraft.getInstance();
        mc.options.renderDistance().set(4);
        LevelSettings settings = new LevelSettings("retuzik_ci", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("retuzik_ci", settings, new WorldOptions(1L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(),
                event.getScreen());
        RetuzikMod.LOGGER.info("[Retuzik smoke] створюю тестовий світ");
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        if (!active || quitting) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        ticksInWorld++;
        if (ticksInWorld < 80) return;

        if (shotIndex < 0) {
            mc.options.hideGui = true;
            spawnCat(mc);
            shotIndex = 0;
            applyShot(mc, SHOTS.get(0));
            return;
        }
        Shot cur = SHOTS.get(shotIndex);
        // інтерфейс ховаємо, крім кадрів, де перевіряємо саме його (репліки, меню, інвентар)
        String act = cur.action();
        mc.options.hideGui = act == null || !(act.startsWith("speak") || act.startsWith("menu") || act.equals("inventory") || act.startsWith("guide"));
        placeCamera(mc, cur);
        if (cur.walk()) {
            mc.getSingleplayerServer().execute(() -> {
                if (mc.getSingleplayerServer().overworld().getEntity(catId) instanceof RetuzikEntity cat) {
                    // без ШІ кіт сам не ходить — переставляємо його потроху, як при ході
                    cat.moveTo(cat.getX(), cat.getY(), cat.getZ() - 0.13, 180, 0);
                }
            });
        }
        if (settleLeft > 0) {
            if (--settleLeft == 0 && cur.action() != null) {
                if (cur.action().startsWith("guide:")) {
                    mc.setScreen(new com.retuzik.client.screen.GuideScreen(Integer.parseInt(cur.action().substring(6))));
                    return;
                }
                if (cur.action().startsWith("menu:") && mc.level.getEntity(catId) instanceof RetuzikEntity clientCat) {
                    mc.setScreen(new com.retuzik.client.screen.InteractionScreen(clientCat,
                            Integer.parseInt(cur.action().substring(5))));
                    return;
                }
                mc.getSingleplayerServer().execute(() -> {
                    if (mc.getSingleplayerServer().overworld().getEntity(catId) instanceof RetuzikEntity cat) {
                        if ("equip".equals(cur.action())) {
                            cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                            cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH));
                            cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                            cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
                            cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_LEGGINGS));
                            cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS));
                            // трохи «досвіду», щоб екрани не були порожні
                            cat.inventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 5));
                            cat.inventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 12));
                            cat.skills().setLevel(com.retuzik.skill.Skill.GATHERING, 3);
                            cat.skills().setLevel(com.retuzik.skill.Skill.COMBAT, 2);
                            cat.skills().setLevel(com.retuzik.skill.Skill.SURVIVAL, 4);
                            cat.skills().setLevel(com.retuzik.skill.Skill.FORAGING, 3);
                            cat.skills().setLevel(com.retuzik.skill.Skill.FRIENDSHIP, 5);
                            cat.inventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SWEET_BERRIES, 9));
                            cat.inventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
                            cat.knowledge().raise("recipe:minecraft:wooden_pickaxe", com.retuzik.knowledge.KnowledgeLevel.PURPOSE);
                            cat.knowledge().raise("recipe:minecraft:stick", com.retuzik.knowledge.KnowledgeLevel.PURPOSE);
                            cat.observer().seeItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND),
                                    com.retuzik.knowledge.Knowledge.Contact.EXAMINED, "given");
                            // плани, про які «розповів», — щоб журнал показав підказки, як їх здійснити
                            cat.plans().tick2s();
                            cat.plans().toldAt = cat.level().getGameTime();
                        } else if (cur.action().startsWith("posture:")) {
                            if (cat.getVehicle() != null) {
                                var v = cat.getVehicle();
                                cat.stopRiding();
                                v.discard();
                                cat.moveTo(catPos.x, catPos.y, catPos.z, 180, 0);
                            }
                            byte pz = Byte.parseByte(cur.action().substring(8));
                            cat.setPose(net.minecraft.world.entity.Pose.STANDING);
                            if (pz == RetuzikEntity.POSTURE_SLEEP) {
                                net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(catPos);
                                mc.getSingleplayerServer().overworld().setBlockAndUpdate(bp, com.retuzik.registry.ModBlocks.CAT_BED.get().defaultBlockState());
                                cat.moveTo(catPos.x, catPos.y + 0.19, catPos.z, 180, 0);
                            } else {
                                mc.getSingleplayerServer().overworld().setBlockAndUpdate(net.minecraft.core.BlockPos.containing(catPos),
                                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                            }
                            if (pz == RetuzikEntity.POSTURE_FAINT) cat.faintFromExhaustion(20);
                            else cat.setPosture(pz);
                        } else if ("crouch".equals(cur.action())) {
                            cat.setPosture(RetuzikEntity.POSTURE_STAND);
                            cat.crouchFor(200);
                            cat.setPose(net.minecraft.world.entity.Pose.CROUCHING);
                        } else if ("swim".equals(cur.action()) || "boat".equals(cur.action())) {
                            var lvl = mc.getSingleplayerServer().overworld();
                            cat.setPosture(RetuzikEntity.POSTURE_STAND);
                            cat.setPose(net.minecraft.world.entity.Pose.STANDING);
                            boolean swim = "swim".equals(cur.action());
                            net.minecraft.core.BlockPos c = net.minecraft.core.BlockPos.containing(catPos);
                            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                                lvl.setBlockAndUpdate(c.offset(dx, 0, dz), swim ? net.minecraft.world.level.block.Blocks.WATER.defaultBlockState()
                                        : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                            }
                            if (!swim) {
                                var boat = net.minecraft.world.entity.EntityType.BOAT.create(lvl);
                                boat.moveTo(catPos.x, catPos.y, catPos.z, 180, 0);
                                lvl.addFreshEntity(boat);
                                cat.startRiding(boat, true);
                            }
                            cat.playVoice(com.retuzik.registry.ModSounds.Kind.JOY);
                        } else if ("die".equals(cur.action())) {
                            if (cat.getVehicle() != null) {
                                var v = cat.getVehicle();
                                cat.stopRiding();
                                v.discard();
                            }
                            cat.moveTo(catPos.x, catPos.y, catPos.z, 180, 0);
                            cat.setPosture(RetuzikEntity.POSTURE_STAND);
                            cat.setPose(net.minecraft.world.entity.Pose.STANDING);
                            cat.hurt(cat.damageSources().generic(), 1000f);
                            RetuzikMod.LOGGER.info("[Retuzik smoke] die: hp {} dead {} removed {} pos {}", cat.getHealth(), cat.isDeadOrDying(), cat.isRemoved(), cat.position());
                        } else if ("inventory".equals(cur.action())) {
                            var sp = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
                            cat.openInventoryFor(sp);
                        } else if ("speak".equals(cur.action())) {
                            cat.speak(net.minecraft.network.chat.Component.literal("Ого, это что, ")
                                    .append(net.minecraft.world.item.Items.DIAMOND.getDescription())
                                    .append("? Проверка букв: ёжик, щука, ъ. Здесь так интересно, всё квадратное!"));
                        } else {
                            cat.triggerAction(cur.action());
                        }
                    }
                });
            }
            return;
        }
        if (--waitLeft > 0) return;

        Shot shot = SHOTS.get(shotIndex);
        Screenshot.grab(mc.gameDirectory, shot.name() + ".png", mc.getMainRenderTarget(),
                msg -> RetuzikMod.LOGGER.info("[Retuzik smoke] {}", msg.getString()));
        if (mc.screen != null) mc.setScreen(null);
        shotIndex++;
        if (shotIndex >= SHOTS.size()) {
            quitting = true;
            RetuzikMod.LOGGER.info("[Retuzik smoke] готово, {} скриншотів", SHOTS.size());
            mc.stop();
            return;
        }
        applyShot(mc, SHOTS.get(shotIndex));
    }

    private static void spawnCat(Minecraft mc) {
        Vec3 p = mc.player.position();
        catPos = new Vec3(Math.floor(p.x) + 0.5, p.y, Math.floor(p.z) + 3.5);
        mc.player.getAbilities().flying = true;
        mc.getSingleplayerServer().execute(() -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            RetuzikEntity cat = ModEntities.RETUZIK.get().create(level);
            if (cat == null) return;
            cat.moveTo(catPos.x, catPos.y, catPos.z, 180, 0);
            cat.setYHeadRot(180);
            cat.setYBodyRot(180);
            cat.setNoAi(true);
            level.addFreshEntity(cat);
            catId = cat.getId();
        });
    }

    /** Ставить камеру (гравця) по колу навколо кота, кіт завжди дивиться на північ (yaw 180). */
    private static void placeCamera(Minecraft mc, Shot shot) {
        double a = Math.toRadians(shot.camAngle());
        // перед кота — це -Z; обертаємо точку (0, 0, -dist) навколо Y
        double cx = catPos.x - Math.sin(a) * shot.dist();
        double cz = catPos.z - Math.cos(a) * shot.dist();
        double eye = mc.player.getEyeHeight();
        double camY = catPos.y + shot.aim() + 0.25 - eye;
        double dx = catPos.x - cx, dz = catPos.z - cz;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float pitch = (float) Math.toDegrees(Math.atan2((camY + eye) - (catPos.y + shot.aim()), horiz));
        mc.player.getAbilities().flying = true;
        mc.player.setDeltaMovement(Vec3.ZERO);
        mc.player.moveTo(cx, camY, cz, yaw, pitch);
        mc.player.setYHeadRot(yaw);
    }

    private static void applyShot(Minecraft mc, Shot shot) {
        waitLeft = shot.delay();
        settleLeft = shot.action() != null ? SETTLE : 0;
        mc.options.fov().set(shot.dist() < 2 ? 50 : 60);
        placeCamera(mc, shot);
        mc.getSingleplayerServer().execute(() -> {
            if (!(mc.getSingleplayerServer().overworld().getEntity(catId) instanceof RetuzikEntity cat)) return;
            cat.setExpressionOverride(shot.expr());
            cat.moveTo(catPos.x, catPos.y, catPos.z + (shot.walk() ? 1.0 : 0.0), 180, 0);
            cat.setYRot(180);
            cat.setYBodyRot(180);
            cat.setYHeadRot(180);
        });
    }
}
