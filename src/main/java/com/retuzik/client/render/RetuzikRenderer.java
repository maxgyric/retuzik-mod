package com.retuzik.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.List;

public class RetuzikRenderer extends GeoEntityRenderer<RetuzikEntity> {
    /** Трохи нижчий за гравця: 0.875 від зросту Стіва. */
    public static final float MODEL_SCALE = 0.875f;

    // бульбашка з репліками
    private static final int MAX_WIDTH = 160;
    private static final int MAX_LINES = 4;
    private static final double MAX_DIST_SQR = 24 * 24;

    public RetuzikRenderer(EntityRendererProvider.Context context) {
        super(context, new RetuzikModel());
        this.withScale(MODEL_SCALE);
        this.shadowRadius = 0.4f;
    }

    @Override
    public void render(RetuzikEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        this.renderSpeech(entity, partialTick, poseStack, bufferSource, packedLight);
    }

    /**
     * Репліка над головою: плавно зʼявляється й зникає, переноситься на кілька рядків,
     * обрізається, якщо задовга. Кирилицю шрифт Minecraft підтримує.
     */
    private void renderSpeech(RetuzikEntity e, float partialTick, PoseStack ps, MultiBufferSource buf, int light) {
        int id = e.getSpeechId();
        String text = e.getSpeech();
        long now = e.level().getGameTime();
        if (id != e.clientSpeechId) {
            e.clientSpeechId = id;
            e.clientSpeechStart = now;
            e.clientSpeech = text;
        }
        if (e.clientSpeech.isEmpty() || id == 0) return;
        if (this.entityRenderDispatcher.distanceToSqr(e) > MAX_DIST_SQR) return;

        float age = (now - e.clientSpeechStart + partialTick) / 20f;
        float duration = Mth.clamp(2.5f + e.clientSpeech.length() * 0.06f, 3f, 9f);
        if (age > duration) return;
        float alpha = Math.min(Math.min(age / 0.25f, (duration - age) / 0.5f), 1f);
        if (alpha <= 0.02f) return;

        Font font = this.getFont();
        List<FormattedCharSequence> lines = font.split(Component.literal(e.clientSpeech), MAX_WIDTH);
        if (lines.size() > MAX_LINES) lines = lines.subList(0, MAX_LINES);

        boolean nameShown = this.shouldShowName(e);
        double y = e.getBbHeight() + (nameShown ? 0.85 : 0.55) + 0.02 * (1 - alpha); // ледь «підпливає»
        ps.pushPose();
        ps.translate(0, y, 0);
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        ps.scale(0.025f, -0.025f, 0.025f);
        Matrix4f m = ps.last().pose();
        int a = Math.max(8, (int) (alpha * 255));
        int textColor = (a << 24) | 0xFFFFFF;
        int bg = ((int) (alpha * Minecraft.getInstance().options.getBackgroundOpacity(0.35f) * 255) << 24);
        int lineH = font.lineHeight + 1;
        float top = -lines.size() * lineH;
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            float x = -font.width(line) / 2f;
            font.drawInBatch(line, x, top + i * lineH, textColor, false, m, buf, Font.DisplayMode.NORMAL, bg, light);
        }
        ps.popPose();
    }
}
