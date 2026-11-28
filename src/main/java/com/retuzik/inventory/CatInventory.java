package com.retuzik.inventory;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.knowledge.ItemValue;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;

/**
 * Власний інвентар Ретузіка (п. 12 ТЗ): 16 комірок + спорядження (дві руки й броня — звичайні
 * слоти моба, тож броня справді захищає, а зброя справді додає шкоди).
 * Ретузік розуміє призначення речей: їжа — щоб їсти, інструменти — щоб добувати, зброя — для бою.
 */
public final class CatInventory {
    public static final int SIZE = 16;
    public static final EquipmentSlot[] EQUIPMENT = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private final RetuzikEntity cat;
    public final SimpleContainer storage = new SimpleContainer(SIZE);

    public CatInventory(RetuzikEntity cat) {
        this.cat = cat;
    }

    /** Покласти в рюкзак; @return те, що не влізло. */
    public ItemStack add(ItemStack stack) {
        return this.storage.addItem(stack);
    }

    public boolean canAdd(ItemStack stack) {
        return this.storage.canAddItem(stack);
    }

    public boolean isFull() {
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = this.storage.getItem(i);
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    public int freeSlots() {
        int n = 0;
        for (int i = 0; i < SIZE; i++) if (this.storage.getItem(i).isEmpty()) n++;
        return n;
    }

    public int find(Predicate<ItemStack> p) {
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = this.storage.getItem(i);
            if (!s.isEmpty() && p.test(s)) return i;
        }
        return -1;
    }

