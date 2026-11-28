package com.retuzik.network;

import com.retuzik.RetuzikMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер → клієнт: знімок стану Ретузіка для екранів (потреби, настрій, навички, знання, журнал). */
public record StatusPayload(int entityId, CompoundTag data) implements CustomPacketPayload {
    public static final Type<StatusPayload> TYPE = new Type<>(RetuzikMod.id("status"));
    public static final StreamCodec<ByteBuf, StatusPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StatusPayload::entityId,
            ByteBufCodecs.COMPOUND_TAG, StatusPayload::data,
            StatusPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
