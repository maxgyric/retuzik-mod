package com.retuzik.knowledge;

import com.retuzik.dialogue.SpeechArgs;
import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Що робить гравець: Ретузік бачить кожен поставлений і зламаний блок поруч (у полі зору) і
 * складає з них «заняття» — будуєш, копаєш шахту, рубаєш ліс, садиш город, прикрашаєш, тягнеш
 * редстоун. Коментує початок, хід роботи й окремі помітні кроки (двері, вікна, дах, ліжко, сундук).
 * Говорить лише про те, що справді бачив: назви блоків — ті, що ти ставив.
 */
public final class PlayerWatch {
    public enum Kind { BUILD, LIGHT, DOOR, WINDOW, BED, STORAGE, WORKSHOP, CROP, DECOR, REDSTONE, ROOF,
        BREAK_STONE, BREAK_ORE, BREAK_WOOD, BREAK_DIRT, BREAK_CROP, BREAK_OTHER }

    public enum Doing { NONE, BUILDING, MINING, CHOPPING, FARMING, DIGGING, DECORATING, REDSTONE }

    private record Act(long t, BlockPos pos, Kind kind, Block block) {}

    private final RetuzikEntity cat;
    private final ArrayDeque<Act> acts = new ArrayDeque<>();
    private final Map<String, Long> said = new HashMap<>();
    private Doing doing = Doing.NONE;
    private long doingSince;
    private long lastProgress;
    @Nullable
    private BlockPos focus;

    public PlayerWatch(RetuzikEntity cat) {
        this.cat = cat;
    }

    public Doing doing() {
        return this.doing;
    }

    /** Де зараз «кипить робота» (для погляду й щоб підійти подивитися). */
    @Nullable
    public BlockPos focus() {
        return this.focus;
    }

    private long now() {
        return this.cat.level().getGameTime();
    }

    private boolean ready(String key, long gap) {
        long n = now();
        Long t = this.said.get(key);
        if (t != null && n - t < gap) return false;
        this.said.put(key, n);
        return true;
    }

    // ------------------------------------------------------------ події
    public void onPlaced(Player p, BlockState st, BlockPos pos) {
        Block b = st.getBlock();
        Kind k;
        if (b instanceof BedBlock) k = Kind.BED;
        else if (b instanceof DoorBlock || st.is(BlockTags.TRAPDOORS) || st.is(BlockTags.FENCE_GATES)) k = Kind.DOOR;
        else if (st.is(Tags.Blocks.GLASS_BLOCKS) || st.is(Tags.Blocks.GLASS_PANES)) k = Kind.WINDOW;
        else if (st.is(Tags.Blocks.CHESTS) || st.is(Tags.Blocks.BARRELS) || b == Blocks.ENDER_CHEST) k = Kind.STORAGE;
        else if (b == Blocks.CRAFTING_TABLE || b == Blocks.FURNACE || b == Blocks.SMOKER || b == Blocks.BLAST_FURNACE
                || b == Blocks.ANVIL || b == Blocks.ENCHANTING_TABLE || b == Blocks.BREWING_STAND || b == Blocks.STONECUTTER) k = Kind.WORKSHOP;
        else if (b instanceof CropBlock || b == Blocks.SUGAR_CANE || b == Blocks.MELON_STEM || b == Blocks.PUMPKIN_STEM
                || st.is(BlockTags.SAPLINGS)) k = Kind.CROP;
        else if (st.is(BlockTags.FLOWERS) || st.is(BlockTags.WOOL_CARPETS) || st.is(BlockTags.FLOWER_POTS)) k = Kind.DECOR;
        else if (b == Blocks.TORCH || b == Blocks.WALL_TORCH || b == Blocks.LANTERN || b == Blocks.GLOWSTONE
                || b == Blocks.SEA_LANTERN || b == Blocks.SOUL_TORCH || st.is(BlockTags.CANDLES)) k = Kind.LIGHT;
        else if (ContentClassifier.kind(b) == ContentKind.MECHANISM) k = Kind.REDSTONE;
        else k = Kind.BUILD;
        // дах: будівельний блок над головою гравця, поруч з іншими поставленими
        if (k == Kind.BUILD && pos.getY() >= p.getBlockY() + 2 && this.count(Kind.BUILD, 1200) >= 8) k = Kind.ROOF;
        this.add(new Act(now(), pos.immutable(), k, b));
        this.react(k, st);
        // дивиться, як ти будуєш, — і сам потроху вчиться
        this.cat.gainXp(com.retuzik.skill.Skill.BUILDING, 0.3f);
    }

