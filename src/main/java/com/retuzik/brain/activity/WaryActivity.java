package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.combat.ThreatAssessment;
import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Насторожився: помітив небезпеку здалеку — присідає й задкує, не зводячи з неї очей (як гравець
 * на Shift). Позаду перевіряє, чи є куди ступити (нема ями, лави, вогню). Кілька секунд — далі
 * вирішують інші заняття (тікати, ховатися за гравцем, битися).
 */
public class WaryActivity extends Activity {
    private int ticks;
    private int lastMobId = -1;
    private long lastAt = -10000;
    private Mob mob;

    public WaryActivity() {
        super("wary", "обережно задкує від небезпеки");
    }

    @Override
    public float score(Brain b) {
        Mob m = b.perception.scariest;
        if (m == null || !b.cat.onGround()) return 0;
        // від кріпера й великої загрози — не задкувати, а тікати
        if (m instanceof net.minecraft.world.entity.monster.Creeper || b.perception.threat > 0.3f) return 0;
        long now = b.cat.level().getGameTime();
        if (m.getId() == this.lastMobId && now - this.lastAt < 600 && b.cat.brain().currentId() != null
                && !"wary".equals(b.cat.brain().currentId())) return 0;
        double d = b.cat.distanceTo(m);
        if (d < 4.5 || d > 14) return 0;
        var dec = ThreatAssessment.decide(b.cat, m, java.util.List.of(m), b.perception.player != null && b.perception.playerDist < 12);
        if (dec == ThreatAssessment.Decision.FIGHT) return 0;
        return "wary".equals(b.cat.brain().currentId()) ? 0.62f : (m.getId() != this.lastMobId || now - this.lastAt > 600 ? 0.62f : 0);
    }

    @Override
    public void start(Brain b) {
        this.mob = b.perception.scariest;
        this.ticks = 50 + b.cat.getRandom().nextInt(30);
        if (this.mob != null) {
            this.lastMobId = this.mob.getId();
            this.lastAt = b.cat.level().getGameTime();
            b.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("mob", this.mob.getType().getDescription()), "danger.backoff", "danger");
        }
        b.cat.movement().stop();
        b.cat.getNavigation().stop();
        b.cat.gainXp(com.retuzik.skill.Skill.STEALTH, 1);
        b.cat.gainXp(com.retuzik.skill.Skill.BRAVERY, 0.5f);
    }

    @Override
    public boolean tick(Brain b) {
        if (this.mob == null || !this.mob.isAlive() || --this.ticks <= 0) return false;
        b.cat.crouchHold = true;
        b.cat.getNavigation().stop();
        b.cat.lookAt(this.mob, 30f, 30f);
        b.cat.getLookControl().setLookAt(this.mob, 30f, 30f);
        b.cat.setYBodyRot(b.cat.getYRot());
        Vec3 away = b.cat.position().subtract(this.mob.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) return false;
        Vec3 step = b.cat.position().add(away.normalize().scale(0.9));
        if (safe(b, BlockPos.containing(step))) {
            b.cat.getMoveControl().strafe(-0.55f, 0f);
        } else {
            b.cat.getMoveControl().strafe(0f, 0f);
        }
        return b.cat.distanceTo(this.mob) < 16;
    }

    private static boolean safe(Brain b, BlockPos feet) {
        var level = b.cat.level();
        BlockState at = level.getBlockState(feet), head = level.getBlockState(feet.above()), below = level.getBlockState(feet.below());
        if (!at.getCollisionShape(level, feet).isEmpty() || !head.getCollisionShape(level, feet.above()).isEmpty()) return false;
        if (below.getCollisionShape(level, feet.below()).isEmpty()) return false; // яма
        return !below.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) && level.getFluidState(feet).isEmpty()
                && !at.is(net.minecraft.tags.BlockTags.FIRE) && level.getFluidState(feet.below()).isEmpty();
    }

    @Override
    public void stop(Brain b) {
        b.cat.crouchHold = false;
        b.cat.getMoveControl().strafe(0f, 0f);
        b.cat.setZza(0);
        b.cat.setXxa(0);
    }
}
