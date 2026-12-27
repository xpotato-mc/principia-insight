package dev.xpotato.mc.insight.mixin;
import dev.xpotato.mc.insight.ServerPlatform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.InteractionResult;

@Mixin(BlockItem.class)
abstract class PlacementMixin {
    @Inject(method="place",at=@At("RETURN"))
    private void insight$placed(BlockPlaceContext context,CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue().consumesAction() && context.getPlayer()!=null
                && context.getLevel() instanceof ServerLevel level)
            ServerPlatform.placed(level,context.getClickedPos());
    }
}
