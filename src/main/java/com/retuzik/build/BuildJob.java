package com.retuzik.build;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Що й де будувати. Креслення прості, «котячі»:
 *  WALL    — стіна 7×3 перед тобою (з будь-яким рівнем навички);
 *  HUT     — навіс над його ліжком: кільце стін 3×3 заввишки 2 з входом і дах (Будівництво 2);
 *  SHELTER — хатинка 5×5 заввишки 3 з дверним прорізом до тебе й пласким дахом (Будівництво 3).
 * Будує знизу вгору; там, де вже щось тверде стоїть, не ставить.
 */
public final class BuildJob {
    public enum Kind {
        WALL(0), HUT(2), SHELTER(3);

        public final int minLevel;

        Kind(int minLevel) {
            this.minLevel = minLevel;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public final Kind kind;
    public final BlockPos anchor;
    public final Direction facing;
    /** Бракувало блоків — пішов добувати; коли назбирає, повернеться до будови. */
    public boolean gatheringMaterials;

    public BuildJob(Kind kind, BlockPos anchor, Direction facing) {
        this.kind = kind;
        this.anchor = anchor.immutable();
        this.facing = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
    }

    /** Усі позиції креслення (знизу вгору). */
    public List<BlockPos> positions() {
        List<BlockPos> out = new ArrayList<>();
        Direction f = this.facing, r = f.getClockWise();
        switch (this.kind) {
            case WALL -> {
                BlockPos c = this.anchor.relative(f, 3);
                for (int y = 0; y < 3; y++) for (int i = -3; i <= 3; i++) out.add(c.relative(r, i).above(y));
            }
            case HUT -> {
                // anchor — ліжко; вхід з боку facing
                for (int y = 0; y < 2; y++) {
                    for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
                        if (i == 0 && k == 0) continue;
                        if (k == 1 && i == 0) continue; // вхід
                        out.add(this.anchor.relative(r, i).relative(f, k).above(y));
                    }
                }
                for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) out.add(this.anchor.relative(r, i).relative(f, k).above(2));
            }
            case SHELTER -> {
                // anchor — де ти стояла; хатинка перед тобою, вхід дивиться на тебе
                BlockPos c = this.anchor.relative(f, 4);
                for (int y = 0; y < 3; y++) {
                    for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++) {
                        if (Math.abs(i) != 2 && Math.abs(k) != 2) continue;
                        if (k == -2 && i == 0 && y < 2) continue; // дверний проріз
                        out.add(c.relative(r, i).relative(f, k).above(y));
                    }
                }
                for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++) out.add(c.relative(r, i).relative(f, k).above(3));
            }
        }
        return out;
    }

    /** Що ще лишилося поставити. */
    public List<BlockPos> remaining(Level level) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : this.positions()) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.canBeReplaced()) out.add(p);
        }
        out.sort(Comparator.comparingInt(BlockPos::getY));
        return out;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("kind", this.kind.key());
        t.putLong("anchor", this.anchor.asLong());
        t.putString("facing", this.facing.getName());
        t.putBoolean("gathering", this.gatheringMaterials);
        return t;
    }

    @Nullable
    public static BuildJob load(CompoundTag t) {
        if (!t.contains("kind")) return null;
        try {
            Kind k = Kind.valueOf(t.getString("kind").toUpperCase(Locale.ROOT));
            Direction d = Direction.byName(t.getString("facing"));
            BuildJob j = new BuildJob(k, BlockPos.of(t.getLong("anchor")), d == null ? Direction.NORTH : d);
            j.gatheringMaterials = t.getBoolean("gathering");
            return j;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
