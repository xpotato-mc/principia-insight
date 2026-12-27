package dev.xpotato.mc.insight.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;

/** Read only the contents already synchronized to the client. No container requests. */
final class ShulkerPreview {
    private static final int WIDTH=9*18+6, HEIGHT=3*18+6;
    private static final NonNullList<ItemStack> slots=NonNullList.withSize(27,ItemStack.EMPTY);
    private static ItemContainerContents cached;
    private static ModConfigSpec.BooleanValue enabled;

    static void configure(ModConfigSpec.Builder config) {
        enabled=config.define("shulkerPreview",true);
        NeoForge.EVENT_BUS.addListener(ShulkerPreview::render);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing event) -> {
            if (cached!=null) {
                cached=null;
                slots.clear();
            }
        });
    }

    // Color fires after vanilla has positioned the tooltip. Leave its text and other mods' lines intact.
    private static void render(RenderTooltipEvent.Color event) {
        if (!enabled.get() || !Screen.hasShiftDown()
                || !(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen)
                || !screen.getMenu().getCarried().isEmpty()) return;
        var stack=event.getItemStack();
        var hovered=screen.getSlotUnderMouse();
        if (hovered==null || hovered.getItem()!=stack || !(stack.getItem() instanceof BlockItem item)
                || !(item.getBlock() instanceof ShulkerBoxBlock) || stack.has(DataComponents.CONTAINER_LOOT)) return;

        var contents=stack.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
        if (contents!=cached) {
            contents.copyInto(slots);
            cached=contents;
        }

        var g=event.getGraphics();
        if (g.guiWidth()<WIDTH || g.guiHeight()<HEIGHT) return;
        int height=0, width=0;
        for (var line:event.getComponents()) {
            height+=line.getHeight();
            width=Math.max(width,line.getWidth(event.getFont()));
        }
        int x=event.getX()-3, y=event.getY()+height+7;
        if (y+HEIGHT>g.guiHeight()) {
            y=event.getY()-HEIGHT-7;
            if (y<0) {
                // A tall tooltip may leave room only on the opposite side.
                x=event.getX()>=WIDTH+7 ? event.getX()-WIDTH-7 : event.getX()+width+7;
                if (x+WIDTH>g.guiWidth()) return;
                y=event.getY();
            }
        }
        x=Mth.clamp(x,0,g.guiWidth()-WIDTH);
        y=Mth.clamp(y,0,g.guiHeight()-HEIGHT);

        g.pose().pushPose();
        g.pose().translate(x,y,400);
        g.fill(0,0,WIDTH,HEIGHT,0xf5181027);
        g.renderOutline(0,0,WIDTH,HEIGHT,0xffac88dd);
        for (int i=0;i<27;i++) {
            int sx=4+i%9*18, sy=4+i/9*18;
            g.fill(sx,sy,sx+16,sy+16,0xff413750);
            var icon=slots.get(i);
            if (icon.isEmpty()) continue;
            g.renderItem(icon,sx,sy);
            g.renderItemDecorations(event.getFont(),icon,sx,sy);
        }
        g.pose().popPose();
    }
}
