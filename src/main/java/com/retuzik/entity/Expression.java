package com.retuzik.entity;

import java.util.Locale;

/**
 * Вираз мордочки. Очі не мають брів і повік: змінюється ФОРМА самого ока.
 * Око — EYE_ROWS горизонтальних рядків (0 — нижній). Для кожного рядка задано видиму частину
 * lo..hi, де 0 — край біля носа, 1 — зовнішній край. vb..vt — видима висота ока (0..1).
 * Зіниця — прямокутник (pupilX, pupilY, pupilW, pupilH) у тих самих координатах 0..1.
 *
 * Таблиця дзеркалить EXPRESSIONS у tools/model/retuzik_model.py — там можна згенерувати
 * превʼю (build/preview/faces.png) перед тим, як міняти значення тут.
 */
public enum Expression {
    NEUTRAL(Eye.of()),
    CUTE(Eye.of().pupil(0.5f, 0.6f, 0.86f, 0.78f).shine(1f), 6, -4, 8, -12, 0),
    HAPPY(Eye.happy(), 4, -6, 0, -18, 0.15f),
    CALM(Eye.of().vt(0.6f).pupil(0.45f, 0.4f, 0.45f, 0.5f), 0, 10, 0, 0, 0),
    CURIOUS(Eye.of().pupil(0.5f, 0.55f, 0.62f, 0.7f).shine(0.8f).scale(1.05f), 14, -6, 14, -10, 0),
    SCARED(Eye.of().pupil(0.5f, 0.55f, 0.2f, 0.28f).shine(0.3f).scale(1.08f), -45, 35, 0, 60, 0.2f),
    ANGRY(Eye.of().lo(Eye.slantInner(0.78f, 0.5f)).pupil(0.3f, 0.32f, 0.36f, 0.42f), -30, 22, 0, 10, 0.25f),
    SAD(Eye.of().hi(Eye.slantOuter(0.7f, 1.5f)).pupil(0.5f, 0.42f, 0.5f, 0.55f).shine(0.6f), -12, 30, -6, 45, 0),
    TIRED(Eye.tired(), -6, 20, 0, 25, 0),
    SURPRISED(Eye.of().pupil(0.5f, 0.55f, 0.3f, 0.38f).shine(0.4f).scale(1.12f), 15, -12, 0, -20, 0.5f),
    ANNOYED(Eye.of().vt(0.55f).pupil(0.3f, 0.35f, 0.35f, 0.4f), -14, 14, 0, 10, 0),
    SLEEPING(Eye.sleeping(), -8, 18, 0, 30, 0);

    public static final int EYE_ROWS = 7;

    public final Eye eye;
    /** вуха: + нахил уперед, − назад; розведення в боки; нахил голови; хвіст: + опущений; рот 0..1 */
    public final float earPitch, earSpread, headTilt, tailDrop, mouth;

    Expression(Eye eye) {
        this(eye, 0, 0, 0, 0, 0);
    }

    Expression(Eye eye, float earPitch, float earSpread, float headTilt, float tailDrop, float mouth) {
        this.eye = eye;
        this.earPitch = earPitch;
        this.earSpread = earSpread;
        this.headTilt = headTilt;
        this.tailDrop = tailDrop;
        this.mouth = mouth;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Expression byId(int id) {
        Expression[] v = values();
        return id >= 0 && id < v.length ? v[id] : NEUTRAL;
    }

    public static Expression byKey(String key) {
        for (Expression e : values()) {
            if (e.key().equals(key)) return e;
        }
        return null;
    }

    /** Цільова форма ока. Незмінна після створення. */
    public static final class Eye {
        public final float[] lo = new float[EYE_ROWS];
        public final float[] hi = new float[EYE_ROWS];
        public float vb = 0f, vt = 1f;
        public float pupilX = 0.34f, pupilY = 0.58f, pupilW = 0.40f, pupilH = 0.55f;
        public float shine = 0f;
        public float eyeScale = 1f;

        private Eye() {
            for (int r = 0; r < EYE_ROWS; r++) {
                lo[r] = 0f;
                hi[r] = 1f;
            }
        }

        static Eye of() {
            return new Eye();
        }

        Eye lo(float[] v) {
            System.arraycopy(v, 0, lo, 0, EYE_ROWS);
            return this;
        }

        Eye hi(float[] v) {
            System.arraycopy(v, 0, hi, 0, EYE_ROWS);
            return this;
        }

        Eye vt(float v) {
            vt = v;
            return this;
        }

        Eye vb(float v) {
            vb = v;
            return this;
        }

        Eye pupil(float x, float y, float w, float h) {
            pupilX = x;
            pupilY = y;
            pupilW = w;
            pupilH = h;
            return this;
        }

        Eye shine(float s) {
            shine = s;
            return this;
        }

        Eye scale(float s) {
            eyeScale = s;
            return this;
        }

        /** Злість: внутрішній верхній кут зрізаний сходинками (як у референсі). */
        static float[] slantInner(float k, float start) {
            float[] v = new float[EYE_ROWS];
            for (int r = 0; r < EYE_ROWS; r++) {
                v[r] = clamp01((r - start) / (EYE_ROWS - 1 - start)) * k;
            }
            return v;
        }

        /** Сум: зрізаний зовнішній верхній кут. */
        static float[] slantOuter(float k, float start) {
            float[] v = new float[EYE_ROWS];
            for (int r = 0; r < EYE_ROWS; r++) {
                v[r] = 1f - clamp01((r - start) / (EYE_ROWS - 1 - start)) * k;
            }
            return v;
        }

        /** Радісний прищур: низ ока прихований, верх заокруглений. */
        static Eye happy() {
            Eye e = of().vb(0.30f).pupil(0.5f, 0.62f, 0.56f, 0.5f).shine(0.7f);
            e.lo[6] = 0.30f;
            e.hi[6] = 0.70f;
            e.lo[5] = 0.12f;
            e.hi[5] = 0.88f;
            return e;
        }

        static Eye tired() {
            Eye e = of().vt(0.5f).pupil(0.5f, 0.3f, 0.42f, 0.4f);
            e.hi[3] = 0.9f;
            return e;
        }

        /** Закриті очі — тонка щілинка внизу. */
        static Eye sleeping() {
            Eye e = of().vt(1f / EYE_ROWS).pupil(0.5f, 0.5f, 0f, 0f);
            e.lo[0] = 0.12f;
            e.hi[0] = 0.88f;
            return e;
        }

        private static float clamp01(float v) {
            return v < 0 ? 0 : (v > 1 ? 1 : v);
        }
    }
}
