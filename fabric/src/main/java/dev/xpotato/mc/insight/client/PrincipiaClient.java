package dev.xpotato.mc.insight.client;

import java.nio.file.*;
import java.io.IOException;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.lwjgl.glfw.GLFW;

public final class PrincipiaClient implements ClientModInitializer {
    static final Entries stars = new Entries("favorites",64), history = new Entries("history",20);
    static final boolean CORE=false, PAPER=false;
    static final int revision=0;
    record Process(RecipeHolder<?> preview, Component name, Supplier<Screen> guide) {}
    static final List<Supplier<Process>> processes=List.of();

    @Override public void onInitializeClient() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(mc -> com.mojang.logging.LogUtils.getLogger().info("INSIGHT_FABRIC_READY"));
        var key=KeyBindingHelper.registerKeyBinding(new KeyMapping("key.xpotato_paper.guide",
                GLFW.GLFW_KEY_K,"key.categories.principia"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) {
                if (mc.screen==null && mc.player!=null && mc.level!=null) mc.setScreen(new RecipeBrowser());
            }
        });
    }

    static final class Entries {
        private final Path path;
        private List<String> values=List.of();
        Entries(String name,int max) {
            path=FabricLoader.getInstance().getConfigDir().resolve("principia-insight-"+name+".txt");
            if (Files.exists(path)) try (var lines=Files.lines(path)) {
                values=lines.limit(max).filter(s -> s.length()<=256).toList();
            } catch (IOException | java.io.UncheckedIOException e) { warn(e); }
        }
        List<String> get() { return values; }
        void set(List<String> list) { values=list; }
        void save() {
            try { Files.write(path,values); } catch (IOException e) { warn(e); }
        }
        void warn(Exception e) { com.mojang.logging.LogUtils.getLogger().warn("Cannot access {}",path,e); }
    }
}
