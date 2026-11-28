package com.retuzik.item;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.event.LostPlayerTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Дзвіночок Ретузіка: ПКМ — покликати його до себе. Видається при першому вході у світ
 * (і крафтиться: золотий злиток + нитка). Поруч (до 48 блоків) — він прибігає сам; далі чи
 * в іншому вимірі — зʼявляється біля тебе (якщо його ділянку світу не завантажено — підвантажимо).
 */
public class CatBellItem extends Item {
    public CatBellItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 1.6f);
        player.getCooldowns().addCooldown(this, 30);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.sidedSuccess(stack, true);
        int found = 0;
        for (ServerLevel lvl : sp.server.getAllLevels()) {
            for (Entity e : lvl.getAllEntities()) {
                if (e instanceof RetuzikEntity cat && cat.isAlive() && cat.mind().relationshipOrNull(sp.getUUID()) != null) {
                    cat.callByBell(sp);
                    found++;
                }
            }
        }
        if (found == 0) {
            // не завантажений — шукаємо за останнім відомим місцем
            found = LostPlayerTracker.fetchKnown(sp);
            sp.displayClientMessage(Component.translatable(found > 0 ? "retuzik.bell.far" : "retuzik.bell.none")
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.retuzik.bell.tip").withStyle(ChatFormatting.GRAY));
    }
}
