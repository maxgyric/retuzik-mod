package com.retuzik.client;

import com.retuzik.RetuzikMod;
import com.retuzik.client.render.RetuzikRenderer;
import com.retuzik.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Клієнтська частина: тут лише реєстрація рендерів. На сервері цей клас не завантажується. */
@Mod(value = RetuzikMod.MOD_ID, dist = Dist.CLIENT)
public final class RetuzikClient {
    public RetuzikClient(IEventBus modBus) {
        modBus.addListener(RetuzikClient::registerRenderers);
        NeoForge.EVENT_BUS.addListener(ClientSelfCheck::onScreenInit);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.RETUZIK.get(), RetuzikRenderer::new);
    }
}
