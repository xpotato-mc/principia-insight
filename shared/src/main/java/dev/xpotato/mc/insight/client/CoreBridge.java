package dev.xpotato.mc.insight.client;

import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

final class CoreBridge {
    static Function<ItemStack,String> material = stack -> "";
    static String exact(ItemStack stack) {
        String value = material.apply(stack);
        return value.startsWith("?") ? "" : value;
    }
    static Component label(ItemStack stack, Component fallback) {
        String value = material.apply(stack);
        if (value.isEmpty()) return fallback;
        return value.startsWith("?")
                ? Component.translatable("principia.search.candidate",value.substring(1))
                : Component.translatable("principia.search.spec",value);
    }
}
