package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.craft.CraftingHelper;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.knowledge.ContentClassifier;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Майстрування (етап 10): Ретузік дивиться, чого йому бракує (кирки, сокири, меча), чи знає рецепт
 * (рецепти засвоюються, коли він бачить, як ти їх робиш), чи вистачає матеріалів, і робить річ
 * за справжнім рецептом гри. Великі рецепти — біля верстака (за потреби поставить свій).
 * Якщо чогось бракує — скаже, чого саме.
 */
public class CraftActivity extends Activity {
    @Nullable
    private Item goal;
    @Nullable
    private CraftingHelper.Plan plan;
    @Nullable
    private BlockPos table;
    private int workTicks;
    private int timeout;
    private long cooldownUntil;

    public CraftActivity() {
        super("craft", "майструє");
    }

    /** Що зараз варто зробити для себе. */
    @Nullable
    private static Item wanted(Brain b) {
        var inv = b.cat.inventory();
        boolean pick = inv.count(s -> s.getItem() instanceof PickaxeItem) > 0;
        boolean axe = inv.count(s -> s.getItem() instanceof AxeItem) > 0;
        boolean sword = inv.count(s -> s.getItem() instanceof SwordItem) > 0;
        boolean iron = inv.count(s -> s.is(Items.IRON_INGOT)) >= 3;
        boolean stone = inv.count(s -> s.is(ItemTags.STONE_TOOL_MATERIALS)) >= 3;
        if (!pick) return iron ? Items.IRON_PICKAXE : stone ? Items.STONE_PICKAXE : Items.WOODEN_PICKAXE;
        if (!axe) return iron ? Items.IRON_AXE : stone ? Items.STONE_AXE : Items.WOODEN_AXE;
        if (!sword) return iron ? Items.IRON_SWORD : stone ? Items.STONE_SWORD : Items.WOODEN_SWORD;
        return null;
    }

    @Override
    public float score(Brain b) {
        boolean ordered = b.order().is(Order.CRAFT);
        if (ordered) return 0.86f;
        if (!b.order().is(Order.FREE) || b.cat.level().getGameTime() < this.cooldownUntil) return 0;
        if (b.perception.threat > 0.05f || b.cat.skills().level(Skill.INDEPENDENCE) < 3) return 0;
        Item w = wanted(b);
        if (w == null || !b.cat.knowsRecipe(w)) return 0;
        return 0.3f + 0.1f * b.personality().independence;
    }

    @Override
    public void start(Brain b) {
        this.goal = wanted(b);
        this.plan = null;
        this.table = null;
        this.workTicks = 0;
        this.timeout = 600;
        if (this.goal == null) {
            if (b.order().is(Order.CRAFT)) {
                b.cat.speaker().say(Speaker.Priority.NORMAL, "craft.have_all");
                b.cat.clearOrder();
            }
            this.cooldownUntil = b.cat.level().getGameTime() + 2400;
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (this.goal == null || --this.timeout <= 0) {
            this.finishOrder(b);
            return false;
        }
        if (this.plan == null) {
            Item step = this.nextStep(b, this.goal, 0);
            if (step == null) {
                this.finishOrder(b);
                return false;
            }
            boolean needTable = !this.smallRecipe(b, step);
            if (needTable && b.cat.skills().level(Skill.CRAFTING) < 2) {
                // великі рецепти — лише з «Верстаком» (Майстрування 2)
                b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", step.getDescription()), "craft.need_skill");
                this.finishOrder(b);
                return false;
            }
            if (needTable) {
                this.table = this.findOrPlaceTable(b);
                if (this.table == null) {
                    b.cat.speaker().say(Speaker.Priority.NORMAL, "craft.need_table");
                    this.finishOrder(b);
                    return false;
                }
            }
            this.plan = CraftingHelper.findCraftable(b.cat, step, needTable);
            if (this.plan == null) {
                this.finishOrder(b);
                return false;
            }
        }
        if (this.plan.needsTable() && this.table != null) {
            double d = b.cat.position().distanceTo(Vec3.atCenterOf(this.table));
            if (d > 2.8) {
                b.cat.movement().moveTo(this.table, b.speed(1.0), 1.8);
                return true;
            }
            b.cat.getLookControl().setLookAt(Vec3.atCenterOf(this.table));
        }
        b.cat.movement().stop();
        if (++this.workTicks % 8 == 0) b.cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        int need = com.retuzik.skill.SkillEffects.has(b.cat, Skill.CRAFTING, "master") ? 15 : 30;
        if (this.workTicks < need) return true;
        this.workTicks = 0;
        ItemStack result = this.plan.result().copy();
        if (CraftingHelper.craft(b.cat, this.plan)) {
            b.cat.gainXp(Skill.CRAFTING, 8);
            String key = CraftingHelper.recipeKey(result.getItem());
            b.cat.knowledge().touch(key, Knowledge.Contact.USED, b.cat.learning());
            b.cat.knowledge().touch(ContentClassifier.itemKey(result.getItem()), Knowledge.Contact.USED, b.cat.learning());
            boolean first = b.cat.memory().record(MemoryEvent.CRAFTED, key, b.cat.level().getGameTime(), true);
            if (result.getItem() == this.goal) {
                b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", result.getHoverName()),
                        first ? "craft.first" : null, "craft.done");
                b.cat.inventory().equipBetterArmor();
                this.goal = null;
            }
        }
        this.plan = null;
        return true;
    }

