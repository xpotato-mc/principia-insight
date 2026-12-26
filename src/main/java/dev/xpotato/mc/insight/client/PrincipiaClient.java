package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.SortInventory;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.fml.ModList;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.phys.EntityHitResult;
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
    static ModConfigSpec.BooleanValue mobHud, blockHud, jis, sorting;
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
        PerformanceHud.configure(config);
        sorting = config.define("enableSortingKey",true);
        jis = config.define("jisKeyboard", false);
        mobHud = config.define("showMobHud", clear);
        blockHud = config.define("showBlockHud", clear);
        stars = config.defineListAllowEmpty("favorites", List.<String>of(), () -> "", v -> v instanceof String s && s.length() <= 256);
        history = config.defineListAllowEmpty("history", List.<String>of(), () -> "", v -> v instanceof String s && s.length() <= 128);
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
                PacketDistributor.sendToServer(new SortInventory.Chest(player.containerMenu.containerId,player.containerMenu.getStateId()));
                return;
            }
            if (event.getScreen() instanceof InventoryScreen screen && !screen.getRecipeBookComponent().isVisible()
                    && player.containerMenu==player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty()
                    && player.connection.hasChannel(SortInventory.TYPE))
                PacketDistributor.sendToServer(new SortInventory());
        });
        NeoForge.EVENT_BUS.addListener(KeyAtlas::attach);
        NeoForge.EVENT_BUS.addListener(PrincipiaClient::tick);
        dev.xpotato.mc.insight.Action.Fall.display = Felling::show;
        dev.xpotato.mc.insight.Action.Preview.display = Selection::receive;
        NeoForge.EVENT_BUS.addListener(Selection::render);
        NeoForge.EVENT_BUS.addListener(Selection::attack);
        NeoForge.EVENT_BUS.addListener(Felling::render);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { Felling.clear(); PerformanceHud.clear(); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone e) -> Felling.clear());
        NeoForge.EVENT_BUS.addListener((RecipesUpdatedEvent e) -> revision++);
    }

    private static int targetId = -1;
    private static Component name;
    private static String label;
    private static String health;
    private static float hp, max, absorption;

    private static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (guide == null) return;
        Felling.input(mc);
        Selection.tick(mc);
        while (guide.consumeClick()) {
            if (mc.screen != null || mc.player == null) continue;
            for (var provider : targets) {
                var screen = provider.get();
                if (screen != null) { mc.setScreen(screen); break; }
            }
            if (mc.screen == null) browse();
        }
        updateBlock(mc);
        if (mc.player == null || mc.screen != null || mc.options.hideGui || !mobHud.get()
                || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Mob mob)
                || !mob.isAlive() || mob.isInvisibleTo(mc.player)) {
            name = null;
            return;
        }
        float current = mob.getHealth(), limit = mob.getMaxHealth(), extra = mob.getAbsorptionAmount();
        if (name == null || targetId != mob.getId() || current != hp || limit != max || extra != absorption) {
            hp = current;
            max = limit;
            absorption = extra;
            health = (int) Math.ceil(hp) + " / " + (int) Math.ceil(max)
                    + (extra > 0 ? "  +" + (int) Math.ceil(extra) : "");
        }
        var currentName = mob.getName();
        if (targetId != mob.getId() || !currentName.equals(name)) {
            name = currentName;
            targetId = mob.getId();
            label = mc.font.plainSubstrByWidth(name.getString(), 172);
        }
    }

    private static net.minecraft.core.BlockPos pos;
    private static String title, detail;
    private static net.minecraft.world.level.block.state.BlockState lastState;
    private static int lastRevision;
    private static boolean canMine;
    private static net.minecraft.locale.Language language;
    private static void updateBlock(Minecraft mc) {
        pos = null;
        if (mc.screen != null || mc.options.hideGui || !blockHud.get() || mc.level == null || mc.player == null
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !mc.level.isLoaded(hit.getBlockPos())) return;
        var state = mc.level.getBlockState(hit.getBlockPos());
        var block = state.getBlock();
        if (state.isAir()) return;
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (PAPER && id.getNamespace().equals("xpotato_paper") && id.getPath().equals("vat")) return;
        pos = hit.getBlockPos();
        boolean correct = state.requiresCorrectToolForDrops() && mc.player.hasCorrectToolForDrops(state,mc.level,pos);
        var lang = net.minecraft.locale.Language.getInstance();
        if (lastState == state && canMine == correct && lastRevision == revision && language == lang) return;
        lastState = state;
        lastRevision = revision;
        canMine = correct;
        language = lang;
        title = mc.font.plainSubstrByWidth(block.getName().getString(), 240);
        String tool = state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? "pickaxe" : state.is(BlockTags.MINEABLE_WITH_AXE)
                ? "axe" : state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? "shovel" : state.is(BlockTags.MINEABLE_WITH_HOE) ? "hoe" : "";
        String spec = CORE ? CoreBridge.exact(new ItemStack(block)) : "";
        detail = mc.font.plainSubstrByWidth(id.getNamespace() + (tool.isEmpty() ? "" : " · " +
                Component.translatable("insight." + tool).getString())
                + (state.requiresCorrectToolForDrops() ? (canMine ? " ✓" : " ✗") : "")
                + (spec.isEmpty() ? "" : " · " + spec), 240);
    }

    private static void render(GuiGraphics g) {
        PerformanceHud.draw(g);
        Selection.hud(g);
        if (pos != null) {
            var mc = Minecraft.getInstance();
            if (mc.screen == null && !mc.options.hideGui && mc.hitResult instanceof BlockHitResult hit
                    && hit.getType() == HitResult.Type.BLOCK && pos.equals(hit.getBlockPos())) {
                int x = g.guiWidth()/2;
                g.fill(x-124,6,x+124,33,0xc0101419);
                g.drawCenteredString(mc.font,title,x,10,0xffffff);
                g.drawCenteredString(mc.font,detail,x,21,0xb2dedb);
            }
            return;
        }
        if (name == null) return;
        var mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui || !(mc.hitResult instanceof EntityHitResult hit)
                || hit.getEntity().getId() != targetId) return;
        int x = g.guiWidth() / 2;
        g.fill(x - 90, 6, x + 90, 37, 0xc0101419);
        g.drawCenteredString(mc.font, label, x, 10, 0xffffff);
        g.fill(x - 84, 21, x + 84, 24, 0xff493239);
        int bar = max > 0 ? (int) (168 * Math.clamp(hp / max, 0f, 1f)) : 0;
        g.fill(x - 84, 21, x - 84 + bar, 24, 0xffef7777);
        g.drawCenteredString(mc.font, health, x, 26, 0xffffff);
    }
}
