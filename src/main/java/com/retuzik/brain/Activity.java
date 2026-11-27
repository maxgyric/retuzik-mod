package com.retuzik.brain;

/**
 * Одне «заняття» Ретузіка (Utility AI). Мозок щопівсекунди питає кожне заняття, наскільки воно
 * зараз доречне (score 0..1), і виконує найкраще. Оцінки складаються з потреб, емоцій,
 * характеру, стосунків і того, що він бачить довкола.
 */
public abstract class Activity {
    public final String id;
    public final String label;

    protected Activity(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** Наскільки доречне заняття зараз, 0..1. 0 — неможливе. */
    public abstract float score(Brain b);

    public void start(Brain b) {}

    /** @return false, коли заняття само завершилось. */
    public boolean tick(Brain b) {
        return true;
    }

    public void stop(Brain b) {}

    protected static float clamp01(double v) {
        return (float) Math.max(0, Math.min(1, v));
    }
}
