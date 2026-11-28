package com.retuzik.event;

import com.retuzik.dialogue.Speaker;
import com.retuzik.entity.RetuzikEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Коли гравець гине (п. 41 і побажання авторки): Ретузік помічає, що гравця не стало,
 *  - якщо є дім — за ~10 с іде додому (переноситься туди, навіть з іншого виміру) і чекає там;
 *  - якщо дому немає — після відродження гравця за ~30 с сам його знаходить.
 * Якщо гравець відродився не вдома, а далеко, кіт теж прийде до нього (~3 хв).
 * Щоб кіт міг «піти», навіть коли його ділянку світу вже вивантажено, ділянку на кілька
 * секунд примусово завантажуємо, переносимо кота й одразу відпускаємо.
 */
public final class LostPlayerTracker {
    private static final int GO_HOME_AFTER = 200;
    private static final int FIND_AFTER_RESPAWN = 600;
    private static final int FIND_FROM_HOME_AFTER = 3600;

    private enum Phase { WAIT_HOME, AT_HOME, WAIT_RESPAWN, FETCH }

    private static final class Lost {
        final UUID cat, player;
        ResourceKey<Level> dim;
        BlockPos pos;
        long since;
        long respawnedAt = -1;
        Phase phase;
        int loadTries;
        boolean forced;
        ChunkPos forcedChunk;
        ResourceKey<Level> forcedDim;

        Lost(UUID cat, UUID player, ResourceKey<Level> dim, BlockPos pos, long now, boolean hasHome) {
            this.cat = cat;
            this.player = player;
            this.dim = dim;
            this.pos = pos;
            this.since = now;
            this.phase = hasHome ? Phase.WAIT_HOME : Phase.WAIT_RESPAWN;
        }
    }

    private static final List<Lost> LOST = new ArrayList<>();

    private LostPlayerTracker() {}

    public static void onPlayerDied(ServerPlayer p, List<RetuzikEntity> cats) {
        long now = p.server.overworld().getGameTime();
        for (RetuzikEntity c : cats) {
            LOST.removeIf(l -> l.cat.equals(c.getUUID()));
            c.setLostPlayer(p.getUUID());
            LOST.add(new Lost(c.getUUID(), p.getUUID(), c.level().dimension(), c.blockPosition(), now, c.places().home() != null));
        }
    }

