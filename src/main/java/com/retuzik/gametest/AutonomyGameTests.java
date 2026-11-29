package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.build.BuildJob;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.hobby.Hobbies.Hobby;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Самостійність і нові доручення: сон досхочу, полювання без навички, пошук, крона, стіна, камінь, захоплення. */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AutonomyGameTests {
    private AutonomyGameTests() {}

    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y + 1, z);
    }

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

    private static RetuzikEntity cat(GameTestHelper h, BlockPos pos) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), pos);
        cat.mind().needs.hunger = 0.1f;
        cat.mind().needs.fatigue = 0.05f;
        return cat;
    }

    private static void order(RetuzikEntity cat, Order o) {
        cat.orderState().set(o, null, cat.level().getGameTime(), cat.blockPosition());
    }

    /** «Виспись»: іде в ліжко й спить, доки бадьорість не стане 100%, тоді встає сам. */
    @GameTest(template = "floor5", timeoutTicks = 420)
    public static void sleepsUntilFullyRested(GameTestHelper h) {
        h.setBlock(new BlockPos(4, 2, 4), com.retuzik.registry.ModBlocks.CAT_BED.get());
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 1, 2, 1);
        cat.mind().needs.hunger = 0.1f;
        cat.mind().needs.fatigue = 0.07f;
        boolean[] slept = {false};
        h.runAfterDelay(2, () -> {
            cat.scanForCatBed();
            order(cat, Order.SLEEP);
        });
        within(h, "sleepsUntilFullyRested", 410, () -> {
            if (cat.getPosture() == RetuzikEntity.POSTURE_SLEEP) slept[0] = true;
            return slept[0] && cat.orderState().is(Order.FREE) && cat.mind().needs.fatigue == 0f;
        }, () -> "Не виспався до 100%: спав " + slept[0] + ", втома " + cat.mind().needs.fatigue + ", доручення "
                + cat.orderState().order + ", заняття " + cat.brain().currentLabel());
    }

    /** «Полюй» без навички: усе одно полює на курку (раніше казав «ок» і нічого не робив). */
    @GameTest(template = "arena16", timeoutTicks = 620)
    public static void huntsOnOrderWithoutSkill(GameTestHelper h) {
        var chicken = h.spawn(EntityType.CHICKEN, at(8, 1, 12));
        chicken.setNoAi(true);
        RetuzikEntity cat = cat(h, at(8, 1, 4));
        order(cat, Order.HUNT);
        within(h, "huntsOnOrderWithoutSkill", 600, () -> !chicken.isAlive(),
                () -> "Не полював: заняття " + cat.brain().currentLabel() + ", причина " + cat.recentFailure());
    }

    /** Погодився полювати, а дичини немає — іде шукати, а не стоїть. */
    @GameTest(template = "arena16", timeoutTicks = 260)
    public static void searchesWhenNothingAround(GameTestHelper h) {
        RetuzikEntity cat = cat(h, at(8, 1, 8));
        order(cat, Order.HUNT);
        within(h, "searchesWhenNothingAround", 250, () -> "search".equals(cat.brain().currentId()),
                () -> "Не пішов шукати: заняття " + cat.brain().currentLabel() + ", простій " + cat.brain().orderStall);
    }

    /** Стовбур, повністю схований у листі (і низ, і крона): рубає всі 5 колод, а не лише 3 нижні. */
    @GameTest(template = "arena16", timeoutTicks = 1820)
    public static void chopsWholeTrunkInLeaves(GameTestHelper h) {
        h.setBlock(at(8, 0, 10), Blocks.DIRT);
        for (int y = 1; y <= 5; y++) h.setBlock(at(8, y, 10), Blocks.OAK_LOG);
        var leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = 1; y <= 5; y++) {
            int r = y >= 3 ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (dx == 0 && dz == 0) continue;
                h.setBlock(at(8 + dx, y, 10 + dz), leaf);
            }
        }
        RetuzikEntity cat = cat(h, at(8, 1, 4));
        cat.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        order(cat, Order.GATHER_WOOD);
        within(h, "chopsWholeTrunkInLeaves", 1800, () -> cat.inventory().count(s -> s.is(Items.OAK_LOG)) >= 5,
                () -> "Порубав не весь стовбур: колод " + cat.inventory().count(s -> s.is(Items.OAK_LOG)) + ", заняття "
                        + cat.brain().currentLabel() + ", причина " + cat.recentFailure() + ", рух " + cat.movement().status()
                        + ", стан " + cat.brain().currentDebug() + ", база " + h.absolutePos(at(8, 1, 10)));
    }

    /** «Збудуй стіну»: ставить блоки з рюкзака перед тобою. */
    @GameTest(template = "arena16", timeoutTicks = 1220)
    public static void buildsWallFromBackpack(GameTestHelper h) {
        RetuzikEntity cat = cat(h, at(8, 1, 3));
        cat.inventory().add(new ItemStack(Items.COBBLESTONE, 30));
        cat.setBuildJob(new BuildJob(BuildJob.Kind.WALL, h.absolutePos(at(8, 1, 3)), Direction.SOUTH));
        order(cat, Order.BUILD_WALL);
        within(h, "buildsWallFromBackpack", 1200, () -> cat.buildJob() == null
                        && h.getLevel().getBlockState(h.absolutePos(at(8, 2, 6))).is(Blocks.COBBLESTONE),
                () -> "Стіну не збудовано: лишилося " + (cat.buildJob() == null ? "?" : cat.buildJob().remaining(h.getLevel()).size())
                        + ", бруківки " + cat.inventory().count(s -> s.is(Items.COBBLESTONE)) + ", заняття " + cat.brain().currentLabel());
    }

    /** «Добудь каменю» з кіркою: копає природний камінь. */
    @GameTest(template = "arena16", timeoutTicks = 620)
    public static void getsStoneWithPickaxe(GameTestHelper h) {
        for (int x = 6; x <= 10; x++) for (int y = 1; y <= 2; y++) h.setBlock(at(x, y, 10), Blocks.STONE);
        RetuzikEntity cat = cat(h, at(8, 1, 5));
        cat.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        order(cat, Order.GATHER_STONE);
        within(h, "getsStoneWithPickaxe", 600, () -> cat.inventory().count(s -> s.is(Items.COBBLESTONE)) >= 3,
                () -> "Не добув каменю: бруківки " + cat.inventory().count(s -> s.is(Items.COBBLESTONE)) + ", заняття "
                        + cat.brain().currentLabel() + ", причина " + cat.recentFailure());
    }

    /** Вільний час: сам збирає квіти собі в рюкзак (улюблена справа). */
    @GameTest(template = "arena16", timeoutTicks = 720)
    public static void picksFlowersAsHobby(GameTestHelper h) {
        for (int x = 3; x <= 5; x++) {
            h.setBlock(at(x, 0, 12), Blocks.DIRT);
            h.setBlock(at(x, 1, 12), Blocks.POPPY);
        }
        RetuzikEntity cat = cat(h, at(8, 1, 8));
        var pers = cat.mind().personality();
        pers.curiosity = 0.1f;
        pers.independence = 0.9f;
        pers.sociability = 0.1f;
        for (Hobby hb : Hobby.values()) cat.hobbies().set(hb, 0.05f);
        cat.hobbies().set(Hobby.FLOWERS, 1f);
        // дім далеко (квіти біля дому — то твій сад, їх не чіпає)
        cat.places().remember(Places.Kind.HOME, h.getLevel().dimension(), h.absolutePos(at(15, 1, 0)));
        within(h, "picksFlowersAsHobby", 700, () -> cat.inventory().count(s -> s.is(Items.POPPY)) >= 1,
                () -> "Не збирав квітів: заняття " + cat.brain().currentLabel() + ", маків " + cat.inventory().count(s -> s.is(Items.POPPY)));
    }

    /** Справжній ліс (дуби й берези з генератора світу): рубає швидко, без «стрибків на місці». */
    @GameTest(template = "forest24", timeoutTicks = 1820)
    public static void chopsRealForest(GameTestHelper h) {
        forest(h, 0);
    }

    /** Густий ліс, як у справжньому світі: низька крона, кущі, трава, горбки — і без сокири. */
    @GameTest(template = "forest24", timeoutTicks = 2420)
    public static void chopsDenseForestByHand(GameTestHelper h) {
        forest(h, -1);
    }

    /** Те саме з навичкою Будівництво 1 (підставляє блоки під себе в кроні). */
    @GameTest(template = "forest24", timeoutTicks = 1820)
    public static void chopsRealForestClimbing(GameTestHelper h) {
        forest(h, 1);
    }

    private static void forest(GameTestHelper h, int building) {
        var level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) {
            h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
            h.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
        }
        int planted = 0;
        boolean dense = building < 0;
        int[][] trees = dense
                ? new int[][]{{4, 4}, {9, 3}, {14, 5}, {19, 4}, {3, 9}, {16, 10}, {20, 9}, {4, 15}, {8, 19}, {14, 18}, {19, 16}, {9, 8}, {15, 14}}
                : new int[][]{{5, 5}, {11, 4}, {17, 6}, {4, 12}, {18, 12}, {6, 18}, {12, 19}, {17, 17}};
        if (dense) {
            // горбки й трава
            var rnd = net.minecraft.util.RandomSource.create(7);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) {
                int r = rnd.nextInt(10);
                if (r == 0 && Math.abs(x - 12) + Math.abs(z - 12) > 2) {
                    h.setBlock(new BlockPos(x, 2, z), Blocks.GRASS_BLOCK);
                    h.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
                } else if (r < 4) {
                    h.setBlock(new BlockPos(x, 2, z), Blocks.SHORT_GRASS);
                } else if (r == 4) {
                    h.setBlock(new BlockPos(x, 2, z), Blocks.FERN);
                }
            }
        }
        for (int i = 0; i < trees.length; i++) {
            // як ванільний дуб/береза: стовбур 4–6, крона 5×5 на два шари (без випадкових кутів) і 3×3 на два шари
            boolean birch = i % 3 == 2;
            int height = 4 + (i * 7) % 3 + (birch ? 1 : 0);
            var log = birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG;
            var leaf = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            int x0 = trees[i][0], z0 = trees[i][1];
            h.setBlock(new BlockPos(x0, 1, z0), Blocks.GRASS_BLOCK);
            for (int y = 0; y < height; y++) h.setBlock(new BlockPos(x0, 2 + y, z0), log);
            int top = 2 + height - 1;
            if (dense) {
                // кущик листя біля стовбура на рівні землі
                for (Direction d : Direction.Plane.HORIZONTAL) if ((i + d.ordinal()) % 3 == 0) h.setBlock(new BlockPos(x0, 2, z0).relative(d), leaf);
            }
            for (int y = top - (dense ? 3 : 2); y <= top + 1; y++) {
                int r = y <= top - 1 ? 2 : 1;
                for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r && Math.abs(dz) == r && ((x0 + y + dz) % 2 == 0 || y == top + 1)) continue;
                    BlockPos q = new BlockPos(x0 + dx, y, z0 + dz);
                    if (h.getLevel().getBlockState(h.absolutePos(q)).isAir()) h.setBlock(q, leaf);
                }
            }
            planted++;
        }
        final int plantedF = planted;
        RetuzikMod.LOGGER.info("[Retuzik test] ліс: посаджено {} з {}, під ногами {}", planted, trees.length,
                level.getBlockState(h.absolutePos(new BlockPos(12, 1, 12))));
        RetuzikEntity cat = cat(h, new BlockPos(12, 2, 12));
        if (!dense) cat.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        cat.skills().setLevel(com.retuzik.skill.Skill.BUILDING, Math.max(0, building));
        if (building > 0) cat.inventory().add(new ItemStack(Items.DIRT, 16));
        order(cat, Order.GATHER_WOOD);
        int[] firstLog = {-1};
        java.util.function.IntSupplier logs = () -> cat.inventory().count(s -> s.is(net.minecraft.tags.ItemTags.LOGS));
        String name = dense ? "chopsDenseForestByHand" : "chopsRealForest" + (building > 0 ? "Climbing" : "");
        int limit = dense ? 2400 : 1800;
        int need = dense ? 12 : 14;
        for (int t = 1; t <= limit; t++) {
            final int tick = t;
            h.runAfterDelay(t, () -> {
                if (firstLog[0] < 0 && logs.getAsInt() > 0) firstLog[0] = tick;
                if (tick % 200 == 0) RetuzikMod.LOGGER.info("[Retuzik test] {} t={} колод {} стрибків {} заняття {} рух {} стан {}", name, tick,
                        logs.getAsInt(), cat.jumpsDebug, cat.brain().currentLabel(), cat.movement().status(), cat.brain().currentDebug());
            });
        }
        within(h, name, limit, () -> {
                    boolean ok = logs.getAsInt() >= need;
                    if (ok) RetuzikMod.LOGGER.info("[Retuzik test] {}: перша колода на тіку {}, стрибків {}", name, firstLog[0], cat.jumpsDebug);
                    return ok;
                },
                () -> "Рубає повільно: дерев " + plantedF + ", колод " + logs.getAsInt() + ", перша колода на тіку " + firstLog[0]
                        + ", стрибків " + cat.jumpsDebug + ", заняття " + cat.brain().currentLabel() + ", причина " + cat.recentFailure()
                        + ", рух " + cat.movement().status() + ", стан " + cat.brain().currentDebug());
    }
}
