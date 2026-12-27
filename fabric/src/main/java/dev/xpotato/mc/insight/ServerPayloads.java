package dev.xpotato.mc.insight;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.fabricmc.fabric.api.networking.v1.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.ArrayList;
import net.minecraft.server.level.ServerPlayer;

public class ServerPayloads {
    public static final ArrayList<Consumer<ClientReceiver>> receivers=new ArrayList<>();
    public interface ClientReceiver {
        <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type,Consumer<T> receiver);
    }
    <T extends CustomPacketPayload> ServerPayloads playToServer(CustomPacketPayload.Type<T> type,StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf,T> codec,ServerPlayNetworking.PlayPayloadHandler<T> handler) {
        PayloadTypeRegistry.playC2S().register(type,codec);
        ServerPlayNetworking.registerGlobalReceiver(type,handler);
        return this;
    }
    <T extends CustomPacketPayload> ServerPayloads playToClient(CustomPacketPayload.Type<T> type,StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Void> handler) {
        PayloadTypeRegistry.playS2C().register(type,codec);
        receivers.add(bus -> bus.register(type,value->handler.accept(value,null)));
        return this;
    }
}
