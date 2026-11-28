package com.retuzik.gametest;

import com.retuzik.RetuzikMod;
import com.retuzik.dialogue.DialogueLibrary;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.Memory;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.registry.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Автотести діалогів і памʼяті. */
@GameTestHolder(RetuzikMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DialogueGameTests {
    private DialogueGameTests() {}

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void libraryLoaded(GameTestHelper h) {
        int n = DialogueLibrary.totalLines();
        RetuzikMod.LOGGER.info("[Retuzik test] бібліотека: {} реплік, {} категорій", n, DialogueLibrary.categories());
        h.assertTrue(n >= 300, "Замало реплік: " + n);
        for (String c : List.of("first_meeting", "greeting", "hungry", "thanks_food", "fear", "hurt", "petted",
                "weather.rain", "time.night", "chatter", "mob.creeper", "animal.cow")) {
            h.assertTrue(DialogueLibrary.has(c), "Немає категорії " + c);
        }
        h.succeed();
    }

    @GameTest(template = "floor5", timeoutTicks = 40)
    public static void thanksWhenFed(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        cat.mind().needs.hunger = 0.8f;
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_BEEF, 3));
        h.runAfterDelay(5, () -> {
            cat.interact(p, InteractionHand.MAIN_HAND);
            h.assertTrue(cat.mind().needs.hunger < 0.5f, "Не поїв: голод " + cat.mind().needs.hunger);
            h.assertTrue(cat.memory().count(MemoryEvent.FED) == 1, "Не запамʼятав годування");
            h.assertTrue(!cat.getSpeech().getString().isEmpty(), "Нічого не сказав");
            RetuzikMod.LOGGER.info("[Retuzik test] сказав після їжі: {}", cat.getSpeech().getString());
            h.assertTrue(p.getMainHandItem().getCount() == 2, "Їжа не забралася з руки");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void respectsCooldowns(GameTestHelper h) {
        RetuzikEntity cat = h.spawn(ModEntities.RETUZIK.get(), 2, 2, 2);
        h.runAfterDelay(2, () -> {
            // окремий «мовець», щоб власні репліки кота під час появи не заважали перевірці
            Speaker sp = new Speaker(cat);
            boolean first = sp.say(Speaker.Priority.NORMAL, "chatter");
            boolean second = sp.say(Speaker.Priority.NORMAL, "chatter");
            h.assertTrue(first, "Перша репліка мала прозвучати");
            h.assertTrue(!second, "Друга одразу після першої — не можна (пауза)");
            h.succeed();
        });
    }

    @GameTest(template = "floor5", timeoutTicks = 20)
    public static void memorySaves(GameTestHelper h) {
        Memory m = new Memory();
        boolean first = m.record(MemoryEvent.SAW_MOB, "creeper", 100);
        boolean again = m.record(MemoryEvent.SAW_MOB, "creeper", 200);
        m.record(MemoryEvent.FED, "cooked_beef", 300);
        h.assertTrue(first && !again, "Перший раз має визначатись правильно");
        Memory copy = new Memory();
        copy.load(m.save());
        h.assertTrue(copy.count(MemoryEvent.SAW_MOB) == 2, "Лічильник не зберігся");
        h.assertTrue(copy.hasFirst(MemoryEvent.SAW_MOB, "creeper"), "Перший раз не зберігся");
        h.assertTrue(copy.journal().size() == 2, "Журнал: " + copy.journal().size());
        h.succeed();
    }
}
