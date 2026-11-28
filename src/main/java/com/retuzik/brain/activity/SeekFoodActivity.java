package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.config.RetuzikConfig;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.inventory.CatInventory;
import com.retuzik.knowledge.ContentClassifier;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.mind.Emotion;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Голодний — шукає їжу (п. 11 ТЗ), по черзі:
 *   1) свій рюкзак (з Виживання 1 — сам; раніше — лише коли зовсім голодний);
 *   2) їстівне на землі неподалік;
 *   3) сундук біля дому (з Виживання 3, якщо дозволено налаштуваннями);
 *   4) підходить до гравця й просить.
 * Їжу, якої ще не куштував, спершу недовірливо роздивляється.
 */
public class SeekFoodActivity extends Activity {
    private enum Mode { OWN, GROUND, CHEST, BEG }

    private Mode mode = Mode.BEG;
    @Nullable
    private ItemEntity food;
    @Nullable
    private BlockPos chest;
    private int ticksLeft;
    private int eatTicks;
    private int slot = -1;
    private long begCooldownUntil;
    private long chestCooldownUntil;
    /** Чи показуємо їжу в другій руці (лише якщо вона була порожня). */
    private boolean showing;
    private ItemStack eating = ItemStack.EMPTY;

    public SeekFoodActivity() {
        super("food", "шукає їжу");
    }

    private static boolean canEatOwn(Brain b) {
        return b.cat.skills().level(Skill.SURVIVAL) >= 1 || b.needs().hunger > 0.7f;
    }

