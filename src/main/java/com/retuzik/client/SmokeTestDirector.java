package com.retuzik.client;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.BodyPose;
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
    private record Shot(String name, Expression expr, BodyPose pose, float camAngle, float dist, float aim,
                        String action, int delay) {}

    private static final List<Shot> SHOTS = List.of(
            new Shot("01_front", Expression.NEUTRAL, BodyPose.STAND, 0, 2.6f, 0.8f, null, 40),
            new Shot("02_three_quarter", Expression.NEUTRAL, BodyPose.STAND, 35, 2.6f, 0.8f, null, 30),
            new Shot("03_side", Expression.NEUTRAL, BodyPose.STAND, 90, 2.6f, 0.8f, null, 30),
            new Shot("04_back", Expression.NEUTRAL, BodyPose.STAND, 180, 2.6f, 0.8f, null, 30),
            new Shot("05_face_neutral", Expression.NEUTRAL, BodyPose.STAND, 0, 1.25f, 1.3f, null, 30),
            new Shot("06_face_angry", Expression.ANGRY, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("07_face_cute", Expression.CUTE, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("08_face_happy", Expression.HAPPY, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("09_face_sad", Expression.SAD, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("10_face_scared", Expression.SCARED, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("11_face_surprised", Expression.SURPRISED, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("12_face_tired", Expression.TIRED, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("13_face_curious", Expression.CURIOUS, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("14_face_annoyed", Expression.ANNOYED, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("15_face_sleeping", Expression.SLEEPING, BodyPose.STAND, 0, 1.25f, 1.3f, null, 40),
            new Shot("16_sit", Expression.CALM, BodyPose.SIT, 30, 2.4f, 0.5f, null, 40),
            new Shot("17_lie", Expression.CALM, BodyPose.LIE, 60, 2.6f, 0.3f, null, 40),
            new Shot("18_sleep", Expression.SLEEPING, BodyPose.SLEEP, 30, 2.4f, 0.3f, null, 50),
            new Shot("19_wave", Expression.HAPPY, BodyPose.STAND, 20, 2.6f, 0.9f, "wave", 14),
            new Shot("20_yawn", Expression.NEUTRAL, BodyPose.STAND, 20, 2.6f, 0.9f, "yawn", 22),
            new Shot("21_dig", Expression.NEUTRAL, BodyPose.STAND, 60, 2.6f, 0.8f, "dig", 6),
            new Shot("22_startle", Expression.SCARED, BodyPose.STAND, 30, 2.6f, 0.8f, "startle", 4));

    private static boolean active;
    private static boolean worldRequested;
    private static int ticksInWorld;
    private static int shotIndex = -1;
    private static int waitLeft;
    private static int catId = -1;
    private static Vec3 catPos = Vec3.ZERO;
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

        mc.options.hideGui = true;
        if (shotIndex < 0) {
            spawnCat(mc);
            shotIndex = 0;
            applyShot(mc, SHOTS.get(0));
            return;
        }
        placeCamera(mc, SHOTS.get(shotIndex));
        if (--waitLeft > 0) return;

        Shot shot = SHOTS.get(shotIndex);
        Screenshot.grab(mc.gameDirectory, shot.name() + ".png", mc.getMainRenderTarget(),
                msg -> RetuzikMod.LOGGER.info("[Retuzik smoke] {}", msg.getString()));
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
        mc.options.fov().set(shot.dist() < 2 ? 50 : 60);
        placeCamera(mc, shot);
        mc.getSingleplayerServer().execute(() -> {
            if (!(mc.getSingleplayerServer().overworld().getEntity(catId) instanceof RetuzikEntity cat)) return;
            cat.setExpressionOverride(shot.expr());
            cat.setBodyPose(shot.pose());
            cat.setYRot(180);
            cat.setYBodyRot(180);
            cat.setYHeadRot(180);
            if (shot.action() != null) cat.triggerAction(shot.action());
        });
    }
}
