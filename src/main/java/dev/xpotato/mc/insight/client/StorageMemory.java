package dev.xpotato.mc.insight.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class StorageMemory {
    private record Place(ResourceKey<Level> world,BlockPos pos,Block block,int slots) {}
    private record Snapshot(Map<Item,Integer> counts,long seen) {}
    private static final LinkedHashMap<Place,Snapshot> history=new LinkedHashMap<>();
    private static ModConfigSpec.BooleanValue remember;
    private static Place pending,open,marker;
    private static long deadline,expires;
    private static int menuId;

    static void configure(ModConfigSpec.Builder builder) {
        remember=builder.define("rememberStorage",true);
        NeoForge.EVENT_BUS.addListener(StorageMemory::click);
        NeoForge.EVENT_BUS.addListener(StorageMemory::opened);
        NeoForge.EVENT_BUS.addListener(StorageMemory::closed);
        NeoForge.EVENT_BUS.addListener(StorageMemory::outline);
    }

    static boolean enabled() { return remember.get(); }
    static void clear() { pending=open=marker=null; history.clear(); }

    private static Place place(Level level,BlockPos pos) {
        if(!level.isLoaded(pos)) return null;
        var state=level.getBlockState(pos);
        var block=state.getBlock();
        int slots=27;
        if(block==Blocks.CHEST || block==Blocks.TRAPPED_CHEST) {
            var type=state.getValue(ChestBlock.TYPE);
            if(type!=ChestType.SINGLE) {
                slots=54;
                if(type==ChestType.LEFT) pos=pos.relative(ChestBlock.getConnectedDirection(state));
            }
        } else if(block!=Blocks.BARREL) return null;
        return new Place(level.dimension(),pos.immutable(),block,slots);
    }

    private static void click(PlayerInteractEvent.RightClickBlock e) {
        if(!e.getLevel().isClientSide || !enabled()) return;
        pending=place(e.getLevel(),e.getPos());
        deadline=net.minecraft.Util.getMillis()+1500;
    }

    private static void opened(ScreenEvent.Opening e) {
        var candidate=pending;
        pending=null;
        open=null;
        if(candidate==null || net.minecraft.Util.getMillis()>deadline ||
                !(e.getNewScreen() instanceof ContainerScreen box) ||
                box.getMenu().getRowCount()*9!=candidate.slots) return;
        open=candidate;
        menuId=box.getMenu().containerId;
    }

    private static void closed(ScreenEvent.Closing e) {
        var mc=Minecraft.getInstance();
        var key=open;
        open=null;
        if(key==null || !enabled() || mc.level==null || !(e.getScreen() instanceof ContainerScreen screen)
                || screen.getMenu().containerId!=menuId || !key.equals(place(mc.level,key.pos))) return;
        var counts=new HashMap<Item,Integer>();
        for(int i=0;i<key.slots;i++) {
            var stack=screen.getMenu().getSlot(i).getItem();
            if(!stack.isEmpty()) counts.merge(stack.getItem(),stack.getCount(),Integer::sum);
        }
        history.remove(key);
        if(counts.isEmpty()) return;
        history.put(key,new Snapshot(counts,net.minecraft.Util.getMillis()));
        if(history.size()>128) history.pollFirstEntry();
    }

    static void find(Item item) {
        var mc=Minecraft.getInstance();
        marker=null;
        if(mc.player==null || mc.level==null || !enabled()) return;
        double best=64*64;
        for(var entry:history.entrySet()) {
            var key=entry.getKey();
            if(key.world!=mc.level.dimension() || !entry.getValue().counts.containsKey(item)) continue;
            double d=key.pos.distToCenterSqr(mc.player.position());
            if(d<=best && key.equals(place(mc.level,key.pos))) { best=d; marker=key; }
        }
        if(marker==null) {
            mc.player.displayClientMessage(Component.translatable("principia.search.miss"),true);
            return;
        }
        var data=history.get(marker);
        long now=net.minecraft.Util.getMillis();
        expires=now+10000;
        mc.player.displayClientMessage(Component.translatable("principia.search.found",
                marker.pos.toShortString(),data.counts.get(item),(now-data.seen)/1000),true);
    }

    private static void outline(RenderLevelStageEvent e) {
        if(marker==null || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc=Minecraft.getInstance();
        if(net.minecraft.Util.getMillis()>expires || mc.level==null || marker.world!=mc.level.dimension()
                || !marker.equals(place(mc.level,marker.pos))) { marker=null; return; }
        var eye=e.getCamera().getPosition();
        var box=new AABB(marker.pos).inflate(.01).move(-eye.x,-eye.y,-eye.z);
        var buffers=mc.renderBuffers().bufferSource();
        if(PrincipiaClient.throughBlocks.get()) {
            LevelRenderer.renderLineBox(e.getPoseStack(),buffers.getBuffer(Selection.OCCLUDED),box,1f,.8f,.2f,.65f);
            buffers.endBatch(Selection.OCCLUDED);
        }
        LevelRenderer.renderLineBox(e.getPoseStack(),buffers.getBuffer(RenderType.lines()),box,1f,.8f,.2f,1f);
    }
}
