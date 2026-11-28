package com.retuzik.network;

import com.retuzik.entity.RetuzikEntity;
import com.retuzik.order.Order;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Реєстрація мережевих повідомлень і їх обробка на сервері. */
public final class RetuzikNetwork {
    private RetuzikNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(OrderPayload.TYPE, OrderPayload.CODEC, RetuzikNetwork::onOrder);
        r.playToServer(CatActionPayload.TYPE, CatActionPayload.CODEC, RetuzikNetwork::onAction);
        r.playToClient(StatusPayload.TYPE, StatusPayload.CODEC, (p, ctx) -> StatusCache.put(p.entityId(), p.data()));
    }

    private static RetuzikEntity cat(IPayloadContext ctx, int id) {
        if (!(ctx.player() instanceof ServerPlayer sp)) return null;
        if (!(sp.level().getEntity(id) instanceof RetuzikEntity cat)) return null;
        if (!cat.isAlive() || cat.distanceToSqr(sp) > 24 * 24) return null; // лише поруч
        return cat;
    }

    private static void onOrder(OrderPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            RetuzikEntity cat = cat(ctx, p.entityId());
            Order order = Order.byKey(p.order());
            if (cat == null || order == null) return;
            cat.receiveOrder((ServerPlayer) ctx.player(), order);
            sendStatus((ServerPlayer) ctx.player(), cat);
        });
    }

    private static void onAction(CatActionPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            RetuzikEntity cat = cat(ctx, p.entityId());
            if (cat == null) return;
            ServerPlayer sp = (ServerPlayer) ctx.player();
            switch (p.action()) {
                case "inventory" -> cat.openInventoryFor(sp);
                case "status" -> sendStatus(sp, cat);
                case "plans" -> cat.tellPlans(sp);
                case "apologize" -> cat.apologize(sp);
                case "talk" -> {
                    cat.onTalkedTo(sp);
                    sendStatus(sp, cat);
                }
                case "sort" -> {
                    cat.inventory().sort();
                    sendStatus(sp, cat);
                }
                default -> {
                    // «set:ключ:значення» — налаштування поведінки цього кота
                    if (p.action().startsWith("set:")) {
                        String[] parts = p.action().split(":", 3);
                        if (parts.length == 3) cat.settings().apply(parts[1], parts[2]);
                        sendStatus(sp, cat);
                    }
                }
            }
        });
    }

    public static void sendStatus(ServerPlayer to, RetuzikEntity cat) {
        PacketDistributor.sendToPlayer(to, new StatusPayload(cat.getId(), cat.buildStatus(to)));
    }
}
