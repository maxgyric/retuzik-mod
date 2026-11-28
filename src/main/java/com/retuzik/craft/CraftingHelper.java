package com.retuzik.craft;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.inventory.CatInventory;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Крафт за СПРАВЖНІМИ рецептами гри (п. 18 ТЗ): шукає в менеджері рецептів ті, що дають потрібну річ,
 * перевіряє, чи вистачає матеріалів у рюкзаку, списує їх і кладе результат. Нічого «з повітря».
 * Великі рецепти (3×3) — лише поруч із верстаком.
 */
public final class CraftingHelper {
    /** Що Ретузік уміє планувати для себе (інструменти, зброя й те, з чого їх роблять). */
    public static final List<Item> USEFUL = List.of(
            Items.OAK_PLANKS, Items.STICK, Items.CRAFTING_TABLE, Items.WOODEN_PICKAXE, Items.WOODEN_AXE,
            Items.WOODEN_SWORD, Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SWORD, Items.IRON_PICKAXE,
            Items.IRON_AXE, Items.IRON_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD, Items.TORCH, Items.BREAD);

    public record Plan(RecipeHolder<CraftingRecipe> recipe, ItemStack result, boolean needsTable) {}

    /** Чого бракує для рецепта (для реплік «мені не вистачає …»). */
    public record Missing(RecipeHolder<CraftingRecipe> recipe, List<Ingredient> missing) {}

    private CraftingHelper() {}

    public static ResourceLocation id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    /** Ключ знання «вміє робити» — за результатом рецепта. */
    public static String recipeKey(Item result) {
        return "recipe:" + id(result);
    }

    /** Усі рецепти верстака, що дають цю річ (або річ того ж «роду», напр. будь-які дошки). */
    public static List<RecipeHolder<CraftingRecipe>> recipesFor(Level level, Item target) {
        List<RecipeHolder<CraftingRecipe>> out = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> h : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (h.value().isSpecial()) continue;
            ItemStack res = h.value().getResultItem(level.registryAccess());
            if (res.isEmpty()) continue;
            if (res.is(target) || (target == Items.OAK_PLANKS && res.is(net.minecraft.tags.ItemTags.PLANKS))) out.add(h);
        }
        return out;
    }

    /** Знайти рецепт, який можна зробити просто зараз із рюкзака. */
    @Nullable
    public static Plan findCraftable(RetuzikEntity cat, Item target, boolean tableNear) {
        Level level = cat.level();
        for (RecipeHolder<CraftingRecipe> h : recipesFor(level, target)) {
            CraftingRecipe r = h.value();
            boolean small = r.canCraftInDimensions(2, 2);
            if (!small && !tableNear) continue;
            if (match(cat.inventory(), r.getIngredients(), false) != null) {
                return new Plan(h, r.getResultItem(level.registryAccess()).copy(), !small);
            }
        }
        return null;
    }

    /** Найкращий варіант «чого бракує» (рецепт, де бракує найменше). */
    @Nullable
    public static Missing whatsMissing(RetuzikEntity cat, Item target) {
        Missing best = null;
        for (RecipeHolder<CraftingRecipe> h : recipesFor(cat.level(), target)) {
            List<Ingredient> miss = missingFor(cat.inventory(), h.value().getIngredients());
            if (best == null || miss.size() < best.missing().size()) best = new Missing(h, miss);
        }
        return best;
    }

    /** Списати матеріали й покласти результат. */
    public static boolean craft(RetuzikEntity cat, Plan plan) {
        CatInventory inv = cat.inventory();
        List<int[]> uses = match(inv, plan.recipe().value().getIngredients(), true);
        if (uses == null) return false;
        ItemStack left = inv.add(plan.result().copy());
        if (!left.isEmpty()) {
            net.minecraft.world.entity.item.ItemEntity ie = new net.minecraft.world.entity.item.ItemEntity(
                    cat.level(), cat.getX(), cat.getY() + 0.5, cat.getZ(), left);
            cat.level().addFreshEntity(ie);
        }
        return true;
    }

    /**
     * Підібрати для кожного інгредієнта по одній речі з рюкзака.
     * consume=false — лише перевірка (на копії). @return список [слот] або null, якщо не вистачає.
     */
    @Nullable
    private static List<int[]> match(CatInventory inv, NonNullList<Ingredient> ingredients, boolean consume) {
        int[] counts = new int[CatInventory.SIZE];
        for (int i = 0; i < CatInventory.SIZE; i++) counts[i] = inv.storage.getItem(i).getCount();
        List<int[]> uses = new ArrayList<>();
        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) continue;
            int found = -1;
            for (int i = 0; i < CatInventory.SIZE; i++) {
                if (counts[i] > 0 && ing.test(inv.storage.getItem(i))) {
                    found = i;
                    break;
                }
            }
            if (found < 0) return null;
            counts[found]--;
            uses.add(new int[]{found});
        }
        if (consume) {
            for (int[] u : uses) {
                ItemStack s = inv.storage.getItem(u[0]);
                ItemStack remainder = s.getCraftingRemainingItem();
                s.shrink(1);
                if (s.isEmpty()) inv.storage.setItem(u[0], ItemStack.EMPTY);
                if (!remainder.isEmpty()) inv.add(remainder);
            }
            inv.storage.setChanged();
        }
        return uses;
    }

    private static List<Ingredient> missingFor(CatInventory inv, NonNullList<Ingredient> ingredients) {
        int[] counts = new int[CatInventory.SIZE];
        for (int i = 0; i < CatInventory.SIZE; i++) counts[i] = inv.storage.getItem(i).getCount();
        List<Ingredient> miss = new ArrayList<>();
        for (Ingredient ing : ingredients) {
            if (ing.isEmpty()) continue;
            boolean ok = false;
            for (int i = 0; i < CatInventory.SIZE; i++) {
                if (counts[i] > 0 && ing.test(inv.storage.getItem(i))) {
                    counts[i]--;
                    ok = true;
                    break;
                }
            }
            if (!ok) miss.add(ing);
        }
        return miss;
    }

    /** Назва для інгредієнта (перша річ, яка йому підходить). */
    public static ItemStack example(Ingredient ing) {
        ItemStack[] items = ing.getItems();
        return items.length > 0 ? items[0] : ItemStack.EMPTY;
    }
}
