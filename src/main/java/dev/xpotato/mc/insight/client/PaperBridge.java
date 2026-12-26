package dev.xpotato.mc.insight.client;

import java.util.function.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;

/** Client-only, versioned IMC hooks. Both registration orders are supported. */
final class PaperBridge {
    private static ToIntFunction<ItemStack> ink = stack -> -1;
    private static BiConsumer<KeyMapping,Runnable> connect;
    private static Function<Boolean,Screen> guide;
    private static Supplier<RecipeHolder<?>> recipe;
    private static Supplier<Component> label;
    private static boolean linked;

    static int inkScore(ItemStack stack) { return ink.applyAsInt(stack); }

    @SuppressWarnings("unchecked")
    static void receive(InterModProcessEvent event) {
        event.getIMCStream().forEach(message -> {
            if (message.senderModId().equals("xpotato_core") && message.method().equals("material_v1"))
                CoreBridge.material = (Function<ItemStack,String>) message.messageSupplier().get();
            if (!message.senderModId().equals("xpotato_paper")) return;
            var source = message.messageSupplier();
            switch (message.method()) {
                case "ink_v1" -> ink = (ToIntFunction<ItemStack>) source.get();
                case "connect_v1" -> connect = (BiConsumer<KeyMapping,Runnable>) source.get();
                case "guide_v1" -> guide = (Function<Boolean,Screen>) source.get();
                case "recipe_v1" -> recipe = (Supplier<RecipeHolder<?>>) source.get();
                case "label_v1" -> label = (Supplier<Component>) source.get();
            }
        });
        event.enqueueWork(() -> connect(PrincipiaClient.guideKey()));
    }

    static void connect(KeyMapping key) {
        if (linked || key==null || connect==null || guide==null || recipe==null || label==null) return;
        connect.accept(key,PrincipiaClient::browse);
        PrincipiaClient.register(() -> guide.apply(true), () -> new PrincipiaClient.Process(
                recipe.get(),label.get(),() -> guide.apply(false)));
        linked = true;
    }
}
