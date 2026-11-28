package com.retuzik.network;

import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;

/** Клієнт: останній отриманий стан кожного Ретузіка (екрани читають звідси). Без клієнтських класів. */
public final class StatusCache {
    private static final Map<Integer, CompoundTag> DATA = new HashMap<>();
    private static final Map<Integer, Long> RECEIVED = new HashMap<>();

    private StatusCache() {}

    public static synchronized void put(int id, CompoundTag tag) {
        DATA.put(id, tag);
        RECEIVED.put(id, System.currentTimeMillis());
    }

    public static synchronized CompoundTag get(int id) {
        return DATA.getOrDefault(id, new CompoundTag());
    }

    public static synchronized long age(int id) {
        Long t = RECEIVED.get(id);
        return t == null ? Long.MAX_VALUE : System.currentTimeMillis() - t;
    }
}
