package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.SortInventory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class InventoryActions extends Button {
    private final boolean search;
    private final AbstractContainerScreen<?> owner;

    private InventoryActions(AbstractContainerScreen<?> owner,boolean search) {
        super(0,0,34,14,Component.translatable(search?"insight.open_search":"insight.sort_button"),
                button->((InventoryActions)button).invoke(),DEFAULT_NARRATION);
        this.search=search;
        this.owner=owner;
        update();
    }

    static void attach(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen screen) {
            event.addListener(new InventoryActions(screen,true));
            event.addListener(new InventoryActions(screen,false));
        } else if (event.getScreen() instanceof CreativeModeInventoryScreen creative) {
            event.addListener(new InventoryActions(creative,true));
            event.addListener(new InventoryActions(creative,false));
        }
    }

    static void position(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen || event.getScreen() instanceof CreativeModeInventoryScreen)) return;
        for (var child:event.getScreen().children()) if (child instanceof InventoryActions action) action.update();
    }

    private void update() {
        var mc=Minecraft.getInstance();
        var player=mc.player;
        boolean creative=owner instanceof CreativeModeInventoryScreen;
        int left=owner.getGuiLeft(),top=owner.getGuiTop();
        setPosition(creative?left+197:left+137,creative?top+(search?4:20):top+(search?50:66));
        visible=player!=null && (creative || !((InventoryScreen)owner).getRecipeBookComponent().isVisible()
                || owner.width>=379);
        if (creative && !search) visible &= ((CreativeModeInventoryScreen)owner).isInventoryOpen();
        active=visible && player.containerMenu.getCarried().isEmpty() &&
                (search || !player.isSpectator() && player.connection.hasChannel(SortInventory.TYPE));
    }

    private void invoke() {
        update();
        if (!active) return;
        var mc=Minecraft.getInstance();
        if (search) {
            // End the vanilla container lifecycle (especially the creative picker) before browsing.
            if (mc.screen!=owner || mc.player.containerMenu!=owner.getMenu()) return;
            owner.onClose();
            if (mc.player!=null && mc.level!=null && mc.screen==null)
                mc.setScreen(new RecipeBrowser(true));
        }
        else if (mc.screen==owner && mc.player.containerMenu==owner.getMenu()
                && mc.player.inventoryMenu.getCarried().isEmpty())
            PacketDistributor.sendToServer(new SortInventory());
    }
}
