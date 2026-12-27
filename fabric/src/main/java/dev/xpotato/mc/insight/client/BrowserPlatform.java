package dev.xpotato.mc.insight.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class BrowserPlatform {
    static final boolean HAS_SETTINGS=false;
    static boolean storageEnabled() { return false; }
    static void locate(Item item) { }
    static Component label(ItemStack stack,Component fallback) { return fallback; }
    static String exact(ItemStack stack) { return ""; }
    static int inkScore(ItemStack stack) { return -1; }
    static void settings(RecipeBrowser parent, boolean history) {
        Minecraft.getInstance().setScreen(new Screen(Component.translatable("insight.history")) {
            int page;
            @Override public void onClose() { minecraft.setScreen(parent); }
            @Override protected void init() {
                var entries=PrincipiaClient.history.get();
                int count=Math.max(1,(height-60)/22);
                page=Math.min(page,Math.max(0,(entries.size()-1)/count));
                int start=page*count;
                for(int i=start;i<Math.min(entries.size(),start+count);i++) {
                    String value=entries.get(i);
                    addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(value,230)),
                        b -> { parent.search(value); onClose(); }).bounds(width/2-120,24+(i-start)*22,240,20).build());
                }
                addRenderableWidget(Button.builder(Component.literal("<"),b->{page--; rebuildWidgets();})
                    .bounds(width/2-120,height-26,40,20).build()).active=page>0;
                addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose())
                    .bounds(width/2-75,height-26,150,20).build());
                addRenderableWidget(Button.builder(Component.literal(">"),b->{page++; rebuildWidgets();})
                    .bounds(width/2+80,height-26,40,20).build()).active=start+count<entries.size();
            }
        });
    }
}
