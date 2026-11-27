package com.retuzik.mind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/**
 * Стосунки з конкретним гравцем.
 *  trust      — довіра: охочіше виконує прохання, менше боїться поруч;
 *  attachment — привʼязаність: росте ПОВІЛЬНО з часом поруч і від турботи; від неї залежить,
 *               як часто він шукає гравця, як радіє йому, чи показує «милоту».
 */
public final class Relationship {
    public float trust = 0.30f;
    public float attachment = 0.05f;
    public long ticksTogether;
    public int timesFed;
    public int timesPetted;
    public int timesHurtByPlayer;
    public long lastSeenGameTime;

    public void addTrust(float v) {
        trust = Mth.clamp(trust + v, 0f, 1f);
    }

    public void addAttachment(float v) {
        attachment = Mth.clamp(attachment + v, 0f, 1f);
    }

    /** Час поруч поволі зближує: ~+0.08 привʼязаності за ігрову добу разом. */
    public void tickTogether(int ticks) {
        ticksTogether += ticks;
        addAttachment(ticks * 3.5e-6f * (1f - attachment * 0.5f));
        addTrust(ticks * 2.0e-6f);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putFloat("trust", trust);
        t.putFloat("attachment", attachment);
        t.putLong("together", ticksTogether);
        t.putInt("fed", timesFed);
        t.putInt("petted", timesPetted);
        t.putInt("hurt", timesHurtByPlayer);
        t.putLong("lastSeen", lastSeenGameTime);
        return t;
    }

    public static Relationship load(CompoundTag t) {
        Relationship r = new Relationship();
        r.trust = t.getFloat("trust");
        r.attachment = t.getFloat("attachment");
        r.ticksTogether = t.getLong("together");
        r.timesFed = t.getInt("fed");
        r.timesPetted = t.getInt("petted");
        r.timesHurtByPlayer = t.getInt("hurt");
        r.lastSeenGameTime = t.getLong("lastSeen");
        return r;
    }
}
