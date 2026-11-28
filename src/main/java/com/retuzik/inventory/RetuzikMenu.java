package com.retuzik.inventory;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.registry.ModMenus;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Вікно інвентаря Ретузіка: броня (4), дві руки, рюкзак 4×4 і інвентар гравця.
 * Через нього гравець передає й забирає речі. Сервер — справжній інвентар кота;
 * клієнт отримує вміст стандартною синхронізацією меню.
 */
public class RetuzikMenu extends AbstractContainerMenu {
    public static final int CAT_SLOTS = CatInventory.SIZE + CatInventory.EQUIPMENT.length; // 22
    @Nullable
    public final RetuzikEntity cat;
    private final Container storage;
    private final Container equipment;

    /** Сервер. */
    public RetuzikMenu(int id, Inventory playerInv, RetuzikEntity cat) {
        this(id, playerInv, cat, cat.inventory().storage, new EquipmentContainer(cat));
    }

    /** Клієнт: номер сутності приходить у буфері. */
    public static RetuzikMenu client(int id, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        Entity e = playerInv.player.level().getEntity(entityId);
        if (e instanceof RetuzikEntity cat) return new RetuzikMenu(id, playerInv, cat);
        return new RetuzikMenu(id, playerInv, null, new SimpleContainer(CatInventory.SIZE),
                new SimpleContainer(CatInventory.EQUIPMENT.length));
    }

    private RetuzikMenu(int id, Inventory playerInv, @Nullable RetuzikEntity cat, Container storage, Container equipment) {
        super(ModMenus.RETUZIK.get(), id);
        this.cat = cat;
        this.storage = storage;
        this.equipment = equipment;
        // броня — стовпчик ліворуч
        for (int i = 0; i < 4; i++) {
            EquipmentSlot es = CatInventory.EQUIPMENT[i];
            this.addSlot(new EquipSlot(equipment, i, 8, 18 + i * 18, es, cat));
        }
        // руки — біля портрета
        this.addSlot(new EquipSlot(equipment, 4, 77, 54, EquipmentSlot.MAINHAND, cat));
        this.addSlot(new EquipSlot(equipment, 5, 77, 72, EquipmentSlot.OFFHAND, cat));
        // рюкзак 4×4 праворуч
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                this.addSlot(new Slot(storage, r * 4 + c, 98 + c * 18, 18 + r * 18));
            }
        }
        // інвентар гравця
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                this.addSlot(new Slot(playerInv, c + r * 9 + 9, 8 + c * 18, 106 + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            this.addSlot(new Slot(playerInv, c, 8 + c * 18, 164));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return this.cat == null || (this.cat.isAlive() && !this.cat.isRemoved() && this.cat.distanceToSqr(player) < 64);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int catEnd = CAT_SLOTS;
        int playerEnd = this.slots.size();
        if (index < catEnd) {
            if (!this.moveItemStackTo(stack, catEnd, playerEnd, true)) return ItemStack.EMPTY;
        } else {
            // спершу — у відповідний слот спорядження (броня), потім у рюкзак
            boolean moved = false;
            for (int i = 0; i < 6 && !moved; i++) {
                Slot s = this.slots.get(i);
                if (!s.hasItem() && s.mayPlace(stack) && i < 4) moved = this.moveItemStackTo(stack, i, i + 1, false);
            }
            if (!moved && !this.moveItemStackTo(stack, 6, catEnd, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (this.cat != null && !player.level().isClientSide) this.cat.onInventoryClosed(player);
    }

    /** Слот спорядження: броня лише у свій слот. */
    private static final class EquipSlot extends Slot {
        private final EquipmentSlot slot;
        @Nullable
        private final RetuzikEntity cat;

        EquipSlot(Container c, int index, int x, int y, EquipmentSlot slot, @Nullable RetuzikEntity cat) {
            super(c, index, x, y);
            this.slot = slot;
            this.cat = cat;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (this.slot == EquipmentSlot.MAINHAND || this.slot == EquipmentSlot.OFFHAND) return true;
            if (this.cat == null) return true;
            return this.cat.getEquipmentSlotForItem(stack) == this.slot;
        }

        @Override
        public int getMaxStackSize() {
            return this.slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? 1 : super.getMaxStackSize();
        }
    }

    /** Обгортка: слоти спорядження моба як звичайний контейнер. */
    public static final class EquipmentContainer implements Container {
        private final RetuzikEntity cat;

        public EquipmentContainer(RetuzikEntity cat) {
            this.cat = cat;
        }

        @Override
        public int getContainerSize() {
            return CatInventory.EQUIPMENT.length;
        }

        @Override
        public boolean isEmpty() {
            for (EquipmentSlot s : CatInventory.EQUIPMENT) if (!this.cat.getItemBySlot(s).isEmpty()) return false;
            return true;
        }

        @Override
        public ItemStack getItem(int i) {
            return this.cat.getItemBySlot(CatInventory.EQUIPMENT[i]);
        }

        @Override
        public ItemStack removeItem(int i, int count) {
            ItemStack s = this.getItem(i);
            if (s.isEmpty()) return ItemStack.EMPTY;
            ItemStack out = s.split(count);
            this.cat.setItemSlot(CatInventory.EQUIPMENT[i], s.isEmpty() ? ItemStack.EMPTY : s);
            return out;
        }

        @Override
        public ItemStack removeItemNoUpdate(int i) {
            ItemStack s = this.getItem(i);
            this.cat.setItemSlot(CatInventory.EQUIPMENT[i], ItemStack.EMPTY);
            return s;
        }

        @Override
        public void setItem(int i, ItemStack stack) {
            this.cat.setItemSlot(CatInventory.EQUIPMENT[i], stack);
        }

        @Override
        public void setChanged() {}

        @Override
        public boolean stillValid(Player player) {
            return this.cat.isAlive() && this.cat.distanceToSqr(player) < 64;
        }

        @Override
        public void clearContent() {
            for (EquipmentSlot s : CatInventory.EQUIPMENT) this.cat.setItemSlot(s, ItemStack.EMPTY);
        }
    }
}
