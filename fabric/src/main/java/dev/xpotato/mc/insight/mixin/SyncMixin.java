package dev.xpotato.mc.insight.mixin;

import dev.xpotato.mc.insight.client.PrincipiaClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class SyncMixin {
    @Inject(method="handleUpdateRecipes",at=@At("RETURN"))
    private void insight$recipes(CallbackInfo ci) { PrincipiaClient.recipesUpdated(); }

    @Inject(method="handleRespawn",at=@At("RETURN"))
    private void insight$respawn(CallbackInfo ci) { PrincipiaClient.resetWorld(); }
}
