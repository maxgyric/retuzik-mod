package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.navigation.NavigationMemory;
import com.retuzik.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Автотести навігації на справжньому сервері. Арена 16x7x16 (камʼяна підлога на y=0),
 * перешкоди будуються прямо в тесті. Успіх — Ретузік дійшов до цілі, не постраждавши.
 */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NavigationGameTests {
    private NavigationGameTests() {}

    private static RetuzikEntity spawnAndSend(GameTestHelper h, BlockPos from, BlockPos to) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), from);
        cat.commandMoveTo(h.absolutePos(to));
        return cat;
    }

    private static void arriveSafely(GameTestHelper h, RetuzikEntity cat, BlockPos to) {
        h.onEachTick(() -> {
            if (cat.isInLava() || cat.isOnFire()) h.fail("Ретузік ступив у лаву/вогонь");
        });
        h.succeedWhen(() -> {
            double d = cat.position().distanceTo(h.absoluteVec(to.getCenter()).subtract(0, 0.5, 0));
            h.assertTrue(d < 1.8, "Ще йде, відстань " + String.format("%.1f", d));
        });
    }

    /** Стіна через усю арену, у ній дерев'яні двері: треба відчинити й пройти. */
    @GameTest(template = "arena16", timeoutTicks = 500)
    public static void opensDoor(GameTestHelper h) {
        for (int x = 0; x < 16; x++) {
            for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, 8), Blocks.STONE_BRICKS);
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        h.setBlock(new BlockPos(8, 1, 8), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        h.setBlock(new BlockPos(8, 2, 8), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        BlockPos to = new BlockPos(8, 1, 13);
        arriveSafely(h, spawnAndSend(h, new BlockPos(8, 1, 3), to), to);
    }

    /** Смуга лави майже через усю арену: обійти з краю, не ступивши в неї. */
    @GameTest(template = "arena16", timeoutTicks = 600)
    public static void avoidsLava(GameTestHelper h) {
        for (int x = 0; x <= 11; x++) {
            for (int z = 7; z <= 8; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.LAVA);
        }
        BlockPos to = new BlockPos(4, 1, 13);
        arriveSafely(h, spawnAndSend(h, new BlockPos(4, 1, 2), to), to);
    }

    /** Канал з водою через усю арену: перейти вбрід/перепливти. */
    @GameTest(template = "arena16", timeoutTicks = 600)
    public static void crossesWater(GameTestHelper h) {
        for (int x = 0; x < 16; x++) {
            for (int z = 6; z <= 9; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.WATER);
                h.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
            }
        }
        BlockPos to = new BlockPos(8, 1, 13);
        arriveSafely(h, spawnAndSend(h, new BlockPos(8, 1, 2), to), to);
    }

    /** Платформа заввишки 4 блоки, на неї веде лише драбина. */
    @GameTest(template = "arena16", timeoutTicks = 800)
    public static void climbsLadder(GameTestHelper h) {
        for (int x = 0; x < 16; x++) {
            for (int z = 9; z < 16; z++) {
                for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
            }
        }
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH);
        for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(8, y, 8), ladder);
        BlockPos to = new BlockPos(8, 5, 12);
        arriveSafely(h, spawnAndSend(h, new BlockPos(8, 1, 3), to), to);
    }

    /** Обхід звивистої стіни (простий лабіринт). */
    @GameTest(template = "arena16", timeoutTicks = 600)
    public static void walksAroundWalls(GameTestHelper h) {
        for (int x = 0; x <= 12; x++) {
            for (int y = 1; y <= 2; y++) h.setBlock(new BlockPos(x, y, 5), Blocks.STONE_BRICKS);
        }
        for (int x = 3; x <= 15; x++) {
            for (int y = 1; y <= 2; y++) h.setBlock(new BlockPos(x, y, 10), Blocks.STONE_BRICKS);
        }
        BlockPos to = new BlockPos(8, 1, 14);
        arriveSafely(h, spawnAndSend(h, new BlockPos(8, 1, 1), to), to);
    }

    /** Памʼять складних місць зберігається й завантажується. */
    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void navMemorySaves(GameTestHelper h) {
        NavigationMemory m = new NavigationMemory();
        m.markHard(new BlockPos(1, 2, 3));
        m.markHard(new BlockPos(1, 2, 3));
        NavigationMemory copy = new NavigationMemory();
        copy.load(m.save());
        h.assertTrue(copy.hardSpotCount() == 1, "Мало бути 1 складне місце");
        h.assertTrue(copy.malusAt(1, 2, 3) > 0, "Штраф за складне місце мав зберегтися");
        h.assertTrue(copy.stuckEvents() == 2, "Лічильник застрягань мав зберегтися");
        h.succeed();
    }
}
