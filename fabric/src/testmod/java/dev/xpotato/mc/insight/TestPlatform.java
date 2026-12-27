package dev.xpotato.mc.insight;
import net.minecraft.server.level.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.entity.FakePlayer;

final class TestPlatform {
    static ServerPlayer player(ServerLevel level,GameProfile profile,boolean creative) {
        var p=FakePlayer.get(level,profile);
        p.gameMode.changeGameModeForPlayer(creative?net.minecraft.world.level.GameType.CREATIVE:net.minecraft.world.level.GameType.SURVIVAL);
        return p;
    }
    static void tick(ServerPlayer player) { ServerPlatform.game.tick(player); }
    static void place(ServerLevel level,BlockPos pos,ServerPlayer player) {
        level.setBlockAndUpdate(pos,net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
        ServerPlatform.placed(level,pos);
    }
    static int mods() { return net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().size(); }
}
