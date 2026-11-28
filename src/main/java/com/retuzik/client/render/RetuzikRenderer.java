package com.retuzik.client.render;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Рендер Ретузіка. Репліки малюються не тут, а внизу екрана (client.hud.SpeechHud).
 */
public class RetuzikRenderer extends GeoEntityRenderer<RetuzikEntity> {
    /** Трохи нижчий за гравця: 0.875 від зросту Стіва. */
    public static final float MODEL_SCALE = 0.875f;

    public RetuzikRenderer(EntityRendererProvider.Context context) {
        super(context, new RetuzikModel());
        this.withScale(MODEL_SCALE);
        this.shadowRadius = 0.4f;
    }
}
