package com.retuzik.client.render;

import com.retuzik.entity.Expression;
import com.retuzik.entity.FaceState;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.AnimationProcessor;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.data.EntityModelData;

/**
 * Процедурна міміка: форма очей, зіниці, моргання, погляд, вуха, нахил голови, хвіст, рот.
 * Викликається щокадру з {@link RetuzikModel#setCustomAnimations}. Усі значення плавно
 * наближаються до цілей виразу, тому переходи між емоціями мʼякі.
 *
 * Математика очей повторює eye_bones() у tools/model/retuzik_model.py.
 */
public final class FaceAnimator {
    // геометрія очей (ті самі числа, що в генераторі моделі)
    private static final float EYE_INNER = 0.9f, EYE_OUTER = 5.0f;
    private static final float EYE_W = EYE_OUTER - EYE_INNER;
    private static final float EYE_H = 3.5f;
    private static final int N = Expression.EYE_ROWS;
    private static final String[] SIDES = {"l", "r"};
    private static final int[] SGN = {1, -1};

    private final RandomSource random = RandomSource.create();

    public void apply(RetuzikEntity cat, AnimationProcessor<RetuzikEntity> bones, @Nullable EntityModelData data,
                      float partialTick, float limbSwing, float limbSwingAmount) {
        FaceState f = cat.face;
        double now = (cat.tickCount + partialTick) / 20.0;
        if (!f.initialized) {
            f.initialized = true;
            f.lastTime = now;
            f.nextBlinkAt = now + 1 + random.nextFloat() * 3;
            f.nextSaccadeAt = now + 1;
            f.nextEarTwitchAt = now + 3 + random.nextFloat() * 5;
            snapTo(f, cat.getExpression());
        }
        float dt = (float) Mth.clamp(now - f.lastTime, 0, 0.25);
        f.lastTime = now;

        Expression expr = cat.getExpression();
        smoothTowards(f, expr, dt);
        if (expr != f.lastExpr) {
            // новий настрій — очі легенько «підстрибують»
            if (f.lastExpr != null && expr != Expression.SLEEPING) f.popStart = now;
            f.lastExpr = expr;
        }

        // ---- службова кістка: анімації можуть примружити очі / змінити зіниці.
        // Рот анімації НЕ відкривають (і під час їжі теж) — лише вираз мордочки.
        float ctrlClose = 0, ctrlPupil = 0;
        GeoBone ctrl = bones.getBone("ctrl_face");
        if (ctrl != null) {
            ctrlClose = Mth.clamp(ctrl.getPosX(), 0, 1);
            ctrlPupil = Mth.clamp(ctrl.getPosZ(), -1, 1);
        }

        // ---- моргання (не коли спить)
        // позіхання: утомлений іноді потягується, очі заплющує
        if ((expr == Expression.TIRED || cat.mind().needs.fatigue > 0.7f) && cat.getPosture() == RetuzikEntity.POSTURE_STAND && now >= f.nextYawnAt) {
            f.yawnStart = now;
            f.nextYawnAt = now + 14 + random.nextFloat() * 26;
        } else if (now >= f.nextYawnAt) {
            f.nextYawnAt = now + 10;
        }
        double yp = (now - f.yawnStart) / 2.2;
        f.yawn = yp >= 0 && yp <= 1 ? Mth.sin((float) (yp * Math.PI)) : 0;
        float blink = 0;
        if (expr != Expression.SLEEPING) {
            if (now >= f.nextBlinkAt) {
                f.blinkStart = now;
                boolean slow = (expr == Expression.CALM || expr == Expression.CUTE) && random.nextInt(3) == 0;
                f.blinkDuration = slow ? 0.9f : 0.16f;
                f.doubleBlinkPending = !slow && random.nextInt(5) == 0;
                f.nextBlinkAt = now + 2.0 + random.nextFloat() * 4.5;
            }
            double ph = (now - f.blinkStart) / f.blinkDuration;
            if (ph >= 0 && ph <= 1) {
                blink = Mth.sin((float) (ph * Math.PI));
            } else if (ph > 1 && f.doubleBlinkPending) {
                f.doubleBlinkPending = false;
                f.blinkStart = now + 0.08;
            }
        }
        blink = Math.max(blink, ctrlClose);

        // ---- погляд: зіниці трохи випереджають голову + дрібні саккади
        // голова не повертається далі, ніж може справжня шия
        float yaw = data != null ? Mth.clamp(Mth.wrapDegrees(data.netHeadYaw()), -75f, 75f) : 0;
        float pitch = data != null ? Mth.clamp(data.headPitch(), -50f, 50f) : 0;
        if (now >= f.nextSaccadeAt) {
            f.nextSaccadeAt = now + 1.2 + random.nextFloat() * 2.8;
            f.saccadeX = (random.nextFloat() - 0.5f) * 0.10f;
            f.saccadeY = (random.nextFloat() - 0.5f) * 0.06f;
        }
        // переляканий — зіниці тремтять; цікавий — роззирається частіше
        float tremble = expr == Expression.SCARED ? (random.nextFloat() - 0.5f) * 0.035f : 0f;
        if (expr == Expression.CURIOUS && now + 0.8 < f.nextSaccadeAt) f.nextSaccadeAt -= dt * 0.6;
        float gxTarget = Mth.clamp(yaw / 70f, -1, 1) * 0.12f + f.saccadeX + f.look + tremble;
        float gyTarget = -Mth.clamp(pitch / 45f, -1, 1) * 0.10f + f.saccadeY;
        float ga = 1 - (float) Math.exp(-dt * 18);
        f.gazeX += (gxTarget - f.gazeX) * ga;
        f.gazeY += (gyTarget - f.gazeY) * ga;

        // ---- очі
        // як у справжнього кота: на яскравому світлі зіниці звужуються в щілинку, у темряві — круглі
        float light = cat.level().getMaxLocalRawBrightness(cat.blockPosition()) / 15f;
        float lightW = 1f, lightH = 1f;
        if (expr == Expression.NEUTRAL || expr == Expression.CALM || expr == Expression.ANNOYED
                || expr == Expression.TIRED || expr == Expression.ANGRY || expr == Expression.OFFENDED) {
            lightW = 1.2f - 0.62f * light;
            lightH = 0.95f + 0.2f * light;
        }
        f.lightW += (lightW - f.lightW) * (1 - (float) Math.exp(-dt * 2));
        f.lightH += (lightH - f.lightH) * (1 - (float) Math.exp(-dt * 2));
        float pupilMul = 1 + 0.5f * ctrlPupil;
        // «живі» очі: пульс, мерехтіння відблиску, підстрибування
        float t = (float) now;
        float pulse = 1f, shineMul = 1f;
        switch (expr) {
            case LOVE -> {
                float beat = (t * 1.3f) % 1f;
                pulse = 1f + 0.07f * (float) (Math.exp(-beat * 14) + 0.6 * Math.exp(-Math.max(0, beat - 0.22) * 14) * (beat > 0.22 ? 1 : 0));
            }
            case ANGRY -> pulse = 1f + 0.025f * Mth.sin(t * 7f);
            case EXCITED, HAPPY -> shineMul = 1f + 0.22f * Mth.sin(t * 5.5f);
            case CUTE -> shineMul = 1f + 0.12f * Mth.sin(t * 3f);
            case HURT -> pulse = 1f + 0.04f * Mth.sin(t * 40f);
            case SLEEPING -> pulse = 1f + 0.03f * Mth.sin(t * 1.6f);
            default -> {}
        }
        double popT = now - f.popStart;
        if (popT >= 0 && popT < 0.6) pulse += (float) (0.12 * Math.exp(-popT * 7) * Math.sin(popT * 22));
        // під час моргання око трохи сплющується в ширину
        float blinkWide = 1f + 0.08f * blink;
        for (int i = 0; i < 2; i++) {
            applyEye(bones, f, SIDES[i], SGN[i], Math.max(blink, f.yawn), pupilMul, pulse, blinkWide, shineMul);
        }

        // ---- вуха (+ випадкове посмикування)
        float twitch = 0;
        if (now >= f.nextEarTwitchAt) {
            f.earTwitchStart = now;
            f.earTwitchSide = random.nextInt(2);
            f.nextEarTwitchAt = now + 3 + random.nextFloat() * 7;
        }
        double tph = (now - f.earTwitchStart) / 0.28;
        if (tph >= 0 && tph <= 1) twitch = Mth.sin((float) (tph * Math.PI)) * 22f;
        for (int i = 0; i < 2; i++) {
            GeoBone ear = bones.getBone("ear_" + SIDES[i]);
            if (ear == null) continue;
            float pitchDeg = f.earPitch - (f.earTwitchSide == i ? twitch : 0);
            ear.setRotX(ear.getRotX() - pitchDeg * Mth.DEG_TO_RAD);
            ear.setRotZ(ear.getRotZ() + SGN[i] * f.earSpread * Mth.DEG_TO_RAD);
        }

        // ---- голова: стежить за ціллю погляду (крім сну) + нахил від емоції
        GeoBone head = bones.getBone("head");
        if (head != null) {
            head.setRotX(head.getRotX() + pitch * Mth.DEG_TO_RAD);
            head.setRotY(head.getRotY() + yaw * Mth.DEG_TO_RAD);
            head.setRotZ(head.getRotZ() + f.headTilt * Mth.DEG_TO_RAD);
        }

        // ---- хвіст: настрій + легке «мисляче» похитування кінчиком
        GeoBone tail1 = bones.getBone("tail1");
        if (tail1 != null) {
            tail1.setRotX(tail1.getRotX() + f.tailDrop * Mth.DEG_TO_RAD);
            if (expr == Expression.ANGRY || expr == Expression.ANNOYED) {
                tail1.setRotY(tail1.getRotY() + Mth.sin((float) now * 9f) * 0.30f);
            }
        }
        GeoBone tail3 = bones.getBone("tail3");
        if (tail3 != null) {
            tail3.setRotY(tail3.getRotY() + Mth.sin((float) now * 1.7f) * 0.12f);
        }

        // ---- руки й ноги як у звичайного гравця
        applyBody(bones, (float) (now * 20.0), limbSwing, limbSwingAmount);
        applyPosture(cat, bones, (float) now);
        applyAir(cat, bones, f, partialTick);
    }

