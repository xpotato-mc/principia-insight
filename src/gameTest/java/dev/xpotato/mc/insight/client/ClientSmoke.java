package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Performance;
import dev.xpotato.mc.insight.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="principia_insight",value=Dist.CLIENT)
public final class ClientSmoke {
    private static int step;
    private static boolean drawn;
    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        if (!"1".equals(System.getenv("INSIGHT_CLIENT_SMOKE"))) return;
        var mc=Minecraft.getInstance();
        if (mc.getOverlay()!=null || (step==0 && !(mc.screen instanceof TitleScreen))) return;
        if (step==0) {
            var wood=Blocks.OAK_LOG.defaultBlockState();
            java.util.function.IntUnaryOperator duration=y->Felling.duration(new Action.Fall(BlockPos.ZERO,wood,0,
                    net.minecraft.core.Direction.NORTH,true,java.util.List.of(new Action.Part(new BlockPos(0,y,0),wood))));
            if (duration.applyAsInt(4)>=duration.applyAsInt(24) || duration.applyAsInt(70)!=42)
                throw new AssertionError("fall timing");
            if (!RecipeBrowser.station(net.minecraft.world.item.crafting.RecipeType.CRAFTING).is(net.minecraft.world.item.Items.CRAFTING_TABLE)
                    || !RecipeBrowser.station(net.minecraft.world.item.crafting.RecipeType.SMELTING).is(net.minecraft.world.item.Items.FURNACE))
                throw new AssertionError("stations");
            for(int rows:new int[]{3,6}) {
                var inv=new net.minecraft.world.entity.player.Inventory(null);
                var menu=rows==3 ? net.minecraft.world.inventory.ChestMenu.threeRows(1,inv,new net.minecraft.world.SimpleContainer(27))
                        : net.minecraft.world.inventory.ChestMenu.sixRows(1,inv,new net.minecraft.world.SimpleContainer(54));
                var screen=new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu,inv,Component.literal("Chest"));
                screen.init(mc,320,240);
                var controls=screen.children().stream().filter(InventoryActions.class::isInstance)
                        .map(InventoryActions.class::cast).toList();
                if (controls.size()!=7) throw new AssertionError("chest controls missing");
                int top=0,bottom=0;
                for(var button:controls) {
                    int x=button.getX()-screen.getGuiLeft(), y=button.getY()-screen.getGuiTop();
                    if (!button.visible || x<0 || x+button.getWidth()>176) throw new AssertionError("hidden sort controls");
                    if(y>=0 && y+button.getHeight()<=17) top++;
                    if(y>=rows*18+17 && y+button.getHeight()<=rows*18+30) bottom++;
                }
                if(top!=4 || bottom!=3) throw new AssertionError("controls overlap slots");
            }
            var a=new BlockPos(15,64,0);
            var b=a.east();
            var pair=new StorageMemory.Place(Level.OVERWORLD,a,b,Blocks.CHEST);
            var single=new StorageMemory.Place(Level.OVERWORLD,b,b,Blocks.CHEST);
            if(pair.slots()!=54 || single.slots()!=27 || pair.bounds().getXsize()!=2
                    || !pair.overlaps(single) || !single.overlaps(pair)
                    || pair.overlaps(new StorageMemory.Place(Level.NETHER,a,b,Blocks.CHEST))
                    || pair.overlaps(new StorageMemory.Place(Level.OVERWORLD,b.east(),b.east(),Blocks.BARREL)))
                throw new AssertionError("double chest footprint and dimension isolation");
            mc.setScreen(new InsightSettings(mc.screen));
        }
        if (step==10) {
            var stone=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE);
            var slots=new java.util.ArrayList<>(java.util.Collections.nCopies(36,stone.copyWithCount(64)));
            slots.set(4,stone.copyWithCount(61));
            if (RecipeBrowser.planTake(slots,stone,64)!=null || slots.get(4).getCount()!=61)
                throw new AssertionError("insufficient capacity");
            slots.set(35,net.minecraft.world.item.ItemStack.EMPTY);
            var plan=RecipeBrowser.planTake(slots,stone,64);
            if (plan==null || plan[4]!=3 || plan[35]!=61) throw new AssertionError("creative split");
            var apple=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE);
            if (RecipeBrowser.planTake(slots,apple,1)[35]!=1) throw new AssertionError("full hotbar");
            InsightSettings.accept(new dev.xpotato.mc.insight.Inspection.Flags(31,1));
            var labels=mc.screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                    .map(b->((net.minecraft.client.gui.components.Button)b).getMessage().getString()).toList();
            if (!labels.contains(Component.translatable("insight.ore").getString()+" ON")
                    || !labels.contains(Component.translatable("insight.stone").getString()+" OFF")
                    || !labels.contains(Component.translatable("insight.swap").getString()+" "
                    +Component.translatable("insight.locked").getString())) throw new AssertionError("world flags");
        }
        if (step==13) {
            for (int d:new int[]{3,4,15,16,64}) {
                var whole=BuildShell.generate(6,d,0);
                var cells=new java.util.HashSet<>(whole);
                int sum=0;
                for (int i=1;i<=d;i++) sum+=BuildShell.generate(6,d,i).size();
                if (sum!=whole.size() || sum!=cells.size() || cells.contains(BlockPos.ZERO)) throw new AssertionError("sphere layers");
                int c=1-d%2;
                for (var cell:cells) if (!cells.contains(new BlockPos(c-cell.getX(),cell.getY(),cell.getZ()))
                        || !cells.contains(new BlockPos(cell.getZ(),cell.getX(),cell.getY()))) throw new AssertionError("sphere symmetry");
                var ring=BuildShell.generate(3,d,0);
                if (ring.isEmpty() || ring.size()!=BuildShell.generate(4,d,0).size()
                        || ring.size()!=BuildShell.generate(5,d,0).size()) throw new AssertionError("circle planes");
            }
            if (SpawnFloors.light(1,1,0,7)!=null || SpawnFloors.light(0,15,0,7)!=SpawnFloors.Mark.LATER
                    || SpawnFloors.light(7,7,15,7)!=SpawnFloors.Mark.NOW || SpawnFloors.light(8,8,15,7)!=null)
                throw new AssertionError("spawn thresholds");
            if (!FieldTools.aligned(.4,.1,60,1) || FieldTools.aligned(.1,0,60,1)
                    || FieldTools.aligned(.3,.5,60,1) || FieldTools.aligned(.4,0,30,1)
                    || FieldTools.aligned(.4,0,60,.7)) throw new AssertionError("bridge aim");
            if (!FieldTools.dimensions(BlockPos.ZERO,new BlockPos(-3,0,4)).equals("4 × 1 × 5  |  5.0 m"))
                throw new AssertionError("measurement");
            for (int width:new int[]{320,389,390,480}) {
                var panel=HudLayout.perf(width,240,1);
                if (HudLayout.info(width,240,140,54,1).intersects(panel)) throw new AssertionError("HUD overlap");
            }
            mc.setScreen(new HudLayout(mc.screen));
        }
        if (step==18) {
            if (!(mc.screen instanceof HudLayout)) throw new AssertionError("HUD editor");
            mc.screen.onClose();
        }
        if (step==20) {
            if (!(mc.screen instanceof InsightSettings)) throw new AssertionError("settings");
            var before=PerformanceHud.label().getString();
            for (int width:new int[]{320,389,390,480}) {
                int top=PerformanceHud.panelY(width);
                if (top!=(width<390?70:6) || PerformanceHud.effectOffset(width,2,true)+1!=top+39+5
                        || PerformanceHud.effectOffset(width,2,false)!=0)
                    throw new AssertionError("fixed HUD and status effect spacing");
                for (int style:new int[]{0,1,3})
                    if (PerformanceHud.effectOffset(width,style,true)!=0) throw new AssertionError("vanilla effects");
            }
            PerformanceHud.cycle();
            if (PerformanceHud.label().getString().equals(before)) throw new AssertionError("metrics");
            mc.setScreen(new KeyAtlas(mc.screen));
        }
        if (step==40) {
            if (!(mc.screen instanceof KeyAtlas)) throw new AssertionError("atlas");
            KeyAtlas.switchLayout();
            mc.setScreen(new KeyAtlas(mc.screen));
        }
        if (step==60) {
            mc.setScreen(new Screen(Component.empty()) {
                @Override public void render(GuiGraphics g,int x,int y,float delta) {
                    if (drawn) return;
                    PerformanceHud.clear();
                    long now=System.nanoTime();
                    if (PerformanceHud.fresh(now)) throw new AssertionError("stale after logout");
                    PerformanceHud.panel(g,1,62,now);
                    Performance.receive.accept(new Performance(19.8f,21.4f,20f));
                    now=System.nanoTime();
                    if (!PerformanceHud.fresh(now) || PerformanceHud.fresh(now+5_000_000_000L))
                        throw new AssertionError("sample lifetime");
                    PerformanceHud.panel(g,2,58,now);
                    PerformanceHud.panel(g,3,25,now);
                    Performance.receive.accept(new Performance(Float.NaN,20f,20f));
                    if (PerformanceHud.fresh(System.nanoTime())) throw new AssertionError("invalid sample");
                    TargetHud.frame(g,94,6,150,59);
                    TargetHud.bar(g,137,92,7,20);
                    TargetHud.effects(g,137,new dev.xpotato.mc.insight.Inspection.Effects(java.util.UUID.randomUUID(),
                            java.util.List.of(net.minecraft.resources.ResourceLocation.withDefaultNamespace("poison"),
                            net.minecraft.resources.ResourceLocation.withDefaultNamespace("regeneration")),2));
                    var buffers=mc.renderBuffers().bufferSource();
                    net.minecraft.client.renderer.LevelRenderer.renderLineBox(g.pose(),buffers.getBuffer(Selection.OCCLUDED),
                            new net.minecraft.world.phys.AABB(1,1,1,3,3,3),1f,.8f,.2f,.24f);
                    buffers.endBatch(Selection.OCCLUDED);
                    drawn=true;
                }
            });
        }
        if (step>60 && drawn) {
            com.mojang.logging.LogUtils.getLogger().info("INSIGHT_CLIENT_OK");
            mc.stop();
        }
        step++;
    }
}
