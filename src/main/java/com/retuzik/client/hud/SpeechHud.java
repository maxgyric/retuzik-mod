package com.retuzik.client.hud;

import com.retuzik.config.ClientConfig;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/**
 * Репліки Ретузіка — нерухомий напис унизу екрана, над панеллю предметів (як субтитри).
 * Одночасно показується лише одна репліка: найсвіжіша від найближчого кота в радіусі.
 * Плавно зʼявляється й зникає, переноситься на кілька рядків, кирилиця відображається шрифтом гри.
 */
public final class SpeechHud implements LayeredDraw.Layer {
    private static final int MAX_LINES = 3;
    private static final float FADE_IN = 0.25f, FADE_OUT = 0.6f;
    private static final int NAME_COLOR = 0x8CE06A;

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !ClientConfig.SPEECH_HUD.get()) return;
        long now = mc.level.getGameTime();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        double r = ClientConfig.SPEECH_RADIUS.get();

        RetuzikEntity speaker = null;
        for (RetuzikEntity cat : mc.level.getEntitiesOfClass(RetuzikEntity.class, mc.player.getBoundingBox().inflate(r))) {
            cat.updateClientSpeech(now);
            if (cat.clientSpeechStart < 0 || cat.clientSpeech.getString().isEmpty()) continue;
            if (age(cat, now, partial) > duration(cat)) continue;
            if (speaker == null || cat.clientSpeechStart > speaker.clientSpeechStart) speaker = cat;
        }
        if (speaker == null) return;

        float age = age(speaker, now, partial);
        float dur = duration(speaker);
        float alpha = Mth.clamp(Math.min(age / FADE_IN, (dur - age) / FADE_OUT), 0f, 1f);
        if (alpha < 0.05f) return;

        Font font = mc.font;
        int screenW = g.guiWidth(), screenH = g.guiHeight();
        int maxW = Math.min(300, screenW - 40);
        List<FormattedCharSequence> lines = font.split(speaker.clientSpeech, maxW);
        if (lines.size() > MAX_LINES) lines = lines.subList(0, MAX_LINES);
        Component name = speaker.getName();

        int textW = font.width(name);
        for (FormattedCharSequence l : lines) textW = Math.max(textW, font.width(l));
        int lineH = font.lineHeight + 1;
        int boxW = textW + 12;
        int boxH = 6 + lineH * (lines.size() + 1) + 2;
        // над хотбаром, смужками здоровʼя/їжі/броні й написом назви предмета
        int bars = Math.max(mc.gui.leftHeight, mc.gui.rightHeight);
        int bottom = Math.min(screenH - 76, screenH - bars - 24) - ClientConfig.SPEECH_OFFSET.get();
        int lift = (int) ((1f - Math.min(1f, age / FADE_IN)) * 4); // ледь «підпливає» на появі
        int x0 = (screenW - boxW) / 2;
        int y0 = bottom - boxH + lift;

        int a = (int) (alpha * 255);
        int bgA = (int) (alpha * 150);
        g.fill(x0, y0, x0 + boxW, y0 + boxH, bgA << 24);
        g.fill(x0, y0, x0 + 2, y0 + boxH, (a << 24) | NAME_COLOR);
        int ty = y0 + 4;
        g.drawString(font, name, x0 + 7, ty, (a << 24) | NAME_COLOR, false);
        ty += lineH;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, x0 + 7, ty, (a << 24) | 0xFFFFFF, false);
            ty += lineH;
        }
    }

    private static float age(RetuzikEntity cat, long now, float partial) {
        return (now - cat.clientSpeechStart + partial) / 20f;
    }

    private static float duration(RetuzikEntity cat) {
        float base = Mth.clamp(3f + cat.clientSpeech.getString().length() * 0.065f, 3.5f, 10f);
        return (float) (base * ClientConfig.SPEECH_DURATION.get());
    }
}
