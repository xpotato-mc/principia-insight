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

public final class ClientSmoke implements net.fabricmc.api.ClientModInitializer {
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc->tick());
    }
    private static int step;
    private static boolean drawn;
    public static void tick() {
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
                    int x=button.getX()-screen.leftPos, y=button.getY()-screen.topPos;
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
        if (step>=61 && drawn) {
            world(mc);
            return;
        }
        step++;
    }

    private static int phase,wait;
    private static BlockPos platform;
    private static volatile boolean placed;
    private static net.minecraft.client.gui.components.Button button(Screen screen,String label) {
        for (var child : screen.children())
            if(child instanceof net.minecraft.client.gui.components.Button b && b.visible && b.active
                    && b.getMessage().getString().equals(label)) return b;
        return null;
    }
    private static void world(Minecraft mc) {
        if(++wait>2000) throw new AssertionError("world smoke phase "+phase+" screen "+mc.screen);
        if(phase==0) {
            phase++;
            mc.options.renderDistance().set(3);
            mc.options.simulationDistance().set(5);
            var settings=new net.minecraft.world.level.LevelSettings("Insight CI",
                    net.minecraft.world.level.GameType.SURVIVAL,false,net.minecraft.world.Difficulty.PEACEFUL,
                    true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("insight-ci-"+java.util.UUID.randomUUID(),settings,
                    new net.minecraft.world.level.levelgen.WorldOptions(42L,false,false),
                    net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions,new TitleScreen());
            return;
        }
        if(mc.player==null || mc.level==null || mc.player.tickCount<20) return;
        if(phase==1) {
            if(mc.screen!=null) return;
            platform=mc.player.blockPosition().atY(250);
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(id);
                server.overworld().setBlockAndUpdate(platform,Blocks.STONE.defaultBlockState());
                p.teleportTo(platform.getX()+.5,251,platform.getZ()+.9);
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(Blocks.COBBLESTONE,3));
            });
            FieldTools.xyz.set(true);
            FieldTools.biome.set(true);
            FieldTools.dark.set(true);
            phase=10;
            return;
        }
        if(phase==10) {
            var player=mc.player;
            if (!player.onGround() || player.getY()!=251 || player.getMainHandItem().getCount()!=3
                    || !mc.level.getBlockState(platform).is(Blocks.STONE)) return;
            player.setYRot(0);
            player.setXRot(60);
            player.input.shiftKeyDown=false;
            player.setShiftKeyDown(false);
            mc.hitResult=player.pick(player.blockInteractionRange(),1,false);
            FieldTools.bridge.set(false);
            if (FieldTools.useTarget(mc.hitResult)!=mc.hitResult) throw new AssertionError("disabled bridge");
            FieldTools.bridge.set(true);
            var real=new net.minecraft.world.phys.BlockHitResult(platform.getCenter(),net.minecraft.core.Direction.UP,platform,false);
            if (FieldTools.useTarget(real)!=real || player.isShiftKeyDown()) throw new AssertionError("normal use priority");
            if (FieldTools.bridgeTarget(mc)==null) throw new AssertionError("bridge target: shift="+player.isShiftKeyDown()
                    +" hit="+mc.hitResult.getType()+" view="+player.getLookAngle()+" facing="+player.getDirection()
                    +" stack="+player.getMainHandItem()+" block="+Blocks.COBBLESTONE.getClass()
                    +" collision="+mc.level.noCollision(player,new net.minecraft.world.phys.AABB(platform.south()))
                    +" build="+player.mayBuild()+" range="+player.blockInteractionRange());
            net.minecraft.client.KeyMapping.click(mc.options.keyUse.getDefaultKey());
            phase=11;
            return;
        }
        if(phase==11) {
            var server=mc.getSingleplayerServer();
            var id=mc.player.getUUID();
            if (!placed) {
                server.execute(()->{
                    var p=server.getPlayerList().getPlayer(id);
                    placed=server.overworld().getBlockState(platform.south()).is(Blocks.COBBLESTONE)
                            && server.overworld().isEmptyBlock(platform.south(2))
                            && p.getMainHandItem().getCount()==2;
                });
                return;
            }
            com.mojang.logging.LogUtils.getLogger().info("INSIGHT_BRIDGE_OK");
            var foot=platform.above();
            var zombie=net.minecraft.world.entity.EntityType.ZOMBIE;
            var spider=net.minecraft.world.entity.EntityType.SPIDER;
            var enderman=net.minecraft.world.entity.EntityType.ENDERMAN;
            if (SpawnFloors.check(mc.level,foot,zombie)==null || SpawnFloors.check(mc.level,foot,spider)==null
                    || SpawnFloors.check(mc.level,foot,enderman)==null) throw new AssertionError("open floor");
            mc.level.setBlock(foot.east(),Blocks.STONE.defaultBlockState(),2);
            if (SpawnFloors.check(mc.level,foot,spider)!=null || SpawnFloors.check(mc.level,foot,zombie)==null)
                throw new AssertionError("spider clearance");
            mc.level.setBlock(foot.east(),Blocks.AIR.defaultBlockState(),2);
            mc.level.setBlock(foot.above(2),Blocks.STONE.defaultBlockState(),2);
            if (SpawnFloors.check(mc.level,foot,enderman)!=null || SpawnFloors.check(mc.level,foot,zombie)==null)
                throw new AssertionError("enderman clearance");
            mc.level.setBlock(foot.above(2),Blocks.AIR.defaultBlockState(),2);
            com.mojang.logging.LogUtils.getLogger().info("INSIGHT_SPAWN_CLEARANCE_OK");
            phase=1;
            var browser=new RecipeBrowser();
            browser.search("=minecraft:paper");
            mc.setScreen(browser);
            phase++;
            return;
        }
        if(phase==2) {
            var star=button(mc.screen,"☆");
            if(star==null) return;
            star.onPress();
            if(PrincipiaClient.stars.get().isEmpty()) throw new AssertionError("favorite missing");
            mc.screen.onClose();
            if(!PrincipiaClient.history.get().contains("=minecraft:paper")) throw new AssertionError("history");
            var beforeHistory=new RecipeBrowser();
            beforeHistory.search("=minecraft:stone");
            mc.setScreen(beforeHistory);
            var history=new InsightSettings(beforeHistory,true);
            mc.setScreen(history);
            button(history,Component.translatable("insight.recipe_mode").getString()+"  /  =minecraft:paper").onPress();
            if(mc.screen!=beforeHistory) throw new AssertionError("history parent");
            button(beforeHistory,Component.translatable("insight.back").getString()).onPress();
            if(beforeHistory.children().stream().noneMatch(c->c instanceof net.minecraft.client.gui.components.EditBox e
                    && e.getValue().equals("=minecraft:stone"))) throw new AssertionError("history back");
            mc.setScreen(new InsightSettings(new RecipeBrowser()));
            phase++;
            return;
        }
        var name=Component.translatable("insight.ore").getString();
        if(phase==3) {
            var ore=button(mc.screen,name+" OFF");
            if(ore==null) return;
            ore.onPress();
            phase++;
            return;
        }
        if(phase==4 && button(mc.screen,name+" ON")!=null) {
            phase++;
            com.mojang.logging.LogUtils.getLogger().info("INSIGHT_WORLD_OK");
            com.mojang.logging.LogUtils.getLogger().info("INSIGHT_CLIENT_OK");
            mc.stop();
        }
    }
}
