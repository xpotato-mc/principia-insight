package dev.xpotato.mc.insight.client;

import com.google.common.collect.Iterators;
import dev.xpotato.mc.insight.search.PageScan;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.crafting.*;

/** All query state belongs to the open screen. Never iterate recipes during rendering. */
final class RecipeBrowser extends Screen {
    private static final int COLS=8, ROWS=COLS*5;
    private final boolean fromInventory;
    private boolean catalog;
    private Button back, mode, recipes, take, locate;
    private ItemStack stationIcon=ItemStack.EMPTY;
    private record State(String query,boolean catalog,boolean reverse,boolean pinned,int page,int row,int batches) {}
    private State restoring;
    private final IdentityHashMap<RecipeHolder<?>, PrincipiaClient.Process> extra = new IdentityHashMap<>();
    private final List<RecipeHolder<?>> first = new ArrayList<>();
    private PageScan<?> scan;
    private EditBox box;
    private Button prev, next, guide, uses;
    private final Button[] rows = new Button[ROWS];
    private final ItemStack[] icons = new ItemStack[ROWS];
    private String query = "";
    private boolean reverse, pinned;
    private int batches = 1;
    private Button star, only, less, more;
    private final ArrayDeque<State> trail = new ArrayDeque<>();

    void search(String value) {
        catalog = pinned = reverse = false;
        query = value;
        trail.clear();
    }

    static final String ITEMS_PREFIX="[items] ";
    private String dismissed;
    void recall(String entry) {
        if (scan!=null) {
            if (trail.size()==16) trail.removeLast();
            trail.push(new State(query,catalog,reverse,pinned,scan.page(),selected,batches));
        }
        catalog=entry.startsWith(ITEMS_PREFIX);
        query=catalog ? entry.substring(ITEMS_PREFIX.length()) : entry;
        pinned=reverse=false;
        batches=1;
        scan=null;
        dismissed=null;
        remember();
    }

    void forgetCurrent() { dismissed=historyEntry(); }
    private String historyEntry() { return (catalog ? ITEMS_PREFIX : "")+query.strip(); }

    private void remember() {
        String value = historyEntry();
        if (query.isBlank() || query.length()>128 || value.equals(dismissed)) return;
        var recent = new ArrayList<String>(PrincipiaClient.history.get());
        if (!recent.isEmpty() && recent.get(0).equals(value)) return;
        recent.remove(value);
        recent.add(0,value);
        PrincipiaClient.history.set(List.copyOf(recent.subList(0,Math.min(20,recent.size()))));
        PrincipiaClient.history.save();
    }

    @Override public void onClose() {
        remember();
        if (fromInventory && minecraft.player!=null && minecraft.level!=null && minecraft.player.isAlive())
            minecraft.setScreen(new InventoryScreen(minecraft.player));
        else super.onClose();
    }

    private void follow(ItemStack stack) {
        remember();
        if (trail.size()==16) trail.removeLast();
        trail.push(new State(query,catalog,reverse,pinned,scan.page(),selected,batches));
        catalog=reverse=pinned=false;
        batches=1;
        query="="+BuiltInRegistries.ITEM.getKey(stack.getItem());
        box.setValue(query);
        reset();
    }

    private void goBack() {
        if (trail.isEmpty()) return;
        var state=trail.pop();
        query=state.query();
        box.setValue(query);
        catalog=state.catalog();
        reverse=state.reverse();
        pinned=state.pinned();
        batches=state.batches();
        reset();
        restoring=state;
    }

    private boolean creative() {
        return minecraft.gameMode!=null && minecraft.gameMode.getPlayerMode()==GameType.CREATIVE
                && minecraft.player!=null && minecraft.player.isCreative();
    }

    private void takeItem() {
        if (!creative() || !catalog || scan.count()==0 || restoring!=null
                || minecraft.player.containerMenu!=minecraft.player.inventoryMenu
                || !minecraft.player.containerMenu.getCarried().isEmpty()) return;
        var inventory=minecraft.player.getInventory();
        var item=icons[selected].copy();
        if (item.isEmpty() || !item.getItem().isEnabled(minecraft.level.enabledFeatures())) return;
        int count=hasShiftDown()?item.getMaxStackSize():1;
        int[] additions=planTake(inventory.items,item,count);
        if (additions==null) { take.setMessage(tr("full")); return; }
        for (int slot=0;slot<36;slot++) {
            if (additions[slot]==0) continue;
            var updated=item.copyWithCount(inventory.getItem(slot).getCount()+additions[slot]);
            inventory.setItem(slot,updated);
            minecraft.gameMode.handleCreativeModeItemAdd(updated,slot<9 ? 36+slot : slot);
        }
        take.setMessage(tr("added",count));
        remember();
    }

