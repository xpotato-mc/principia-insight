package dev.xpotato.mc.insight.client;
import dev.xpotato.mc.insight.Options;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.xpotato.mc.insight.SortInventory;
import java.util.ArrayDeque;
import java.util.BitSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Locks only constrain Insight operations. Normal clicks, including the first Shift-click, remain vanilla. */
final class InventoryGestures {
    private static Options.Value<Boolean> wheel, drag;
    private static final BitSet visited = new BitSet(81);
    private static final ArrayDeque<Move> pending = new ArrayDeque<>();
    private record Move(int index, boolean single, ItemStack expected) {}
    private static ContainerScreen owner;
    private static boolean dragging, fromChest;
    private static int lastState, waitTicks;

    static void configure(Options config) {
        boolean enabled = !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("mousetweaks");
        wheel = config.define("wheelTransfer",enabled);
        drag = config.define("dragTransfer",enabled);
    }

    static void release() { dragging=false; }
    static void close(Screen screen) { if(screen==owner) reset(); }

    private static boolean available(Screen screen) {
        var player=Minecraft.getInstance().player;
        if (player==null || player.isSpectator() || !player.isAlive()
                || !(screen instanceof AbstractContainerScreen<?> container)
                || player.containerMenu!=container.getMenu()) return false;
        if (screen instanceof InventoryScreen inv)
            return (!inv.getRecipeBookComponent().isVisible() || inv.width>=379)
                    && ClientPlayNetworking.canSend(SortInventory.TYPE);
        return screen instanceof ContainerScreen box && (box.getMenu().getRowCount()==3 || box.getMenu().getRowCount()==6)
                && ClientPlayNetworking.canSend(SortInventory.Chest.TYPE);
    }

    private static int bit(Slot slot) {
        int i=slot.getContainerSlot()-9;
        return i>=0 && i<27 && slot.container==Minecraft.getInstance().player.getInventory() ? 1<<i : 0;
    }

    // Mouse events can precede the next render, so getSlotUnderMouse() can be stale.
    private static Slot at(AbstractContainerScreen<?> screen,double x,double y) {
        x-=screen.leftPos;
        y-=screen.topPos;
        for (var slot:screen.getMenu().slots)
            if (slot.isActive() && x>=slot.x-1 && x<slot.x+17 && y>=slot.y-1 && y<slot.y+17) return slot;
        return null;
    }

    static void render(AbstractContainerScreen<?> screen,net.minecraft.client.gui.GuiGraphics g) {
        int mask=InventoryActions.locks();
        if (mask==0 || !available(screen)) return;

        g.pose().pushPose();
        g.pose().translate(screen.leftPos,screen.topPos,230);
        for (var slot:screen.getMenu().slots) {
            if ((bit(slot)&mask)==0 || !slot.isActive()) continue;
            int x=slot.x, y=slot.y;
            g.fill(x-1,y+1,x+6,y+7,0xff412913);
            g.renderOutline(x,y-1,5,5,0xff412913);
            g.renderOutline(x+1,y,3,4,0xffffd870);
            g.fill(x,y+2,x+5,y+6,0xffffd870);
            g.fill(x+2,y+3,x+3,y+5,0xff412913);
        }
        g.pose().popPose();
    }

    static boolean press(Screen view,double x,double y,int button) {
        reset();
        if (button!=0 || !available(view)) return true;
        var screen=(AbstractContainerScreen<?>)view;
        if (!screen.getMenu().getCarried().isEmpty()) return true;
        var slot=at(screen,x,y);
        if (slot==null) return true;
        if (Screen.hasAltDown()) {
            int mask=bit(slot);
            if (mask!=0) {
                InventoryActions.toggleLock(mask);
                return false;
            }
        } else if (!Minecraft.getInstance().player.isCreative() && drag.get() && Screen.hasShiftDown() && screen instanceof ContainerScreen box
                && (slot.container==box.getMenu().getContainer() || bit(slot)!=0)) {
            owner=box;
            dragging=true;
            fromChest=slot.container==box.getMenu().getContainer();
            visited.set(slot.index);
            // Let the first vanilla QUICK_MOVE synchronize before sending a state-checked transfer.
            if (slot.hasItem()) waitForChange();
        }
        return true;
    }

    static boolean dragOver(Screen view,double x,double y,int button) {
        if (!dragging || button!=0 || view!=owner || !Screen.hasShiftDown()
                || !available(owner) || !owner.getMenu().getCarried().isEmpty()) return true;
        var slot=at(owner,x,y);
        if (slot==null || visited.get(slot.index) || fromChest!=(slot.container==owner.getMenu().getContainer())) return true;
        visited.set(slot.index);
        if (queue(owner,slot,false)) return false;
        return true;
    }

    static boolean scroll(Screen view,double x,double y,double delta) {
        if (!wheel.get() || Minecraft.getInstance().player==null || Minecraft.getInstance().player.isCreative() || delta==0 || !(view instanceof ContainerScreen box)
                || !available(box) || !box.getMenu().getCarried().isEmpty()) return true;
        var slot=at(box,x,y);
        if (slot!=null && queue(box,slot,true)) return false;
        return true;
    }

    private static boolean queue(ContainerScreen box,Slot slot,boolean single) {
        if (!slot.hasItem() || pending.size()>=54 || slot.index<0
                || slot.index>=box.getMenu().getRowCount()*9+27) return false;
        if (slot.container!=box.getMenu().getContainer() && (bit(slot)==0 || (bit(slot)&InventoryActions.locks())!=0))
            return false;
        if (owner!=box) reset();
        owner=box;
        pending.addLast(new Move(slot.index,single,slot.getItem().copyWithCount(1)));
        return true;
    }

    private static void waitForChange() {
        lastState=owner.getMenu().getStateId();
        waitTicks=6;
    }

    static void tick() {
        if (owner==null) return;
        if (Minecraft.getInstance().screen!=owner || !available(owner) || !owner.getMenu().getCarried().isEmpty()) {
            reset();
            return;
        }
        var menu=owner.getMenu();
        if (waitTicks>0 && menu.getStateId()==lastState && --waitTicks>0) return;
        while (!pending.isEmpty()) {
            Move move=pending.removeFirst();
            var slot=menu.getSlot(move.index());
            if (!ItemStack.isSameItemSameComponents(slot.getItem(),move.expected())) continue;
            int op=SortInventory.Chest.move(move.index(),move.single());
            ClientPlayNetworking.send(new SortInventory.Chest(menu.containerId,menu.getStateId(),
                    InventoryActions.order(),InventoryActions.locks(),op));
            waitForChange();
            return;
        }
        if (!dragging) reset();
    }

    private static void reset() {
        owner=null;
        dragging=false;
        visited.clear();
        pending.clear();
        waitTicks=0;
    }
}
