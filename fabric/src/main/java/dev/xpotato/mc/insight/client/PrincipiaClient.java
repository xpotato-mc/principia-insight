package dev.xpotato.mc.insight.client;
import dev.xpotato.mc.insight.Options;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import dev.xpotato.mc.insight.SortInventory;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.HitResult;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.lwjgl.glfw.GLFW;

import java.nio.file.*;
import java.io.IOException;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionResult;
import dev.xpotato.mc.insight.ServerPayloads;

public final class PrincipiaClient implements net.fabricmc.api.ClientModInitializer {
    // Keep the original translation key so existing options.txt mappings still work.
    private static KeyMapping guide, sort;
    static KeyMapping chain;
    static Options.Value<Boolean> mobHud, blockHud, jis, sorting, throughBlocks;
    static final Entries stars=new Entries("favorites",64), history=new Entries("history",20);
    static boolean CORE, PAPER;
    static java.util.function.ToIntFunction<net.minecraft.world.item.ItemStack> ink = stack -> -1;

    /** Called from a provider's principia_insight:client entrypoint. */
    public static void materialProvider(java.util.function.Function<net.minecraft.world.item.ItemStack,String> provider) {
        CoreBridge.material=java.util.Objects.requireNonNull(provider);
        CORE=true;
    }
    public static void inkProvider(java.util.function.ToIntFunction<net.minecraft.world.item.ItemStack> provider) {
        ink=java.util.Objects.requireNonNull(provider);
        PAPER=true;
    }
    public static void recipesUpdated() { revision++; }
    public static void resetWorld() {
        Selection.clear();
        Felling.clear();
        TargetHud.clear();
        StorageMemory.clear();
        revision++;
    }
    static int revision;
    static final List<Supplier<Process>> processes = new ArrayList<>();
    public record Process(RecipeHolder<?> preview, Component name, Supplier<Screen> guide) {}
    private static final List<Supplier<Screen>> targets = new ArrayList<>();

    /** Client registration event only. Suppliers must not retain a world or player. */
    public static void register(Supplier<Screen> target, Supplier<Process> process) {
        targets.add(target);
        processes.add(process);
    }

    public static KeyMapping guideKey() { return guide; }
    public static void browse() { Minecraft.getInstance().setScreen(new RecipeBrowser()); }


