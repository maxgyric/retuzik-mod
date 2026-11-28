package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.registry.ModEntities;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Автотести етапів 6–10: доручення, добування за правилами інструментів, крафт, бій, полювання, дім. */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorkGameTests {
    private WorkGameTests() {}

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

    @GameTest(template = "arena16", timeoutTicks = 820)
    public static void chopsTree(GameTestHelper h) {
        h.setBlock(at(8, 0, 10), Blocks.DIRT);
        for (int y = 1; y <= 4; y++) h.setBlock(at(8, y, 10), Blocks.OAK_LOG);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) h.setBlock(at(8 + dx, 5, 10 + dz), Blocks.OAK_LEAVES);
        }
        RetuzikEntity cat = cat(h, at(8, 1, 5));
        cat.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        order(cat, Order.GATHER_WOOD);
        within(h, "chopsTree", 800, () -> cat.inventory().count(s -> s.is(Items.OAK_LOG)) >= 3,
                () -> "Не нарубав: колод " + cat.inventory().count(s -> s.is(Items.OAK_LOG)) + ", заняття " + cat.brain().currentLabel()
                        + ", доручення " + cat.orderState().order.key() + ", рух " + cat.movement().status());
    }

    @GameTest(template = "arena16", timeoutTicks = 820)
    public static void minesOreWithRightTool(GameTestHelper h) {
        h.setBlock(at(8, 1, 10), Blocks.IRON_ORE);
        RetuzikEntity cat = cat(h, at(8, 1, 5));
        cat.skills().setLevel(Skill.GATHERING, 3);
        cat.inventory().add(new ItemStack(Items.STONE_PICKAXE));
        order(cat, Order.GATHER_ORE);
        within(h, "minesOreWithRightTool", 800, () -> cat.inventory().count(s -> s.is(Items.RAW_IRON)) >= 1,
                () -> "Не добув залізо: заняття " + cat.brain().currentLabel() + ", доручення " + cat.orderState().order.key()
                        + ", руда на місці: " + h.getBlockState(at(8, 1, 10)).getBlock());
    }

    @GameTest(template = "arena16", timeoutTicks = 300)
    public static void leavesOreWithWeakTool(GameTestHelper h) {
        h.setBlock(at(8, 1, 10), Blocks.IRON_ORE);
        RetuzikEntity cat = cat(h, at(8, 1, 5));
        cat.skills().setLevel(Skill.GATHERING, 3);
        cat.knowledge().raise("mech:tool_tiers", KnowledgeLevel.PURPOSE);
        cat.inventory().add(new ItemStack(Items.WOODEN_PICKAXE));
        order(cat, Order.GATHER_ORE);
        h.runAfterDelay(260, () -> {
            h.assertBlockPresent(Blocks.IRON_ORE, at(8, 1, 10));
            h.assertTrue(cat.inventory().count(s -> s.is(Items.RAW_IRON)) == 0, "Добув те, що не можна");
            h.assertTrue(!cat.orderState().is(Order.GATHER_ORE), "Не відмовився від доручення");
            h.succeed();
        });
    }

    @GameTest(template = "arena16", timeoutTicks = 1220)
    public static void craftsPickaxeFromLogs(GameTestHelper h) {
        h.setBlock(at(10, 1, 8), Blocks.CRAFTING_TABLE);
        RetuzikEntity cat = cat(h, at(8, 1, 8));
        cat.skills().setLevel(Skill.CRAFTING, 2);
        cat.inventory().add(new ItemStack(Items.OAK_LOG, 3));
        for (String r : new String[]{"oak_planks", "stick", "wooden_pickaxe"}) {
            cat.knowledge().raise("recipe:minecraft:" + r, KnowledgeLevel.PURPOSE);
        }
        order(cat, Order.CRAFT);
        within(h, "craftsPickaxeFromLogs", 1200, () -> cat.inventory().count(s -> s.is(Items.WOODEN_PICKAXE)) >= 1,
                () -> "Не зробив кирку: дошок " + cat.inventory().count(s -> s.is(net.minecraft.tags.ItemTags.PLANKS))
                        + ", палиць " + cat.inventory().count(s -> s.is(Items.STICK)) + ", заняття " + cat.brain().currentLabel()
                        + ", остання репліка " + cat.speaker().lastCategory);
    }

    @GameTest(template = "arena16", timeoutTicks = 30)
    public static void doesNotCraftUnknown(GameTestHelper h) {
        RetuzikEntity cat = cat(h, at(8, 1, 8));
        cat.inventory().add(new ItemStack(Items.OAK_PLANKS, 8));
        h.assertTrue(!cat.knowsRecipe(Items.WOODEN_PICKAXE), "Знає рецепт, якого не бачив");
        h.assertTrue(com.retuzik.craft.CraftingHelper.findCraftable(cat, Items.STICK, false) != null, "Справжній рецепт палиці не знайдено");
        h.succeed();
    }

    @GameTest(template = "arena16", timeoutTicks = 520)
    public static void fightsZombie(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        Zombie z = h.spawn(EntityType.ZOMBIE, at(8, 1, 10));
        z.setNoAi(true);
        z.setPersistenceRequired();
        RetuzikEntity cat = cat(h, at(8, 1, 6));
        cat.skills().setLevel(Skill.COMBAT, 5);
        cat.mind().personality(net.minecraft.util.RandomSource.create(1)).courage = 0.9f;
        cat.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        order(cat, Order.GUARD);
        within(h, "fightsZombie", 500, () -> !z.isAlive(),
                () -> "Не переміг зомбі: його здоровʼя " + z.getHealth() + ", заняття " + cat.brain().currentLabel());
    }

    @GameTest(template = "arena16", timeoutTicks = 720)
    public static void huntsChickenWhenHungry(GameTestHelper h) {
        Chicken c = h.spawn(EntityType.CHICKEN, at(8, 1, 11));
        RetuzikEntity cat = cat(h, at(8, 1, 4));
        cat.mind().needs.hunger = 0.75f;
        cat.skills().setLevel(Skill.HUNTING, 1);
        within(h, "huntsChickenWhenHungry", 700, () -> !c.isAlive(),
                () -> "Не вполював: заняття " + cat.brain().currentLabel() + ", голод " + cat.mind().needs.hunger);
    }

    @GameTest(template = "arena16", timeoutTicks = 60)
    public static void findsHome(GameTestHelper h) {
        // кімната 7×7 з дверима, ліжком, сундуком, факелами й дахом
        for (int x = 4; x <= 10; x++) {
            for (int z = 4; z <= 10; z++) {
                for (int y = 1; y <= 4; y++) {
                    boolean wall = x == 4 || x == 10 || z == 4 || z == 10;
                    if (y == 4) h.setBlock(at(x, y, z), Blocks.OAK_PLANKS);
                    else if (wall) h.setBlock(at(x, y, z), Blocks.OAK_PLANKS);
                }
            }
        }
        BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        h.setBlock(at(7, 1, 7), foot.setValue(BedBlock.PART, BedPart.HEAD));
        h.setBlock(at(7, 1, 8), foot.setValue(BedBlock.PART, BedPart.FOOT));
        h.setBlock(at(5, 1, 5), Blocks.CHEST);
        h.setBlock(at(9, 1, 5), Blocks.CRAFTING_TABLE);
        h.setBlock(at(5, 1, 9), Blocks.FURNACE);
        h.setBlock(at(9, 1, 9), Blocks.LANTERN);
        h.setBlock(at(5, 3, 7), Blocks.GLOWSTONE);
        RetuzikEntity cat = cat(h, at(6, 1, 6));
        cat.places().remember(Places.Kind.BED, h.getLevel().dimension(), h.absolutePos(at(7, 1, 7)));
        h.runAfterDelay(5, () -> {
            cat.checkHome();
            h.assertTrue(cat.places().home() != null, "Не впізнав дім: оцінка " +
                    com.retuzik.home.HomeEvaluator.evaluate(h.getLevel(), h.absolutePos(at(7, 1, 7))).score);
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 30)
    public static void inventorySaves(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        cat.inventory().add(new ItemStack(Items.DIAMOND, 5));
        cat.inventory().add(new ItemStack(Items.BREAD, 3));
        cat.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        cat.skills().setLevel(Skill.COMBAT, 4);
        cat.knowledge().raise("item:minecraft:diamond", KnowledgeLevel.USED);
        cat.places().remember(Places.Kind.HOME, h.getLevel().dimension(), new BlockPos(1, 2, 3));
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        cat.saveWithoutId(tag);
        RetuzikEntity copy = ModEntities.RETUZIK.get().create(h.getLevel());
        h.assertTrue(copy != null, "не створився");
        copy.load(tag);
        h.assertTrue(copy.inventory().count(s -> s.is(Items.DIAMOND)) == 5, "алмази не збереглися");
        h.assertTrue(copy.inventory().count(s -> s.is(Items.BREAD)) == 3, "хліб не зберігся");
        h.assertTrue(copy.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "шолом не зберігся");
        h.assertTrue(copy.skills().level(Skill.COMBAT) == 4, "навичка не збереглася");
        h.assertTrue(copy.knowledge().level("item:minecraft:diamond") == KnowledgeLevel.USED, "знання не збереглися");
        h.assertTrue(copy.places().home() != null && copy.places().home().pos().equals(new BlockPos(1, 2, 3)), "дім не зберігся");
        h.succeed();
    }

    @GameTest(template = "floor5", timeoutTicks = 80)
    public static void survivesLethalHit(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        cat.hurt(h.getLevel().damageSources().generic(), 1000f);
        h.runAfterDelay(10, () -> h.assertTrue(cat.isDeadOrDying() && !cat.isRemoved(), "Мав лежати «мертвим», а не зникнути"));
        h.runAfterDelay(55, () -> {
            h.assertTrue(cat.isAlive() && cat.getHealth() > 0 && !cat.isRemoved(), "Не відродився за 2 с");
            h.assertTrue(cat.memory().count(com.retuzik.memory.MemoryEvent.NEAR_DEATH) == 1, "Не запамʼятав");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 30)
    public static void consentDependsOnState(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        cat.mind().relationship(p).trust = 0.8f;
        cat.mind().relationship(p).attachment = 0.5f;
        var ok = com.retuzik.order.Consent.evaluate(cat, p, Order.FOLLOW, 0);
        h.assertTrue(ok.accepted(), "Відмовився йти за другом: " + ok.reason());
        cat.mind().needs.fatigue = 0.97f;
        cat.mind().needs.hunger = 0.9f;
        var tired = com.retuzik.order.Consent.evaluate(cat, p, Order.GATHER_WOOD, 0);
        h.assertTrue(!tired.accepted() || tired.verdict() == com.retuzik.order.Consent.Verdict.RELUCTANT,
                "Виснажений охоче погодився рубати: " + tired.willingness());
        var noPick = com.retuzik.order.Consent.evaluate(cat, p, Order.GATHER_ORE, 0);
        h.assertTrue(!noPick.accepted(), "Погодився добувати руду без кирки й навички");
        h.succeed();
    }

    /** Голодний сам іде до куща солодких ягід і збирає їх (заняття «forage»). */
    @GameTest(template = "arena16", timeoutTicks = 620)
    public static void picksBerriesWhenHungry(GameTestHelper h) {
        for (int i = 0; i < 3; i++) {
            h.setBlock(at(4 + i * 3, 1, 12), net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3));
        }
        RetuzikEntity cat = cat(h, at(8, 1, 4));
        cat.mind().needs.hunger = 0.7f;
        within(h, "picksBerriesWhenHungry", 600,
                () -> cat.inventory().count(st -> st.is(net.minecraft.world.item.Items.SWEET_BERRIES)) > 0 || cat.mind().needs.hunger < 0.5f,
                () -> "Не зібрав ягід: заняття " + cat.brain().currentLabel() + ", голод " + cat.mind().needs.hunger);
    }

    /** «Дай мені їжі» — кидає їжу гравцю, рюкзак худне. */
    @GameTest(template = "floor5", timeoutTicks = 60)
    public static void givesFoodOnOrder(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        cat.mind().relationship(p).trust = 0.8f;
        cat.inventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 6));
        h.runAfterDelay(5, () -> cat.receiveOrder(p, Order.GIVE_FOOD));
        h.runAfterDelay(30, () -> {
            int left = cat.inventory().count(st -> st.is(net.minecraft.world.item.Items.BREAD));
            h.assertTrue(left < 6, "Не віддав їжі: у рюкзаку досі " + left);
            h.assertTrue(cat.orderState().order != Order.GIVE_FOOD, "Миттєве доручення стало станом");
            h.succeed();
        });
    }

    /** Дерево в гущавині: довкола стовбура листя — прорубує його й рубає колоди. */
    @GameTest(template = "arena16", timeoutTicks = 1220)
    public static void chopsTreeThroughLeaves(GameTestHelper h) {
        h.setBlock(at(8, 0, 10), Blocks.DIRT);
        for (int y = 1; y <= 4; y++) h.setBlock(at(8, y, 10), Blocks.OAK_LOG);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = 1; y <= 5; y++) {
                    if (dx == 0 && dz == 0 && y <= 4) continue;
                    h.setBlock(at(8 + dx, y, 10 + dz), Blocks.OAK_LEAVES.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                }
            }
        }
        RetuzikEntity cat = cat(h, at(8, 1, 4));
        cat.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        order(cat, Order.GATHER_WOOD);
        within(h, "chopsTreeThroughLeaves", 1200, () -> cat.inventory().count(s -> s.is(Items.OAK_LOG)) >= 2,
                () -> "Не прорубався до дерева: колод " + cat.inventory().count(s -> s.is(Items.OAK_LOG)) + ", заняття "
                        + cat.brain().currentLabel() + ", причина " + cat.recentFailure() + ", рух " + cat.movement().status());
    }

    /** Упав у яму (стіни в 3 блоки): з «Підставкою» й землею в рюкзаку вилазить стовпом. */
    @GameTest(template = "arena16", timeoutTicks = 520)
    public static void pillarsOutOfPit(GameTestHelper h) {
        for (int y = 1; y <= 3; y++) {
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                h.setBlock(at(8, y, 8).relative(d), Blocks.STONE);
            }
        }
        RetuzikEntity cat = cat(h, at(8, 1, 8));
        cat.skills().setLevel(Skill.BUILDING, 1);
        cat.inventory().add(new ItemStack(Items.DIRT, 8));
        cat.commandMoveTo(h.absolutePos(at(8, 1, 13)));
        double startY = h.absoluteVec(net.minecraft.world.phys.Vec3.atBottomCenterOf(at(8, 1, 8))).y;
        within(h, "pillarsOutOfPit", 500, () -> cat.getY() >= startY + 2.9 || cat.blockPosition().getZ() >= h.absolutePos(at(8, 1, 10)).getZ(),
                () -> "Не виліз: y " + cat.getY() + " (старт " + startY + "), землі " + cat.inventory().count(s -> s.is(Items.DIRT))
                        + ", причина " + cat.recentFailure() + ", рух " + cat.movement().status());
    }

    /** Ворожі моби помічають кота й нападають на нього. */
    @GameTest(template = "arena16", timeoutTicks = 140)
    public static void hostileMobTargetsCat(GameTestHelper h) {
        RetuzikEntity cat = cat(h, at(4, 1, 4));
        var zombie = h.spawn(EntityType.ZOMBIE, at(10, 1, 10));
        within(h, "hostileMobTargetsCat", 120, () -> zombie.getTarget() == cat,
                () -> "Зомбі не націлився на кота: ціль " + zombie.getTarget());
    }

    /** Довіряє — розповідає плани. */
    @GameTest(template = "floor5", timeoutTicks = 40)
    public static void tellsPlansWhenTrusting(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        cat.mind().relationship(p).trust = 0.9f;
        cat.mind().relationship(p).attachment = 0.8f;
        h.runAfterDelay(5, () -> {
            cat.plans().tick2s();
            h.assertTrue(!cat.plans().active().isEmpty(), "Не придумав жодного плану");
            cat.tellPlans(p);
            h.assertTrue(cat.speaker().lastCategory != null && cat.speaker().lastCategory.startsWith("plans.tell"),
                    "Не розповів плани: " + cat.speaker().lastCategory);
            h.succeed();
        });
    }

    /** Налаштування кота зберігаються; сортування обʼєднує й упорядковує рюкзак. */
    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void settingsAndSort(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        cat.settings().apply("auto", "false");
        cat.settings().apply("w.work", "0");
        cat.settings().apply("chat", "1.5");
        var copy = new com.retuzik.settings.CatSettings();
        copy.load(cat.settings().save());
        h.assertTrue(!copy.autonomousWork && copy.weight(com.retuzik.settings.CatSettings.Group.WORK) == 0f
                && Math.abs(copy.chattiness - 1.5f) < 1e-4, "Налаштування не зберіглися");
        cat.inventory().storage.setItem(5, new ItemStack(Items.BREAD, 3));
        cat.inventory().storage.setItem(9, new ItemStack(Items.BREAD, 4));
        cat.inventory().storage.setItem(12, new ItemStack(Items.IRON_SWORD));
        cat.inventory().sort();
        h.assertTrue(cat.inventory().storage.getItem(0).is(Items.IRON_SWORD), "Зброя мала стати першою");
        h.assertTrue(cat.inventory().storage.getItem(1).is(Items.BREAD) && cat.inventory().storage.getItem(1).getCount() == 7,
                "Хліб мав обʼєднатися: " + cat.inventory().storage.getItem(1));
        h.succeed();
    }

    /** Дзвіночок: поруч — «Підійди»; далеко — зʼявляється біля гравця. Порожній човен його не «ловить». */
    @GameTest(template = "arena16", timeoutTicks = 30)
    public static void bellCallsCatAndBoatRules(GameTestHelper h) {
        RetuzikEntity cat = cat(h, at(3, 1, 3));
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(12.5, 2, 12.5)));
        cat.mind().relationship(p);
        order(cat, Order.STAY);
        cat.callByBell(p);
        h.assertTrue(cat.orderState().is(Order.COME), "Після дзвіночка мав іти до гравця, а доручення " + cat.orderState().order);
        p.moveTo(p.getX() + 80, p.getY(), p.getZ());
        cat.callByBell(p);
        h.assertTrue(cat.distanceTo(p) < 4, "Далекий кіт не зʼявився біля гравця: " + cat.distanceTo(p));
        var boat = EntityType.OAK_BOAT.create(h.getLevel());
        boat.moveTo(cat.getX() + 1, cat.getY(), cat.getZ());
        h.getLevel().addFreshEntity(boat);
        h.assertFalse(cat.startRiding(boat), "Сів у порожній човен без гравця");
        h.succeed();
    }

    /** Вода не гальмує його, як звичайного моба. */
    @GameTest(template = "floor5", timeoutTicks = 40)
    public static void swimsAtNormalSpeed(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        h.runAfterDelay(25, () -> {
            var a = cat.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.WATER_MOVEMENT_EFFICIENCY);
            h.assertTrue(a != null && a.getValue() >= 0.3, "Опір води як у моба: " + (a == null ? "нема атрибута" : a.getValue()));
            h.succeed();
        });
    }
}
