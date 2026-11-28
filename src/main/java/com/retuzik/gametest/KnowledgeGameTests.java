package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.dialogue.DialogueLibrary;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.ContentClassifier;
import com.retuzik.knowledge.ContentKind;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Автотести системи пізнання світу: класифікація, рівні знань, збереження, навчання рецептам, реакції. */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnowledgeGameTests {
    private KnowledgeGameTests() {}

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void classifiesVanillaContent(GameTestHelper h) {
        h.assertTrue(ContentClassifier.kind(Items.DIAMOND) == ContentKind.GEM, "алмаз — не самоцвіт");
        h.assertTrue(ContentClassifier.kind(Items.DIAMOND_PICKAXE) == ContentKind.TOOL, "кирка — не інструмент");
        h.assertTrue(ContentClassifier.kind(Items.IRON_SWORD) == ContentKind.WEAPON, "меч — не зброя");
        h.assertTrue(ContentClassifier.kind(Items.ELYTRA) == ContentKind.TROPHY, "елітри — не трофей");
        h.assertTrue(ContentClassifier.kind(Items.COOKED_BEEF) == ContentKind.FOOD, "стейк — не їжа");
        h.assertTrue(ContentClassifier.kind(Items.IRON_ORE) == ContentKind.ORE, "залізна руда — не руда");
        h.assertTrue(ContentClassifier.kind(Items.OAK_LOG) == ContentKind.WOOD, "колода — не деревина");
        h.assertTrue(ContentClassifier.kind(Items.REPEATER) == ContentKind.MECHANISM, "повторювач — не механізм");
        h.assertTrue(ContentClassifier.origin(ResourceLocation.withDefaultNamespace("netherite_ingot")) == ContentClassifier.Origin.NETHER, "незерит не з Незера");
        h.assertTrue(ContentClassifier.origin(ResourceLocation.withDefaultNamespace("shulker_shell")) == ContentClassifier.Origin.END, "панцир шалкера не з Края");
        h.assertTrue(ContentClassifier.origin(ResourceLocation.withDefaultNamespace("prismarine_shard")) == ContentClassifier.Origin.OVERWORLD, "призмарин віднесено не до того виміру");
        // увесь реєстр класифікується без помилок
        int n = 0;
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            ContentClassifier.kind(item);
            n++;
        }
        RetuzikMod.LOGGER.info("[Retuzik test] класифіковано предметів: {}", n);
        h.succeed();
    }

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void knowledgeGrowsGradually(GameTestHelper h) {
        Knowledge k = new Knowledge();
        String key = "item:minecraft:redstone";
        k.touch(key, Knowledge.Contact.SAW, 1f);
        h.assertTrue(k.level(key) == KnowledgeLevel.NOTICED, "після погляду не «помітив»");
        k.touch(key, Knowledge.Contact.EXAMINED, 1f);
        h.assertTrue(k.level(key) == KnowledgeLevel.INTERESTED, "не зацікавився");
        k.touch(key, Knowledge.Contact.OBSERVED_USE, 1f);
        h.assertTrue(k.level(key) == KnowledgeLevel.SURFACE, "одразу все зрозумів — так не має бути");
        k.touch(key, Knowledge.Contact.OBSERVED_USE, 1f);
        h.assertTrue(k.level(key) == KnowledgeLevel.PURPOSE, "не зрозумів призначення");
        k.touch(key, Knowledge.Contact.USED, 1f);
        h.assertTrue(k.level(key) == KnowledgeLevel.USED, "не відмітив власне використання");
        k.markCommented(key);
        Knowledge copy = new Knowledge();
        copy.load(k.save());
        h.assertTrue(copy.level(key) == KnowledgeLevel.USED && copy.commented(key), "знання не збереглися");
        h.succeed();
    }

    @GameTest(template = "floor5", timeoutTicks = 30)
    public static void learnsRecipeByWatching(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        SimpleContainer grid = new SimpleContainer(9);
        grid.setItem(0, new ItemStack(Items.OAK_PLANKS));
        h.assertTrue(!cat.knowsRecipe(Items.WOODEN_PICKAXE), "знав рецепт заздалегідь");
        cat.observer().onPlayerCrafted(p, new ItemStack(Items.WOODEN_PICKAXE), grid);
        h.assertTrue(!cat.knowsRecipe(Items.WOODEN_PICKAXE), "вивчив рецепт з одного погляду");
        cat.observer().onPlayerCrafted(p, new ItemStack(Items.WOODEN_PICKAXE), grid);
        cat.observer().onPlayerCrafted(p, new ItemStack(Items.WOODEN_PICKAXE), grid);
        h.assertTrue(cat.knowsRecipe(Items.WOODEN_PICKAXE), "не вивчив рецепт після трьох разів");
        h.assertTrue(cat.knowledge().knows("mech:crafting_table", KnowledgeLevel.SURFACE), "не зрозумів, що таке верстак");
        h.succeed();
    }

    @GameTest(template = "floor5", timeoutTicks = 130)
    public static void reactsToNewItemOnce(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        cat.observer().seeItem(new ItemStack(Items.DIAMOND), Knowledge.Contact.EXAMINED, "given");
        h.runAfterDelay(110, () -> {
            h.assertTrue(cat.knowledge().commented("item:minecraft:diamond"), "не відреагував на алмаз: " + cat.speaker().lastCategory);
            h.assertTrue(cat.memory().hasFirst(com.retuzik.memory.MemoryEvent.FOUND_RARE, "item:minecraft:diamond"), "не записав у журнал");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void dialogueCoversSystems(GameTestHelper h) {
        List<String> required = List.of("item.first", "item.first.diamond", "item.first.elytra", "item.link", "item.many",
                "block.first", "ore.notice", "biome.first", "biome.first.mushroom_fields", "biome.first.deep_dark",
                "biome.first.crimson_forest", "dim.first.the_nether", "dim.first.the_end", "structure.first.fortress",
                "structure.first.end_city", "boss.dragon.first", "boss.dragon.victory", "boss.wither.victory",
                "learn.mob.ghast", "learn.recipe", "mech.first.smelting", "order.accept.follow", "refuse.tired",
                "refuse.scared", "gift.thanks", "home.found", "craft.done", "craft.missing", "fight.win", "hunt.success",
                "skill.up", "recall", "prep.nether.first", "near_death", "player.digging_long",
                "hurt.angry", "hurt.offended", "offended.forgive", "petted_asleep", "player.lost.home", "player.found",
                "player.reunion", "forage.start", "fish.caught", "present.give", "question.item", "about.home_far",
                "order.accept.give_all", "order.accept.guard_home", "refuse.no_chest", "danger.warn", "talk.love",
                "sleep.no_bed", "faint.warn", "death.respawn", "bed.gift", "hide.behind", "fail.no_blocks", "deliver",
                "watch.building.start", "watch.door", "obs.animal", "apology.accepted", "plans.tell", "plan.done", "swim.scared", "dark.scared",
                "farewell", "joke", "defeat", "travel.talk", "rest.talk", "end.pillars", "end.ship", "boss.wither.summoned",
                "obs.chest", "obs.fire", "weather.snow", "suggest.rest", "bell.come", "boat.board", "boat.leave", "walk.back", "walk.back.found", "hobby.flowers.got",
                "build.need", "build.done.wall", "search.start", "search.give_up", "sleep.full", "gather.stone.start");
        for (String c : required) h.assertTrue(DialogueLibrary.has(c), "немає категорії реплік: " + c);
        h.assertTrue(DialogueLibrary.totalLines() >= 2600, "замало реплік: " + DialogueLibrary.totalLines());
        RetuzikMod.LOGGER.info("[Retuzik test] реплік: {} у {} категоріях", DialogueLibrary.totalLines(), DialogueLibrary.categories());
        h.succeed();
    }
}