    private boolean smallRecipe(Brain b, Item item) {
        for (var h : CraftingHelper.recipesFor(b.cat.level(), item)) {
            if (h.value().canCraftInDimensions(2, 2)) return true;
        }
        return false;
    }

    /**
     * Наступний крок до мети: сама мета, якщо її вже можна зробити; інакше — проміжна річ
     * (дошки, палиці, верстак), якої бракує. null — не знає як або нема з чого (і каже про це).
     */
    @Nullable
    private Item nextStep(Brain b, Item target, int depth) {
        if (depth > 3) return null;
        if (!b.cat.knowsRecipe(target)) {
            if (this.tryFigureOut(b, target)) return target;
            if (depth == 0) b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", target.getDescription()), "craft.dont_know");
            return null;
        }
        boolean big = !this.smallRecipe(b, target);
        boolean tableKnown = this.table != null || this.tableNear(b) != null;
        if (CraftingHelper.findCraftable(b.cat, target, !big || tableKnown || b.cat.inventory().count(s -> s.is(Items.CRAFTING_TABLE)) > 0) != null) {
            return target;
        }
        CraftingHelper.Missing miss = CraftingHelper.whatsMissing(b.cat, target);
        if (miss == null) return null;
        for (var ing : miss.missing()) {
            ItemStack ex = CraftingHelper.example(ing);
            Item sub = ex.is(ItemTags.PLANKS) ? Items.OAK_PLANKS : ex.getItem();
            if (sub == Items.OAK_PLANKS || sub == Items.STICK) {
                Item s = this.nextStep(b, sub, depth + 1);
                if (s != null) return s;
            }
        }
        if (depth == 0) {
            ItemStack ex = miss.missing().isEmpty() ? ItemStack.EMPTY : CraftingHelper.example(miss.missing().get(0));
            b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", target.getDescription())
                    .with("material", ex.isEmpty() ? target.getDescription() : ex.getHoverName()), "craft.missing");
        }
        return null;
    }

    /** Досвідчений майстер (4+) сам здогадується про простий рецепт, якщо все потрібне під рукою. */
    private boolean tryFigureOut(Brain b, Item target) {
        if (b.cat.skills().level(Skill.CRAFTING) < 4) return false;
        if (CraftingHelper.findCraftable(b.cat, target, false) == null) return false;
        b.cat.knowledge().raise(CraftingHelper.recipeKey(target), KnowledgeLevel.PURPOSE);
        b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", target.getDescription()), "craft.figured_out");
        b.cat.memory().record(MemoryEvent.LEARNED_RECIPE, CraftingHelper.recipeKey(target), b.cat.level().getGameTime(), true);
        return true;
    }

    @Nullable
    private BlockPos tableNear(Brain b) {
        BlockPos known = b.cat.places().nearest(Places.Kind.CRAFTING_TABLE, b.cat.level().dimension(), b.cat.blockPosition(), 24);
        if (known != null && b.cat.level().getBlockState(known).is(Blocks.CRAFTING_TABLE)) return known;
        for (BlockPos p : BlockPos.betweenClosed(b.cat.blockPosition().offset(-5, -2, -5), b.cat.blockPosition().offset(5, 2, 5))) {
            if (b.cat.level().getBlockState(p).is(Blocks.CRAFTING_TABLE)) {
                BlockPos t = p.immutable();
                b.cat.places().remember(Places.Kind.CRAFTING_TABLE, b.cat.level().dimension(), t);
                return t;
            }
        }
        return null;
    }

    @Nullable
    private BlockPos findOrPlaceTable(Brain b) {
        BlockPos t = this.tableNear(b);
        if (t != null) return t;
        if (b.cat.inventory().count(s -> s.is(Items.CRAFTING_TABLE)) <= 0) return null;
        // поставити свій верстак поруч
        for (BlockPos p : BlockPos.betweenClosed(b.cat.blockPosition().offset(-1, 0, -1), b.cat.blockPosition().offset(1, 0, 1))) {
            if (p.equals(b.cat.blockPosition())) continue;
            var level = b.cat.level();
            if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender(level, p.below())) {
                BlockPos at = p.immutable();
                level.setBlockAndUpdate(at, Blocks.CRAFTING_TABLE.defaultBlockState());
                b.cat.inventory().take(s -> s.is(Items.CRAFTING_TABLE), 1);
                b.cat.places().remember(Places.Kind.CRAFTING_TABLE, level.dimension(), at);
                b.cat.speaker().say(Speaker.Priority.NORMAL, "craft.placed_table");
                return at;
            }
        }
        return null;
    }

    private void finishOrder(Brain b) {
        if (b.order().is(Order.CRAFT)) b.cat.clearOrder();
        this.cooldownUntil = b.cat.level().getGameTime() + 3600;
    }
}
