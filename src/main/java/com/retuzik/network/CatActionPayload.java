package com.retuzik.network;

import com.retuzik.RetuzikMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Клієнт → сервер: дія з меню, що не є дорученням — відкрити інвентар, запросити стан для екрана.
 * action: "inventory" | "status" | "talk"
 */
public record CatActionPayload(int entityId, String action) implements CustomPacketPayload {
    public static final Type<CatActionPayload> TYPE = new Type<>(RetuzikMod.id("action"));
    public static final StreamCodec<ByteBuf, CatActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CatActionPayload::entityId,
            ByteBufCodecs.stringUtf8(32), CatActionPayload::action,
            CatActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
