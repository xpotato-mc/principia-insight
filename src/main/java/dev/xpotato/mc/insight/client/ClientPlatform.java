package dev.xpotato.mc.insight.client;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.fml.ModList;

final class ClientPlatform {
    record Toggle(ModConfigSpec.BooleanValue value) {
        boolean get() { return value.get(); }
        void set(boolean enabled) { value.set(enabled); }
        void save() { value.save(); }
    }
    record Mode(ModConfigSpec.IntValue value) {
        int get() { return value.get(); }
        void set(int mode) { value.set(mode); }
        void save() { value.save(); }
    }
    static Toggle toggle(ModConfigSpec.BooleanValue value) { return new Toggle(value); }
    static Mode mode(ModConfigSpec.Builder config) { return new Mode(config.defineInRange("performanceHud",1,0,3)); }
    static boolean canSend(CustomPacketPayload.Type<?> type) {
        var connection=Minecraft.getInstance().getConnection();
        return connection!=null && connection.hasChannel(type);
    }
    static void send(CustomPacketPayload packet) { PacketDistributor.sendToServer(packet); }
    static String modName(String id) { return ModList.get().getModContainerById(id).map(m->m.getModInfo().getDisplayName()).orElse(id); }
    static boolean harvest(Minecraft mc,BlockState state,BlockPos pos) { return mc.player.hasCorrectToolForDrops(state,mc.level,pos); }
}
