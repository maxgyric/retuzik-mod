package com.retuzik.skill;

import com.retuzik.RetuzikMod;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.inventory.CatInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Постійні ефекти вузлів дерева навичок, що діють «самі собою» (не через вибір заняття):
 * здоровʼя, сила удару, плавання, тихий крок, подарунки гравцеві, підгодовування голодного гравця.
 * Викликається раз на секунду на сервері. Решта вузлів перевіряється прямо в коді занять.
 */
public final class SkillEffects {
    private static final ResourceLocation TOUGH = RetuzikMod.id("tough");
    private static final ResourceLocation STRENGTH = RetuzikMod.id("combat_strength");
    private static final ResourceLocation RUNNER = RetuzikMod.id("runner");

    private SkillEffects() {}

    public static boolean has(RetuzikEntity cat, Skill s, String perk) {
        // викликається й з конструктора Entity (getMaxAirSupply), коли навичок ще немає
        if (cat.skills() == null) return false;
        for (Skill.Perk p : s.perks) {
            if (p.key().equals(perk)) return cat.skills().level(s) >= p.level();
        }
        return false;
    }

    public static void tickSecond(RetuzikEntity cat) {
        Skills sk = cat.skills();
        // Виживання 8 «Загартований»: +6 здоровʼя
        modifier(cat.getAttribute(Attributes.MAX_HEALTH), TOUGH, has(cat, Skill.SURVIVAL, "tough") ? 6 : 0);
        // Бій: +0.3 шкоди за рівень, «Майстер клинка» — ще +2
        float dmg = 0.3f * sk.level(Skill.COMBAT) + (has(cat, Skill.COMBAT, "blade_master") ? 2 : 0);
        modifier(cat.getAttribute(Attributes.ATTACK_DAMAGE), STRENGTH, dmg);
        // Навігація 8 «Бігун»: +10% швидкості
        modifier(cat.getAttribute(Attributes.MOVEMENT_SPEED), RUNNER, has(cat, Skill.NAVIGATION, "runner") ? 0.025 : 0);
        // Плавання 2: вода вже не лякає при виборі шляху
        cat.setPathfindingMalus(PathType.WATER, has(cat, Skill.SWIMMING, "swimmer") ? 1.0f : 4.0f);
        // Навігація 5 «Шукач шляху»: обходить довші перепони
        cat.getNavigation().setMaxVisitedNodesMultiplier(has(cat, Skill.NAVIGATION, "pathfinder") ? 2.5f : 1.5f);
        // Виживання 6: сам вдягає кращу броню з рюкзака
        if (cat.tickCount % 200 == 0 && has(cat, Skill.SURVIVAL, "armor_self")) cat.inventory().equipBetterArmor();
        // Скрытність 3: біля скалку — крадеться (присідає: датчики не чують)
        boolean sneak = has(cat, Skill.STEALTH, "sneak_sculk") && sculkNear(cat);
        if (cat.isShiftKeyDown() != sneak) cat.setShiftKeyDown(sneak);
        // досвід плавання й скрытності
        if (cat.isInWater() && cat.getDeltaMovement().horizontalDistanceSqr() > 0.001) cat.gainXp(Skill.SWIMMING, 0.4f);
        if (sneak && cat.tickCount % 200 == 0) cat.gainXp(Skill.STEALTH, 2);
        // Дружба: час разом
        Player p = cat.brain().perception.player;
        if (p != null && cat.brain().perception.playerDist < 12 && cat.tickCount % 1200 == 0) cat.gainXp(Skill.FRIENDSHIP, 1);
        if (p != null) {
            presents(cat, p);
            shareFood(cat, p);
            // Дружба 6: поруч із тобою загоюється швидше
            if (has(cat, Skill.FRIENDSHIP, "devoted") && cat.brain().perception.playerDist < 8 && cat.tickCount % 80 == 0
                    && cat.getHealth() < cat.getMaxHealth()) cat.heal(1f);
        }
    }

    private static void modifier(AttributeInstance inst, ResourceLocation id, double amount) {
        if (inst == null) return;
        AttributeModifier cur = inst.getModifier(id);
        if (amount <= 0) {
            if (cur != null) inst.removeModifier(id);
            return;
        }
        if (cur == null || cur.amount() != amount) {
            inst.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static boolean sculkNear(RetuzikEntity cat) {
        BlockPos c = cat.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-6, -2, -6), c.offset(6, 2, 6))) {
            var s = cat.level().getBlockState(q);
            if (s.is(Blocks.SCULK_SENSOR) || s.is(Blocks.CALIBRATED_SCULK_SENSOR) || s.is(Blocks.SCULK_SHRIEKER)) return true;
        }
        return false;
    }

    /** Дружба 4 «Подарунки»: зрідка приносить тобі щось зі своїх знахідок. */
    private static void presents(RetuzikEntity cat, Player p) {
        if (!has(cat, Skill.FRIENDSHIP, "presents") || cat.brain().perception.playerDist > 5) return;
        if (cat.getRandom().nextInt(900) != 0 || cat.mind().isOffended()) return;
        CatInventory inv = cat.inventory();
        int idx = inv.find(s -> !s.has(DataComponents.FOOD) && CatInventory.weaponScore(s) <= 0
                && !(s.getItem() instanceof net.minecraft.world.item.DiggerItem));
        if (idx < 0) return;
        ItemStack gift = inv.storage.getItem(idx).split(1);
        inv.storage.setChanged();
        throwTo(cat, p, gift);
        cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("item", gift.getHoverName()), "present.give");
    }

    /** Збирання 7 «Щедрий»: якщо ти голодний, а в нього є їжа — поділиться. */
    private static void shareFood(RetuzikEntity cat, Player p) {
        if (!has(cat, Skill.FORAGING, "generous") || p.getFoodData().getFoodLevel() > 8) return;
        if (cat.brain().perception.playerDist > 6 || cat.getRandom().nextInt(30) != 0) return;
        int idx = cat.inventory().pickFood(false);
        if (idx < 0 || cat.mind().needs.hunger > 0.6f) return;
        ItemStack food = cat.inventory().storage.getItem(idx).split(1);
        cat.inventory().storage.setChanged();
        throwTo(cat, p, food);
        cat.speaker().say(Speaker.Priority.URGENT, SpeechArgs.of("item", food.getHoverName()), "share.food");
    }

    /** Кинути предмет гравцю (як гравець кидає Q). */
    public static void throwTo(RetuzikEntity cat, Player p, ItemStack stack) {
        if (stack.isEmpty()) return;
        Vec3 from = cat.getEyePosition().subtract(0, 0.3, 0);
        ItemEntity ie = new ItemEntity(cat.level(), from.x, from.y, from.z, stack);
        Vec3 dir = p.position().add(0, 0.5, 0).subtract(from);
        double d = Math.max(0.5, dir.length());
        ie.setDeltaMovement(dir.scale(0.12 / Math.sqrt(d)).add(0, 0.18, 0));
        ie.setPickUpDelay(10);
        cat.level().addFreshEntity(ie);
        cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        cat.getLookControl().setLookAt(p);
    }
}
