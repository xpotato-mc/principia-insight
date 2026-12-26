package dev.xpotato.mc.insight;

import dev.xpotato.mc.insight.search.TickWindow;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public record Performance(float tps, float mspt, float target) implements CustomPacketPayload {
    public static final Type<Performance> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"performance"));
    static final StreamCodec<FriendlyByteBuf,Performance> CODEC = StreamCodec.of((b,p) -> {
        b.writeFloat(p.tps);
        b.writeFloat(p.mspt);
        b.writeFloat(p.target);
    }, b -> new Performance(b.readFloat(),b.readFloat(),b.readFloat()));
    public Type<Performance> type() { return TYPE; }
    public static Consumer<Performance> receive = p -> {};

    static void register(ModConfigSpec.BooleanValue enabled) {
        var window = new TickWindow();
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> window.reset());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            var server = e.getServer();
            if (!enabled.get() || server.getPlayerCount()==0 || server.isPaused()) {
                window.reset();
                return;
            }
            float rate = window.tick(System.nanoTime());
            if (rate < 0) return;
            var sample = new Performance(rate,server.getAverageTickTimeNanos()/1_000_000f,
                    server.tickRateManager().tickrate());
            for (var player : server.getPlayerList().getPlayers())
                if (player.connection.hasChannel(TYPE)) PacketDistributor.sendToPlayer(player,sample);
        });
    }
}
