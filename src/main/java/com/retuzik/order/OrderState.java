package com.retuzik.order;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Поточне доручення: що, від кого, з якого часу, до якого (і де стояти для «стій тут»). */
public final class OrderState {
    public Order order = Order.FREE;
    @Nullable
    public UUID issuer;
    public long since;
    public long until;
    @Nullable
    public BlockPos anchor;
    /** Скільки разів поспіль просили одне й те саме (для настирливості). */
    public int timesAsked;
    @Nullable
    public Order lastAsked;
    public long lastAskedAt;

    public void set(Order o, @Nullable UUID by, long now, @Nullable BlockPos anchor) {
        this.order = o;
        this.issuer = by;
        this.since = now;
        this.until = o.duration > 0 ? now + o.duration : Long.MAX_VALUE;
        this.anchor = anchor == null ? null : anchor.immutable();
    }

    public void clear() {
        this.order = Order.FREE;
        this.issuer = null;
        this.anchor = null;
        this.until = Long.MAX_VALUE;
    }

    public boolean is(Order o) {
        return this.order == o;
    }

    /** Чи закінчився час доручення. */
    public boolean expired(long now) {
        return this.order != Order.FREE && now > this.until;
    }

    public int noteAsked(Order o, long now) {
        if (o == this.lastAsked && now - this.lastAskedAt < 400) this.timesAsked++;
        else this.timesAsked = 0;
        this.lastAsked = o;
        this.lastAskedAt = now;
        return this.timesAsked;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("order", order.key());
        if (issuer != null) t.putUUID("issuer", issuer);
        t.putLong("since", since);
        t.putLong("until", until);
        if (anchor != null) t.putLong("anchor", anchor.asLong());
        return t;
    }

    public void load(CompoundTag t) {
        Order o = Order.byKey(t.getString("order"));
        this.order = o == null ? Order.FREE : o;
        this.issuer = t.hasUUID("issuer") ? t.getUUID("issuer") : null;
        this.since = t.getLong("since");
        this.until = t.contains("until") ? t.getLong("until") : Long.MAX_VALUE;
        this.anchor = t.contains("anchor") ? BlockPos.of(t.getLong("anchor")) : null;
    }
}
