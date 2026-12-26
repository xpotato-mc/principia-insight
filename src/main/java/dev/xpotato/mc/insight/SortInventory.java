package dev.xpotato.mc.insight;

import java.util.ArrayList;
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
public record SortInventory(SortOrder order) implements CustomPacketPayload {
    public static final Type<SortInventory> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"sort_v2"));
    static final StreamCodec<FriendlyByteBuf,SortInventory> CODEC = StreamCodec.of((b,s)->s.order.write(b),b->new SortInventory(SortOrder.read(b)));
    public Type<SortInventory> type() { return TYPE; }

    static boolean apply(ServerPlayer player) { return apply(player,SortOrder.DEFAULT); }
    static boolean apply(ServerPlayer player,SortOrder order) {
        var menu = player.inventoryMenu;
        var inv = player.getInventory();
        if (player.containerMenu != menu || !menu.getCarried().isEmpty() || !player.isAlive()
                || player.isSpectator() || inv.items.size() != 36) return false;
        return pack(inv,9,27,menu,order);
    }

    public record Chest(int menuId,int state,SortOrder order) implements CustomPacketPayload {
        public Chest(int menuId,int state) { this(menuId,state,SortOrder.DEFAULT); }
        public static final Type<Chest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"sort_chest_v2"));
        static final StreamCodec<FriendlyByteBuf,Chest> CODEC = StreamCodec.of((b,c) -> {
            b.writeInt(c.menuId);
            b.writeInt(c.state);
            c.order.write(b);
        }, b -> new Chest(b.readInt(),b.readInt(),SortOrder.read(b)));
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
            } else if (size!=27 || (box.getClass()!=ChestBlockEntity.class && box.getClass()!=BarrelBlockEntity.class && box!=player.getEnderChestInventory())) return false;
            for (int i=0;i<size;i++) {
                var slot=m.getSlot(i);
                if (slot.container!=box || slot.getContainerSlot()!=i || !slot.mayPickup(player)) return false;
            }
            return pack(box,0,size,m,order);
        }
    }

    private static boolean pack(Container inv,int start,int size,net.minecraft.world.inventory.AbstractContainerMenu menu,SortOrder order) {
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
        var arranged=order.arrange(packed,size);
        if (start==0) for (int i=0;i<size;i++) {
            var slot=menu.getSlot(i);
            var next=arranged[i];
            if (next.isEmpty()) continue;
            if (!slot.mayPlace(next) || next.getCount()>slot.getMaxStackSize(next)) return false;
        }
        boolean changed = false;
        for (int i=0; i<size; i++) {
            var next = arranged[i];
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
