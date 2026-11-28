package com.retuzik.knowledge;

import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import com.retuzik.memory.MemoryEvent;
import com.retuzik.mind.Emotion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Боси (п. 39 ТЗ): дракон Края, візер, а також древній страж, вартовий і набіги.
 * Стадії: побачив уперше / знову (уже перемагали) → бій (кристали, низький політ) → перемога.
 * Поведінку під час бою (тримати дистанцію, тікати від подиху) дає заняття BossEvadeActivity,
 * воно бере ціль звідси.
 */
public final class BossTracker {
    private final RetuzikEntity cat;
    @Nullable
    public LivingEntity boss;
    private int crystals = -1;
    private long fightLinesAt;
    private boolean raidSeen;

    public BossTracker(RetuzikEntity cat) {
        this.cat = cat;
    }

    public void tick2s(ServerLevel level) {
        LivingEntity found = null;
        AABB box = this.cat.getBoundingBox().inflate(level.dimension().equals(net.minecraft.world.level.Level.END) ? 160 : 48);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                x -> x.isAlive() && (x instanceof EnderDragon || x instanceof WitherBoss || x instanceof ElderGuardian || x instanceof Warden))) {
            if (found == null || this.cat.distanceToSqr(e) < this.cat.distanceToSqr(found)) found = e;
        }
        if (found != null && found != this.boss) this.onBossSeen(found);
        this.boss = found;
        if (found instanceof EnderDragon) this.tickDragonFight(level);
        else this.crystals = -1;
        if (found != null && level.getGameTime() - this.fightLinesAt > 900 && this.cat.distanceTo(found) < 40) {
            this.fightLinesAt = level.getGameTime();
            this.cat.speaker().say(Speaker.Priority.NORMAL, "boss." + bossKey(found) + ".fight", "boss.fight");
        }
        Raid raid = level.getRaidAt(this.cat.blockPosition());
        if (raid != null && !this.raidSeen) {
            this.raidSeen = true;
            this.cat.memory().record(MemoryEvent.RAID, "", level.getGameTime(), true);
            this.cat.mind().onScaryEvent(0.5f);
            this.cat.speaker().say(Speaker.Priority.URGENT, "raid.start");
        } else if (raid == null && this.raidSeen) {
            this.raidSeen = false;
            this.cat.speaker().say(Speaker.Priority.NORMAL, "raid.end");
        }
    }

    public static String bossKey(LivingEntity e) {
        if (e instanceof EnderDragon) return "dragon";
        if (e instanceof WitherBoss) return "wither";
        if (e instanceof ElderGuardian) return "elder_guardian";
        if (e instanceof Warden) return "warden";
        return "boss";
    }

    private void onBossSeen(LivingEntity e) {
        String k = bossKey(e);
        long now = this.cat.level().getGameTime();
        boolean defeatedBefore = this.cat.memory().hasFirst(MemoryEvent.BOSS_DEFEATED, k);
        boolean first = this.cat.memory().record(MemoryEvent.MET_BOSS, k, now, true);
        this.cat.knowledge().touch("boss:" + k, Knowledge.Contact.SAW, this.cat.learning());
        this.cat.mind().onScaryEvent(defeatedBefore ? 0.3f : 0.8f);
        this.cat.speaker().say(Speaker.Priority.URGENT,
                defeatedBefore ? "boss." + k + ".again" : null,
                first ? "boss." + k + ".first" : "boss." + k + ".seen",
                "boss.seen");
    }

    private void tickDragonFight(ServerLevel level) {
        int n = level.getEntitiesOfClass(EndCrystal.class, new AABB(-80, 0, -80, 80, 200, 80)).size();
        if (this.crystals >= 0 && n < this.crystals) {
            this.cat.speaker().say(Speaker.Priority.NORMAL, n == 0 ? "boss.dragon.last_crystal" : "boss.dragon.crystal");
            this.cat.mind().emotions.add(Emotion.JOY, 0.15f);
        }
        this.crystals = n;
    }

    /** Подія: бос загинув неподалік. */
    public void onBossDied(LivingEntity e) {
        String k = bossKey(e);
        long now = this.cat.level().getGameTime();
        boolean first = this.cat.memory().record(MemoryEvent.BOSS_DEFEATED, k, now, true);
        this.cat.knowledge().raise("boss:" + k, KnowledgeLevel.PURPOSE);
        this.cat.mind().emotions.add(Emotion.JOY, 0.8f);
        this.cat.mind().emotions.add(Emotion.SURPRISE, 0.4f);
        this.cat.mind().emotions.set(Emotion.FEAR, 0f);
        this.cat.speaker().say(Speaker.Priority.URGENT, first ? "boss." + k + ".victory" : "boss." + k + ".victory_again",
                "boss." + k + ".victory", "boss.victory");
        if (this.boss == e) this.boss = null;
    }
}
