package dev.xpotato.mc.insight.mixin;
import dev.xpotato.mc.insight.ServerPlatform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;

@Mixin(ServerPlayerGameMode.class)
abstract class MiningMixin {
    @Shadow @Final protected ServerPlayer player;
    @Inject(method="handleBlockBreakAction",at=@At("HEAD"))
    private void insight$attack(BlockPos pos,Action action,Direction face,int height,int sequence,CallbackInfo ci) {
        if(action==Action.START_DESTROY_BLOCK || action==Action.ABORT_DESTROY_BLOCK)
            ServerPlatform.attack(player,pos,action==Action.ABORT_DESTROY_BLOCK);
    }
}
