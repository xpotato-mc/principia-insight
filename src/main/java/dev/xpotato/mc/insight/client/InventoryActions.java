package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.SortInventory;
import dev.xpotato.mc.insight.SortOrder;
import dev.xpotato.mc.insight.SortOrder.Group;
import dev.xpotato.mc.insight.SortOrder.Layout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.Locale;

final class InventoryActions extends Button {
    private enum Action { SEARCH, GROUP, LAYOUT, RUN, DEPOSIT }
    private static ModConfigSpec.IntValue locked;
    private static ModConfigSpec.EnumValue<Group> group;
    private static ModConfigSpec.EnumValue<Layout> layout;
    private static final Group[] GROUPS=Group.values();
    private static final Layout[] LAYOUTS=Layout.values();
    private final Action action;
    private final AbstractContainerScreen<?> owner;
    private Group shownGroup;
    private Layout shownLayout;

    static void configure(ModConfigSpec.Builder config) {
        group=config.defineEnum("sortGroup",Group.ITEM);
        layout=config.defineEnum("sortLayout",Layout.PACK);
        locked=config.comment("Insight operations only. Bits 0 to 26 protect backpack slots 9 to 35. Vanilla clicks are unaffected.")
                .defineInRange("lockedBackpackSlots",0,0,(1<<27)-1);
        InventoryGestures.configure(config);
    }

    static int locks() { return locked.get(); }

    static void toggleLock(int bit) {
        locked.set(locks() ^ bit);
        locked.save();
    }

    static SortOrder order() { return new SortOrder(group.get(),layout.get()); }

    private InventoryActions(AbstractContainerScreen<?> owner,Action action) {
        super(0,0,action==Action.SEARCH?34:owner instanceof InventoryScreen?14:16,action==Action.SEARCH || owner instanceof InventoryScreen?14:16,
                action==Action.SEARCH?Component.translatable("insight.open_search"):Component.empty(),
                button->((InventoryActions)button).invoke(),DEFAULT_NARRATION);
        this.action=action;
        this.owner=owner;
        update();
    }

