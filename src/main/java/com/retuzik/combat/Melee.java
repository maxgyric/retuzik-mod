package com.retuzik.combat;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.skill.Skill;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

/** Ближній бій «як гравець»: підійти, вдарити з паузою між ударами (залежить від навички). */
public final class Melee {
    private int cooldown;

    public void reset() {
        this.cooldown = 0;
    }

    /** @return true, якщо цього тіку вдарив. */
    public boolean tick(RetuzikEntity cat, LivingEntity target, double speed) {
        if (this.cooldown > 0) this.cooldown--;
        cat.getLookControl().setLookAt(target, 30f, 30f);
        double reach = cat.getBbWidth() * 2.0 + target.getBbWidth() + 0.6;
        double d2 = cat.distanceToSqr(target);
        if (d2 > reach * reach) {
            cat.movement().follow(target, speed, 1.0);
            return false;
        }
        if (this.cooldown <= 0 && cat.hasLineOfSight(target)) {
            int combat = cat.skills().level(Skill.COMBAT);
            this.cooldown = Math.max(10, 22 - combat);
            // «Хижак» (Полювання 8): по дичині бʼє частіше
            if ((target instanceof net.minecraft.world.entity.animal.Animal || target instanceof net.minecraft.world.entity.animal.AbstractFish)
                    && com.retuzik.skill.SkillEffects.has(cat, Skill.HUNTING, "predator")) this.cooldown = Math.max(6, this.cooldown - 6);
            cat.swing(InteractionHand.MAIN_HAND);
            boolean hit = cat.doHurtTarget(target);
            if (hit) cat.gainXp(Skill.COMBAT, 2);
            return hit;
        }
        return false;
    }
}
