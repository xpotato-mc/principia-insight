package dev.xpotato.mc.insight;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** No client-provided item or slot data. Only the 27 vanilla backpack slots. */
public record SortInventory() implements CustomPacketPayload {
    public static final Type<SortInventory> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"sort"));
    static final StreamCodec<FriendlyByteBuf,SortInventory> CODEC = StreamCodec.unit(new SortInventory());
    public Type<SortInventory> type() { return TYPE; }

    static boolean apply(ServerPlayer player) {
        var menu = player.inventoryMenu;
        var inv = player.getInventory();
        if (player.containerMenu != menu || !menu.getCarried().isEmpty() || !player.isAlive()
                || player.isSpectator() || player.isCreative() || inv.items.size() != 36) return false;
        var packed = new ArrayList<ItemStack>(27);
        for (int i=9; i<36; i++) {
            var stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            int max = Math.min(inv.getMaxStackSize(), stack.getMaxStackSize());
            if (stack.getCount()>max) return false;
            var rest = stack.copy();
            if (max>1) for (var target : packed) {
                if (!ItemStack.isSameItemSameComponents(target,rest)) continue;
                int move = Math.min(max-target.getCount(),rest.getCount());
                if (move<=0) continue;
                target.grow(move);
                rest.shrink(move);
                if (rest.isEmpty()) break;
            }
            if (!rest.isEmpty()) packed.add(rest);
        }
        packed.sort(Comparator.comparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem())));
        boolean changed = false;
        for (int i=0; i<27; i++) {
            var next = i<packed.size() ? packed.get(i) : ItemStack.EMPTY;
            if (!ItemStack.matches(inv.getItem(i+9),next)) {
                inv.setItem(i+9,next);
                changed = true;
            }
        }
        if (changed) {
            inv.setChanged();
            menu.broadcastChanges();
        }
        return changed;
    }
}
