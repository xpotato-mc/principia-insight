package dev.xpotato.mc.insight.client;
import dev.xpotato.mc.insight.Options;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class BrowserPlatform {
    static final boolean HAS_SETTINGS=true;
    static boolean storageEnabled() { return StorageMemory.enabled(); }
    static void locate(Item item) { StorageMemory.find(item); }
    static Component label(ItemStack stack,Component fallback) { return CoreBridge.label(stack,fallback); }
    static String exact(ItemStack stack) { return CoreBridge.exact(stack); }
    static int inkScore(ItemStack stack) { return PrincipiaClient.ink.applyAsInt(stack); }
    static void settings(RecipeBrowser parent,boolean history) {
        Minecraft.getInstance().setScreen(history ? new InsightSettings(parent,true) : new InsightSettings(parent));
    }
}
