package com.retuzik.registry;

import com.retuzik.RetuzikMod;
import com.retuzik.inventory.RetuzikMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RetuzikMod.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<RetuzikMenu>> RETUZIK =
            MENUS.register("retuzik", () -> IMenuTypeExtension.create(RetuzikMenu::client));

    private ModMenus() {}
}
