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
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.CompoundContainer;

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
        return pack(inv,9,27,menu);
    }

    public record Chest(int menuId,int state) implements CustomPacketPayload {
        public static final Type<Chest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"sort_chest"));
        static final StreamCodec<FriendlyByteBuf,Chest> CODEC = StreamCodec.of((b,c) -> {
            b.writeInt(c.menuId);
            b.writeInt(c.state);
        }, b -> new Chest(b.readInt(),b.readInt()));
        public Type<Chest> type() { return TYPE; }

        boolean apply(ServerPlayer player) {
            if (!(player.containerMenu instanceof ChestMenu m) || m.getClass()!=ChestMenu.class
                    || m.containerId!=menuId || m.getStateId()!=state || !player.isAlive()
                    || player.isSpectator() || player.isCreative() || !m.getCarried().isEmpty()
                    || !m.stillValid(player)) return false;
            Container box = m.getContainer();
            int size=box.getContainerSize();
            if (size==54 && box.getClass()==CompoundContainer.class) {
                if (m.getRowCount()!=6) return false;
            } else if (size!=27 || (box.getClass()!=ChestBlockEntity.class && box.getClass()!=BarrelBlockEntity.class)) return false;
            for (int i=0;i<size;i++) {
                var slot=m.getSlot(i);
                if (slot.container!=box || slot.getContainerSlot()!=i || !slot.mayPickup(player)) return false;
            }
            return pack(box,0,size,m);
        }
    }

    private static boolean pack(Container inv,int start,int size,net.minecraft.world.inventory.AbstractContainerMenu menu) {
        var packed = new ArrayList<ItemStack>(size);
        for (int i=start; i<start+size; i++) {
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
        if (start==0) for (int i=0;i<packed.size();i++) {
            var slot=menu.getSlot(i);
            var next=packed.get(i);
            if (!slot.mayPlace(next) || next.getCount()>slot.getMaxStackSize(next)) return false;
        }
        boolean changed = false;
        for (int i=0; i<size; i++) {
            var next = i<packed.size() ? packed.get(i) : ItemStack.EMPTY;
            if (!ItemStack.matches(inv.getItem(i+start),next)) {
                inv.setItem(i+start,next);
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