    @Nullable
    private BlockPos chestWithFood(Brain b) {
        if (!RetuzikConfig.flag(RetuzikConfig.TAKE_FOOD_FROM_CHESTS, true)) return null;
        if (b.cat.skills().level(Skill.SURVIVAL) < 3) return null;
        if (b.cat.level().getGameTime() < this.chestCooldownUntil) return null;
        for (var gp : b.cat.places().all(Places.Kind.CHEST)) {
            if (!gp.dimension().equals(b.cat.level().dimension())) continue;
            if (gp.pos().distSqr(b.cat.blockPosition()) > 24 * 24) continue;
            if (b.cat.level().getBlockEntity(gp.pos()) instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) {
                    if (CatInventory.isSafeFood(c.getItem(i))) return gp.pos();
                }
            }
        }
        return null;
    }

    @Override
    public float score(Brain b) {
        float h = b.needs().hunger;
        if (h < 0.45f || b.perception.threat > 0.3f) return 0;
        if (!b.order().is(Order.FREE) && !b.order().is(Order.FOLLOW) && h < 0.8f) return 0;
        boolean own = canEatOwn(b) && b.cat.inventory().pickFood(h > 0.85f) >= 0;
        boolean canBeg = b.perception.player != null && b.cat.level().getGameTime() >= this.begCooldownUntil;
        if (!own && b.perception.food == null && !canBeg && this.chestWithFood(b) == null) return 0;
        return clamp01(h * 0.9f + (own || b.perception.food != null ? 0.12f : 0f));
    }

    @Override
    public void start(Brain b) {
        this.food = null;
        this.chest = null;
        this.eatTicks = 0;
        this.slot = -1;
        float h = b.needs().hunger;
        if (canEatOwn(b) && (this.slot = b.cat.inventory().pickFood(h > 0.85f)) >= 0) {
            this.mode = Mode.OWN;
            this.ticksLeft = 80;
            b.cat.movement().stop();
            return;
        }
        if (b.perception.food != null) {
            this.mode = Mode.GROUND;
            this.food = b.perception.food;
            this.ticksLeft = 400;
            b.cat.movement().follow(this.food, b.speed(1.1), 1.0);
            return;
        }
        BlockPos c = this.chestWithFood(b);
        if (c != null) {
            this.mode = Mode.CHEST;
            this.chest = c;
            this.ticksLeft = 600;
            b.cat.movement().moveTo(c, b.speed(1.0), 1.6);
            return;
        }
        this.mode = Mode.BEG;
        this.ticksLeft = 240;
        if (b.perception.player != null) {
            b.cat.movement().follow(b.perception.player, b.speed(1.0), 2.0);
            b.mind().emotions.add(Emotion.SADNESS, 0.1f);
            b.cat.speaker().say(Speaker.Priority.NORMAL, b.needs().hunger > 0.85f ? "hungry_starving" : null,
                    b.cat.inventory().isFull() ? null : "hungry_no_food", "hungry");
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (--this.ticksLeft <= 0) return false;
        switch (this.mode) {
            case OWN -> {
                return this.eatOwn(b);
            }
            case GROUND -> {
                if (this.food == null || !this.food.isAlive()) return false;
                b.cat.getLookControl().setLookAt(this.food, 30f, 30f);
                if (b.cat.distanceToSqr(this.food) < 2.6) {
                    ItemStack stack = this.food.getItem();
                    ItemStack one = stack.copyWithCount(1);
                    stack.shrink(1);
                    if (stack.isEmpty()) this.food.discard();
                    else this.food.setItem(stack);
                    b.cat.showCarry(one);
                    this.eat(b, one, false);
                    return false;
                }
                return true;
            }
            case CHEST -> {
                return this.fromChest(b);
            }
            default -> {
                Player p = b.perception.player;
                if (p == null) return false;
                b.cat.getLookControl().setLookAt(p, 10f, b.cat.getMaxHeadXRot());
                return true;
            }
        }
    }

    private boolean eatOwn(Brain b) {
        if (this.eatTicks == 0) {
            ItemStack s = this.slot >= 0 ? b.cat.inventory().storage.getItem(this.slot) : ItemStack.EMPTY;
            if (s.isEmpty() || !s.has(DataComponents.FOOD)) return false;
            // беремо шматок у лапу (справді виймаємо з рюкзака — без дублювання)
            this.eating = s.split(1);
            if (s.isEmpty()) b.cat.inventory().storage.setItem(this.slot, ItemStack.EMPTY);
            b.cat.inventory().storage.setChanged();
            this.showing = b.cat.getOffhandItem().isEmpty();
            if (this.showing) b.cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, this.eating);
            b.cat.triggerAction("eat");
        }
        if (++this.eatTicks < 32) return true;
        ItemStack one = this.eating;
        this.eating = ItemStack.EMPTY;
        if (this.showing) b.cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        this.showing = false;
        if (one.isEmpty()) return false;
        this.eat(b, one, true);
        b.cat.gainXp(Skill.SURVIVAL, 1);
        return false;
    }

    private boolean fromChest(Brain b) {
        if (this.chest == null) return false;
        var level = b.cat.level();
        if (b.cat.position().distanceTo(Vec3.atCenterOf(this.chest)) > 2.6) return true;
        b.cat.movement().stop();
        b.cat.getLookControl().setLookAt(Vec3.atCenterOf(this.chest));
        if (!(level.getBlockEntity(this.chest) instanceof Container c)) return false;
        boolean isChest = level.getBlockState(this.chest).getBlock() instanceof ChestBlock;
        if (isChest) {
            level.blockEvent(this.chest, level.getBlockState(this.chest).getBlock(), 1, 1);
            level.playSound(null, this.chest, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5f, 1f);
        }
        ItemStack taken = ItemStack.EMPTY;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (CatInventory.isSafeFood(s)) {
                taken = s.split(1);
                c.setChanged();
                break;
            }
        }
        if (isChest) {
            level.blockEvent(this.chest, level.getBlockState(this.chest).getBlock(), 1, 0);
            level.playSound(null, this.chest, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 1f);
        }
        this.chestCooldownUntil = level.getGameTime() + 1200;
        if (taken.isEmpty()) return false;
        b.cat.memory().record(MemoryEvent.ATE_FROM_CHEST, "", level.getGameTime());
        b.cat.showCarry(taken);
        b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", taken.getHoverName()), "food.from_chest");
        this.eat(b, taken, true);
        return false;
    }

    private void eat(Brain b, ItemStack one, boolean quiet) {
        FoodProperties fp = one.get(DataComponents.FOOD);
        int nutrition = fp != null ? fp.nutrition() : 2;
        String key = ContentClassifier.itemKey(one.getItem());
        boolean unknown = !b.cat.knowledge().knows(key, KnowledgeLevel.USED);
        b.cat.triggerAction("eat");
        b.mind().onAteFoundFood(nutrition);
        b.cat.knowledge().touch(key, Knowledge.Contact.USED, b.cat.learning());
        b.cat.memory().record(MemoryEvent.ATE_FOUND_FOOD, key, b.cat.level().getGameTime(), false);
        if (unknown) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", one.getHoverName()), "food.first_taste");
        } else if (!quiet) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, "food_found");
        }
    }

    @Override
    public void stop(Brain b) {
        if (this.mode == Mode.BEG) this.begCooldownUntil = b.cat.level().getGameTime() + 900;
        this.hideFood(b);
        this.food = null;
    }

    /** Перервали посеред їжі — шматок назад у рюкзак. */
    private void hideFood(Brain b) {
        if (this.showing) b.cat.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        this.showing = false;
        if (!this.eating.isEmpty()) {
            ItemStack left = b.cat.inventory().add(this.eating);
            if (!left.isEmpty()) b.cat.spawnAtLocation(left);
            this.eating = ItemStack.EMPTY;
        }
    }
}
