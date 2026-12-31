package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.SortInventory;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.ModList;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@Mod(value = "principia_insight", dist = Dist.CLIENT)
public final class PrincipiaClient {
    // Keep the original translation key so existing options.txt mappings still work.
    private static KeyMapping guide, sort;
    static KeyMapping chain;
    static ModConfigSpec.BooleanValue mobHud, blockHud, jis, sorting, throughBlocks;
    static ModConfigSpec.ConfigValue<List<? extends String>> stars, history;
    static final boolean CORE = ModList.get().isLoaded("xpotato_core");
    static final boolean PAPER = ModList.get().isLoaded("xpotato_paper");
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

    public PrincipiaClient(IEventBus bus, ModContainer container) {
        bus.addListener(PaperBridge::receive);
        var config = new ModConfigSpec.Builder();
        var mods = ModList.get();
        boolean clear = !mods.isLoaded("jade") && !mods.isLoaded("wthit") && !mods.isLoaded("theoneprobe");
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
        stars = config.defineListAllowEmpty("favorites", List.<String>of(), () -> "", v -> v instanceof String s && s.length() <= 256);
        history = config.defineListAllowEmpty("history", List.<String>of(), () -> "", v -> v instanceof String s && s.length() <= 136);
        container.registerConfig(ModConfig.Type.CLIENT, config.build());
        IConfigScreenFactory settings = (mod, parent) -> new InsightSettings(parent);
        container.registerExtensionPoint(IConfigScreenFactory.class, settings);
        bus.addListener((RegisterKeyMappingsEvent e) -> {
            guide = new KeyMapping("key.xpotato_paper.guide", KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.principia");
            e.register(guide);
            chain = new KeyMapping("key.principia_insight.chain", KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, "key.categories.principia");
            e.register(chain);
            sort = new KeyMapping("key.principia_insight.sort", KeyConflictContext.GUI,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.principia");
            e.register(sort);
            FieldTools.measureKey = new KeyMapping("key.principia_insight.measure", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.principia");
            e.register(FieldTools.measureKey);
            FieldTools.bridgeKey = new KeyMapping("key.principia_insight.bridge", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, "key.categories.principia");
            e.register(FieldTools.bridgeKey);
            if (PAPER) PaperBridge.connect(guide);
        });
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath("principia_insight", "mob"), (g, dt) -> render(g)));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Post event) -> {
            if (!sorting.get() || !sort.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(),event.getScanCode()))) return;
            var player = Minecraft.getInstance().player;
            if (player==null || !player.containerMenu.getCarried().isEmpty()) return;
            if (event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen screen
                    && screen.getMenu()==player.containerMenu && player.connection.hasChannel(SortInventory.Chest.TYPE)) {
                var slot=screen.getSlotUnderMouse();
                InventoryActions.send(screen,slot==null || slot.container!=player.getInventory(),false);
                return;
            }
            if (event.getScreen() instanceof InventoryScreen screen && !screen.getRecipeBookComponent().isVisible()
                    && player.containerMenu==player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty()
                    && player.connection.hasChannel(SortInventory.TYPE))
                PacketDistributor.sendToServer(new SortInventory(InventoryActions.order(),InventoryActions.locks()));
        });
        NeoForge.EVENT_BUS.addListener(KeyAtlas::attach);
        NeoForge.EVENT_BUS.addListener(InventoryActions::attach);
        NeoForge.EVENT_BUS.addListener(InventoryActions::position);
        NeoForge.EVENT_BUS.addListener(PrincipiaClient::tick);
        dev.xpotato.mc.insight.Action.Fall.display = Felling::show;
        dev.xpotato.mc.insight.Action.Preview.display = Selection::receive;
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,(ViewportEvent.ComputeFov e)->{
            if(e.usedConfiguredFov()) TargetHud.observeFov(e.getFOV());
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e)->{
            if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_ENTITIES)
                new WorldFrame(e.getCamera(),e.getPoseStack(),e.getPartialTick()).draw();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock e)->{
            if(e.getEntity()==Minecraft.getInstance().player &&
                    e.getAction()==net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.START)
                Selection.attack(e.getPos());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e)->
                StorageMemory.click(e.getLevel(),e.getPos()));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e)->StorageMemory.opened(e.getScreen()));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e)->StorageMemory.closed(e.getScreen()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { StorageMemory.clear(); Felling.clear(); PerformanceHud.clear(); TargetHud.clear(); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone e) -> Felling.clear());
        NeoForge.EVENT_BUS.addListener((RecipesUpdatedEvent e) -> revision++);
    }


    private static void tick(ClientTickEvent.Post event) {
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
}
