package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.order.Order;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * Справжній сон — лише у своєму білому ліжку (retuzik:cat_bed). Іде до нього вночі або коли дуже
 * втомився, лягає й спить із закритими очима; уві сні не говорить і не їсть. Прокидається вранці,
 * коли виспався, від небезпеки чи від удару. Без ліжка заснути не може (див. непритомність у
 * RetuzikEntity#tickExhaustion).
 */
public class SleepActivity extends Activity {
    @Nullable
    private BlockPos bed;
    private int repath;
    private boolean lying;
    private int stuck;

    public SleepActivity() {
        super("sleep", "спить у своєму ліжку");
    }

    @Override
    public float score(Brain b) {
        BlockPos bed = b.cat.catBed();
        if (bed == null) return 0;
        if (Math.sqrt(bed.distSqr(b.cat.blockPosition())) > 96) return 0;
        float f = b.needs().fatigue;
        if (b.perception.threat > 0.15f) return 0;
        if (b.order().is(Order.REST)) return 0.97f;
        boolean free = b.order().is(Order.FREE) || b.order().is(Order.HOME) || b.order().is(Order.GUARD_HOME) || b.order().is(Order.STAY);
        if (f > 0.9f) return 0.86f;              // уже падає з ніг — доручення почекає
        if (!free) return 0;
        if (b.perception.night && f > 0.25f) return 0.72f;
        if (f > 0.7f) return 0.7f;
        return 0;
    }

    @Override
    public void start(Brain b) {
        this.bed = b.cat.catBed();
        this.repath = 0;
        this.lying = false;
        this.stuck = 0;
        b.cat.speaker().say(Speaker.Priority.NORMAL, b.perception.night ? "sleep.go_night" : null, "sleep.go");
    }

    @Override
    public boolean tick(Brain b) {
        if (this.bed == null || !b.cat.level().getBlockState(this.bed).is(com.retuzik.registry.ModBlocks.CAT_BED.get())) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, "sleep.bed_gone");
            return false;
        }
        double dx = b.cat.getX() - (this.bed.getX() + 0.5), dz = b.cat.getZ() - (this.bed.getZ() + 0.5);
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (!this.lying) {
            if (horiz > 1.1 || Math.abs(b.cat.getY() - this.bed.getY()) > 1.5) {
                if (--this.repath <= 0) {
                    this.repath = 30;
                    b.cat.movement().moveTo(this.bed, b.speed(1.0), 0.6);
                    if (++this.stuck > 40) {
                        b.cat.failReason("bed_unreachable");
                        return false;
                    }
                }
                return true;
            }
            // ліг
            b.cat.movement().stop();
            b.cat.getNavigation().stop();
            b.cat.moveTo(this.bed.getX() + 0.5, this.bed.getY() + 0.19, this.bed.getZ() + 0.5, b.cat.getYRot(), 0);
            this.lying = true;
            b.mind().dozing = true;
            b.sleeping = true;
            b.cat.setPosture(RetuzikEntity.POSTURE_SLEEP);
            b.cat.memory().record(MemoryEvent.SLEPT_IN_BED, "", b.cat.level().getGameTime(), true);
            b.cat.gainXp(com.retuzik.skill.Skill.SURVIVAL, 1);
            return true;
        }
        b.cat.getNavigation().stop();
        b.mind().dozing = true;
        b.sleeping = true;
        b.cat.setPosture(RetuzikEntity.POSTURE_SLEEP);
        float f = b.needs().fatigue;
        boolean ordered = b.order().is(Order.REST);
        if (b.perception.threat > 0.3f) {
            b.cat.speaker().say(Speaker.Priority.URGENT, "sleep.woken_danger");
            return false;
        }
        if (ordered && f < 0.05f) {
            b.cat.clearOrder();
            return false;
        }
        if (!ordered && !b.perception.night && f < 0.15f) return false;
        if (!ordered && b.perception.night && f < 0.01f && b.cat.getRandom().nextInt(400) == 0) return false;
        return true;
    }

    @Override
    public void stop(Brain b) {
        if (this.lying) {
            b.mind().dozing = false;
            b.sleeping = false;
            b.cat.setPosture(RetuzikEntity.POSTURE_STAND);
            b.cat.setPos(b.cat.getX(), b.cat.getY() + 0.2, b.cat.getZ());
            b.cat.speaker().say(Speaker.Priority.NORMAL, b.perception.night ? null : "sleep.morning", "sleep.wake");
        }
        this.lying = false;
    }
}