    /**
     * Ходьба/біг і спокій — ті самі формули, що у ванільній моделі гравця (HumanoidModel):
     * ноги ±1.4·amount рад, руки протилежно до ноги свого боку, легке похитування рук у спокої.
     * Значення додаються до анімацій GeckoLib, тож удар/копання поєднуються з ходьбою.
     */
    private static void applyBody(AnimationProcessor<RetuzikEntity> bones, float age, float swing, float amount) {
        amount = Math.min(1f, amount);
        float phase = swing * 0.6662f;
        float legSwing = Mth.cos(phase) * 1.4f * amount;
        float armSwing = Mth.cos(phase) * amount;
        float idleZ = Mth.cos(age * 0.09f) * 0.05f + 0.05f;
        float idleX = Mth.sin(age * 0.067f) * 0.05f;

        GeoBone legR = bones.getBone("leg_r"), legL = bones.getBone("leg_l");
        GeoBone armR = bones.getBone("arm_r"), armL = bones.getBone("arm_l");
        if (legR != null) legR.setRotX(legR.getRotX() + legSwing);
        if (legL != null) legL.setRotX(legL.getRotX() - legSwing);
        // права рука йде разом із лівою ногою, ліва — з правою
        if (armR != null) {
            armR.setRotX(armR.getRotX() - armSwing + idleX);
            armR.setRotZ(armR.getRotZ() + idleZ);
        }
        if (armL != null) {
            armL.setRotX(armL.getRotX() + armSwing - idleX);
            armL.setRotZ(armL.getRotZ() - idleZ);
        }
        // хвіст розгойдується в такт крокам
        GeoBone tail1 = bones.getBone("tail1");
        if (tail1 != null) tail1.setRotY(tail1.getRotY() + Mth.sin(phase) * 0.35f * amount);
        GeoBone tail2 = bones.getBone("tail2");
        if (tail2 != null) tail2.setRotY(tail2.getRotY() + Mth.sin(phase - 0.8f) * 0.25f * amount);
    }

