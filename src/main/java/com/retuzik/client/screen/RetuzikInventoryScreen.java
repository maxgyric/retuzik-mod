package com.retuzik.client.screen;

import com.retuzik.inventory.RetuzikMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Вікно інвентаря Ретузіка: броня, руки, рюкзак, портрет і інвентар гравця. */
public class RetuzikInventoryScreen extends AbstractContainerScreen<RetuzikMenu> {
    public RetuzikInventoryScreen(RetuzikMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 188;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = this.leftPos, y = this.topPos;
        UiDraw.panel(g, x, y, this.imageWidth, this.imageHeight);
        UiDraw.inset(g, x + 26, y + 17, 49, 72);
        for (Slot s : this.menu.slots) UiDraw.slot(g, x + s.x, y + s.y);
        if (this.menu.cat != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 27, y + 18, x + 74, y + 88, 28, 0.0625f,
                    mouseX, mouseY, this.menu.cat);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, 8, 6, UiDraw.TEXT, false);
        g.drawString(this.font, Component.translatable("retuzik.ui.backpack"), 98, 6, UiDraw.TEXT, false);
        g.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, UiDraw.TEXT, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        this.renderTooltip(g, mouseX, mouseY);
    }
}
