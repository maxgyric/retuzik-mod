package com.retuzik.client.render;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.RetuzikEntity;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Модель Ретузіка: geo/entity/retuzik.geo.json, textures/entity/retuzik.png,
 * animations/entity/retuzik.animation.json (усі три генерує tools/model/retuzik_model.py).
 */
public class RetuzikModel extends DefaultedEntityGeoModel<RetuzikEntity> {
    private final FaceAnimator face = new FaceAnimator();

    public RetuzikModel() {
        // голову повертаємо самі (додаємо до анімацій), тому headBone = null
        super(RetuzikMod.id("retuzik"), (String) null);
    }

    @Override
    public void setCustomAnimations(RetuzikEntity animatable, long instanceId, AnimationState<RetuzikEntity> state) {
        EntityModelData data = state.getData(DataTickets.ENTITY_MODEL_DATA);
        this.face.apply(animatable, this.getAnimationProcessor(), data, state.getPartialTick(),
                state.getLimbSwing(), state.getLimbSwingAmount());
        // Важливо: GeckoLib не повертає кістку в початкове положення, якщо вона позначена як
        // «змінена». Наші процедурні зміни ставлять цю позначку, і без скидання вони б
        // накопичувалися щокадру (голова/вуха крутилися б). Скидаємо позначки — наступного
        // кадру GeckoLib знову почне з чистих значень анімації.
        for (GeoBone bone : this.getAnimationProcessor().getRegisteredBones()) {
            bone.resetStateChanges();
        }
    }
}
