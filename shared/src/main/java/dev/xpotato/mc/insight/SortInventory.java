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
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.CompoundContainer;

/** Locks are relative to backpack slots 9–35. No client-provided item data. */
public record SortInventory(SortOrder order,int locks) implements CustomPacketPayload {
    public SortInventory(SortOrder order) { this(order,0); }
    private static boolean locked(int mask,int index) { return (mask & (1<<index))!=0; }
    public static final Type<SortInventory> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"sort_v3"));
    static final StreamCodec<FriendlyByteBuf,SortInventory> CODEC = StreamCodec.of((b,s)->{
        s.order.write(b);
        b.writeInt(s.locks);
    },b->new SortInventory(SortOrder.read(b),b.readInt()));
    public Type<SortInventory> type() { return TYPE; }

    static boolean apply(ServerPlayer player) { return apply(player,SortOrder.DEFAULT); }
    static boolean apply(ServerPlayer player,SortOrder order) {
        return apply(player,order,0);
    }
    static boolean apply(ServerPlayer player,SortOrder order,int locks) {
        if ((locks>>>27)!=0) return false;
        var menu = player.inventoryMenu;
        var inv = player.getInventory();
        if (player.containerMenu != menu || !menu.getCarried().isEmpty() || !player.isAlive()
                || player.isSpectator() || inv.items.size() != 36) return false;
        return pack(inv,9,27,menu,order,locks);
    }

    public record Chest(int menuId,int state,SortOrder order,int locks,int operation) implements CustomPacketPayload {
        public static final int STORAGE=0, DEPOSIT=-1, BACKPACK=-2;

        public Chest(int menuId,int state,SortOrder order) { this(menuId,state,order,0,0); }
        public static int move(int menuSlotIndex,boolean single) {
            if (menuSlotIndex<0 || menuSlotIndex>=81) throw new IllegalArgumentException("Invalid storage slot");
            return 1+menuSlotIndex*2+(single?1:0);
        }
        public Chest(int menuId,int state) { this(menuId,state,SortOrder.DEFAULT); }
        public static final Type<Chest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"sort_chest_v4"));
        static final StreamCodec<FriendlyByteBuf,Chest> CODEC = StreamCodec.of((b,c) -> {
            b.writeInt(c.menuId);
            b.writeInt(c.state);
            c.order.write(b);
            b.writeInt(c.locks);
            b.writeInt(c.operation);
        }, b -> new Chest(b.readInt(),b.readInt(),SortOrder.read(b),b.readInt(),b.readInt()));
        public Type<Chest> type() { return TYPE; }

        boolean apply(ServerPlayer player) {
            if ((locks>>>27)!=0 || operation < BACKPACK || !(player.containerMenu instanceof ChestMenu m) || m.getClass()!=ChestMenu.class
                    || m.containerId!=menuId || m.getStateId()!=state || !player.isAlive()
                    || player.isSpectator() || !m.getCarried().isEmpty()
                    || (player.isCreative() && operation!=STORAGE && operation!=BACKPACK)
                    || !m.stillValid(player)) return false;
            Container box = m.getContainer();
            int size=box.getContainerSize();
            if (size==54 && box.getClass()==CompoundContainer.class) {
                var pair=(CompoundContainer)box;
                if (m.getRowCount()!=6 || pair.contains(player.getInventory())
                        || pair.contains(player.getEnderChestInventory())) return false;
                // A mod may wrap the same backing container twice. Applying two independently
                // planned writes to one slot can destroy items.
                if (!distinctHalves(pair)) return false;
            } else if (size!=27 || (!vanillaChest(box) && box.getClass()!=BarrelBlockEntity.class
                    && box.getClass()!=MinecartChest.class && box!=player.getEnderChestInventory())) return false;
            if (m.getRowCount()*9!=size || m.slots.size()!=size+36 || operation>2*(size+27)) return false;
            for (int i=0;i<size;i++) {
                var slot=m.getSlot(i);
                if (slot.container!=box || slot.getContainerSlot()!=i || !slot.mayPickup(player)) return false;
            }
            if (operation==STORAGE) return pack(box,0,size,m,order,0);
            if (player.getInventory().items.size()!=36) return false;
            for (int i=0;i<27;i++) {
                var slot=m.getSlot(size+i);
                if (slot.container!=player.getInventory() || slot.getContainerSlot()!=9+i || !slot.mayPickup(player)) return false;
            }
            if (operation==BACKPACK) return pack(player.getInventory(),9,27,m,order,locks);
            return transfer(player,m,size);
        }

        private static boolean distinctHalves(CompoundContainer pair) {
            return pair.container1!=pair.container2
                    && vanillaChest(pair.container1) && pair.container1.getClass()==pair.container2.getClass()
                    && pair.container1.getContainerSize()==27
                    && pair.container2.getContainerSize()==27;
        }

        // Plan all changes before writing. The last nine menu slots (hotbar) are never included.
        private boolean transfer(ServerPlayer player,ChestMenu menu,int size) {
            int end=size+27;
            int first=operation==DEPOSIT ? size : (operation-1)/2;
            int last=operation==DEPOSIT ? end : first+1;
            boolean single=operation>0 && (operation&1)==0;
            var plan=new ItemStack[end];
            for (int i=0;i<end;i++) {
                var slot=menu.getSlot(i);
                var stack=slot.getItem();
                if (!stack.isEmpty() && stack.getCount()>Math.min(stack.getMaxStackSize(),slot.getMaxStackSize(stack)))
                    return false;
                plan[i]=stack;
            }
            boolean changed=false;
            for (int i=first;i<last;i++) {
                if (i>=size && locked(locks,i-size)) continue;
                var source=plan[i];
                if (source.isEmpty() || !menu.getSlot(i).mayPickup(player)) continue;
                int start=i<size ? size : 0;
                int limit=i<size ? end : size;
                int requested=single ? 1 : source.getCount();
                int left=requested;
                boolean matched=operation!=DEPOSIT;
                // Fill existing stacks first. Bulk deposit needs a match even if that stack is full.
                for (int pass=0;pass<2 && left>0;pass++) {
                    if (pass==1 && !matched) break;
                    for (int j=start;j<limit && left>0;j++) {
                        if (j>=size && locked(locks,j-size)) continue;
                        var target=plan[j];
                        if (pass==0) {
                            if (!ItemStack.isSameItemSameComponents(source,target)) continue;
                            matched=true;
                        } else if (!target.isEmpty()) continue;
                        var slot=menu.getSlot(j);
                        if (!accepts(slot,source)) continue;
                        int capacity=Math.min(source.getMaxStackSize(),slot.getMaxStackSize(source))-target.getCount();
                        if (capacity<=0) continue;
                        int moved=Math.min(left,capacity);
                        plan[j]=source.copyWithCount(target.getCount()+moved);
                        left-=moved;
                    }
                }
                if (left<requested) {
                    plan[i]=source.copyWithCount(source.getCount()-requested+left);
                    changed=true;
                }
            }
            if (!changed) return false;
            for (int i=0;i<end;i++) {
                var slot=menu.getSlot(i);
                if (plan[i]!=slot.getItem()) slot.set(plan[i]);
            }
            menu.broadcastChanges();
            return true;
        }
    }

    private static boolean vanillaChest(Container box) {
        return box.getClass()==ChestBlockEntity.class
                || box.getClass()==net.minecraft.world.level.block.entity.TrappedChestBlockEntity.class;
    }

    static boolean accepts(net.minecraft.world.inventory.Slot slot, ItemStack stack) {
        return slot.mayPlace(stack) && slot.container.canPlaceItem(slot.getContainerSlot(),stack);
    }

    private static boolean pack(Container inv,int start,int size,net.minecraft.world.inventory.AbstractContainerMenu menu,SortOrder order,int locks) {
        var packed = new ArrayList<ItemStack>(size);
        for (int i=start; i<start+size; i++) {
            if (locked(locks,i-start)) continue;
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
        var arranged=order.arrange(packed,size,locks);
        int offset=start==0 ? 0 : menu instanceof ChestMenu chest ? chest.getContainer().getContainerSize() : start;
        for (int i=0;i<size;i++) {
            if (locked(locks,i)) continue;
            var slot=menu.getSlot(offset+i);
            if (slot.container!=inv || slot.getContainerSlot()!=start+i) return false;
            var next=arranged[i];
            if (next.isEmpty()) continue;
            if (!accepts(slot,next)
                    || next.getCount()>slot.getMaxStackSize(next)) return false;
        }
        boolean changed = false;
        for (int i=0; i<size; i++) {
            if (locked(locks,i)) continue;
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
