package dev.xpotato.mc.insight.mixin;
import dev.xpotato.mc.insight.client.PrincipiaClient;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class)
abstract class DragMixin {
    @Inject(method="mouseDragged",at=@At("HEAD"),cancellable=true)
    private void insight$drag(double x,double y,int button,double dx,double dy,CallbackInfoReturnable<Boolean> cir) {
        if(!PrincipiaClient.allowDrag((net.minecraft.client.gui.screens.Screen)(Object)this,x,y,button)) cir.setReturnValue(true);
    }
}
