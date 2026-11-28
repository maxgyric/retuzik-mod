package com.retuzik.brain;

import com.retuzik.entity.RetuzikEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Що Ретузік помічає довкола. Оновлюється не щотіку, а раз на пів секунди (сканування сутностей
 * у радіусі — дорога операція).
 */
public final class Perception {
    public static final double THREAT_RADIUS = 12.0;

    @Nullable
    public Player player;
    public double playerDist = Double.MAX_VALUE;
    public float threat;
    public Vec3 threatCenter = Vec3.ZERO;
    @Nullable
    public Mob scariest;
    @Nullable
    public ItemEntity food;
    @Nullable
    public LivingEntity interesting;
    public boolean night;
    public boolean raining;
    public boolean thundering;

    private final Map<EntityType<?>, Long> lastNoticed = new HashMap<>();
    private long playerLastSeen = -1;
    /** Гравця довго не було, а тепер він знову тут (одноразовий прапорець). */
    public boolean playerJustReturned;
    public long playerAbsentTicks;

    public void update(RetuzikEntity cat) {
        long now = cat.level().getGameTime();
        Player p = cat.level().getNearestPlayer(cat, 64.0);
        if (p != null && p.isSpectator()) p = null;
        this.playerJustReturned = false;
        if (p != null) {
            if (this.playerLastSeen >= 0 && now - this.playerLastSeen > 1200) {
                this.playerJustReturned = true;
                this.playerAbsentTicks = now - this.playerLastSeen;
            }
            this.playerLastSeen = now;
        }
        this.player = p;
        this.playerDist = p == null ? Double.MAX_VALUE : cat.distanceTo(p);

        // загрози
        AABB box = cat.getBoundingBox().inflate(THREAT_RADIUS, 6, THREAT_RADIUS);
        List<Mob> mobs = cat.level().getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && m != cat);
        float total = 0;
        double cx = 0, cy = 0, cz = 0, wsum = 0;
        float worst = 0;
        Mob scariest = null;
        LivingEntity interesting = null;
        double interestingDist = Double.MAX_VALUE;
        for (Mob m : mobs) {
            double d = cat.distanceTo(m);
            if (isEnemy(m, cat)) {
                float danger = danger(m);
                if (danger <= 0) continue;
                float w = danger * (float) Math.max(0, 1 - d / THREAT_RADIUS);
                total += w;
                cx += m.getX() * w;
                cy += m.getY() * w;
                cz += m.getZ() * w;
                wsum += w;
                if (w > worst) {
                    worst = w;
                    scariest = m;
                }
            } else if (m instanceof Animal && d < 10 && d < interestingDist) {
                Long seen = this.lastNoticed.get(m.getType());
                if (seen == null || now - seen > 6000) {
                    interesting = m;
                    interestingDist = d;
                }
            }
        }
        this.threat = Math.min(1.5f, total);
        this.threatCenter = wsum > 0 ? new Vec3(cx / wsum, cy / wsum, cz / wsum) : cat.position();
        this.scariest = scariest;
        this.interesting = interesting;

        // їжа на землі
        ItemEntity bestFood = null;
        double bestD = Double.MAX_VALUE;
        for (ItemEntity it : cat.level().getEntitiesOfClass(ItemEntity.class, cat.getBoundingBox().inflate(12, 4, 12),
                e -> e.isAlive() && e.getItem().has(DataComponents.FOOD))) {
            double d = cat.distanceToSqr(it);
            if (d < bestD) {
                bestD = d;
                bestFood = it;
            }
        }
        this.food = bestFood;

        this.night = cat.level().isNight();
        this.raining = cat.level().isRainingAt(cat.blockPosition());
        this.thundering = cat.level().isThundering();
    }

    /** Невідомий (з іншого мода) — оцінка за здоровʼям і силою удару. */
    public static float unknownDanger(LivingEntity m) {
        double atk = m.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                ? m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) : 3;
        return (float) Math.max(0.3, Math.min(1.0, 0.2 + m.getMaxHealth() / 80.0 + atk / 14.0));
    }

    public void markNoticed(LivingEntity e, long now) {
        this.lastNoticed.put(e.getType(), now);
    }

    /**
     * Ворог: ванільний Enemy, будь-який моб категорії MONSTER (так позначають ворогів і моди),
     * або той, хто прямо зараз націлився на кота чи гравця.
     */
    public static boolean isEnemy(Mob m, RetuzikEntity cat) {
        if (m instanceof net.minecraft.world.entity.NeutralMob nm && !nm.isAngry() && m.getTarget() == null) return false;
        if (m instanceof Enemy || m.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER) return true;
        LivingEntity t = m.getTarget();
        return t != null && (t == cat || t instanceof Player);
    }

    /** Наскільки моб страшний для Ретузіка (до урахування відстані й характеру). */
    public static float danger(Mob m) {
        if (m instanceof Creeper || m instanceof Warden || m instanceof WitherBoss || m instanceof EnderDragon) return 1.0f;
        if (m instanceof Witch) return 0.7f;
        if (m instanceof AbstractSkeleton) return 0.6f;
        if (m instanceof Zombie || m instanceof Spider || m instanceof Phantom) return 0.5f;
        if (m instanceof EnderMan e) return e.isCreepy() ? 0.8f : 0.15f;
        if (m instanceof Slime) return 0.3f;
        return unknownDanger(m);
    }
}