    static void attach(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> owner)) return;
        if (owner instanceof ContainerScreen box) {
            if (box.getMenu().getRowCount()!=3 && box.getMenu().getRowCount()!=6) return;
        } else if (owner instanceof InventoryScreen || owner instanceof CreativeModeInventoryScreen)
            event.addListener(new InventoryActions(owner,Action.SEARCH));
        else return;
        event.addListener(new InventoryActions(owner,Action.GROUP));
        event.addListener(new InventoryActions(owner,Action.LAYOUT));
        event.addListener(new InventoryActions(owner,Action.RUN));
        if (owner instanceof ContainerScreen) event.addListener(new InventoryActions(owner,Action.DEPOSIT));
    }

    static void position(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) return;
        for (var child:event.getScreen().children()) if (child instanceof InventoryActions action) action.update();
    }

    private void describe(boolean chest) {
        if (shownGroup==group.get() && shownLayout==layout.get()) return;
        shownGroup=group.get();
        shownLayout=layout.get();
        var g=Component.translatable("insight.sort.group."+shownGroup.name().toLowerCase(Locale.ROOT));
        var l=Component.translatable("insight.sort.layout."+shownLayout.name().toLowerCase(Locale.ROOT));
        var message=switch(action) {
            case GROUP -> Component.translatable("insight.sort.choose_group",g);
            case LAYOUT -> Component.translatable("insight.sort.choose_layout",l);
            case RUN -> Component.translatable(chest?"insight.sort.storage":"insight.sort.backpack",g,l);
            case DEPOSIT -> Component.translatable("insight.sort.deposit");
            default -> throw new IllegalStateException();
        };
        if ((action==Action.RUN || action==Action.DEPOSIT) && !(owner instanceof CreativeModeInventoryScreen))
            message.append("\n").append(Component.translatable("insight.sort.lock_hint"));
        setMessage(message);
        setTooltip(Tooltip.create(message));
    }

    private void update() {
        var player=Minecraft.getInstance().player;
        boolean creative=owner instanceof CreativeModeInventoryScreen;
        boolean chest=owner instanceof ContainerScreen;
        int left=owner.getGuiLeft(),top=owner.getGuiTop();
        visible=player!=null && (!(owner instanceof InventoryScreen inv) ||
                !inv.getRecipeBookComponent().isVisible() || owner.width>=379);
        if (action==Action.SEARCH) {
            setPosition(creative?left+197:left+137,creative?top+4:top+50);
            active=visible && player.containerMenu.getCarried().isEmpty();
            return;
        }
        if (creative) visible &= ((CreativeModeInventoryScreen)owner).isInventoryOpen();
        if (chest && player!=null && player.isCreative()) visible=false;
        int offset=(action.ordinal()-1)*(getWidth()+2);
        if (chest && left+248>owner.width) {
            // Keep the deposit button reachable at the minimum GUI width.
            setPosition(left+178,top+3+offset);
        } else setPosition(left+(creative?197:chest?178:125)+offset,top+(creative?20:chest?3:66));
        describe(chest);
        active=visible && ((action!=Action.RUN && action!=Action.DEPOSIT) || (!player.isSpectator() && player.containerMenu.getCarried().isEmpty()
                && (chest?player.connection.hasChannel(SortInventory.Chest.TYPE):player.connection.hasChannel(SortInventory.TYPE))));
    }

    @Override public void renderString(GuiGraphics g,Font font,int color) {
        if (action==Action.SEARCH) { super.renderString(g,font,color); return; }
        int x=getX()+(getWidth()-10)/2,y=getY()+(getHeight()-10)/2;
        int ink=active?0xfff5f6ff:0xff888888;
        if (action==Action.DEPOSIT) {
            g.fill(x+4,y,x+6,y+6,ink);
            g.fill(x+2,y+3,x+8,y+4,ink);
            g.fill(x+3,y+4,x+7,y+5,ink);
            g.fill(x,y+6,x+2,y+10,ink);
            g.fill(x+8,y+6,x+10,y+10,ink);
            g.fill(x+2,y+8,x+8,y+10,ink);
            return;
        }
        if (action==Action.RUN) {
            for (int i=0;i<3;i++) g.fill(x,y+1+i*3,x+10-i*2,y+3+i*3,ink);
            return;
        }
        if (action==Action.GROUP) {
            if (shownGroup==Group.MOD) {
                g.renderOutline(x,y,7,7,0xff91edda);
                g.renderOutline(x+3,y+3,7,7,ink);
            } else {
                for (int i=0;i<4;i++) {
                    int a=x+i%2*6,b=y+i/2*6;
                    g.fill(a,b,a+4,b+4,shownGroup==Group.ITEM?ink:i<2?0xff91edda:0xffffce7e);
                }
                if (shownGroup==Group.GENRE) g.fill(x,y+6,x+10,y+10,0xffffce7e);
            }
            return;
        }
        for (int i=0;i<3;i++) {
            int p=i*4;
            if (shownLayout==Layout.ROWS) g.fill(x,y+p,x+10,y+p+2,ink);
            else if (shownLayout==Layout.COLUMNS) g.fill(x+p,y,x+p+2,y+10,ink);
            else for (int j=0;j<3;j++) g.fill(x+j*4,y+p,x+j*4+2,y+p+2,ink);
        }
    }

    private void invoke() {
        update();
        if (!active) return;
        var mc=Minecraft.getInstance();
        if (mc.screen!=owner || mc.player.containerMenu!=owner.getMenu()) return;
        switch (action) {
            case SEARCH -> {
                owner.onClose();
                if (mc.player!=null && mc.level!=null && mc.screen==null) mc.setScreen(new RecipeBrowser(true));
            }
            case GROUP -> {
                group.set(GROUPS[(shownGroup.ordinal()+1)%GROUPS.length]);
                group.save();
            }
            case LAYOUT -> {
                layout.set(LAYOUTS[(shownLayout.ordinal()+1)%LAYOUTS.length]);
                layout.save();
            }
            case RUN, DEPOSIT -> {
                var menu=mc.player.containerMenu;
                if (owner instanceof ContainerScreen)
                    PacketDistributor.sendToServer(new SortInventory.Chest(menu.containerId,menu.getStateId(),order(),locks(),action==Action.DEPOSIT?-1:0));
                else if (mc.player.inventoryMenu.getCarried().isEmpty())
                    PacketDistributor.sendToServer(new SortInventory(order(),locks()));
            }
        }
    }
}
