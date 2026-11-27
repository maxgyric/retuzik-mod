package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.mind.Emotion;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Голодний — шукає їжу: підбирає їстівне з землі неподалік, а якщо нічого немає —
 * підходить до гравця й дивиться на нього (просить). Власний інвентар і сундуки — етап 6–7.
 */
public class SeekFoodActivity extends Activity {
    @Nullable
    private ItemEntity food;
    private boolean begging;
    private int ticksLeft;
    private long begCooldownUntil;

    public SeekFoodActivity() {
        super("food", "шукає їжу");
    }

    @Override
    public float score(Brain b) {
        float h = b.needs().hunger;
        if (h < 0.45f || b.perception.threat > 0.3f) return 0;
        boolean canBeg = b.perception.player != null && b.cat.level().getGameTime() >= this.begCooldownUntil;
        if (b.perception.food == null && !canBeg) return 0;
        return clamp01(h * 0.9f + (b.perception.food != null ? 0.1f : 0f));
    }

    @Override
    public void start(Brain b) {
        this.food = b.perception.food;
        this.begging = this.food == null;
        this.ticksLeft = this.begging ? 240 : 400;
        if (this.food != null) {
            b.cat.movement().follow(this.food, b.speed(1.1), 1.0);
        } else if (b.perception.player != null) {
            b.cat.movement().follow(b.perception.player, b.speed(1.0), 2.0);
            b.mind().emotions.add(Emotion.SADNESS, 0.1f);
        }
    }

    @Override
    public boolean tick(Brain b) {
        if (--this.ticksLeft <= 0) return false;
        if (this.begging) {
            Player p = b.perception.player;
            if (p == null) return false;
            b.cat.getLookControl().setLookAt(p, 10f, b.cat.getMaxHeadXRot());
            return true;
        }
        if (this.food == null || !this.food.isAlive()) return false;
        b.cat.getLookControl().setLookAt(this.food, 30f, 30f);
        if (b.cat.distanceToSqr(this.food) < 2.6) {
            ItemStack stack = this.food.getItem();
            FoodProperties fp = stack.get(DataComponents.FOOD);
            int nutrition = fp != null ? fp.nutrition() : 2;
            stack.shrink(1);
            if (stack.isEmpty()) this.food.discard();
            else this.food.setItem(stack);
            b.cat.triggerAction("eat");
            b.mind().onAteFoundFood(nutrition);
            return false;
        }
        return true;
    }

    @Override
    public void stop(Brain b) {
        if (this.begging) this.begCooldownUntil = b.cat.level().getGameTime() + 900;
        this.food = null;
    }
}
