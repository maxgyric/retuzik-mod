package com.retuzik.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Власне оформлення вікон (рамки, комірки, смужки) — малюється заливками, без чужих текстур. */
public final class UiDraw {
    public static final int TEXT = 0xFF3A3A3A;
    public static final int TEXT_LIGHT = 0xFFEDEDED;
    public static final int ACCENT = 0xFF5FB84A;

    private UiDraw() {}

    /** Світла панель з обʼємною рамкою. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF1E1E22);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC9C6BF);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0xFFF2EFE8);
        g.fill(x + 2, y + 2, x + 3, y + h - 2, 0xFFF2EFE8);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0xFF8C8981);
        g.fill(x + w - 3, y + 2, x + w - 2, y + h - 2, 0xFF8C8981);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFD6D3CC);
    }

    /** Заглиблена ділянка (під портрет, списки). */
    public static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF55524C);
        g.fill(x + 1, y + 1, x + w, y + h, 0xFFF5F2EB);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF2B2A28);
    }

    /** Комірка 18×18 під слот (x,y — лівий верхній кут самого предмета 16×16). */
    public static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF6E6B65);
        g.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        g.fill(x, y, x + 16, y + 16, 0xFF8E8B85);
    }

    /** Смужка 0..1 з підписом зліва. */
    public static void bar(GuiGraphics g, Font font, int x, int y, int w, Component label, float v, int color) {
        g.drawString(font, label, x, y, TEXT, false);
        int bx = x + 78, bw = w - 78;
        g.fill(bx, y + 1, bx + bw, y + 8, 0xFF55524C);
        g.fill(bx + 1, y + 2, bx + bw - 1, y + 7, 0xFF2B2A28);
        int fill = (int) ((bw - 2) * Math.max(0, Math.min(1, v)));
        if (fill > 0) g.fill(bx + 1, y + 2, bx + 1 + fill, y + 7, color);
    }
}
