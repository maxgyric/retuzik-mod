package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.Expression;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.mind.Emotion;
import com.retuzik.mind.Mind;
import com.retuzik.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Автотести «розуму» й «мозку»: голод, страх, утома, збереження. */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MindGameTests {
    private MindGameTests() {}

    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y + 1, z);
    }

    /** Щотіку перевіряє умову; успіх — коли виконалась, провал — коли скінчився час. */
    private static void within(GameTestHelper h, String name, int maxTicks, BooleanSupplier ok, Supplier<String> why) {
        boolean[] done = {false};
        for (int t = 1; t <= maxTicks; t++) {
            final int tick = t;
            h.runAfterDelay(t, () -> {
                if (done[0]) return;
                if (ok.getAsBoolean()) {
                    done[0] = true;
                    RetuzikMod.LOGGER.info("[Retuzik test] {}: ок за {} тіків", name, tick);
                    h.succeed();
                } else if (tick == maxTicks) {
                    done[0] = true;
                    h.fail(why.get());
                }
            });
        }
    }

    @GameTest(template = "arena16", timeoutTicks = 460)
    public static void eatsFoodFromGround(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), at(8, 1, 2));
        cat.mind().needs.hunger = 0.9f;
        ItemEntity beef = new ItemEntity(h.getLevel(), 0, 0, 0, new ItemStack(Items.COOKED_BEEF));
        Vec3 p = h.absoluteVec(Vec3.atBottomCenterOf(at(8, 1, 9)));
        beef.setPos(p.x, p.y, p.z);
        beef.setDeltaMovement(Vec3.ZERO);
        h.getLevel().addFreshEntity(beef);
        within(h, "eatsFoodFromGround", 440, () -> !beef.isAlive() && cat.mind().needs.hunger < 0.6f,
                () -> String.format("Не поїв: голод %.2f, заняття %s, їжа жива=%s", cat.mind().needs.hunger,
                        cat.brain().currentLabel(), beef.isAlive()));
    }

    @GameTest(template = "arena16", timeoutTicks = 300)
    public static void fleesFromCreeper(GameTestHelper h) {
        if (h.getLevel().getDifficulty() == Difficulty.PEACEFUL) {
            h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        }
        // кріпер біля стіни, кіт — ближче до середини: тікати є куди
        Creeper creeper = h.spawn(EntityType.CREEPER, at(8, 1, 3));
        creeper.setNoAi(true);
        creeper.setPersistenceRequired();
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), at(8, 1, 5));
        within(h, "fleesFromCreeper", 280, () -> cat.distanceTo(creeper) > 8.5,
                () -> String.format("Не втік: відстань %.1f, заняття %s, загроза %.2f, страх %.2f",
                        cat.distanceTo(creeper), cat.brain().currentLabel(), cat.brain().perception.threat,
                        cat.mind().emotions.get(Emotion.FEAR)));
    }

    @GameTest(template = "floor5", timeoutTicks = 120)
    public static void dozesWhenExhausted(GameTestHelper h) {
        // без свого ліжка не спить: на межі сил падає непритомний (очі закриті)
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        cat.mind().needs.fatigue = 1f;
        h.runAfterDelay(5, () -> cat.faintFromExhaustion(3));
        within(h, "faintsWhenExhausted", 30, () -> cat.isFainted() && cat.getPosture() == RetuzikEntity.POSTURE_FAINT
                        && cat.getExpression() == Expression.SLEEPING,
                () -> "Не знепритомнів: поза " + cat.getPosture() + ", вираз " + cat.getExpression().key());
    }

    /** Спить лише у своєму білому ліжку: іде до нього, лягає, закриває очі. */
    @GameTest(template = "floor5", timeoutTicks = 200)
    public static void sleepsOnCatBed(GameTestHelper h) {
        h.setBlock(new net.minecraft.core.BlockPos(4, 2, 4), com.retuzik.registry.ModBlocks.CAT_BED.get());
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 1, 2, 1);
        cat.mind().needs.fatigue = 0.92f;
        cat.mind().needs.hunger = 0.1f;
        h.runAfterDelay(2, cat::scanForCatBed);
        within(h, "sleepsOnCatBed", 190, () -> "sleep".equals(cat.brain().currentId()) && cat.getPosture() == RetuzikEntity.POSTURE_SLEEP
                        && cat.getExpression() == Expression.SLEEPING,
                () -> "Не ліг спати: заняття " + cat.brain().currentLabel() + ", поза " + cat.getPosture() + ", ліжко " + cat.catBed());
    }

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void mindSaves(GameTestHelper h) {
        Mind m = new Mind();
        m.personality(net.minecraft.util.RandomSource.create(42));
        m.needs.hunger = 0.42f;
        m.emotions.set(Emotion.JOY, 0.7f);
        Mind copy = new Mind();
        copy.load(m.save());
        h.assertTrue(Math.abs(copy.needs.hunger - 0.42f) < 1e-4, "Голод не зберігся");
        h.assertTrue(Math.abs(copy.emotions.get(Emotion.JOY) - 0.7f) < 1e-4, "Радість не зберіглася");
        h.assertTrue(Math.abs(copy.personality().curiosity - m.personality().curiosity) < 1e-6, "Характер не зберігся");
        h.succeed();
    }
}
