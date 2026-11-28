package com.retuzik.registry;

import com.retuzik.RetuzikMod;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RetuzikMod.MOD_ID);

    /** Яйце виклику — тимчасовий спосіб з'явитися в світі (пізніше буде «знайомство»). */
    public static final DeferredItem<DeferredSpawnEggItem> RETUZIK_SPAWN_EGG = ITEMS.register("retuzik_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.RETUZIK, 0x18171C, 0x6CCF4E, new Item.Properties()));

    private ModItems() {}

    public static void onCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(RETUZIK_SPAWN_EGG.get());
        }
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS || event.getTabKey() == CreativeModeTabs.COLORED_BLOCKS) {
            event.accept(ModBlocks.CAT_BED_ITEM.get());
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(ModBlocks.BELL.get());
    }
}
