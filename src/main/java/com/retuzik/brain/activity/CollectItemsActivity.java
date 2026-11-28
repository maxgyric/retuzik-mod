package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.knowledge.Knowledge;
import com.retuzik.memory.MemoryEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Підібрати речі: подарунок, який гравець кинув йому під лапи, або здобич, що випала під час
 * роботи (руда, колоди, саджанці, мʼясо після полювання). Чужі випадкові речі не тягне.
 */
public class CollectItemsActivity extends Activity {
    @Nullable
    private ItemEntity item;
    private int timeout;

    public CollectItemsActivity() {
        super("collect", "збирає речі");
    }

    @Nullable
    private ItemEntity find(Brain b) {
        ItemEntity best = null;
        double bd = Double.MAX_VALUE;
        for (ItemEntity ie : b.cat.level().getEntitiesOfClass(ItemEntity.class, b.cat.getBoundingBox().inflate(8, 3, 8),
                e -> e.isAlive() && !e.hasPickUpDelay() && b.cat.inventory().canAdd(e.getItem()))) {
            boolean gift = isGift(ie);
            boolean work = b.cat.isNearWorkSpot(ie.blockPosition());
            if (!gift && !work) continue;
            double d = b.cat.distanceToSqr(ie);
            if (d < bd) {
                bd = d;
                best = ie;
            }
        }
        return best;
    }

    private static boolean isGift(ItemEntity ie) {
        Entity owner = ie.getOwner();
        return owner instanceof Player && ie.getAge() < 20 * 60;
    }

    @Override
    public float score(Brain b) {
        if (b.perception.threat > 0.1f) return 0;
        ItemEntity ie = this.find(b);
        if (ie == null) return 0;
        return isGift(ie) ? 0.72f : 0.5f;
    }

    @Override
    public void start(Brain b) {
        this.item = this.find(b);
        this.timeout = 200;
        if (this.item != null) b.cat.movement().follow(this.item, b.speed(1.05), 0.6);
    }

    @Override
    public boolean tick(Brain b) {
        if (this.item == null || !this.item.isAlive() || --this.timeout <= 0) return false;
        if (b.cat.distanceToSqr(this.item) > 2.2) return true;
        ItemStack stack = this.item.getItem().copy();
        boolean gift = isGift(this.item);
        Entity owner = this.item.getOwner();
        ItemStack left = b.cat.inventory().add(stack);
        if (left.isEmpty()) this.item.discard();
        else this.item.setItem(left);
        b.cat.take(this.item, stack.getCount() - left.getCount());
        b.cat.showCarry(stack);
        b.cat.observer().seeItem(stack, gift ? Knowledge.Contact.EXAMINED : Knowledge.Contact.SAW, gift ? "given" : "ground");
        if (gift && owner instanceof Player p) {
            b.cat.onGift(p, stack);
        }
        // налови риби — що наловив, одразу тобі
        if (!gift && b.order().is(com.retuzik.order.Order.FISH)) b.cat.deliverToIssuer(s -> s.is(net.minecraft.tags.ItemTags.FISHES));
        return false;
    }

    @Override
    public void stop(Brain b) {
        this.item = null;
    }
}