    /**
     * Пози поверх ходьби: сидить (утомився), лежить на боці у своєму ліжку (спить), лежить на спині
     * (непритомний), присів (подив, радість, вода, обережність). У просторі GeckoLib додатний rotX
     * виносить кінцівку вперед, а тулуб — назад.
     */
    private static void applyPosture(RetuzikEntity cat, AnimationProcessor<RetuzikEntity> bones, float now) {
        GeoBone root = bones.getBone("root"), body = bones.getBone("body"), head = bones.getBone("head");
        GeoBone legR = bones.getBone("leg_r"), legL = bones.getBone("leg_l");
        GeoBone armR = bones.getBone("arm_r"), armL = bones.getBone("arm_l");
        if (root == null || body == null || legR == null || legL == null || armR == null || armL == null) return;
        byte p = cat.getPosture();
        float half = Mth.HALF_PI;
        switch (p) {
            case RetuzikEntity.POSTURE_SIT -> {
                // сидить просто на землі, ноги вперед (як гравець у човні)
                root.setPosY(-10f);
                legR.setRotX(1.41f);
                legR.setRotY(-0.31f);
                legL.setRotX(1.41f);
                legL.setRotY(0.31f);
                armR.setRotX(0.35f + Mth.sin(now * 1.3f) * 0.03f);
                armL.setRotX(0.35f - Mth.sin(now * 1.3f) * 0.03f);
                armR.setRotZ(0.1f);
                armL.setRotZ(-0.1f);
                return;
            }
            case RetuzikEntity.POSTURE_SLEEP -> {
                // клубочком на боці: коліна й лапи підтягнуті, повільне дихання
                float breath = Mth.sin(now * 1.6f) * 0.03f;
                root.setRotZ(half);
                root.setPosY(6f);
                root.setPosX(-14f);
                body.setRotX(-0.12f + breath);
                legR.setRotX(1.0f);
                legL.setRotX(1.15f);
                armR.setRotX(1.1f);
                armL.setRotX(0.95f);
                if (head != null) {
                    head.setRotX(-0.25f);
                    head.setRotY(0f);
                }
                return;
            }
            case RetuzikEntity.POSTURE_FAINT -> {
                // на спині, лапи розкинуті
                root.setRotX(half);
                root.setPosY(4f);
                root.setPosZ(-15f);
                armR.setRotZ(0.9f);
                armL.setRotZ(-0.9f);
                armR.setRotX(0f);
                armL.setRotX(0f);
                legR.setRotZ(0.25f);
                legL.setRotZ(-0.25f);
                legR.setRotX(0f);
                legL.setRotX(0f);
                if (head != null) {
                    head.setRotX(0f);
                    head.setRotY(0.35f);
                }
                return;
            }
            default -> {
            }
        }
        root.setPosX(0);
        root.setPosY(0);
        root.setPosZ(0);
        root.setRotX(0);
        root.setRotZ(0);
        if (cat.isCrouching()) {
            // присів: нахил уперед від стегон, трохи нижче, голова дивиться вперед
            body.setRotX(-0.45f);
            root.setPosY(-2.5f);
            if (head != null) head.setRotX(head.getRotX() + 0.4f);
            armR.setRotX(armR.getRotX() + 0.25f);
            armL.setRotX(armL.getRotX() + 0.25f);
        }
    }

