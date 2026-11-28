package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import com.retuzik.dialogue.Speaker;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.memory.Places;
import com.retuzik.order.Order;
import com.retuzik.skill.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Повернутися додому (п. 14): за дорученням, або сам — увечері/вночі, коли навчився (Виживання 4+)
 * і гравець теж поруч із домом. Удома вночі йде до ліжка й спить поруч (очі закриті, сили
 * відновлюються швидко). Далеку дорогу долає відрізками — пошук шляху не розрахований на сотні блоків.
 */
public class GoHomeActivity extends Activity {
    @Nullable
    private BlockPos bed;
    private boolean arrivedSaid;
    private int repath;

    public GoHomeActivity() {
        super("home", "іде додому");
    }

    @Nullable
    private static BlockPos home(Brain b) {
        GlobalPos h = b.cat.places().home();
        if (h == null || !h.dimension().equals(b.cat.level().dimension())) return null;
        return h.pos();
    }

    @Override
    public float score(Brain b) {
        BlockPos home = home(b);
        if (home == null) return 0;
        if (b.order().is(Order.HOME) || b.order().is(Order.GUARD_HOME)) return 0.9f;
        if (!b.order().is(Order.FREE)) return 0;
        if (b.perception.threat > 0.2f) return 0;
        double d = Math.sqrt(b.cat.blockPosition().distSqr(home));
        if (d > 160) return 0;
        var p = b.perception.player;
        boolean playerNearHome = p != null && p.blockPosition().distSqr(home) < 32 * 32;
        boolean learned = b.cat.skills().level(Skill.SURVIVAL) >= 4;
        float s = 0;
        if (b.perception.night && learned && (playerNearHome || p == null)) s = 0.62f;
        if (b.perception.night && b.needs().fatigue > 0.5f && playerNearHome) s = Math.max(s, 0.66f);
        if (d < 4 && !b.perception.night) return 0; // удень удома нічого особливого
        return s;
    }

    @Override
    public void start(Brain b) {
        this.arrivedSaid = false;
        this.repath = 0;
        this.bed = null;
        BlockPos home = home(b);
        if (home != null) {
            this.bed = b.cat.places().nearest(Places.Kind.BED, b.cat.level().dimension(), home, 12);
        }
    }

    @Override
    public boolean tick(Brain b) {
        BlockPos home = home(b);
        if (home == null) return false;
        BlockPos goal = home;
        if (b.perception.night && this.bed != null && b.cat.level().getBlockState(this.bed).getBlock() instanceof BedBlock) {
            goal = this.bed;
        }
        double d = Math.sqrt(b.cat.blockPosition().distSqr(goal));
        if (d > 2.5) {
            if (--this.repath <= 0) {
                this.repath = 40;
                BlockPos step = goal;
                if (d > 40) {
                    // далеко — відрізками
                    Vec3 dir = Vec3.atCenterOf(goal).subtract(b.cat.position()).normalize().scale(36);
                    step = BlockPos.containing(b.cat.position().add(dir));
                    step = b.cat.level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, step);
                }
                b.cat.movement().moveTo(step, b.speed(1.0), 1.5);
            }
            b.mind().dozing = false;
            return true;
        }
        b.cat.movement().stop();
        if (!this.arrivedSaid) {
            this.arrivedSaid = true;
            b.cat.speaker().say(Speaker.Priority.NORMAL, "home.arrived");
            b.cat.observer().resetTravel();
            if (b.order().is(Order.HOME)) b.cat.gainXp(Skill.SURVIVAL, 2);
        }
        if (b.perception.night && b.perception.threat < 0.05f && b.needs().fatigue > 0.15f) {
            if (!b.mind().dozing) {
                b.mind().dozing = true;
                b.cat.memory().record(MemoryEvent.SLEPT_IN_BED, "", b.cat.level().getGameTime(), this.bed != null);
                b.cat.speaker().say(Speaker.Priority.NORMAL, this.bed != null ? "sleep.bed" : "sleep.home");
            }
            b.sleeping = true;
            return true;
        }
        b.mind().dozing = false;
        b.sleeping = false;
        // за дорученням — лишається вдома; сам — до ранку
        return b.order().is(Order.HOME) || b.order().is(Order.GUARD_HOME) || b.perception.night;
    }

    @Override
    public void stop(Brain b) {
        b.sleeping = false;
        b.mind().dozing = false;
    }
}
