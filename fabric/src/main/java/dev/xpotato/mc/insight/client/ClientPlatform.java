package dev.xpotato.mc.insight.client;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import dev.xpotato.mc.insight.Options;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

final class ClientPlatform {
    record Toggle(Options.Value<Boolean> value) {
        boolean get() { return value.get(); }
        void set(boolean enabled) { value.set(enabled); }
        void save() { value.save(); }
    }
    record Mode(Options.Value<Integer> value) {
        int get() { return value.get(); }
        void set(int mode) { value.set(mode); }
        void save() { value.save(); }
    }
    static Toggle toggle(Options.Value<Boolean> value) { return new Toggle(value); }
    static Mode mode(Options config) { return new Mode(config.defineInRange("performanceHud",1,0,3)); }
    static boolean canSend(CustomPacketPayload.Type<?> type) { return ClientPlayNetworking.canSend(type); }
    static void send(CustomPacketPayload packet) { ClientPlayNetworking.send(packet); }
    static String modName(String id) { return FabricLoader.getInstance().getModContainer(id).map(m->m.getMetadata().getName()).orElse(id); }
    static boolean harvest(Minecraft mc,BlockState state,BlockPos pos) { return mc.player.hasCorrectToolForDrops(state); }
}
