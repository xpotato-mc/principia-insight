package dev.xpotato.mc.insight.client;
import dev.xpotato.mc.insight.Options;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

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

/** Read only the contents already synchronized to the client. No container requests. */
final class ShulkerPreview {
    private static final int WIDTH=9*18+6, HEIGHT=3*18+6;
    private static final NonNullList<ItemStack> slots=NonNullList.withSize(27,ItemStack.EMPTY);
    private static ItemContainerContents cached;
    private static Options.Value<Boolean> enabled;

    static void configure(Options config) {
        enabled=config.define("shulkerPreview",true);
    }
    static void clear() {
            if (cached!=null) {
                cached=null;
                slots.clear();
            }
    }

    static void render(net.minecraft.client.gui.GuiGraphics graphics,int mouseX,int mouseY) {
        if (!enabled.get() || !Screen.hasShiftDown()
                || !(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen)
                || !screen.getMenu().getCarried().isEmpty()) return;
        var hovered=screen.hoveredSlot;
        if(hovered==null) return;
        var stack=hovered.getItem();
        if (hovered==null || hovered.getItem()!=stack || !(stack.getItem() instanceof BlockItem item)
                || !(item.getBlock() instanceof ShulkerBoxBlock) || stack.has(DataComponents.CONTAINER_LOOT)) return;

        var contents=stack.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
        if (contents!=cached) {
            contents.copyInto(slots);
            cached=contents;
        }

        var g=graphics;
        if (g.guiWidth()<WIDTH || g.guiHeight()<HEIGHT) return;
        int height=0, width=0;
        var font=Minecraft.getInstance().font;
        for(var line:net.minecraft.client.gui.screens.Screen.getTooltipFromItem(Minecraft.getInstance(),stack)) {
            height+=font.lineHeight+1;
            width=Math.max(width,font.width(line));
        }
        int x=mouseX+12-3, y=mouseY-12+height+7;
        if (y+HEIGHT>g.guiHeight()) {
            y=mouseY-12-HEIGHT-7;
            if (y<0) {
                // A tall tooltip may leave room only on the opposite side.
                x=mouseX+12>=WIDTH+7 ? mouseX+12-WIDTH-7 : mouseX+12+width+7;
                if (x+WIDTH>g.guiWidth()) return;
                y=mouseY-12;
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
            g.renderItemDecorations(font,icon,sx,sy);
        }
        g.pose().popPose();
    }
}
