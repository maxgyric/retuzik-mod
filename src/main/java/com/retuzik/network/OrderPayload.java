package com.retuzik.network;

import com.retuzik.RetuzikMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Клієнт → сервер: гравець дав доручення в меню (order — ключ із order.Order). */
public record OrderPayload(int entityId, String order) implements CustomPacketPayload {
    public static final Type<OrderPayload> TYPE = new Type<>(RetuzikMod.id("order"));
    public static final StreamCodec<ByteBuf, OrderPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OrderPayload::entityId,
            ByteBufCodecs.stringUtf8(32), OrderPayload::order,
            OrderPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