    // Plan the full request before changing any stack. Leave armor and offhand alone.
    static int[] planTake(List<ItemStack> slots,ItemStack item,int count) {
        int[] additions=new int[36];
        for (int pass=0;pass<2;pass++) {
            for (int i=0;i<36;i++) {
                var old=slots.get(i);
                if (pass==0 ? old.isEmpty() || !ItemStack.isSameItemSameComponents(old,item) : !old.isEmpty()) continue;
                int add=Math.min(count,Math.max(0,item.getMaxStackSize()-old.getCount()));
                additions[i]=add;
                count-=add;
                if (count==0) return additions;
            }
        }
        return null;
    }

    private void pin() {
        if (catalog || scan.count()==0) return;
        var pins = new ArrayList<String>(PrincipiaClient.stars.get());
        if (!pins.remove(recipeId)) {
            if (recipeId.length() > 256) return;
            pins.add(0, recipeId);
        }
        PrincipiaClient.stars.set(List.copyOf(pins.subList(0,Math.min(64,pins.size()))));
        PrincipiaClient.stars.save();
        if (pinned) reset(); else select(selected);
    }

    private ItemStack held;
    private int version, selected, delay;
    private int x, y;
    private Component page;
    private String materialLabel, stationLabel, recipeId;
    private List<Ingredient> slots = List.of();
    private int columns;
    private PrincipiaClient.Process process;

    private static Component tr(String key, Object... args) {
        return Component.translatable("principia.search." + key, args);
    }
    RecipeBrowser() { this(false); }
    RecipeBrowser(boolean fromInventory) {
        super(tr("title"));
        this.fromInventory=fromInventory;
        catalog=fromInventory;
    }
    @Override public boolean isPauseScreen() { return false; }

    private Button button(int left, int top, int w, Component label, Runnable action) {
        return addRenderableWidget(Button.builder(label, b -> action.run()).bounds(x + left, y + top, w, 18).build());
    }