    /** Позіхання, стрибок і падіння: руки вгору (потягується), у польоті — розкинуті для рівноваги. */
    private static void applyAir(RetuzikEntity cat, AnimationProcessor<RetuzikEntity> bones, FaceState f, float pt) {
        GeoBone armR = bones.getBone("arm_r"), armL = bones.getBone("arm_l"), head = bones.getBone("head");
        GeoBone legR = bones.getBone("leg_r"), legL = bones.getBone("leg_l");
        if (armR == null || armL == null || cat.getPosture() != RetuzikEntity.POSTURE_STAND) return;
        if (f.yawn > 0.01f) {
            armR.setRotX(armR.getRotX() + 2.7f * f.yawn);
            armL.setRotX(armL.getRotX() + 2.7f * f.yawn);
            armR.setRotZ(armR.getRotZ() + 0.35f * f.yawn);
            armL.setRotZ(armL.getRotZ() - 0.35f * f.yawn);
            if (head != null) head.setRotX(head.getRotX() + 0.35f * f.yawn);
        }
        if (cat.isPassenger()) {
            // сидить у човні: ноги вперед, як гравець
            if (legR != null) {
                legR.setRotX(1.41f);
                legR.setRotY(-0.31f);
            }
            if (legL != null) {
                legL.setRotX(1.41f);
                legL.setRotY(0.31f);
            }
            return;
        }
        if (cat.isInWater()) {
            // гребе лапами; під водою в русі — лягає горизонтально, як гравець, що пливе
            float t = (float) (net.minecraft.Util.getMillis() / 1000.0);
            double moved = Math.sqrt(Math.pow(cat.getX() - cat.xo, 2) + Math.pow(cat.getZ() - cat.zo, 2));
            float k = (float) Math.min(1, moved * 8 + 0.35);
            armR.setRotX(0.9f + Mth.sin(t * 7f) * 0.9f * k);
            armL.setRotX(0.9f + Mth.sin(t * 7f + Mth.PI) * 0.9f * k);
            armR.setRotZ(0.35f);
            armL.setRotZ(-0.35f);
            if (legR != null) legR.setRotX(Mth.sin(t * 9f) * 0.5f * k);
            if (legL != null) legL.setRotX(Mth.sin(t * 9f + Mth.PI) * 0.5f * k);
            GeoBone root = bones.getBone("root");
            if (root != null && cat.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) && moved > 0.03) {
                root.setRotX(-1.25f);
                root.setPosY(6f);
                if (head != null) head.setRotX(head.getRotX() + 1.0f);
            }
            return;
        }
        if (cat.onGround()) return;
        double dy = cat.getY() - cat.yo;
        if (dy < -0.2) {
            // падає — розкинув лапи
            float k = (float) Math.min(1, (-dy - 0.2) * 3);
            armR.setRotZ(armR.getRotZ() + 1.1f * k);
            armL.setRotZ(armL.getRotZ() - 1.1f * k);
            if (legR != null) legR.setRotZ(legR.getRotZ() + 0.25f * k);
            if (legL != null) legL.setRotZ(legL.getRotZ() - 0.25f * k);
        } else if (dy > 0.05) {
            // стрибок — лапи трохи назад, одна нога вперед
            armR.setRotX(armR.getRotX() - 0.45f);
            armL.setRotX(armL.getRotX() - 0.45f);
            if (legR != null) legR.setRotX(legR.getRotX() + 0.4f);
            if (legL != null) legL.setRotX(legL.getRotX() - 0.2f);
        }
    }

    /** Наскільки «квадратні» кути ока: 2 — еліпс, більше — заокруглений прямокутник. */
    private static final double EYE_ROUND = 2.8;
    /** Форма зіниці: 2 — овал. */
    private static final double PUPIL_ROUND = 2.2;

    /** Напівширина суперeліпса на висоті t (−1..1). */
    private static float superHalf(float t, double p) {
        double a = Math.min(1.0, Math.abs(t));
        return (float) Math.pow(1.0 - Math.pow(a, p), 1.0 / p);
    }

    private static void applyEye(AnimationProcessor<RetuzikEntity> bones, FaceState f, String side, int sgn,
                                 float blink, float pupilMul, float pulse, float blinkWide, float shineMul) {
        float vt = Math.min(f.vt, 1f - blink * (1f - Expression.CLOSED_SLIT));
        float vb = Math.min(f.vb, vt - 1f / N);
        // зіниці зсуваються в один бік світу: для правого ока «назовні» — це інший напрям
        float cx = f.pupilX + sgn * f.gazeX;
        float cy = f.pupilY + f.gazeY;
        float pw = f.pupilW * pupilMul * f.lightW;
        float ph = Math.min(0.95f, f.pupilH * pupilMul * f.lightH);
        float winH = Math.max(1e-3f, vt - vb);

        for (int r = 0; r < N; r++) {
            float bot = Math.max(vb, (float) r / N);
            float top = Math.min(vt, (float) (r + 1) / N);
            float frac = (top - bot) * N;
            GeoBone row = bones.getBone("eyerow_" + side + r);
            GeoBone pup = bones.getBone("pupilrow_" + side + r);
            if (row == null || pup == null) continue;

            // заокруглення кутів відносно видимої частини ока (тому й прищур має мʼякі краї)
            float vc = (bot + top) / 2;
            float m = superHalf((vc - vb) / winH * 2f - 1f, EYE_ROUND);
            m = 1f - f.round * (1f - m);
            float lo = Math.max(f.lo[r], 0.5f - 0.5f * m);
            float hi = Math.min(f.hi[r], 0.5f + 0.5f * m);
            float w = hi - lo;
            if (frac < 0.02f || w < 0.01f) {
                row.setHidden(true);
                pup.setHidden(true);
                continue;
            }
            float rowCenter = Expression.rowCenter(r);
            row.setHidden(false);
            row.setScaleX(w);
            row.setScaleY(frac);
            row.setPosX(sgn * ((lo + hi) / 2 - 0.5f) * EYE_W);
            row.setPosY((vc - rowCenter) * EYE_H);

            // зіниця — овал, обрізаний формою ока
            float v0 = Math.max(bot, cy - ph / 2), v1 = Math.min(top, cy + ph / 2);
            if (v1 - v0 < 0.005f || pw < 0.01f) {
                pup.setHidden(true);
                continue;
            }
            float pvc = (v0 + v1) / 2;
            float half = pw / 2 * superHalf((pvc - cy) / (ph / 2), PUPIL_ROUND);
            float u0 = Math.max(lo, cx - half), u1 = Math.min(hi, cx + half);
            if (u1 - u0 < 0.01f) {
                pup.setHidden(true);
            } else {
                pup.setHidden(false);
                pup.setScaleX(u1 - u0);
                pup.setScaleY((v1 - v0) * N);
                pup.setPosX(sgn * ((u0 + u1) / 2 - 0.5f) * EYE_W);
                pup.setPosY((pvc - rowCenter) * EYE_H);
            }
        }

        // без зіниці (сердечко) відблиски ставимо відносно центру ока
        float spw = Math.max(pw, f.pupilW < 0.05f ? 0.6f : 0f);
        float scx = f.pupilW < 0.05f ? 0.5f + sgn * 0f : cx;
        shine(bones, "shine_big_" + side, f, sgn, scx + spw * 0.2f, cy + ph * 0.2f, 1.0f * shineMul, spw, vb, vt);
        shine(bones, "shine_small_" + side, f, sgn, scx - spw * 0.22f, cy - ph * 0.24f, 0.8f * shineMul, spw, vb, vt);

        GeoBone eye = bones.getBone("eye_" + side);
        if (eye != null) {
            eye.setScaleX(f.eyeScale * pulse * blinkWide);
            eye.setScaleY(f.eyeScale * pulse);
        }
    }

    private static void shine(AnimationProcessor<RetuzikEntity> bones, String name, FaceState f, int sgn,
                              float u, float v, float k, float pw, float vb, float vt) {
        GeoBone b = bones.getBone(name);
        if (b == null) return;
        float sc = f.shine * k * Math.min(1f, pw / 0.5f);
        int r = Mth.clamp((int) (v * N), 0, N - 1);
        float m = superHalf((v - vb) / Math.max(1e-3f, vt - vb) * 2f - 1f, EYE_ROUND);
        m = 1f - f.round * (1f - m);
        float lo = Math.max(f.lo[r], 0.5f - 0.5f * m) + 0.06f;
        float hi = Math.min(f.hi[r], 0.5f + 0.5f * m) - 0.06f;
        boolean visible = v >= vb + 0.05f && v <= vt - 0.05f && u >= lo && u <= hi;
        if (sc < 0.05f || !visible) {
            b.setHidden(true);
            return;
        }
        b.setHidden(false);
        b.setScaleX(sc);
        b.setScaleY(sc);
        b.setPosX(sgn * (u - 0.5f) * EYE_W);
        b.setPosY((v - 0.5f) * EYE_H);
    }

    private static void smoothTowards(FaceState f, Expression e, float dt) {
        float a = 1 - (float) Math.exp(-dt * 9);      // форма ока
        float b = 1 - (float) Math.exp(-dt * 5);      // вуха/хвіст/голова повільніше
        Expression.Eye t = e.eye;
        for (int r = 0; r < N; r++) {
            f.lo[r] += (t.lo[r] - f.lo[r]) * a;
            f.hi[r] += (t.hi[r] - f.hi[r]) * a;
        }
        f.vb += (t.vb - f.vb) * a;
        f.vt += (t.vt - f.vt) * a;
        f.pupilX += (t.pupilX - f.pupilX) * a;
        f.pupilY += (t.pupilY - f.pupilY) * a;
        f.pupilW += (t.pupilW - f.pupilW) * a;
        f.pupilH += (t.pupilH - f.pupilH) * a;
        f.shine += (t.shine - f.shine) * a;
        f.eyeScale += (t.eyeScale - f.eyeScale) * a;
        f.round += (t.round - f.round) * a;
        f.look += (t.look - f.look) * b;
        f.earPitch += (e.earPitch - f.earPitch) * b;
        f.earSpread += (e.earSpread - f.earSpread) * b;
        f.headTilt += (e.headTilt - f.headTilt) * b;
        f.tailDrop += (e.tailDrop - f.tailDrop) * b;
    }

    private static void snapTo(FaceState f, Expression e) {
        Expression.Eye t = e.eye;
        System.arraycopy(t.lo, 0, f.lo, 0, N);
        System.arraycopy(t.hi, 0, f.hi, 0, N);
        f.vb = t.vb;
        f.vt = t.vt;
        f.pupilX = t.pupilX;
        f.pupilY = t.pupilY;
        f.pupilW = t.pupilW;
        f.pupilH = t.pupilH;
        f.shine = t.shine;
        f.eyeScale = t.eyeScale;
        f.round = t.round;
        f.look = t.look;
        f.earPitch = e.earPitch;
        f.earSpread = e.earSpread;
        f.headTilt = e.headTilt;
        f.tailDrop = e.tailDrop;
    }
}
