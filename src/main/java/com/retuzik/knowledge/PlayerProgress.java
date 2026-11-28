package com.retuzik.knowledge;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;

/**
 * Етап проходження гравця за справжніми даними гри (п. 42): досягнення + що в інвентарі.
 *   0 — щойно почав, 1 — камінь і перші печери, 2 — залізо, 3 — алмази / перший Незер,
 *   4 — фортеці, бастіони, незерит, око Края, 5 — Край, 6 — дракон переможений.
 * Знання Ретузіка від цього НЕ зʼявляються — етап лише впливає на оцінку речей і репліки.
 */
public final class PlayerProgress {
    public static final String[] NAMES = {"самий початок", "камʼяна доба", "залізо", "алмази й Незер",
            "фортеці й незерит", "Край", "після дракона"};

    private PlayerProgress() {}

    public static int stage(ServerPlayer p) {
        int s = 0;
        if (done(p, "story/mine_stone") || hasTier(p, 1)) s = 1;
        if (done(p, "story/smelt_iron") || done(p, "story/iron_tools") || hasTier(p, 2)) s = 2;
        if (done(p, "story/mine_diamond") || done(p, "story/enter_the_nether") || hasTier(p, 3)) s = 3;
        if (done(p, "nether/find_fortress") || done(p, "nether/find_bastion") || done(p, "nether/obtain_ancient_debris")
                || done(p, "story/follow_ender_eye") || hasTier(p, 5)) s = 4;
        if (done(p, "story/enter_the_end")) s = 5;
        if (done(p, "end/kill_dragon")) s = 6;
        return s;
    }

    public static boolean done(ServerPlayer p, String path) {
        var server = p.getServer();
        if (server == null) return false;
        AdvancementHolder h = server.getAdvancements().get(ResourceLocation.withDefaultNamespace(path));
        return h != null && p.getAdvancements().getOrStartProgress(h).isDone();
    }

    private static boolean hasTier(ServerPlayer p, int tier) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.getItem() instanceof TieredItem ti && ItemValue.tierIndex(ti.getTier()) >= tier) return true;
        }
        return false;
    }
}
