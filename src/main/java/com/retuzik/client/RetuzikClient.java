package com.retuzik.client;

import com.retuzik.RetuzikMod;
import com.retuzik.client.hud.SpeechHud;
import com.retuzik.client.render.RetuzikRenderer;
import com.retuzik.config.ClientConfig;
import com.retuzik.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Клієнтська частина: рендер, інтерфейс, екрани. На сервері цей клас не завантажується. */
@Mod(value = RetuzikMod.MOD_ID, dist = Dist.CLIENT)
public final class RetuzikClient {
    public RetuzikClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener(RetuzikClient::registerRenderers);
        modBus.addListener(RetuzikClient::registerGuiLayers);
        NeoForge.EVENT_BUS.addListener(ClientSelfCheck::onScreenInit);
        if (SmokeTestDirector.enabled()) {
            NeoForge.EVENT_BUS.addListener(SmokeTestDirector::onScreenInit);
            NeoForge.EVENT_BUS.addListener(SmokeTestDirector::onClientTick);
        }
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.RETUZIK.get(), RetuzikRenderer::new);
    }

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        // після смужок здоровʼя/їжі та назви предмета — щоб знати їхню висоту
        event.registerAbove(VanillaGuiLayers.SELECTED_ITEM_NAME, RetuzikMod.id("speech"), new SpeechHud());
    }
}
