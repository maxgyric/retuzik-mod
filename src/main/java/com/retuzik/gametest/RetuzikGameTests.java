package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.BodyPose;
import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Автотести на справжньому сервері Minecraft (./gradlew runGameTestServer, запускаються в CI).
 * Перевіряють серверну частину: реєстрацію, тік, цілі, збереження. Рендер і міміку тут не видно —
 * їх перевіряємо в грі за docs/TESTING.md.
 */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RetuzikGameTests {
    private RetuzikGameTests() {}

    @GameTest(template = "floor5", timeoutTicks = 200)
    public static void livesAndSaves(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 1, 2);
        h.runAfterDelay(100, () -> {
            h.assertTrue(cat.isAlive(), "Ретузік мав прожити 100 тіків");
            cat.setExpressionOverride(Expression.CURIOUS);
            CompoundTag tag = cat.saveWithoutId(new CompoundTag());
            RetuzikEntity copy = ModEntities.RETUZIK.get().create(h.getLevel());
            h.assertTrue(copy != null, "Не вдалося створити копію");
            copy.load(tag);
            h.assertTrue(copy.getExpressionOverride() == Expression.CURIOUS, "Вираз не зберігся");
            h.assertTrue(copy.getBodyPose() == cat.getBodyPose(), "Поза не зберіглася");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 100)
    public static void sitsOnRequest(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 1, 2);
        h.runAfterDelay(10, () -> cat.requestPose(BodyPose.SIT));
        h.succeedWhen(() -> h.assertTrue(cat.getBodyPose() == BodyPose.SIT, "Ще не сів"));
    }

    @GameTest(template = "floor5", timeoutTicks = 100)
    public static void scaredWhenHurt(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 1, 2);
        h.runAfterDelay(20, () -> cat.hurt(h.getLevel().damageSources().generic(), 1.0f));
        h.runAfterDelay(25, () -> {
            h.assertTrue(cat.getExpression() == Expression.SCARED, "Після удару мав злякатися");
            h.succeed();
        });
    }
}
