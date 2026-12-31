package dev.xpotato.mc.insight.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.xpotato.mc.insight.client.FieldTools;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class BridgeUseMixin {
    // Keep the global crosshair intact. Vanilla handles timing, events, inventory and swing.
    @ModifyExpressionValue(method="startUseItem", at=@At(value="FIELD",
            target="Lnet/minecraft/client/Minecraft;hitResult:Lnet/minecraft/world/phys/HitResult;"))
    private HitResult insight$useTarget(HitResult original) {
        return FieldTools.useTarget(original);
    }
}
