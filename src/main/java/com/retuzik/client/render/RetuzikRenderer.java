package com.retuzik.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;
import software.bernie.geckolib.renderer.layer.ItemArmorGeoLayer;

/**
 * Рендер Ретузіка: модель, предмети в руках (як у гравця) і броня (ванільні моделі броні на
 * відповідних кістках). Репліки малюються не тут, а внизу екрана (client.hud.SpeechHud).
 */
public class RetuzikRenderer extends GeoEntityRenderer<RetuzikEntity> {
    /** Трохи нижчий за гравця: 0.875 від зросту Стіва. */
    public static final float MODEL_SCALE = 0.875f;

    public RetuzikRenderer(EntityRendererProvider.Context context) {
        super(context, new RetuzikModel());
        this.withScale(MODEL_SCALE);
        this.shadowRadius = 0.4f;
        this.addRenderLayer(new ArmorLayer(this));
        this.addRenderLayer(new HandItemsLayer(this));
    }

    /** Предмет у правій (основна) і лівій руці. */
    private static final class HandItemsLayer extends BlockAndItemGeoLayer<RetuzikEntity> {
        HandItemsLayer(RetuzikRenderer r) {
            super(r, (bone, cat) -> switch (bone.getName()) {
                case "hand_r" -> cat.getMainHandItem();
                // щойно взятий предмет він тримає в лівій лапі й роздивляється
                case "hand_l" -> cat.getCarried().isEmpty() ? cat.getOffhandItem() : cat.getCarried();
                default -> null;
            }, (bone, cat) -> null);
        }

        @Override
        protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, RetuzikEntity cat) {
            return "hand_l".equals(bone.getName()) ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        }

        @Override
        protected void renderStackForBone(PoseStack ps, GeoBone bone, ItemStack stack, RetuzikEntity cat,
                                          MultiBufferSource buf, float partial, int light, int overlay) {
            // Простір GeckoLib = простір ванільної моделі після scale(-1,-1,1), тобто поворот на 180° навколо Z.
            // Повертаємо його й далі робимо рівно те саме, що ванільний ItemInHandLayer від плеча.
            boolean left = "hand_l".equals(bone.getName());
            int v = com.retuzik.client.SmokeTestDirector.heldVariant(cat);
            switch (v) {
                case 1 -> {}
                case 2 -> ps.mulPose(Axis.XP.rotationDegrees(180f));
                case 3 -> ps.mulPose(Axis.YP.rotationDegrees(180f));
                default -> ps.mulPose(Axis.ZP.rotationDegrees(180f));
            }
            ps.mulPose(Axis.XP.rotationDegrees(-90f));
            ps.mulPose(Axis.YP.rotationDegrees(180f));
            ps.translate((left ? -1 : 1) / 16f, 0.125f, -0.625f);
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(cat, stack,
                    this.getTransformTypeForStack(bone, stack, cat), left, ps, buf, cat.level(), light, overlay, cat.getId());
        }
    }

    /** Ванільна броня на кістках моделі гравця. */
    private static final class ArmorLayer extends ItemArmorGeoLayer<RetuzikEntity> {
        ArmorLayer(RetuzikRenderer r) {
            super(r);
        }

        @Nullable
        @Override
        protected ItemStack getArmorItemForBone(GeoBone bone, RetuzikEntity cat) {
            return switch (bone.getName()) {
                case "head" -> this.helmetStack;
                case "body", "arm_r", "arm_l" -> this.chestplateStack;
                case "leg_r", "leg_l" -> this.leggingsStack;
                case "boot_r", "boot_l" -> this.bootsStack;
                default -> null;
            };
        }

        @Override
        protected EquipmentSlot getEquipmentSlotForBone(GeoBone bone, ItemStack stack, RetuzikEntity cat) {
            return switch (bone.getName()) {
                case "head" -> EquipmentSlot.HEAD;
                case "body", "arm_r", "arm_l" -> EquipmentSlot.CHEST;
                case "leg_r", "leg_l" -> EquipmentSlot.LEGS;
                case "boot_r", "boot_l" -> EquipmentSlot.FEET;
                default -> super.getEquipmentSlotForBone(bone, stack, cat);
            };
        }

        @Override
        protected ModelPart getModelPartForBone(GeoBone bone, EquipmentSlot slot, ItemStack stack, RetuzikEntity cat,
                                                HumanoidModel<?> base) {
            return switch (bone.getName()) {
                case "head" -> base.head;
                case "body" -> base.body;
                case "arm_r" -> base.rightArm;
                case "arm_l" -> base.leftArm;
                case "leg_r", "boot_r" -> base.rightLeg;
                case "leg_l", "boot_l" -> base.leftLeg;
                default -> super.getModelPartForBone(bone, slot, stack, cat, base);
            };
        }
    }
}
