package com.retuzik.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.retuzik.RetuzikMod;
import com.retuzik.client.hud.SpeechHud;
import com.retuzik.client.render.RetuzikRenderer;
import com.retuzik.client.screen.InteractionScreen;
import com.retuzik.client.screen.RetuzikInventoryScreen;
import com.retuzik.config.ClientConfig;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.registry.ModEntities;
import com.retuzik.registry.ModMenus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Клієнтська частина: рендер, інтерфейс, екрани. На сервері цей клас не завантажується. */
@Mod(value = RetuzikMod.MOD_ID, dist = Dist.CLIENT)
public final class RetuzikClient {
    public static final KeyMapping MENU_KEY = new KeyMapping("key.retuzik.menu", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, "key.categories.retuzik");
    /** Довідник про все в моді. */
    public static final KeyMapping GUIDE_KEY = new KeyMapping("key.retuzik.guide", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G, "key.categories.retuzik");

    public RetuzikClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener(RetuzikClient::registerRenderers);
        modBus.addListener(RetuzikClient::registerGuiLayers);
        modBus.addListener(RetuzikClient::registerScreens);
        modBus.addListener(RetuzikClient::registerKeys);
        NeoForge.EVENT_BUS.addListener(ClientSelfCheck::onScreenInit);
        NeoForge.EVENT_BUS.addListener(RetuzikClient::onClientTick);
        RetuzikEntity.clientOpenMenu = RetuzikClient::openMenu;
        if (SmokeTestDirector.enabled()) {
            NeoForge.EVENT_BUS.addListener(SmokeTestDirector::onScreenInit);
            NeoForge.EVENT_BUS.addListener(SmokeTestDirector::onClientTick);
        }
    }

    public static void openMenu(RetuzikEntity cat) {
        Minecraft.getInstance().setScreen(new InteractionScreen(cat));
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.RETUZIK.get(), RetuzikRenderer::new);
    }

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        // після смужок здоровʼя/їжі та назви предмета — щоб знати їхню висоту
        event.registerAbove(VanillaGuiLayers.SELECTED_ITEM_NAME, RetuzikMod.id("speech"), new SpeechHud());
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.RETUZIK.get(), RetuzikInventoryScreen::new);
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(MENU_KEY);
        event.register(GUIDE_KEY);
    }

    /** Клавіша меню: найближчий Ретузік, на якого дивишся або який поруч. */
    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (GUIDE_KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) mc.setScreen(new com.retuzik.client.screen.GuideScreen());
        }
        while (MENU_KEY.consumeClick()) {
            if (mc.player == null || mc.level == null || mc.screen != null) continue;
            RetuzikEntity target = mc.crosshairPickEntity instanceof RetuzikEntity r ? r : null;
            if (target == null) {
                double best = 16 * 16;
                for (RetuzikEntity c : mc.level.getEntitiesOfClass(RetuzikEntity.class, mc.player.getBoundingBox().inflate(16))) {
                    double d = c.distanceToSqr(mc.player);
                    if (d < best) {
                        best = d;
                        target = c;
                    }
                }
            }
            if (target != null) openMenu(target);
        }
    }
}
