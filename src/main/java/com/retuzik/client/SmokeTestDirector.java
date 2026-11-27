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
    private record Shot(String name, Expression expr, BodyPose pose, float catYaw, String action, int delay) {}

    private static final List<Shot> SHOTS = List.of(
            new Shot("01_front_neutral", Expression.NEUTRAL, BodyPose.STAND, 180, null, 40),
            new Shot("02_side", Expression.NEUTRAL, BodyPose.STAND, 90, null, 30),
            new Shot("03_back", Expression.NEUTRAL, BodyPose.STAND, 0, null, 30),
            new Shot("04_angry", Expression.ANGRY, BodyPose.STAND, 180, null, 40),
            new Shot("05_cute", Expression.CUTE, BodyPose.STAND, 180, null, 40),
            new Shot("06_happy", Expression.HAPPY, BodyPose.STAND, 180, null, 40),
            new Shot("07_sad", Expression.SAD, BodyPose.STAND, 180, null, 40),
            new Shot("08_scared", Expression.SCARED, BodyPose.STAND, 180, null, 40),
            new Shot("09_surprised", Expression.SURPRISED, BodyPose.STAND, 180, null, 40),
            new Shot("10_tired", Expression.TIRED, BodyPose.STAND, 180, null, 40),
            new Shot("11_curious", Expression.CURIOUS, BodyPose.STAND, 180, null, 40),
            new Shot("12_sit", Expression.CALM, BodyPose.SIT, 150, null, 40),
            new Shot("13_lie", Expression.CALM, BodyPose.LIE, 120, null, 40),
            new Shot("14_sleep", Expression.SLEEPING, BodyPose.SLEEP, 150, null, 50),
            new Shot("15_wave", Expression.HAPPY, BodyPose.STAND, 180, "wave", 14),
            new Shot("16_yawn", Expression.NEUTRAL, BodyPose.STAND, 160, "yawn", 22),
            new Shot("17_dig", Expression.NEUTRAL, BodyPose.STAND, 120, "dig", 6));

    private static boolean active;
    private static boolean worldRequested;
    private static int ticksInWorld;
    private static int shotIndex = -1;
    private static int waitLeft;
    private static int catId = -1;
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
        mc.player.setYRot(0);
        mc.player.setXRot(18);
        mc.getSingleplayerServer().execute(() -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            RetuzikEntity cat = ModEntities.RETUZIK.get().create(level);
            if (cat == null) return;
            cat.moveTo(p.x, p.y, p.z + 2.3, 180, 0);
            cat.setNoAi(true);
            level.addFreshEntity(cat);
            catId = cat.getId();
        });
    }

    private static void applyShot(Minecraft mc, Shot shot) {
        waitLeft = shot.delay();
        mc.player.setYRot(0);
        mc.player.setXRot(18);
        mc.getSingleplayerServer().execute(() -> {
            if (!(mc.getSingleplayerServer().overworld().getEntity(catId) instanceof RetuzikEntity cat)) return;
            cat.setExpressionOverride(shot.expr());
            cat.setBodyPose(shot.pose());
            cat.setYRot(shot.catYaw());
            cat.setYBodyRot(shot.catYaw());
            cat.setYHeadRot(shot.catYaw());
            if (shot.action() != null) cat.triggerAction(shot.action());
        });
    }
}
