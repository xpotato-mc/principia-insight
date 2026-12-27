package dev.xpotato.mc.insight.mixin;
import dev.xpotato.mc.insight.client.PrincipiaClient;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(net.minecraft.client.renderer.GameRenderer.class)
abstract class ZoomMixin {
    @Inject(method="getFov",at=@At("RETURN"))
    private void insight$zoom(net.minecraft.client.Camera camera,float partial,boolean configured,CallbackInfoReturnable<Double> cir) {
        if(configured) PrincipiaClient.zoom(cir.getReturnValue());
    }
}
