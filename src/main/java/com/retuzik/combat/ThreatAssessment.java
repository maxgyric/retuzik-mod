package com.retuzik.combat;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.inventory.CatInventory;
import com.retuzik.knowledge.KnowledgeLevel;
import com.retuzik.skill.Skill;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Оцінка загрози (п. 16 ТЗ). Враховує: тип моба, його здоровʼя, власне здоровʼя, бойову навичку,
 * зброю й броню, кількість ворогів, чи поруч гравець, чи є куди тікати, а також досвід із цим
 * видом (переможений кілька разів — уже не такий страшний).
 */
public final class ThreatAssessment {
    public enum Decision { FIGHT, KEEP_CLOSE, WARN, FLEE }

    private ThreatAssessment() {}

    /** Базова небезпечність виду, 0..1. */
    public static float baseDanger(LivingEntity m) {
        if (m instanceof Warden || m instanceof WitherBoss || m instanceof EnderDragon || m instanceof ElderGuardian) return 1.0f;
        if (m instanceof Creeper) return 1.0f;
        if (m instanceof Ravager || m instanceof Evoker) return 0.95f;
        if (m instanceof Ghast || m instanceof Blaze || m instanceof Vindicator || m instanceof Shulker) return 0.75f;
        if (m instanceof Witch || m instanceof Hoglin || m instanceof Zoglin || m instanceof Guardian) return 0.7f;
        if (m instanceof EnderMan e) return e.isCreepy() ? 0.85f : 0.15f;
        if (m instanceof AbstractPiglin pg) return pg.getTarget() != null ? 0.65f : 0.2f;
        if (m instanceof AbstractSkeleton) return 0.6f;
        if (m instanceof CaveSpider || m instanceof Vex) return 0.6f;
        if (m instanceof Zombie || m instanceof Spider || m instanceof Phantom) return 0.5f;
        if (m instanceof MagmaCube || m instanceof Slime) return 0.35f;
        if (m instanceof Silverfish || m instanceof Endermite) return 0.25f;
        if (m instanceof NeutralMob nm) return nm.isAngry() ? 0.5f : 0.1f;
        if (m instanceof Enemy || m.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER)
            return com.retuzik.brain.Perception.unknownDanger(m);
        return 0f;
    }

    /** Мінімальний рівень бою, з якого Ретузік взагалі зважиться битися з цим видом. -1 — ніколи. */
    public static int minCombatLevel(LivingEntity m) {
        if (m instanceof Creeper || m instanceof Warden || m instanceof EnderDragon || m instanceof WitherBoss
                || m instanceof ElderGuardian || m instanceof Ghast || m instanceof Ravager || m instanceof Evoker) return -1;
        if (m instanceof Zombie || m instanceof Spider || m instanceof Silverfish || m instanceof Endermite
                || m instanceof Slime) return 1;
        if (m instanceof AbstractSkeleton || m instanceof Phantom || m instanceof CaveSpider) return 3;
        if (m instanceof EnderMan || m instanceof Blaze || m instanceof Vindicator || m instanceof AbstractPiglin
                || m instanceof Hoglin || m instanceof Zoglin || m instanceof Witch) return 7;
        // моби з інших модів: за силою (здоровʼя й удар)
        float d = com.retuzik.brain.Perception.unknownDanger(m);
        if (d >= 0.95f) return -1;
        return d < 0.45f ? 2 : d < 0.7f ? 5 : 8;
    }

    /** Наскільки Ретузік сильний зараз, 0..~1.5. */
    public static float ownPower(RetuzikEntity cat, boolean playerNear) {
        int combat = cat.skills().level(Skill.COMBAT);
        float weapon = CatInventory.weaponScore(cat.getMainHandItem());
        float hp = cat.getHealth() / cat.getMaxHealth();
        float armor = Math.min(20, cat.getArmorValue()) / 20f;
        float courage = cat.mind().personality().courage;
        return 0.08f * combat + 0.05f * weapon + 0.35f * hp + 0.2f * armor + 0.2f * courage + (playerNear ? 0.2f : 0f);
    }

    /** Знайомство з видом зменшує страх. */
    public static float familiarity(RetuzikEntity cat, EntityType<?> type) {
        String key = "mob:" + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
        KnowledgeLevel lvl = cat.knowledge().level(key);
        int kills = cat.combatStats().kills(type);
        float f = switch (lvl) {
            case UNKNOWN -> -0.15f;   // невідоме лякає
            case NOTICED, INTERESTED -> 0f;
            case SURFACE, PURPOSE -> 0.05f;
            case USED, MASTERED -> 0.1f;
        };
        return f + Math.min(0.2f, kills * 0.04f);
    }

    public static Decision decide(RetuzikEntity cat, LivingEntity enemy, List<? extends LivingEntity> enemies, boolean playerNear) {
        float danger = baseDanger(enemy) * (0.5f + 0.5f * enemy.getHealth() / Math.max(1f, enemy.getMaxHealth()));
        danger += Math.max(0, enemies.size() - 1) * 0.15f;
        float power = ownPower(cat, playerNear) + familiarity(cat, enemy.getType());
        int min = minCombatLevel(enemy);
        int combat = cat.skills().level(Skill.COMBAT);
        // Відвага 7 «Герой»: коли тобі погано — стає на захист навіть сильнішого ворога
        var pl = cat.brain().perception.player;
        if (playerNear && pl != null && pl.getHealth() < 10 && com.retuzik.skill.SkillEffects.has(cat, Skill.BRAVERY, "hero")) combat += 3;
        boolean alone = !playerNear;
        if (min < 0 || combat < min || (alone && combat < 5 && danger > 0.4f)) {
            return danger > 0.35f || enemy instanceof Creeper ? Decision.FLEE : Decision.WARN;
        }
        if (cat.getHealth() < cat.getMaxHealth() * 0.35f) return Decision.FLEE;
        if (power > danger + 0.1f) return Decision.FIGHT;
        if (playerNear) return Decision.KEEP_CLOSE;
        return Decision.FLEE;
    }

    /** Чи можна взагалі вважати істоту ворогом (а не мирною/своєю). */
    public static boolean isHostileTarget(LivingEntity e, RetuzikEntity cat) {
        if (e == cat || !e.isAlive() || e instanceof Player || e instanceof RetuzikEntity) return false;
        if (e instanceof NeutralMob nm) return nm.isAngry() || (e instanceof Mob m && m.getTarget() != null && (m.getTarget() == cat || m.getTarget() instanceof Player));
        if (e instanceof AbstractPiglin pg) return pg.getTarget() != null;
        if (e instanceof Mob m && (m.getTarget() == cat)) return true;
        return e instanceof Enemy || e.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
    }
}