    /** Запамʼятати, де кіт був востаннє (для дзвіночка, коли його ділянку вивантажено). */
    public static void rememberCat(net.minecraft.world.entity.player.Player p, RetuzikEntity cat) {
        var root = p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        var cats = root.getCompound("RetuzikCats");
        var t = new net.minecraft.nbt.CompoundTag();
        t.putString("dim", cat.level().dimension().location().toString());
        t.putLong("pos", cat.blockPosition().asLong());
        cats.put(cat.getUUID().toString(), t);
        root.put("RetuzikCats", cats);
        p.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, root);
    }

    /** Дзвіночок, а кота не видно: підвантажити його місце й привести. @return скільки котів шукаємо */
    public static int fetchKnown(ServerPlayer p) {
        var cats = p.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).getCompound("RetuzikCats");
        long now = p.server.overworld().getGameTime();
        int n = 0;
        for (String key : cats.getAllKeys()) {
            var t = cats.getCompound(key);
            var rl = net.minecraft.resources.ResourceLocation.tryParse(t.getString("dim"));
            if (rl == null) continue;
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException e) {
                continue;
            }
            ResourceKey<Level> dim = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, rl);
            LOST.removeIf(l -> l.cat.equals(id));
            Lost l = new Lost(id, p.getUUID(), dim, BlockPos.of(t.getLong("pos")), now, false);
            l.phase = Phase.FETCH;
            LOST.add(l);
            n++;
        }
        return n;
    }

    public static void onRespawn(ServerPlayer p) {
        long now = p.server.overworld().getGameTime();
        for (Lost l : LOST) if (l.player.equals(p.getUUID())) l.respawnedAt = now;
    }

    public static void tick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (LOST.isEmpty()) return;
        long now = server.overworld().getGameTime();
        Iterator<Lost> it = LOST.iterator();
        while (it.hasNext()) {
            Lost l = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(l.player);
            if (now - l.since > 20 * 60 * 30) {   // через 30 хв забуваємо
                release(server, l);
                it.remove();
                continue;
            }
            boolean alive = player != null && player.isAlive();
            switch (l.phase) {
                case WAIT_HOME -> {
                    if (now - l.since < GO_HOME_AFTER) continue;
                    RetuzikEntity c = load(server, l);
                    if (c == null) {
                        if (l.loadTries > 200) { release(server, l); it.remove(); }
                        continue;
                    }
                    GlobalPos home = c.places().home();
                    if (home != null) {
                        move(c, server.getLevel(home.dimension()), Vec3.atBottomCenterOf(home.pos()).add(0, 0.1, 0));
                        RetuzikEntity moved = find(server, l.cat);
                        if (moved != null) moved.speaker().say(Speaker.Priority.URGENT, "player.lost.home");
                        l.dim = home.dimension();
                        l.pos = home.pos();
                    }
                    release(server, l);
                    l.phase = Phase.AT_HOME;
                }
                case AT_HOME -> {
                    // відродився вдома — зустрінуться самі; відродився деінде — кіт прийде через кілька хвилин
                    if (!alive || l.respawnedAt < 0) continue;
                    boolean near = player.level().dimension().equals(l.dim) && player.blockPosition().distSqr(l.pos) < 48 * 48;
                    if (near) {
                        it.remove();
                        continue;
                    }
                    if (now - l.respawnedAt > FIND_FROM_HOME_AFTER) l.phase = Phase.FETCH;
                }
                case WAIT_RESPAWN -> {
                    if (alive && l.respawnedAt >= 0 && now - l.respawnedAt > FIND_AFTER_RESPAWN) l.phase = Phase.FETCH;
                }
                case FETCH -> {
                    if (!alive) continue;
                    RetuzikEntity c = load(server, l);
                    if (c == null) {
                        if (l.loadTries > 200) { release(server, l); it.remove(); }
                        continue;
                    }
                    Vec3 to = player.position().add(player.getLookAngle().multiply(-1.5, 0, -1.5));
                    move(c, player.serverLevel(), to);
                    RetuzikEntity moved = find(server, l.cat);
                    if (moved != null) {
                        moved.speaker().say(Speaker.Priority.URGENT, "player.found");
                        moved.setLostPlayer(null);
                    }
                    release(server, l);
                    it.remove();
                }
            }
        }
    }

    /** Знайти кота; якщо його ділянка не завантажена — примусово завантажити й чекати. */
    private static RetuzikEntity load(MinecraftServer server, Lost l) {
        RetuzikEntity c = find(server, l.cat);
        if (c != null) {
            l.dim = c.level().dimension();
            l.pos = c.blockPosition();
            return c;
        }
        ServerLevel lvl = server.getLevel(l.dim);
        if (lvl == null) return null;
        if (!l.forced) {
            l.forcedChunk = new ChunkPos(l.pos);
            l.forcedDim = l.dim;
            lvl.setChunkForced(l.forcedChunk.x, l.forcedChunk.z, true);
            l.forced = true;
        }
        l.loadTries++;
        return null;
    }

    private static void release(MinecraftServer server, Lost l) {
        if (!l.forced) return;
        ServerLevel lvl = server.getLevel(l.forcedDim);
        if (lvl != null) lvl.setChunkForced(l.forcedChunk.x, l.forcedChunk.z, false);
        l.forced = false;
    }

    private static RetuzikEntity find(MinecraftServer server, UUID id) {
        for (ServerLevel lvl : server.getAllLevels()) {
            Entity e = lvl.getEntity(id);
            if (e instanceof RetuzikEntity c && c.isAlive()) return c;
        }
        return null;
    }

    private static void move(RetuzikEntity c, ServerLevel to, Vec3 pos) {
        if (to == null) return;
        c.brain().stopAll();
        if (c.level() == to) {
            c.teleportTo(pos.x, pos.y, pos.z);
        } else {
            c.changeDimension(new DimensionTransition(to, pos, Vec3.ZERO, c.getYRot(), 0f, DimensionTransition.DO_NOTHING));
        }
    }
}
