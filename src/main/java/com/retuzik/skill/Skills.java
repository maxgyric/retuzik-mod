package com.retuzik.skill;

import net.minecraft.nbt.CompoundTag;

import java.util.EnumMap;

/**
 * Досвід і рівні навичок. Досвід дає лише справжня дія (зрубав колоду, переміг ворога, пройшов шлях).
 * Рівні 0..10; поріг росте, тож перші рівні швидкі, останні — справжнє досягнення.
 *
 * Що відкривають рівні (перевіряється в коді відповідних занять):
 *   Добування: 0 — лише помічає руду й рубає дерево; 1 — камінь, вугілля, мідь; 3 — залізо, лазурит;
 *              5 — золото, редстоун, алмази; 7 — смарагди, древні уламки; +6% швидкості за рівень.
 *   Бій: 0 — майже завжди тікає; 1 — бʼється зі слабкими поруч із гравцем; 3 — зі скелетами;
 *        5 — сам; 7 — з ендерменами й іфритами; +0.3 шкоди за рівень; 4 — відступає й повертається.
 *   Навігація: +2% швидкості за рівень; 2 — швидше вибирається, коли застряг; 4 — сміливіше плаває.
 *   Дослідження: +2 блоки радіусу за рівень; 3 — досліджує печери.
 *   Самостійність: 2 — сам рубає/добуває без доручення; 4 — складає здобич у сундук удома.
 *   Виживання: 1 — їсть зі своїх запасів; 2 — ховається від дощу; 3 — бере їжу із сундука;
 *              4 — повертається додому на ніч.
 *   Майстрування: 0 — малі вивчені рецепти (2×2); 2 — верстак (3×3); 4 — сам здогадується про прості рецепти.
 *   Полювання: 0 — лише кури й кролики, коли дуже голодний; 1 — дрібна дичина; 3 — свині, вівці, корови.
 */
public final class Skills {
    public static final int MAX_LEVEL = 10;
    private static final int[] THRESHOLDS = {0, 20, 50, 100, 180, 300, 460, 680, 960, 1300, 1700};

    private final EnumMap<Skill, Float> xp = new EnumMap<>(Skill.class);

    public int level(Skill s) {
        float x = xp.getOrDefault(s, 0f);
        int lvl = 0;
        while (lvl < MAX_LEVEL && x >= THRESHOLDS[lvl + 1]) lvl++;
        return lvl;
    }

    public float xp(Skill s) {
        return xp.getOrDefault(s, 0f);
    }

    /** Частка шляху до наступного рівня 0..1. */
    public float progress(Skill s) {
        int l = level(s);
        if (l >= MAX_LEVEL) return 1f;
        float x = xp(s);
        return (x - THRESHOLDS[l]) / (float) (THRESHOLDS[l + 1] - THRESHOLDS[l]);
    }

    /** @return новий рівень, якщо він підвищився, інакше -1. */
    public int addXp(Skill s, float amount) {
        int before = level(s);
        xp.put(s, Math.min(THRESHOLDS[MAX_LEVEL] + 1f, xp(s) + Math.max(0, amount)));
        int after = level(s);
        return after > before ? after : -1;
    }

    /** Для команд і тестів. */
    public void setLevel(Skill s, int level) {
        int l = Math.max(0, Math.min(MAX_LEVEL, level));
        xp.put(s, (float) THRESHOLDS[l]);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (var e : xp.entrySet()) t.putFloat(e.getKey().key(), e.getValue());
        return t;
    }

    public void load(CompoundTag t) {
        xp.clear();
        for (String k : t.getAllKeys()) {
            Skill s = Skill.byKey(k);
            if (s != null) xp.put(s, Math.max(0, t.getFloat(k)));
        }
    }
}
