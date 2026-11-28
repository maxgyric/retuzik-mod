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
        // «Іди спати»: спить, доки не виспиться повністю (100% бадьорості)
        if (b.order().is(Order.SLEEP)) return 0.97f;
        // «Відпочинь» уночі біля дому — краще в ліжку, ніж сидячи
        if (b.order().is(Order.REST) && b.perception.night && Math.sqrt(bed.distSqr(b.cat.blockPosition())) < 40) return 0.95f;
        var p = b.perception.player;
        // ти лягла спати — і він до свого ліжка (хіба що стоїть на варті)
        if (p != null && p.isSleeping() && !b.order().is(Order.STAY) && !b.order().is(Order.GUARD)) return 0.95f;
        if (f > 0.9f) return 0.86f;              // уже падає з ніг — доручення почекає
        boolean free = b.order().is(Order.FREE) || b.order().is(Order.HOME) || b.order().is(Order.GUARD_HOME);
        if (!free) return 0;
        if (b.perception.night) {
            // ніч — час спати, коли ти вдома/поруч із його ліжком (або тебе немає); а якщо ти
            // пішла кудись уночі — він з тобою, доки не втомиться
            boolean youNearBed = p == null || p.blockPosition().distSqr(bed) < 48 * 48;
            if (youNearBed) return 0.9f;
            return f > 0.6f ? 0.72f : 0;
        }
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
        boolean ordered = b.order().is(Order.SLEEP);
        if (b.perception.threat > 0.3f) {
            b.cat.speaker().say(Speaker.Priority.URGENT, "sleep.woken_danger");
            return false;
        }
        if (ordered) {
            if (f > 0f) return true;
            // виспався повністю
            b.cat.speaker().say(Speaker.Priority.NORMAL, "sleep.full");
            b.cat.clearOrder();
            return false;
        }
        if (b.order().is(Order.REST) && !b.perception.night && f < 0.05f) {
            b.cat.speaker().say(Speaker.Priority.NORMAL, "rest.done");
            b.cat.clearOrder();
            return false;
        }
        // уночі спить до ранку (а не прокидається, щойно трохи відпочив); удень — доки не виспиться
        if (b.perception.night) return true;
        var p = b.perception.player;
        if (p != null && p.isSleeping()) return true;
        return f >= 0.02f || b.cat.getRandom().nextInt(200) != 0;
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
