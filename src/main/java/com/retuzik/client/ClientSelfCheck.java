package com.retuzik.client;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.loading.object.BakedAnimations;

import java.util.ArrayList;
import java.util.List;

/**
 * Самоперевірка клієнта при першому показі головного меню: чи GeckoLib завантажив модель і
 * анімації Ретузіка і чи є в моделі всі кістки, яких чекає код. Результат — у logs/latest.log
 * рядком "[Retuzik self-check]". У CI (властивість retuzik.smokeTest=true) гра після цього закривається.
 */
public final class ClientSelfCheck {
    private static boolean done;

    private ClientSelfCheck() {}

    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (done || !(event.getScreen() instanceof TitleScreen)) return;
        done = true;

        List<String> problems = new ArrayList<>();
        BakedGeoModel model = GeckoLibCache.getBakedModels().get(RetuzikMod.id("geo/entity/retuzik.geo.json"));
        BakedAnimations anims = GeckoLibCache.getBakedAnimations().get(RetuzikMod.id("animations/entity/retuzik.animation.json"));
        if (model == null) problems.add("модель не завантажилась");
        if (anims == null) problems.add("анімації не завантажились");

        if (model != null) {
            List<String> bones = new ArrayList<>(List.of("root", "body", "head", "arm_l", "arm_r", "leg_l", "leg_r",
                    "tail1", "tail2", "tail3", "ear_l", "ear_r", "mouth", "ctrl_face",
                    "eye_l", "eye_r", "shine_big_l", "shine_big_r", "shine_small_l", "shine_small_r"));
            for (String s : new String[]{"l", "r"}) {
                for (int r = 0; r < Expression.EYE_ROWS; r++) {
                    bones.add("eyerow_" + s + r);
                    bones.add("pupilrow_" + s + r);
                }
            }
            for (String b : bones) {
                if (model.getBone(b).isEmpty()) problems.add("немає кістки " + b);
            }
        }
        if (anims != null) {
            List<String> names = new ArrayList<>(RetuzikEntity.ACTIONS);
            names.addAll(List.of("idle", "walk", "run", "sit", "lie", "sleep", "swim", "jump", "fall"));
            for (String n : names) {
                if (anims.getAnimation("animation.retuzik." + n) == null) problems.add("немає анімації " + n);
            }
        }

        if (problems.isEmpty()) {
            RetuzikMod.LOGGER.info("[Retuzik self-check] OK: модель, {} анімацій, усі кістки на місці",
                    anims != null ? anims.animations().size() : 0);
        } else {
            RetuzikMod.LOGGER.error("[Retuzik self-check] FAILED: {}", String.join("; ", problems));
        }

        if (Boolean.getBoolean("retuzik.smokeTest")) {
            Minecraft.getInstance().stop();
        }
    }
}
