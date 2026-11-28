package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.craft.CraftingHelper;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import com.retuzik.skill.SkillEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Сам добуває собі їжу (Збирання): обриває стиглі солодкі ягоди, світні ягоди в печерах,
 * збирає гриби й — якщо є миска — варить грибний суп за справжнім рецептом.
 * Коли голодний — збирає, щоб поїсти; з «Запасливим» — і про запас, коли їжі в рюкзаку мало.
 * Чужих посадок (пшениці, моркви) не чіпає. Мʼясо й рибу добуває полювання (HuntActivity).
 */
public class FoodGatherActivity extends Activity {
    @Nullable
    private BlockPos target;
    private int timeout;
    private int picked;
    private long cooldownUntil;
    @Nullable
    private BlockPos cached;
    private long cacheAt = -1000;

    public FoodGatherActivity() {
        super("forage", "збирає їжу");
    }

    private static boolean ripe(Brain b, BlockState s) {
        if (s.is(Blocks.SWEET_BERRY_BUSH)) return s.getValue(SweetBerryBushBlock.AGE) >= 2;
        if (s.getBlock() instanceof CaveVines && CaveVines.hasGlowBerries(s)) return SkillEffects.has(b.cat, Skill.FORAGING, "cave_berries");
        if (s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM)) return SkillEffects.has(b.cat, Skill.FORAGING, "mushrooms");
        return false;
    }

    @Nullable
    private BlockPos find(Brain b) {
        Level level = b.cat.level();
        BlockPos c = b.cat.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        int r = 14;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -4, -r), c.offset(r, 5, r))) {
            BlockState s = level.getBlockState(p);
            if (!ripe(b, s)) continue;
            double d = p.distSqr(c);
            if (d < bd) {
                bd = d;
                best = p.immutable();
            }
        }
        return best;
    }

    private static int foodCount(Brain b) {
        return b.cat.inventory().count(s -> s.has(DataComponents.FOOD));
    }

    @Override
    public float score(Brain b) {
        long now = b.cat.level().getGameTime();
        if (now < this.cooldownUntil || b.perception.threat > 0.15f || b.cat.inventory().isFull()) return 0;
        boolean ordered = b.order().is(Order.GATHER_FOOD);
        float h = b.needs().hunger;
        boolean hungry = h > 0.5f && !b.cat.inventory().hasFood() && b.perception.food == null;
        boolean stock = SkillEffects.has(b.cat, Skill.FORAGING, "stock") && foodCount(b) < 4 && h < 0.5f;
        if (!ordered && !hungry && !stock) return 0;
        if (!ordered && !b.order().is(Order.FREE) && !b.order().is(Order.FOLLOW)) return 0;
        // пошук недешевий: результат памʼятаємо на кілька секунд
        if (now - this.cacheAt > 100 || ordered && this.cached == null) {
            this.cached = this.find(b);
            this.cacheAt = now;
        }
        BlockPos t = this.cached;
        if (t == null) {
            this.cooldownUntil = now + (ordered ? 0 : 600);
            return 0;
        }
        if (ordered) return 0.85f;
        return hungry ? 0.5f + h * 0.3f : 0.3f;
    }

    @Override
    public void start(Brain b) {
        this.target = this.find(b);
        this.cached = null;
        this.timeout = 400;
        this.picked = 0;
        if (this.target != null) {
            b.cat.movement().moveTo(this.target, b.speed(1.0), 1.4);
            b.cat.speaker().say(Speaker.Priority.NORMAL, "forage.start");
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (this.target == null || --this.timeout <= 0) return false;
        Level level = b.cat.level();
        BlockState s = level.getBlockState(this.target);
        if (!ripe(b, s)) return this.next(b);
        if (b.cat.position().distanceTo(Vec3.atCenterOf(this.target)) > 2.3) return true;
        b.cat.movement().stop();
        b.cat.getLookControl().setLookAt(Vec3.atCenterOf(this.target));
        ItemStack got = this.harvest(level, this.target, s, b);
        if (!got.isEmpty()) {
            this.picked += got.getCount();
            b.cat.showCarry(got);
            ItemStack left = b.cat.inventory().add(got);
            if (!left.isEmpty()) b.cat.spawnAtLocation(left);
            b.cat.gainXp(Skill.FORAGING, 2);
            if (b.cat.memory().record(MemoryEvent.ATE_FOUND_FOOD, "forage", level.getGameTime(), false) || this.picked == got.getCount()) {
                b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", got.getHoverName()), "forage.got");
            }
        }
        this.tryStew(b);
        return this.next(b);
    }

    private boolean next(Brain b) {
        boolean ordered = b.order().is(Order.GATHER_FOOD);
        if (ordered && b.order().expired(b.cat.level().getGameTime())) {
            b.cat.clearOrder();
            return false;
        }
        // голодному досить кількох ягід; за дорученням — збирає, доки є що
        if (!ordered && this.picked >= 3) return false;
        this.target = this.find(b);
        if (this.target == null) {
            if (ordered) {
                b.cat.speaker().say(Speaker.Priority.NORMAL, this.picked > 0 ? "forage.done" : "forage.none");
                b.cat.clearOrder();
            }
            return false;
        }
        b.cat.movement().moveTo(this.target, b.speed(1.0), 1.4);
        return true;
    }

    private ItemStack harvest(Level level, BlockPos pos, BlockState s, Brain b) {
        b.cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (s.is(Blocks.SWEET_BERRY_BUSH)) {
            int age = s.getValue(SweetBerryBushBlock.AGE);
            int n = 1 + b.cat.getRandom().nextInt(2) + (age == 3 ? 1 : 0);
            level.setBlock(pos, s.setValue(SweetBerryBushBlock.AGE, 1), 2);
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1f, 0.9f);
            return new ItemStack(Items.SWEET_BERRIES, n);
        }
        if (s.getBlock() instanceof CaveVines) {
            level.setBlock(pos, s.setValue(CaveVines.BERRIES, false), 2);
            level.playSound(null, pos, SoundEvents.CAVE_VINES_PICK_BERRIES, SoundSource.BLOCKS, 1f, 1f);
            return new ItemStack(Items.GLOW_BERRIES);
        }
        if (s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM)) {
            level.destroyBlock(pos, false, b.cat);
            return new ItemStack(s.getBlock().asItem());
        }
        return ItemStack.EMPTY;
    }

    /** Є обидва гриби й миска — варить суп (рецепт гри, без вигадок). */
    private void tryStew(Brain b) {
        if (!SkillEffects.has(b.cat, Skill.FORAGING, "mushrooms")) return;
        CraftingHelper.Plan plan = CraftingHelper.findCraftable(b.cat, Items.MUSHROOM_STEW, false);
        if (plan != null && CraftingHelper.craft(b.cat, plan)) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, "forage.stew");
            b.cat.gainXp(Skill.FORAGING, 4);
        }
    }

    @Override
    public void stop(Brain b) {
        this.target = null;
        this.cooldownUntil = b.cat.level().getGameTime() + 200;
    }
}
