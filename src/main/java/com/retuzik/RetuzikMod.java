package com.retuzik;

import com.mojang.logging.LogUtils;
import com.retuzik.command.RetuzikCommands;
import com.retuzik.registry.ModEntities;
import com.retuzik.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Точка входу мода «Ретузік».
 * Тут лише реєстрація: уся логіка живе в окремих пакетах (entity, client, command, ...).
 */
@Mod(RetuzikMod.MOD_ID)
public final class RetuzikMod {
    public static final String MOD_ID = "retuzik";
    public static final Logger LOGGER = LogUtils.getLogger();

    public RetuzikMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, com.retuzik.config.RetuzikConfig.SPEC);
        ModEntities.ENTITIES.register(modBus);
        com.retuzik.registry.ModBlocks.init();
        com.retuzik.registry.ModBlocks.BLOCKS.register(modBus);
        com.retuzik.registry.ModSounds.SOUNDS.register(modBus);
        ModItems.ITEMS.register(modBus);
        com.retuzik.registry.ModMenus.MENUS.register(modBus);
        modBus.addListener(com.retuzik.network.RetuzikNetwork::register);
        com.retuzik.event.RetuzikEvents.register();

        modBus.addListener(ModEntities::onAttributes);
        modBus.addListener(ModItems::onCreativeTabs);

        NeoForge.EVENT_BUS.addListener(RetuzikCommands::register);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.AddReloadListenerEvent e) ->
                e.addListener(new com.retuzik.dialogue.DialogueLibrary()));

        LOGGER.info("Ретузік завантажується");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