    @Override public void onInitializeClient() {
        var config=new Options("client");
        var mods = net.fabricmc.loader.api.FabricLoader.getInstance();
        boolean clear = !mods.isModLoaded("jade") && !mods.isModLoaded("wthit") && !mods.isModLoaded("theoneprobe");
        PerformanceHud.configure(ClientPlatform.mode(config));
        FieldTools.xyz=ClientPlatform.toggle(config.define("coordinates",false));
        FieldTools.biome=ClientPlatform.toggle(config.define("biome",false));
        FieldTools.dark=ClientPlatform.toggle(config.define("darkFloors",false));
        FieldTools.bridge=ClientPlatform.toggle(config.define("bridgeAssist",false));
        FieldTools.guide=new ClientPlatform.Mode(config.defineInRange("buildGuide",1,0,6));
        FieldTools.diameter=new ClientPlatform.Mode(config.defineInRange("guideDiameter",15,3,64));
        FieldTools.layer=new ClientPlatform.Mode(config.defineInRange("sphereLayer",0,0,64));
        FieldTools.profile=new ClientPlatform.Mode(config.defineInRange("spawnProfile",0,0,6));
        for (int i=0;i<HudLayout.positions.length;i++)
            HudLayout.positions[i]=new ClientPlatform.Mode(config.defineInRange(HudLayout.names[i],-1,-1,10000));
        dev.xpotato.mc.insight.Inspection.Effects.receive=TargetHud::accept;
        dev.xpotato.mc.insight.Inspection.Flags.receive=InsightSettings::accept;
        throughBlocks = config.define("showOccludedPreview",true);
        InventoryActions.configure(config);
        StorageMemory.configure(ClientPlatform.toggle(config.define("rememberStorage",true)));
        ShulkerPreview.configure(config);
        sorting = config.define("enableSortingKey",true);
        jis = config.define("jisKeyboard", false);
        mobHud = config.define("showMobHud", clear);
        blockHud = config.define("showBlockHud", clear);
        config.save();
        ServerPayloads.receivers.forEach(bind->bind.accept(new ServerPayloads.ClientReceiver() {
            public <T extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> void register(
                    net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<T> type,java.util.function.Consumer<T> receiver) {
                ClientPlayNetworking.registerGlobalReceiver(type,(value,context)->receiver.accept(value));
            }
        }));
        guide = new KeyMapping("key.xpotato_paper.guide",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.principia");
        KeyBindingHelper.registerKeyBinding(guide);
        chain = new KeyMapping("key.principia_insight.chain",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, "key.categories.principia");
        KeyBindingHelper.registerKeyBinding(chain);
        sort = new KeyMapping("key.principia_insight.sort",
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.principia");
        KeyBindingHelper.registerKeyBinding(sort);
            FieldTools.measureKey = new KeyMapping("key.principia_insight.measure", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.principia");
            KeyBindingHelper.registerKeyBinding(FieldTools.measureKey);
            FieldTools.bridgeKey = new KeyMapping("key.principia_insight.bridge", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.principia");
            KeyBindingHelper.registerKeyBinding(FieldTools.bridgeKey);
        dev.xpotato.mc.insight.Action.Fall.display = Felling::show;
        dev.xpotato.mc.insight.Action.Preview.display = Selection::receive;

        FabricLoader.getInstance().invokeEntrypoints("principia_insight:client",Runnable.class,Runnable::run);
        ClientTickEvents.END_CLIENT_TICK.register(mc->{ InventoryGestures.tick(); tick(); });
        HudRenderCallback.EVENT.register((g,dt)->render(g));
        WorldRenderEvents.AFTER_ENTITIES.register(ctx->{
            new WorldFrame(ctx.camera(),ctx.matrixStack(),ctx.tickCounter()).draw();
        });
        AttackBlockCallback.EVENT.register((player,level,hand,pos,face)->{
            if(level.isClientSide) Selection.attack(pos);
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            if(level.isClientSide) StorageMemory.click(level,hit.getBlockPos());
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->{
            resetWorld(); PerformanceHud.clear();
        });
        ScreenEvents.AFTER_INIT.register((mc,view,w,h)->{
            KeyAtlas.attach(view);
            InventoryActions.attach(view);
            StorageMemory.opened(view);
            ScreenEvents.remove(view).register(screen->{
                StorageMemory.closed(screen);
                InventoryGestures.close(screen);
                ShulkerPreview.clear();
            });
            if(!(view instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> box)) return;
            ScreenEvents.beforeRender(view).register((v,g,x,y,dt)->InventoryActions.position(v));
            ScreenEvents.afterRender(view).register((v,g,x,y,dt)->{
                InventoryGestures.render(box,g);
                ShulkerPreview.render(g,x,y);
            });
            ScreenMouseEvents.allowMouseClick(view).register(InventoryGestures::press);
            ScreenMouseEvents.allowMouseScroll(view).register((v,x,y,horizontal,vertical)->InventoryGestures.scroll(v,x,y,vertical));
            ScreenMouseEvents.afterMouseRelease(view).register((v,x,y,b)->InventoryGestures.release());
            ScreenKeyboardEvents.afterKeyPress(view).register((v,key,scan,modifiers)->sortKey(v,key,scan));
        });
    }
    public static void zoom(double fov) { TargetHud.observeFov(fov); }
    public static boolean allowDrag(Screen view,double x,double y,int button) {
        return InventoryGestures.dragOver(view,x,y,button);
    }
    private static void sortKey(Screen view,int key,int scan) {
        if(!sorting.get() || !sort.matches(key,scan)) return;
            var player = Minecraft.getInstance().player;
            if (player==null || !player.containerMenu.getCarried().isEmpty()) return;
            if (view instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen screen
                    && screen.getMenu()==player.containerMenu && ClientPlayNetworking.canSend(SortInventory.Chest.TYPE)) {
                var slot=screen.hoveredSlot;
                InventoryActions.send(screen,slot==null || slot.container!=player.getInventory(),false);
                return;
            }
            if (view instanceof InventoryScreen screen && !screen.getRecipeBookComponent().isVisible()
                    && player.containerMenu==player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty()
                    && ClientPlayNetworking.canSend(SortInventory.TYPE))
                ClientPlayNetworking.send(new SortInventory(InventoryActions.order(),InventoryActions.locks()));
    }
    private static void tick() {
        var mc = Minecraft.getInstance();
        if (guide == null) return;
        Felling.input(mc);
        Selection.tick(mc);
        FieldTools.tick(mc);
        while (guide.consumeClick()) {
            if (mc.screen != null || mc.player == null) continue;
            for (var provider : targets) {
                var screen = provider.get();
                if (screen != null) { mc.setScreen(screen); break; }
            }
            if (mc.screen == null) browse();
        }
        TargetHud.tick(mc);
    }

    private static void render(GuiGraphics g) {
        PerformanceHud.draw(g);
        FieldTools.hud(g);
        Selection.hud(g);
        TargetHud.draw(g);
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
