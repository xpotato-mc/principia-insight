package dev.xpotato.mc.insight;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;
final class TestPlatform {
    static net.minecraft.server.level.ServerPlayer player(net.minecraft.server.level.ServerLevel level,GameProfile profile,boolean creative) {
        return new FakePlayer(level,profile) {
            @Override public boolean isCreative() { return creative; }
        };
    }
    static void tick(net.minecraft.server.level.ServerPlayer p) { NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(p)); }
    static void place(net.minecraft.server.level.ServerLevel level,BlockPos pos,net.minecraft.server.level.ServerPlayer p) {
        var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(),level,pos);
        level.setBlockAndUpdate(pos,Blocks.OAK_LOG.defaultBlockState());
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(
                snapshot,Blocks.DIRT.defaultBlockState(),p));
    }
    static int mods() { return net.neoforged.fml.ModList.get().getMods().size(); }
}
