package com.retuzik.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.HashMap;
import java.util.Map;

/** Бойовий досвід за видами: скільки разів перемагав. Впливає на страх і на впевненість. */
public final class CombatStats {
    private final Map<String, Integer> kills = new HashMap<>();
    public int fights;
    public int retreats;

    public int kills(EntityType<?> type) {
        return kills.getOrDefault(key(type), 0);
    }

    public int totalKills() {
        int n = 0;
        for (int v : kills.values()) n += v;
        return n;
    }

    public void addKill(EntityType<?> type) {
        kills.merge(key(type), 1, Integer::sum);
    }

    private static String key(EntityType<?> type) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return id.toString();
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        CompoundTag k = new CompoundTag();
        kills.forEach(k::putInt);
        t.put("kills", k);
        t.putInt("fights", fights);
        t.putInt("retreats", retreats);
        return t;
    }

    public void load(CompoundTag t) {
        kills.clear();
        CompoundTag k = t.getCompound("kills");
        for (String key : k.getAllKeys()) kills.put(key, k.getInt(key));
        fights = t.getInt("fights");
        retreats = t.getInt("retreats");
    }
}