    public int count(Predicate<ItemStack> p) {
        int n = 0;
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = this.storage.getItem(i);
            if (!s.isEmpty() && p.test(s)) n += s.getCount();
        }
        ItemStack mh = this.cat.getMainHandItem();
        if (!mh.isEmpty() && p.test(mh)) n += mh.getCount();
        return n;
    }

    /** Забрати n штук того, що підходить. @return скільки вдалося забрати. */
    public int take(Predicate<ItemStack> p, int n) {
        int left = n;
        for (int i = 0; i < SIZE && left > 0; i++) {
            ItemStack s = this.storage.getItem(i);
            if (s.isEmpty() || !p.test(s)) continue;
            int k = Math.min(left, s.getCount());
            s.shrink(k);
            left -= k;
            if (s.isEmpty()) this.storage.setItem(i, ItemStack.EMPTY);
        }
        this.storage.setChanged();
        return n - left;
    }

    // ------------------------------------------------------------ їжа
    /** Непотрібний будівельний блок (ним можна підкласти собі під лапи чи закласти яму). */
    public static boolean isJunkBlock(ItemStack s) {
        if (!(s.getItem() instanceof net.minecraft.world.item.BlockItem bi)) return false;
        var b = bi.getBlock();
        return b == net.minecraft.world.level.block.Blocks.DIRT || b == net.minecraft.world.level.block.Blocks.COBBLESTONE
                || b == net.minecraft.world.level.block.Blocks.COBBLED_DEEPSLATE || b == net.minecraft.world.level.block.Blocks.NETHERRACK
                || b == net.minecraft.world.level.block.Blocks.STONE || b == net.minecraft.world.level.block.Blocks.ANDESITE
                || b == net.minecraft.world.level.block.Blocks.DIORITE || b == net.minecraft.world.level.block.Blocks.GRANITE
                || b == net.minecraft.world.level.block.Blocks.TUFF || b == net.minecraft.world.level.block.Blocks.DEEPSLATE
                || b == net.minecraft.world.level.block.Blocks.BLACKSTONE || b == net.minecraft.world.level.block.Blocks.COARSE_DIRT
                || b == net.minecraft.world.level.block.Blocks.ROOTED_DIRT || b == net.minecraft.world.level.block.Blocks.END_STONE
                || b == net.minecraft.world.level.block.Blocks.MUD || b == net.minecraft.world.level.block.Blocks.BASALT;
    }

    /** Впорядкувати рюкзак: обʼєднати однакові, далі — зброя, інструменти, їжа, блоки, решта. */
    public void sort() {
        java.util.List<ItemStack> all = new java.util.ArrayList<>();
        for (int i = 0; i < this.storage.getContainerSize(); i++) {
            ItemStack s = this.storage.removeItemNoUpdate(i);
            if (s.isEmpty()) continue;
            for (ItemStack a : all) {
                if (ItemStack.isSameItemSameComponents(a, s) && a.getCount() < a.getMaxStackSize()) {
                    int move = Math.min(s.getCount(), a.getMaxStackSize() - a.getCount());
                    a.grow(move);
                    s.shrink(move);
                    if (s.isEmpty()) break;
                }
            }
            if (!s.isEmpty()) all.add(s);
        }
        all.sort(java.util.Comparator.comparingInt(CatInventory::sortGroup)
                .thenComparing(s -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        for (int i = 0; i < all.size() && i < this.storage.getContainerSize(); i++) this.storage.setItem(i, all.get(i));
        this.storage.setChanged();
    }

    private static int sortGroup(ItemStack s) {
        if (weaponScore(s) > 0) return 0;
        if (s.getItem() instanceof net.minecraft.world.item.DiggerItem) return 1;
        if (s.getItem() instanceof net.minecraft.world.item.ArmorItem) return 2;
        if (s.has(net.minecraft.core.component.DataComponents.FOOD)) return 3;
        if (s.getItem() instanceof net.minecraft.world.item.BlockItem) return 5;
        return 4;
    }

    public int junkBlockSlot() {
        return this.find(CatInventory::isJunkBlock);
    }

    /**
     * Чи годиться блок для будівництва: повний твердий блок, що не падає й не має «начинки»
     * (сундуки, печі), і не цінний (руда, блоки з металів, самоцвітів).
     */
    public static boolean isBuildBlock(ItemStack s) {
        if (!(s.getItem() instanceof net.minecraft.world.item.BlockItem bi)) return false;
        var b = bi.getBlock();
        var st = b.defaultBlockState();
        if (b instanceof net.minecraft.world.level.block.FallingBlock || b instanceof net.minecraft.world.level.block.EntityBlock) return false;
        if (!st.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO)) return false;
        if (st.is(net.neoforged.neoforge.common.Tags.Blocks.ORES) || st.is(net.neoforged.neoforge.common.Tags.Blocks.STORAGE_BLOCKS)
                || st.is(net.minecraft.tags.BlockTags.LEAVES) || st.is(net.minecraft.tags.BlockTags.ICE)) return false;
        return b != net.minecraft.world.level.block.Blocks.TNT && b != net.minecraft.world.level.block.Blocks.CRAFTING_TABLE
                && b != net.minecraft.world.level.block.Blocks.SPONGE && b != net.minecraft.world.level.block.Blocks.WET_SPONGE
                && b != net.minecraft.world.level.block.Blocks.SLIME_BLOCK && b != net.minecraft.world.level.block.Blocks.HONEY_BLOCK
                && b != net.minecraft.world.level.block.Blocks.BUDDING_AMETHYST && b != net.minecraft.world.level.block.Blocks.ANCIENT_DEBRIS
                && b != net.minecraft.world.level.block.Blocks.MAGMA_BLOCK;
    }

    /** Слот із блоком для будівництва: спершу непотрібні (земля, бруківка), потім решта, колоди — останніми. */
    public int buildBlockSlot() {
        int junk = this.find(CatInventory::isJunkBlock);
        if (junk >= 0) return junk;
        int other = this.find(x -> isBuildBlock(x) && !x.is(net.minecraft.tags.ItemTags.LOGS));
        if (other >= 0) return other;
        return this.find(CatInventory::isBuildBlock);
    }

    public int countBuildBlocks() {
        return this.count(CatInventory::isBuildBlock);
    }

    public static boolean isSafeFood(ItemStack s) {
        if (!s.has(DataComponents.FOOD)) return false;
        return !(s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE) || s.is(Items.POISONOUS_POTATO)
                || s.is(Items.PUFFERFISH) || s.is(Items.CHORUS_FRUIT) || s.is(Items.SUSPICIOUS_STEW));
    }

    /** Що зʼїсти: найменш цінну безпечну їжу (зачаровані яблука бережемо). Якщо дуже голодний — будь-яку. */
    public int pickFood(boolean starving) {
        int best = -1;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = this.storage.getItem(i);
            if (s.isEmpty() || !s.has(DataComponents.FOOD)) continue;
            if (!starving && !isSafeFood(s)) continue;
            if (s.is(Items.ENCHANTED_GOLDEN_APPLE) || (s.is(Items.GOLDEN_APPLE) && !starving)) continue;
            FoodProperties fp = s.get(DataComponents.FOOD);
            float score = ItemValue.of(s, 0) * 10 - (fp != null ? fp.nutrition() * 0.1f : 0);
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    public boolean hasFood() {
        return this.pickFood(false) >= 0;
    }

    // ------------------------------------------------------------ інструменти й зброя
    /** Найкращий доречний інструмент для блока: з рюкзака чи з руки. -2 — той, що в руці; -1 — немає. */
    public int bestToolFor(BlockState state) {
        ItemStack hand = this.cat.getMainHandItem();
        float handSpeed = toolScore(hand, state);
        int best = handSpeed > 0 ? -2 : -1;
        float bestSpeed = handSpeed;
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = this.storage.getItem(i);
            float sp = toolScore(s, state);
            if (sp > bestSpeed) {
                bestSpeed = sp;
                best = i;
            }
        }
        return best;
    }

    /** Чи може взагалі здобути блок (з урахуванням правил гри щодо інструментів). */
    public boolean canHarvest(BlockState state) {
        if (!state.requiresCorrectToolForDrops()) return true;
        if (this.cat.getMainHandItem().isCorrectToolForDrops(state)) return true;
        return this.find(s -> s.isCorrectToolForDrops(state)) >= 0;
    }

    private static float toolScore(ItemStack s, BlockState state) {
        if (s.isEmpty()) return 0;
        if (state.requiresCorrectToolForDrops() && !s.isCorrectToolForDrops(state)) return 0;
        float sp = s.getDestroySpeed(state);
        if (sp <= 1.0f) return 0;
        // майже зламаний інструмент — у кінець черги
        if (s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() < 3) sp *= 0.1f;
        return sp;
    }

    public static float weaponScore(ItemStack s) {
        if (s.isEmpty()) return 0;
        int tier = s.getItem() instanceof TieredItem ti ? ItemValue.tierIndex(ti.getTier()) : 0;
        if (s.getItem() instanceof MaceItem) return 9;
        if (s.getItem() instanceof TridentItem) return 8.5f;
        if (s.getItem() instanceof SwordItem) return 4 + tier;
        if (s.getItem() instanceof AxeItem) return 3 + tier;
        return 0;
    }

    /** Взяти в руку інструмент із рюкзака (те, що було в руці, — у рюкзак). */
    public void equipFromStorage(int index) {
        if (index < 0 || index >= SIZE) return;
        ItemStack s = this.storage.getItem(index);
        ItemStack hand = this.cat.getMainHandItem();
        this.storage.setItem(index, hand.copy());
        this.cat.setItemSlot(EquipmentSlot.MAINHAND, s);
    }

    /** Взяти найкращу зброю. @return чи є зброя в руці після цього. */
    public boolean equipBestWeapon() {
        float hand = weaponScore(this.cat.getMainHandItem());
        int best = -1;
        float bs = hand;
        for (int i = 0; i < SIZE; i++) {
            float w = weaponScore(this.storage.getItem(i));
            if (w > bs) {
                bs = w;
                best = i;
            }
        }
        if (best >= 0) this.equipFromStorage(best);
        return weaponScore(this.cat.getMainHandItem()) > 0;
    }

    /** Вдягнути броню з рюкзака, якщо вона краща за вдягнену. @return чи щось вдягнув. */
    public boolean equipBetterArmor() {
        boolean changed = false;
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = this.storage.getItem(i);
            if (!(s.getItem() instanceof net.minecraft.world.item.ArmorItem armor)) continue;
            EquipmentSlot slot = armor.getEquipmentSlot();
            ItemStack worn = this.cat.getItemBySlot(slot);
            int wornDef = worn.getItem() instanceof net.minecraft.world.item.ArmorItem w ? w.getDefense() : -1;
            if (armor.getDefense() > wornDef) {
                this.storage.setItem(i, worn.copy());
                this.cat.setItemSlot(slot, s);
                changed = true;
            }
        }
        return changed;
    }

    // ------------------------------------------------------------ збереження
    public ListTag save(HolderLookup.Provider regs) {
        return this.storage.createTag(regs);
    }

    public void load(ListTag tag, HolderLookup.Provider regs) {
        this.storage.clearContent();
        this.storage.fromTag(tag, regs);
    }
}
