package com.retuzik.navigation;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/**
 * Памʼять «складних місць»: де Ретузік застрягав. Пошук шляху додає до таких клітинок штраф,
 * тож наступного разу він охоче обирає інший маршрут. Записи поступово «забуваються»,
 * кількість обмежена, щоб памʼять не росла безкінечно.
 */
public final class NavigationMemory {
    private static final int MAX_SPOTS = 256;
    private static final int MAX_WEIGHT = 10;

    private final Long2IntOpenHashMap hardSpots = new Long2IntOpenHashMap();
    private int stuckEvents;
    private int teleports;
    private long lastDecayTick;

    public void markHard(BlockPos pos) {
        long key = pos.asLong();
        hardSpots.put(key, Math.min(MAX_WEIGHT, hardSpots.get(key) + 3));
        stuckEvents++;
        if (hardSpots.size() > MAX_SPOTS) {
            // викидаємо найлегший запис
            long weakest = 0;
            int min = Integer.MAX_VALUE;
            for (Long2IntMap.Entry e : hardSpots.long2IntEntrySet()) {
                if (e.getIntValue() < min) {
                    min = e.getIntValue();
                    weakest = e.getLongKey();
                }
            }
            hardSpots.remove(weakest);
        }
    }

    /** Додатковий штраф для вузла пошуку шляху (0 — звичайне місце). */
    public float malusAt(int x, int y, int z) {
        if (hardSpots.isEmpty()) return 0f;
        int w = hardSpots.get(BlockPos.asLong(x, y, z));
        return w * 0.8f;
    }

    public void noteTeleport() {
        teleports++;
    }

    /** Раз на ~5 хвилин зменшує вагу всіх записів, щоб старі проблеми забувались. */
    public void decay(long gameTime) {
        if (gameTime - lastDecayTick < 6000) return;
        lastDecayTick = gameTime;
        hardSpots.long2IntEntrySet().removeIf(e -> {
            int v = e.getIntValue() - 1;
            if (v <= 0) return true;
            e.setValue(v);
            return false;
        });
    }

    public int hardSpotCount() {
        return hardSpots.size();
    }

    public int stuckEvents() {
        return stuckEvents;
    }

    public int teleports() {
        return teleports;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        long[] keys = new long[hardSpots.size()];
        int[] weights = new int[hardSpots.size()];
        int i = 0;
        for (Long2IntMap.Entry e : hardSpots.long2IntEntrySet()) {
            keys[i] = e.getLongKey();
            weights[i] = e.getIntValue();
            i++;
        }
        tag.putLongArray("Spots", keys);
        tag.putIntArray("Weights", weights);
        tag.putInt("Stuck", stuckEvents);
        tag.putInt("Teleports", teleports);
        return tag;
    }

    public void load(CompoundTag tag) {
        hardSpots.clear();
        long[] keys = tag.getLongArray("Spots");
        int[] weights = tag.getIntArray("Weights");
        for (int i = 0; i < Math.min(keys.length, weights.length) && i < MAX_SPOTS; i++) {
            hardSpots.put(keys[i], Math.max(1, Math.min(MAX_WEIGHT, weights[i])));
        }
        stuckEvents = tag.getInt("Stuck");
        teleports = tag.getInt("Teleports");
    }
}