    @Override protected void init() {
        State prior=scan==null ? null : new State(query,catalog,reverse,pinned,scan.page(),selected,batches);
        x = width / 2 - 151;
        y = height / 2 - 87;
        box = addRenderableWidget(new EditBox(font, x + 47, y + 4, 147, 17, title));
        box.setMaxLength(128);
        box.setHint(title);
        box.setValue(query);
        box.setResponder(value -> { dismissed=null; query = value; reset(); delay = 2; });
        back=button(2,4,41,Component.translatable("insight.back"),this::goBack);
        mode=button(198,4,80,Component.empty(),()->{
            catalog=!catalog;
            if (catalog && query.startsWith("=")) box.setValue(query.substring(1));
            pinned=reverse=false;
            reset();
        });
        uses = button(2,154,82, tr("all"), () -> { reverse = !reverse; reset(); });
        button(281, 4, 18, Component.literal("×"), this::onClose);
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            rows[i] = button(4+19*(i%COLS), 28+20*(i/COLS), 18, Component.empty(), () -> select(row));
        }
        prev = button(2, 132, 38, Component.literal("<"), () -> { scan.previous(); refresh(0); });
        next = button(119, 132, 38, Component.literal(">"), () -> { scan.next(); refresh(0); });
        guide = button(166, 132, 79, tr("guide"), () -> {
            remember();
            minecraft.setScreen(process.guide().get());
        });
        star = button(248,132,24,Component.literal("☆"),this::pin);
        only = button(275,132,24,Component.literal(pinned ? "★!" : "★"),() -> {
            pinned = !pinned;
            only.setMessage(Component.literal(pinned ? "★!" : "★"));
            reset();
        });
        only.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("insight.pins")));
        button(166,154,65,Component.translatable("insight.history"),() -> {
            remember(); BrowserPlatform.settings(this,true);
        });
        if (BrowserPlatform.HAS_SETTINGS) button(234,154,65,Component.translatable("insight.settings"),() -> BrowserPlatform.settings(this,false));
        less = button(166,132,20,Component.literal("-"),() -> batches = Math.max(1,batches-1));
        more = button(225,132,20,Component.literal("+"),() -> batches = Math.min(64,batches+1));
        recipes=button(166,132,133,tr("find_recipe"),()->follow(icons[selected]));
        locate=button(166,86,133,tr("locate"),()->{var item=icons[selected].getItem(); onClose(); BrowserPlatform.locate(item);});
        take=button(166,107,133,tr("take"),this::takeItem);
        take.setTooltip(Tooltip.create(tr("take_tip")));
        reset();
        restoring=prior;
        setInitialFocus(box);
    }

    private void reset() {
        restoring=null;
        back.active=!trail.isEmpty();
        mode.setMessage(tr(catalog?"recipes":"items"));
        only.visible=uses.visible=!catalog;
        only.setMessage(Component.literal(pinned ? "★!" : "★"));
        box.setHint(catalog?tr("item_hint"):title);
        version = PrincipiaClient.revision;
        delay = 0;
        held = minecraft.player.getMainHandItem().copy();
        uses.active = !held.isEmpty();
        if (!uses.active) reverse = false;
        uses.setMessage(tr(reverse ? "uses" : "all"));
        Component material = held.isEmpty() ? tr("empty") : tr("held", held.getHoverName());
        if (PrincipiaClient.CORE) material = BrowserPlatform.label(held, material);
        materialLabel = font.plainSubstrByWidth(material.getString(), 68);
        first.clear();
        extra.clear();
        String needle=query.strip().toLowerCase(Locale.ROOT);
        if (catalog) {
            scan=new PageScan<Item>(BuiltInRegistries.ITEM.iterator(), item->item!=Items.AIR
                    && item.isEnabled(minecraft.level.enabledFeatures()) && (needle.isEmpty()
                    || BuiltInRegistries.ITEM.getKey(item).toString().contains(needle)
                    || item.getDefaultInstance().getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)),ROWS);
            refresh(0);
            return;
        }
        for (var provider : PrincipiaClient.processes) {
            var entry = provider.get();
            first.add(entry.preview());
            extra.put(entry.preview(), entry);
        }

        var recipes = minecraft.level.getRecipeManager().getRecipes();
        scan = new PageScan<RecipeHolder<?>>(Iterators.concat(first.iterator(), recipes.iterator()),
                holder -> matches(holder, needle), ROWS);
        refresh(0);
    }

    private boolean matches(RecipeHolder<?> holder, String needle) {
        var recipe = holder.value();
        if (recipe.isSpecial() || (pinned && !PrincipiaClient.stars.get().contains(holder.id().toString()))) return false;
        var result = recipe.getResultItem(minecraft.level.registryAccess());
        if (result.isEmpty()) return false;
        if (needle.startsWith("#ink>=")) {
            if (!PrincipiaClient.PAPER || needle.length() != 7 || needle.charAt(6) < '0' || needle.charAt(6) > '5'
                    || BrowserPlatform.inkScore(result) < needle.charAt(6) - '0') return false;
        } else if (needle.startsWith("#")) {
            if (!PrincipiaClient.CORE || needle.length()==1 || !BrowserPlatform.exact(result).equals(needle.substring(1))) return false;
        } else if (needle.startsWith("=")) {
            if (!BuiltInRegistries.ITEM.getKey(result.getItem()).toString().equals(needle.substring(1))) return false;
        } else if (!needle.isEmpty() && !holder.id().toString().contains(needle)
                && !BuiltInRegistries.ITEM.getKey(result.getItem()).toString().contains(needle)
                && !result.getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)) {
            var nativeEntry = extra.get(holder);
            if (nativeEntry == null || !(nativeEntry.name().getString().toLowerCase(Locale.ROOT).contains(needle)
                    || PrincipiaClient.CORE && BrowserPlatform.exact(result).contains(needle)))
                return false;
        }
        if (!reverse) return true;
        if (extra.containsKey(holder) && !held.getComponentsPatch().isEmpty()) return false;
        for (var ingredient : recipe.getIngredients()) if (ingredient.test(held)) return true;
        return false;
    }

    @Override public void tick() {
        if (minecraft.level == null || minecraft.player == null) { onClose(); return; }
        if (version != PrincipiaClient.revision
                || (!catalog && !ItemStack.isSameItemSameComponents(held, minecraft.player.getMainHandItem()))) reset();
        if (catalog) {
            take.visible=recipes.visible && creative();
            locate.active=take.active=restoring==null && minecraft.player.containerMenu==minecraft.player.inventoryMenu;
        }
        if (delay > 0) { delay--; return; }
        if (restoring!=null) {
            scan.step(256,1_500_000L);
            if (scan.page()<restoring.page() && scan.hasNext()) {
                scan.next();
                refresh(0);
            } else if (!scan.pending() || (scan.page()==restoring.page() && scan.count()>restoring.row())) {
                refresh(Math.max(0,Math.min(restoring.row(),scan.count()-1)));
                restoring=null;
            } else refresh(0);
            return;
        }
        int count = scan.count();
        if (scan.step(256, 1_500_000L) > 0 && (count != scan.count() || !scan.pending())) refresh(selected);
    }

    private void refresh(int row) {
        prev.active = scan.page() > 0;
        next.active = scan.hasNext();
        page = scan.pending() ? tr("busy") : scan.count() == 0 ? tr("none") : tr("page", scan.page() + 1);
        for (int i = 0; i < ROWS; i++) {
            rows[i].visible = i < scan.count();
            icons[i] = ItemStack.EMPTY;
            if (!rows[i].visible) continue;
            if (catalog) {
                icons[i]=((Item)scan.at(i)).getDefaultInstance();
                continue;
            }
            var holder = (RecipeHolder<?>)scan.at(i);
            icons[i] = holder.value().getResultItem(minecraft.level.registryAccess());

        }
        select(row);
    }

    private void select(int row) {
        selected = row;
        process = null;
        guide.visible = false;
        slots = List.of();
        recipes.visible=catalog && row<scan.count();
        locate.visible=recipes.visible && BrowserPlatform.storageEnabled();
        take.visible=recipes.visible && creative();
        take.setMessage(tr("take"));
        star.visible = less.visible = more.visible = !catalog && row < scan.count();
        if (catalog) return;
        if (row >= scan.count()) return;
        var holder = (RecipeHolder<?>)scan.at(row);
        var recipe = holder.value();
        process = extra.get(holder);
        guide.visible = process != null;
        less.visible = more.visible = !guide.visible;
        var type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        stationIcon=process==null ? station(recipe.getType()) : ItemStack.EMPTY;
        Component station=process!=null ? process.name() : !stationIcon.isEmpty() ? stationIcon.getHoverName()
                : Component.literal(type==null?"?":type.toString());
        stationLabel=font.plainSubstrByWidth(station.getString(),stationIcon.isEmpty()?130:110);
        recipeId = holder.id().toString();
        star.setMessage(Component.literal(PrincipiaClient.stars.get().contains(recipeId) ? "★" : "☆"));

        columns = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        slots = recipe.getIngredients();
    }

    static ItemStack station(RecipeType<?> type) {
        if (type==RecipeType.CRAFTING) return new ItemStack(Items.CRAFTING_TABLE);
        if (type==RecipeType.SMELTING) return new ItemStack(Items.FURNACE);
        if (type==RecipeType.BLASTING) return new ItemStack(Items.BLAST_FURNACE);
        if (type==RecipeType.SMOKING) return new ItemStack(Items.SMOKER);
        if (type==RecipeType.CAMPFIRE_COOKING) return new ItemStack(Items.CAMPFIRE);
        if (type==RecipeType.STONECUTTING) return new ItemStack(Items.STONECUTTER);
        if (type==RecipeType.SMITHING) return new ItemStack(Items.SMITHING_TABLE);
        return ItemStack.EMPTY;
    }

    private ItemStack option(Ingredient ingredient) {
        var items = ingredient.getItems();
        return items.length == 0 ? ItemStack.EMPTY : items[Math.floorMod(minecraft.level.getGameTime()/30, items.length)];
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        if (mx<x || mx>=x+160 || my<y+25 || my>=y+151 || restoring!=null || dy==0)
            return super.mouseScrolled(mx,my,dx,dy);
        if (dy<0 && next.active) { scan.next(); refresh(0); }
        if (dy>0 && prev.active) { scan.previous(); refresh(0); }
        return true;
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1 && mx >= x && mx < x+300 && my >= y+25 && my < y+130 && !trail.isEmpty()) {
            goBack();
            return true;
        }
        if (!catalog && button == 0 && columns > 0 && columns <= 3 && slots.size() <= columns * 3) {
            for (int i=0; i<slots.size(); i++) {
                int sx=x+169+i%columns*19, sy=y+48+i/columns*19;
                if (mx<sx || mx>=sx+16 || my<sy || my>=sy+16) continue;
                var item = option(slots.get(i));
                if (item.isEmpty()) break;
                follow(item);
                return true;
            }
        }
        return super.mouseClicked(mx,my,button);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
        g.fill(x - 4, y - 2, x + 306, y + 176, 0xf0161b22);
        g.fill(x + 160, y + 26, x + 161, y + 171, 0xff435360);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        ItemStack hover = ItemStack.EMPTY;
        g.drawCenteredString(font, page, x + 79, y + 137, 0xffffff);
        if (!catalog) g.drawString(font, materialLabel, x + 88, y + 159, 0xb2dedb);
        for (int i = 0; i < scan.count(); i++) {
            int left=x+4+19*(i%COLS), top=y+28+20*(i/COLS);
            if (i==selected) g.renderOutline(left-1,top-1,20,20,0xffffcc77);
            g.renderItem(icons[i],left+1,top+1);
            if (mx>=left && mx<left+18 && my>=top && my<top+18) hover=icons[i];
        }
        if (scan.count()>0 && catalog) {
            var item=icons[selected];
            g.renderItem(item,x+224,y+34);
            g.drawCenteredString(font,font.plainSubstrByWidth(item.getHoverName().getString(),128),x+232,y+58,0xffdc98);
            String id=BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
            g.drawCenteredString(font,font.plainSubstrByWidth(id,128),x+232,y+73,0xb2dedb);
            if (mx>=x+166 && mx<x+299 && my>=y+70 && my<y+86) g.renderTooltip(font,Component.literal(id),mx,my);
        } else if (scan.count()>0) {
            int left=x+169;
            if (!stationIcon.isEmpty()) g.renderItem(stationIcon,left,y+26);
            g.drawString(font,stationLabel,left+(stationIcon.isEmpty()?0:20),y+31,0xffdc98);
            boolean fits = columns > 0 && columns <= 3 && slots.size() <= columns * 3;
            if (!fits || slots.isEmpty()) g.drawWordWrap(font, tr("custom"), left, y + 55, 65, 0xffffff);
            else for (int i = 0; i < slots.size(); i++) {
                int sx = left + i % columns * 19, sy = y + 48 + i / columns * 19;
                g.fill(sx - 1, sy - 1, sx + 17, sy + 17, 0xff36414d);
                var item = option(slots.get(i));
                if (item.isEmpty()) continue;
                g.renderItem(item, sx, sy);
                if (process == null && batches > 1)
                    g.renderItemDecorations(font,item,sx,sy,Integer.toString(batches));
                if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) hover = item;
            }
            g.drawString(font, "→", left + 72, y + 71, 0xffffff);
            var output = icons[selected];
            if (process == null) {
                g.drawCenteredString(font,"×"+batches,x+205,y+137,0xffffff);
                g.drawCenteredString(font,"×"+(long)batches*output.getCount(),left+106,y+89,0xb2dedb);
            }
            g.renderItem(output, left + 98, y + 66);
            g.renderItemDecorations(font, output, left + 98, y + 66);
            if (mx >= left + 98 && mx < left + 114 && my >= y + 66 && my < y + 82) hover = output;
            g.drawString(font,font.plainSubstrByWidth(output.getHoverName().getString(),130),left,y+111,0xaac1d3);
            if (mx >= left && mx < left + 132 && my >= y + 110 && my < y + 122)
                g.renderTooltip(font, Component.literal(recipeId), mx, my);
        }
        if (!hover.isEmpty()) g.renderTooltip(font, hover, mx, my);
    }
}
