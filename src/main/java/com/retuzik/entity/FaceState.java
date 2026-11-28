package com.retuzik.entity;

/**
 * Згладжений стан мордочки однієї сутності. Живе в сутності, але змінюється лише на клієнті
 * (див. client.render.FaceAnimator). Окремий клас без клієнтських імпортів, щоб сервер його
 * спокійно завантажував.
 */
public final class FaceState {
    public boolean initialized;
    public double lastTime;

    // поточна (згладжена) форма ока
    public final float[] lo = new float[Expression.EYE_ROWS];
    public final float[] hi = new float[Expression.EYE_ROWS];
    public float vb, vt = 1f;
    public float pupilX = 0.34f, pupilY = 0.58f, pupilW = 0.4f, pupilH = 0.55f;
    public float shine, eyeScale = 1f, round = 1f, look;
    /** Яким був вираз минулого кадру — щоб «підстрибнути» очима при зміні настрою. */
    public Expression lastExpr;
    public double popStart = -10;
    /** Згладжена реакція зіниць на світло. */
    public float lightW = 1f, lightH = 1f;

    // решта мордочки
    public float earPitch, earSpread, headTilt, tailDrop, mouth;
    public float gazeX, gazeY;

    // моргання
    public double nextBlinkAt;
    public double blinkStart = -10;
    public float blinkDuration = 0.16f;
    public boolean doubleBlinkPending;

    // погляд «по сторонах» (саккади)
    public double nextSaccadeAt;
    public float saccadeX, saccadeY;

    // посмикування вуха
    /** Позіхання з потягуванням (коли втомлений). */
    public double nextYawnAt = 20, yawnStart = -10;
    public float yawn;
    public double nextEarTwitchAt;
    public double earTwitchStart = -10;
    public int earTwitchSide;
}
