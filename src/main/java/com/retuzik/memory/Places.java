package com.retuzik.memory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

/**
 * Памʼять про місця (п. 7 ТЗ): дім, ліжка, сундуки, верстаки, печі, портали, небезпечні місця,
 * де знаходив руду, де відпочивав. На кожен тип — не більше CAP точок (найстаріші витісняються).
 */
public final class Places {
    public enum Kind {
        HOME, BED, CHEST, CRAFTING_TABLE, FURNACE, PORTAL, DANGER, ORE, REST, INTERESTING, CAT_BED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final int CAP = 16;
    private final EnumMap<Kind, List<GlobalPos>> places = new EnumMap<>(Kind.class);

    public void remember(Kind kind, ResourceKey<Level> dim, BlockPos pos) {
        List<GlobalPos> l = places.computeIfAbsent(kind, k -> new ArrayList<>());
        GlobalPos gp = GlobalPos.of(dim, pos.immutable());
        l.removeIf(g -> g.dimension().equals(dim) && g.pos().distManhattan(pos) <= 1);
        l.add(0, gp);
        if (kind == Kind.HOME) {
            while (l.size() > 1) l.remove(l.size() - 1);
        }
        while (l.size() > CAP) l.remove(l.size() - 1);
    }

    public void forget(Kind kind, ResourceKey<Level> dim, BlockPos pos) {
        List<GlobalPos> l = places.get(kind);
        if (l != null) l.removeIf(g -> g.dimension().equals(dim) && g.pos().equals(pos));
    }

    public void clear(Kind kind) {
        places.remove(kind);
    }

    public List<GlobalPos> all(Kind kind) {
        return places.getOrDefault(kind, List.of());
    }

    @Nullable
    public GlobalPos home() {
        List<GlobalPos> l = places.get(Kind.HOME);
        return l == null || l.isEmpty() ? null : l.get(0);
    }

    /** Найближче відоме місце цього типу в тому ж вимірі. */
    @Nullable
    public BlockPos nearest(Kind kind, ResourceKey<Level> dim, BlockPos from, double maxDist) {
        BlockPos best = null;
        double bd = maxDist * maxDist;
        for (GlobalPos g : all(kind)) {
            if (!g.dimension().equals(dim)) continue;
            double d = g.pos().distSqr(from);
            if (d < bd) {
                bd = d;
                best = g.pos();
            }
        }
        return best;
    }

    public boolean isNear(Kind kind, ResourceKey<Level> dim, BlockPos pos, double radius) {
        return nearest(kind, dim, pos, radius) != null;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (var e : places.entrySet()) {
            ListTag l = new ListTag();
            for (GlobalPos g : e.getValue()) {
                CompoundTag p = new CompoundTag();
                p.putString("dim", g.dimension().location().toString());
                p.putLong("pos", g.pos().asLong());
                l.add(p);
            }
            t.put(e.getKey().key(), l);
        }
        return t;
    }

    public void load(CompoundTag t) {
        places.clear();
        for (Kind k : Kind.values()) {
            if (!t.contains(k.key())) continue;
            ListTag l = t.getList(k.key(), Tag.TAG_COMPOUND);
            List<GlobalPos> out = new ArrayList<>();
            for (int i = 0; i < l.size() && i < CAP; i++) {
                CompoundTag p = l.getCompound(i);
                ResourceLocation rl = ResourceLocation.tryParse(p.getString("dim"));
                if (rl == null) continue;
                out.add(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, rl), BlockPos.of(p.getLong("pos"))));
            }
            places.put(k, out);
        }
    }
}
