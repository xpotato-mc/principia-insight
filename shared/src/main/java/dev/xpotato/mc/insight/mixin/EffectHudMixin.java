package dev.xpotato.mc.insight.mixin;

import dev.xpotato.mc.insight.client.PerformanceHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class EffectHudMixin {
    @Unique private boolean insight$shifted;

    @Inject(method="renderEffects",at=@At("HEAD"))
    private void insight$beginEffects(GuiGraphics graphics,DeltaTracker delta,CallbackInfo ci) {
        int offset=PerformanceHud.effectOffset(graphics.guiWidth());
        insight$shifted=offset!=0;
        if (insight$shifted) {
            graphics.pose().pushPose();
            graphics.pose().translate(0,offset,0);
        }
    }

    @Inject(method="renderEffects",at=@At("RETURN"))
    private void insight$endEffects(GuiGraphics graphics,DeltaTracker delta,CallbackInfo ci) {
        if (insight$shifted) {
            graphics.pose().popPose();
            insight$shifted=false;
        }
    }
}
