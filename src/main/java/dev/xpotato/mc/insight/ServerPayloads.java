package dev.xpotato.mc.insight;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

record ServerPayloads(PayloadRegistrar registrar) {
    <T extends CustomPacketPayload> ServerPayloads playToServer(CustomPacketPayload.Type<T> type,StreamCodec<FriendlyByteBuf,T> codec,IPayloadHandler<T> handler) {
        registrar.playToServer(type,codec,handler);
        return this;
    }
    <T extends CustomPacketPayload> ServerPayloads playToClient(CustomPacketPayload.Type<T> type,StreamCodec<FriendlyByteBuf,T> codec,IPayloadHandler<T> handler) {
        registrar.playToClient(type,codec,handler);
        return this;
    }
}
