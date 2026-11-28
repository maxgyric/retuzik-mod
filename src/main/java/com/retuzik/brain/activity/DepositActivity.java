package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.Speaker;
import com.retuzik.inventory.CatInventory;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Скласти здобич у сундук удома (Самостійність 4+ або коли рюкзак повний і поруч дім).
 * Інструменти, зброю й трохи їжі лишає собі.
 */
public class DepositActivity extends Activity {
    @Nullable
    private BlockPos chest;
    private int timeout;
    private int openTicks;
    private long cooldownUntil;

    public DepositActivity() {
        super("deposit", "складає речі в сундук");
    }

    @Nullable
    private BlockPos homeChest(Brain b) {
        GlobalPos h = b.cat.places().home();
        if (h == null || !h.dimension().equals(b.cat.level().dimension())) return null;
        BlockPos c = b.cat.places().nearest(Places.Kind.CHEST, h.dimension(), h.pos(), 12);
        if (c == null || !(b.cat.level().getBlockEntity(c) instanceof Container)) return null;
        if (c.distSqr(b.cat.blockPosition()) > (b.order().is(Order.DEPOSIT) ? 160 * 160 : 48 * 48)) return null;
        return c;
    }

    @Override
    public float score(Brain b) {
        if (b.order().is(Order.DEPOSIT)) return this.homeChest(b) != null ? 0.88f : 0f;
        if (b.cat.level().getGameTime() < this.cooldownUntil || b.perception.threat > 0.1f) return 0;
        if (!(b.order().is(Order.FREE) || b.order().is(Order.HOME))) return 0;
        boolean learned = b.cat.skills().level(Skill.INDEPENDENCE) >= 4;
        int free = b.cat.inventory().freeSlots();
        if (free > (learned ? 6 : 1)) return 0;
        if (this.homeChest(b) == null) return 0;
        return learned ? 0.5f : 0.4f;
    }

    @Override
    public void start(Brain b) {
        this.chest = this.homeChest(b);
        this.timeout = 900;
        this.openTicks = 0;
        if (this.chest != null) b.cat.movement().moveTo(this.chest, b.speed(1.0), 1.6);
    }

    @Override
    public boolean tick(Brain b) {
        if (this.chest == null || --this.timeout <= 0) return false;
        var level = b.cat.level();
        if (b.cat.position().distanceTo(Vec3.atCenterOf(this.chest)) > 2.6) return true;
        b.cat.movement().stop();
        b.cat.getLookControl().setLookAt(Vec3.atCenterOf(this.chest));
        BlockEntity be = level.getBlockEntity(this.chest);
        if (!(be instanceof Container c)) return false;
        if (this.openTicks == 0) {
            if (level.getBlockState(this.chest).getBlock() instanceof ChestBlock) {
                level.blockEvent(this.chest, level.getBlockState(this.chest).getBlock(), 1, 1);
                level.playSound(null, this.chest, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5f, 1f);
            }
        }
        if (++this.openTicks < 20) return true;
        int moved = 0;
        CatInventory inv = b.cat.inventory();
        boolean keptFood = false;
        for (int i = 0; i < CatInventory.SIZE; i++) {
            ItemStack s = inv.storage.getItem(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof DiggerItem || CatInventory.weaponScore(s) > 0) continue;
            if (s.has(DataComponents.FOOD) && !keptFood) {
                keptFood = true;
                continue;
            }
            ItemStack rest = insert(c, s.copy());
            moved += s.getCount() - rest.getCount();
            inv.storage.setItem(i, rest);
        }
        c.setChanged();
        if (level.getBlockState(this.chest).getBlock() instanceof ChestBlock) {
            level.blockEvent(this.chest, level.getBlockState(this.chest).getBlock(), 1, 0);
            level.playSound(null, this.chest, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 1f);
        }
        b.cat.speaker().say(Speaker.Priority.NORMAL, moved > 0 ? "deposit.done" : "deposit.full");
        if (moved > 0) b.cat.gainXp(Skill.INDEPENDENCE, 3);
        if (b.order().is(Order.DEPOSIT)) b.cat.clearOrder();
        this.cooldownUntil = level.getGameTime() + 1200;
        return false;
    }

    private static ItemStack insert(Container c, ItemStack stack) {
        for (int i = 0; i < c.getContainerSize() && !stack.isEmpty(); i++) {
            ItemStack in = c.getItem(i);
            if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, stack) && in.getCount() < in.getMaxStackSize()) {
                int k = Math.min(stack.getCount(), in.getMaxStackSize() - in.getCount());
                in.grow(k);
                stack.shrink(k);
            }
        }
        for (int i = 0; i < c.getContainerSize() && !stack.isEmpty(); i++) {
            if (c.getItem(i).isEmpty() && c.canPlaceItem(i, stack)) {
                c.setItem(i, stack.copy());
                stack.setCount(0);
            }
        }
        return stack.isEmpty() ? ItemStack.EMPTY : stack;
    }
}
