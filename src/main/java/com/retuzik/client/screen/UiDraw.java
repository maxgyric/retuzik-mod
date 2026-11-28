package com.retuzik.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Власне оформлення вікон Ретузіка: темні панелі з кольоровими акцентами, заокруглені плашки,
 * смужки з відблиском — усе малюється заливками, без чужих текстур.
 */
public final class UiDraw {
    // старі кольори (інвентар-контейнер)
    public static final int TEXT = 0xFF3A3A3A;
    public static final int TEXT_LIGHT = 0xFFEDEDED;
    public static final int ACCENT = 0xFF5FB84A;

    // нова тема
    public static final int BG = 0xF2161A23;
    public static final int BG2 = 0xF21C2130;
    public static final int RAIL = 0xFF10131A;
    public static final int CARD = 0xFF202637;
    public static final int CARD_HI = 0xFF29314A;
    public static final int LINE = 0xFF333B52;
    public static final int FG = 0xFFE9EDF5;
    public static final int DIM = 0xFF8D96AB;
    public static final int FAINT = 0xFF5A6278;

    private UiDraw() {}

    // ---------------------------------------------------------------- колір
    public static int alpha(int color, float a) {
        int base = (color >>> 24) == 0 ? 255 : color >>> 24;
        int na = Mth.clamp((int) (base * a), 0, 255);
        return (na << 24) | (color & 0xFFFFFF);
    }

    public static int withAlpha(int rgb, int a) {
        return (Mth.clamp(a, 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    public static int mix(int c1, int c2, float t) {
        t = Mth.clamp(t, 0, 1);
        int a = (int) Mth.lerp(t, c1 >>> 24, c2 >>> 24);
        int r = (int) Mth.lerp(t, (c1 >> 16) & 255, (c2 >> 16) & 255);
        int g = (int) Mth.lerp(t, (c1 >> 8) & 255, (c2 >> 8) & 255);
        int b = (int) Mth.lerp(t, c1 & 255, c2 & 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int lighten(int c, float t) {
        return mix(c, (c & 0xFF000000) | 0xFFFFFF, t);
    }

    public static int darken(int c, float t) {
        return mix(c, c & 0xFF000000, t);
    }

    public static float easeOut(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    public static float easeOutBack(float t) {
        t = Mth.clamp(t, 0, 1);
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    // ---------------------------------------------------------------- фігури
    /** Прямокутник зі зрізаними кутами (схоже на заокруглений). */
    public static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w <= 2 || h <= 2) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Рамка 1 px зі зрізаними кутами. */
    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Картка: заливка + тонка рамка. */
    public static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        round(g, x, y, w, h, border);
        round(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    /** Головна панель вікна з градієнтом і кольоровою рамкою. */
    public static void window(GuiGraphics g, int x, int y, int w, int h, int accent) {
        // тінь
        round(g, x + 3, y + 4, w, h, 0x66000000);
        round(g, x - 1, y - 1, w + 2, h + 2, alpha(accent, 0.9f));
        g.fillGradient(x, y + 1, x + w, y + h - 1, BG2, BG);
        g.fill(x + 1, y, x + w - 1, y + 1, BG2);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, BG);
    }

    /** Горизонтальний градієнт (у GuiGraphics є лише вертикальний) — смугами по 2 px. */
    public static void hgradient(GuiGraphics g, int x, int y, int w, int h, int c1, int c2) {
        for (int i = 0; i < w; i += 2) {
            int c = mix(c1, c2, i / (float) Math.max(1, w));
            g.fill(x + i, y, Math.min(x + w, x + i + 2), y + h, c);
        }
    }

    /**
     * Смужка 0..1: темна основа, кольорова заливка з градієнтом, бігучий відблиск.
     * shine — фаза відблиску 0..1 (або &lt;0 без нього).
     */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float v, int color, float shine) {
        round(g, x, y, w, h, 0xFF0D1018);
        int fw = (int) ((w - 2) * Mth.clamp(v, 0, 1));
        if (fw > 0) {
            g.fillGradient(x + 1, y + 1, x + 1 + fw, y + h - 1, lighten(color, 0.25f), darken(color, 0.15f));
            g.fill(x + 1, y + 1, x + 1 + fw, y + 2, alpha(0xFFFFFFFF, 0.35f));
            if (shine >= 0) {
                int sx = x + 1 + (int) ((fw + 16) * shine) - 12;
                for (int i = 0; i < 8; i++) {
                    int px = sx + i;
                    if (px < x + 1 || px >= x + 1 + fw) continue;
                    float a = 0.35f * (1 - Math.abs(i - 3.5f) / 4f);
                    g.fill(px, y + 1, px + 1, y + h - 1, alpha(0xFFFFFFFF, a));
                }
            }
        }
    }

    /** Старий варіант смужки з підписом (для контейнера інвентаря). */
    public static void bar(GuiGraphics g, Font font, int x, int y, int w, Component label, float v, int color) {
        g.drawString(font, label, x, y, TEXT, false);
        int bx = x + 78, bw = w - 78;
        g.fill(bx, y + 1, bx + bw, y + 8, 0xFF55524C);
        g.fill(bx + 1, y + 2, bx + bw - 1, y + 7, 0xFF2B2A28);
        int fill = (int) ((bw - 2) * Math.max(0, Math.min(1, v)));
        if (fill > 0) g.fill(bx + 1, y + 2, bx + 1 + fill, y + 7, color);
    }

    /** Світла панель (контейнер інвентаря). */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF1E1E22);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC9C6BF);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0xFFF2EFE8);
        g.fill(x + 2, y + 2, x + 3, y + h - 2, 0xFFF2EFE8);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, 0xFF8C8981);
        g.fill(x + w - 3, y + 2, x + w - 2, y + h - 2, 0xFF8C8981);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFD6D3CC);
    }

    public static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF55524C);
        g.fill(x + 1, y + 1, x + w, y + h, 0xFFF5F2EB);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF2B2A28);
    }

    /** Комірка 18×18 (світла тема). */
    public static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF6E6B65);
        g.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        g.fill(x, y, x + 16, y + 16, 0xFF8E8B85);
    }

    /** Комірка темної теми (x,y — кут предмета 16×16). */
    public static void darkSlot(GuiGraphics g, int x, int y, int accent, boolean hover) {
        card(g, x - 2, y - 2, 20, 20, hover ? CARD_HI : 0xFF141824, hover ? accent : LINE);
    }

    // ---------------------------------------------------------------- предмети й текст
    public static void item(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        if (stack.isEmpty()) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** Обрізає рядок до ширини з «…». */
    public static FormattedCharSequence fit(Font font, Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width("…")));
        return net.minecraft.locale.Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of("…")));
    }

    /** Обрізати Component до ширини (з «…»), лишаючи стилі. */
    public static Component fitComponent(Font font, Component text, int width) {
        if (font.width(text) <= width) return text;
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width("…")));
        StringBuilder sb = new StringBuilder();
        cut.visit(part -> {
            sb.append(part);
            return java.util.Optional.empty();
        });
        return Component.literal(sb + "…");
    }

    /** Текст у меншому масштабі. */
    public static void small(GuiGraphics g, Font font, Component text, int x, int y, int color, float scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Плашка з текстом (чип). Повертає ширину. */
    public static int chip(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        int w = font.width(text) + 8;
        card(g, x, y, w, 12, alpha(color, 0.22f), alpha(color, 0.8f));
        g.drawString(font, text, x + 4, y + 2, lighten(color, 0.45f), false);
        return w;
    }
}
