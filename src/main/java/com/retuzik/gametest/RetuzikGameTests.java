package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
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
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        h.runAfterDelay(100, () -> {
            h.assertTrue(cat.isAlive(), "Ретузік мав прожити 100 тіків");
            cat.setExpressionOverride(Expression.CURIOUS);
            CompoundTag tag = cat.saveWithoutId(new CompoundTag());
            RetuzikEntity copy = ModEntities.RETUZIK.get().create(h.getLevel());
            h.assertTrue(copy != null, "Не вдалося створити копію");
            copy.load(tag);
            h.assertTrue(copy.getExpressionOverride() == Expression.CURIOUS, "Вираз не зберігся");
            h.assertTrue(RetuzikEntity.NAME.equals(copy.getCustomName() == null ? null : copy.getCustomName().getString())
                    || copy.getCustomName() == null, "Імʼя зіпсувалося");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 100)
    public static void swingDoesNotCrash(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        h.runAfterDelay(10, () -> {
            cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            for (String a : RetuzikEntity.ACTIONS) cat.triggerAction(a);
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(cat.isAlive(), "Ретузік мав пережити дії");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 100)
    public static void scaredWhenHurt(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        h.runAfterDelay(20, () -> cat.hurt(h.getLevel().damageSources().generic(), 1.0f));
        h.runAfterDelay(25, () -> {
            Expression e = cat.getExpression();
            h.assertTrue(e == Expression.HURT || e == Expression.SCARED, "Після удару мав скривитися/злякатися, а не " + e);
            h.succeed();
        });
    }

    /** Удар від гравця: болить → страшно → злиться → ображається. */
    @GameTest(template = "floor5", timeoutTicks = 300)
    public static void hurtEpisodeFromPlayer(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        net.minecraft.world.entity.player.Player pl = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        pl.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        java.util.List<Expression> seen = new java.util.ArrayList<>();
        h.runAfterDelay(10, () -> cat.hurt(h.getLevel().damageSources().playerAttack(pl), 1.0f));
        h.onEachTick(() -> {
            Expression e = cat.getExpression();
            if (seen.isEmpty() || seen.get(seen.size() - 1) != e) seen.add(e);
        });
        h.runAfterDelay(240, () -> {
            int hurt = seen.indexOf(Expression.HURT), scared = seen.indexOf(Expression.SCARED),
                    angry = seen.indexOf(Expression.ANGRY), off = seen.indexOf(Expression.OFFENDED);
            h.assertTrue(hurt >= 0 && scared > hurt && angry > scared && off > angry,
                    "Мала бути послідовність HURT→SCARED→ANGRY→OFFENDED, а було " + seen);
            h.assertTrue(cat.mind().isOffended(), "Мав ображатися");
            h.succeed();
        });
    }

    /** Уві сні не говорить. */
    @GameTest(template = "floor5", timeoutTicks = 60)
    public static void silentWhileAsleep(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        h.runAfterDelay(10, () -> {
            cat.mind().dozing = true;
            h.assertFalse(cat.speaker().say(com.retuzik.dialogue.Speaker.Priority.URGENT, "thanks_food"), "Говорив уві сні");
            h.succeed();
        });
    }

    /** Shift+ПКМ з предметом не віддає предмет коту. */
    @GameTest(template = "floor5", timeoutTicks = 60)
    public static void shiftClickKeepsItem(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        net.minecraft.world.entity.player.Player pl = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        pl.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 2.5)));
        h.runAfterDelay(10, () -> {
            pl.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            pl.setShiftKeyDown(true);
            cat.interact(pl, net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(pl.getMainHandItem().getCount() == 3, "Shift+ПКМ забрав предмет");
            h.assertTrue(cat.inventory().count(st -> st.is(net.minecraft.world.item.Items.DIAMOND)) == 0 && !cat.getMainHandItem().is(net.minecraft.world.item.Items.DIAMOND), "Кіт отримав предмет через Shift+ПКМ");
            h.succeed();
        });
    }
}