    public void onBroken(Player p, BlockState st, BlockPos pos) {
        ContentKind ck = ContentClassifier.kind(st.getBlock());
        Kind k;
        if (ck == ContentKind.ORE) k = Kind.BREAK_ORE;
        else if (st.is(BlockTags.LOGS)) k = Kind.BREAK_WOOD;
        else if (st.getBlock() instanceof CropBlock) k = Kind.BREAK_CROP;
        else if (st.is(BlockTags.DIRT) || st.is(BlockTags.SAND) || st.is(Blocks.GRAVEL)) k = Kind.BREAK_DIRT;
        else if (st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.BASE_STONE_NETHER) || st.is(Tags.Blocks.STONES)) k = Kind.BREAK_STONE;
        else k = Kind.BREAK_OTHER;
        this.add(new Act(now(), pos.immutable(), k, st.getBlock()));
        if (k == Kind.BREAK_ORE && ready("ore:" + st.getBlock().getDescriptionId(), 6000)) {
            this.cat.speaker().say(Speaker.Priority.NORMAL, SpeechArgs.of("block", st.getBlock().getName()), "watch.ore");
        }
        if (k == Kind.BREAK_CROP && ready("harvest", 6000)) {
            this.cat.speaker().say(Speaker.Priority.NORMAL, "watch.harvest");
        }
    }

    private void add(Act a) {
        this.acts.addLast(a);
        while (this.acts.size() > 240) this.acts.removeFirst();
        this.focus = a.pos;
    }

    private int count(Kind k, long window) {
        long n = now();
        int c = 0;
        for (Act a : this.acts) if (a.kind == k && n - a.t <= window) c++;
        return c;
    }

    /** Окремі помітні кроки — коментує одразу (кожен — не частіше ніж раз на кілька хвилин). */
    private void react(Kind k, BlockState st) {
        SpeechArgs a = SpeechArgs.of("block", st.getBlock().getName());
        switch (k) {
            case DOOR -> {
                if (ready("door", 3600)) this.cat.speaker().say(Speaker.Priority.NORMAL, a, "watch.door");
            }
            case WINDOW -> {
                if (ready("window", 3600)) this.cat.speaker().say(Speaker.Priority.NORMAL, a, "watch.window");
            }
            case BED -> {
                if (ready("bed", 6000)) this.cat.speaker().say(Speaker.Priority.URGENT,
                        this.cat.catBed() == null ? "watch.bed.want_own" : null, "watch.bed");
            }
            case STORAGE -> {
                if (ready("chest", 3600)) this.cat.speaker().say(Speaker.Priority.NORMAL, a, "watch.chest");
            }
            case WORKSHOP -> {
                if (ready("ws:" + st.getBlock().getDescriptionId(), 6000)) this.cat.speaker().say(Speaker.Priority.NORMAL, a, "watch.workshop");
            }
            case LIGHT -> {
                if (ready("light", 3600)) this.cat.speaker().say(Speaker.Priority.CHATTER, a, "watch.light");
            }
            case ROOF -> {
                if (ready("roof", 6000)) this.cat.speaker().say(Speaker.Priority.NORMAL, "watch.roof");
            }
            case DECOR -> {
                if (ready("decor", 3600)) this.cat.speaker().say(Speaker.Priority.CHATTER, a, "watch.decor");
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------ раз на 2 с
    public void tick2s(@Nullable Player p) {
        long n = now();
        Iterator<Act> it = this.acts.iterator();
        while (it.hasNext()) if (n - it.next().t > 3600) it.remove();
        if (p == null) {
            this.doing = Doing.NONE;
            return;
        }
        EnumMap<Kind, Integer> c = new EnumMap<>(Kind.class);
        Map<Block, Integer> placed = new HashMap<>();
        for (Act a : this.acts) {
            if (n - a.t > 1800) continue;
            c.merge(a.kind, 1, Integer::sum);
            if (a.kind.ordinal() < Kind.BREAK_STONE.ordinal()) placed.merge(a.block, 1, Integer::sum);
        }
        int build = c.getOrDefault(Kind.BUILD, 0) + c.getOrDefault(Kind.DOOR, 0) + c.getOrDefault(Kind.WINDOW, 0)
                + c.getOrDefault(Kind.ROOF, 0) + c.getOrDefault(Kind.LIGHT, 0);
        int mine = c.getOrDefault(Kind.BREAK_STONE, 0) + c.getOrDefault(Kind.BREAK_ORE, 0);
        boolean underground = !p.level().canSeeSky(p.blockPosition().above());
        Doing now;
        if (build >= 6) now = Doing.BUILDING;
        else if (mine >= 8 && underground) now = Doing.MINING;
        else if (c.getOrDefault(Kind.BREAK_WOOD, 0) >= 4) now = Doing.CHOPPING;
        else if (c.getOrDefault(Kind.CROP, 0) + c.getOrDefault(Kind.BREAK_CROP, 0) >= 3) now = Doing.FARMING;
        else if (c.getOrDefault(Kind.REDSTONE, 0) >= 4) now = Doing.REDSTONE;
        else if (c.getOrDefault(Kind.DECOR, 0) >= 4) now = Doing.DECORATING;
        else if (c.getOrDefault(Kind.BREAK_DIRT, 0) + mine >= 12) now = Doing.DIGGING;
        else now = Doing.NONE;

        Block top = null;
        int topN = 0;
        for (var e : placed.entrySet()) {
            if (e.getValue() > topN) {
                topN = e.getValue();
                top = e.getKey();
            }
        }
        SpeechArgs args = new SpeechArgs().count(now == Doing.BUILDING ? build : now == Doing.MINING ? mine : Math.max(1, topN));
        if (top != null) args.with("block", top.getName());
        String key = "watch." + now.name().toLowerCase(java.util.Locale.ROOT);
        if (now != this.doing) {
            this.doing = now;
            this.doingSince = n;
            this.lastProgress = n;
            if (now != Doing.NONE && ready("start:" + now, 2400)) {
                boolean nearHome = this.cat.places().home() != null && this.focus != null
                        && this.cat.places().home().pos().distSqr(this.focus) < 24 * 24;
                this.cat.speaker().say(Speaker.Priority.NORMAL, args,
                        now == Doing.BUILDING && nearHome ? "watch.building.home" : null, key + ".start", key);
            }
        } else if (now != Doing.NONE && n - this.lastProgress > 1200 + this.cat.getRandom().nextInt(1200)) {
            this.lastProgress = n;
            this.cat.speaker().say(Speaker.Priority.CHATTER, args, key + ".progress", key);
        }
    }
}
