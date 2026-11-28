package com.retuzik.home;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import org.jetbrains.annotations.Nullable;

/**
 * Оцінка «чи це дім» (п. 14 ТЗ): обходить блоки довкола точки й складає бали з вагами:
 * ліжко — найважливіше, далі двері, сундуки, верстак, піч; світло; стеля над головою;
 * стіни довкола; і ще — чи світло всередині (безпечно).
 * Обхід обмежений радіусом і робиться рідко (раз на десятки секунд), тож FPS не страждає.
 */
public final class HomeEvaluator {
    public static final float HOME_THRESHOLD = 16f;

    public static final class Report {
        public float score;
        public int beds, doors, chests, tables, furnaces, lights;
        public int roofed, samples, walls;
        public boolean litInside;
        @Nullable
        public BlockPos bed;
        @Nullable
        public BlockPos chest;
        public int roomSize;

        public boolean isHome() {
            return score >= HOME_THRESHOLD && (beds > 0 || (chests > 0 && roofed * 2 >= samples));
        }

        /** Найпомітніша риса — про що Ретузік скаже в першу чергу. */
        public String trait() {
            if (beds == 0) return "no_bed";
            if (!litInside || lights == 0) return "dark";
            if (roofed * 2 < samples) return "no_roof";
            if (roomSize < 25) return "small";
            if (roomSize > 150) return "big";
            if (chests >= 3) return "chests";
            if (score > 32) return "cozy";
            return "ok";
        }
    }

    private HomeEvaluator() {}

    public static Report evaluate(Level level, BlockPos center) {
        Report r = new Report();
        int rad = 6;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                for (int dy = -2; dy <= 4; dy++) {
                    m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState s = level.getBlockState(m);
                    if (s.isAir()) continue;
                    if (s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD) {
                        r.beds++;
                        if (r.bed == null || m.distSqr(center) < r.bed.distSqr(center)) r.bed = m.immutable();
                    } else if (s.getBlock() instanceof DoorBlock) {
                        r.doors++;
                    } else if (s.getBlock() instanceof ChestBlock || s.getBlock() instanceof BarrelBlock) {
                        r.chests++;
                        if (r.chest == null) r.chest = m.immutable();
                    } else if (s.getBlock() instanceof CraftingTableBlock) {
                        r.tables++;
                    } else if (s.getBlock() instanceof AbstractFurnaceBlock) {
                        r.furnaces++;
                    } else if (s.getLightEmission() >= 10) {
                        r.lights++;
                    }
                }
            }
        }
        // стеля: дивимося вгору з кількох точок (до 8 блоків), чи є над головою твердий блок
        for (int dx = -2; dx <= 2; dx += 2) {
            for (int dz = -2; dz <= 2; dz += 2) {
                r.samples++;
                for (int dy = 1; dy <= 8; dy++) {
                    m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState s = level.getBlockState(m);
                    if (s.isSolidRender(level, m) || s.is(BlockTags.SLABS) || s.is(BlockTags.STAIRS)) {
                        r.roofed++;
                        break;
                    }
                }
            }
        }
        // стіни й розмір кімнати: промені в 8 напрямках на висоті очей
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        int reach = 0;
        for (int[] d : dirs) {
            for (int k = 1; k <= 10; k++) {
                m.set(center.getX() + d[0] * k, center.getY() + 1, center.getZ() + d[1] * k);
                if (level.getBlockState(m).isSolidRender(level, m)) {
                    r.walls++;
                    reach += k;
                    break;
                }
                if (k == 10) reach += 10;
            }
        }
        float avg = reach / 8f;
        r.roomSize = (int) (avg * avg * 3.1f);
        r.litInside = level.getBrightness(LightLayer.BLOCK, center.above()) >= 8;

        r.score = Math.min(r.beds, 2) * 10 + Math.min(r.doors, 2) * 3 + Math.min(r.chests, 4) * 2.5f
                + Math.min(r.tables, 1) * 3 + Math.min(r.furnaces, 2) * 2.5f + Math.min(r.lights, 6) * 0.6f
                + r.roofed * 1.2f + r.walls * 0.9f + (r.litInside ? 2 : 0);
        return r;
    }

    public static String blockName(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }
}
