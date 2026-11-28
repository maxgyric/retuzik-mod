package com.retuzik.brain.activity;

import com.retuzik.brain.Activity;
import com.retuzik.brain.Brain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Поведінка поруч із босом: тримати дистанцію, ухилятися від драконячого подиху й вибухів,
 * але не кидати гравця — триматися в межах ~20 блоків від нього.
 */
public class BossEvadeActivity extends Activity {
    private int replan;

    public BossEvadeActivity() {
        super("boss_evade", "ухиляється від боса");
    }

    @Override
    public float score(Brain b) {
        List<AreaEffectCloud> clouds = b.cat.level().getEntitiesOfClass(AreaEffectCloud.class, b.cat.getBoundingBox().inflate(6));
        if (!clouds.isEmpty()) return 0.97f;
        LivingEntity boss = b.cat.bosses().boss;
        if (boss == null || !boss.isAlive()) return 0;
        double d = b.cat.distanceTo(boss);
        double safe = boss instanceof EnderDragon ? 16 : 12;
        if (d > safe + 8) return 0;
        return d < safe ? 0.95f : 0.7f;
    }

    @Override
    public void start(Brain b) {
        this.replan = 0;
    }

    @Override
    public boolean tick(Brain b) {
        if (--this.replan > 0) return true;
        this.replan = 15;
        Vec3 danger = null;
        List<AreaEffectCloud> clouds = b.cat.level().getEntitiesOfClass(AreaEffectCloud.class, b.cat.getBoundingBox().inflate(6));
        if (!clouds.isEmpty()) danger = clouds.get(0).position();
        LivingEntity boss = b.cat.bosses().boss;
        if (danger == null && boss != null && boss.isAlive()) danger = boss.position();
        if (danger == null) return false;
        Vec3 away = DefaultRandomPos.getPosAway(b.cat, 12, 4, danger);
        var p = b.perception.player;
        if (away != null && p != null && away.distanceTo(p.position()) > 22) {
            Vec3 alt = DefaultRandomPos.getPosTowards(b.cat, 10, 4, p.position(), Math.PI / 2);
            if (alt != null && alt.distanceTo(danger) > b.cat.position().distanceTo(danger)) away = alt;
        }
        if (away != null) b.cat.movement().moveTo(BlockPos.containing(away), b.speed(1.35), 1.0);
        if (boss != null) b.cat.getLookControl().setLookAt(boss, 30f, 30f);
        return this.score(b) > 0;
    }
}
