package dev.xpotato.mc.insight;

import dev.xpotato.mc.insight.search.TickWindow;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record Performance(float tps, float mspt, float target) implements CustomPacketPayload {
    public static final Type<Performance> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"performance"));
    static final StreamCodec<FriendlyByteBuf,Performance> CODEC = StreamCodec.of((b,p) -> {
        b.writeFloat(p.tps);
        b.writeFloat(p.mspt);
        b.writeFloat(p.target);
    }, b -> new Performance(b.readFloat(),b.readFloat(),b.readFloat()));
    public Type<Performance> type() { return TYPE; }
    public static Consumer<Performance> receive = p -> {};

    static void register(java.util.function.Supplier<Boolean> enabled) {
        var window = new TickWindow();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server->window.reset());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!enabled.get() || server.getPlayerCount()==0 || server.isPaused()) {
                window.reset();
                return;
            }
            float rate = window.tick(System.nanoTime());
            if (rate < 0) return;
            var sample = new Performance(rate,server.getAverageTickTimeNanos()/1_000_000f,
                    server.tickRateManager().tickrate());
            for (var player : server.getPlayerList().getPlayers())
                if (ServerPlatform.canSend(player,TYPE)) ServerPlatform.send(player,sample);
        });
    }
}
