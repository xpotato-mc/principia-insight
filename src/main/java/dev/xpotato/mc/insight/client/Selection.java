package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Action;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.network.PacketDistributor;

final class Selection {
    // Only draw fragments behind terrain. Never write depth or change the normal outline pass.
    static final RenderType OCCLUDED=RenderType.create("insight_occluded_preview",
            DefaultVertexFormat.POSITION_COLOR_NORMAL,VertexFormat.Mode.LINES,65536,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setDepthTestState(RenderStateShard.GREATER_DEPTH_TEST)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(false));
    private static Action.Preview preview;
    private static int serial, request, start;
    private static Item tool;
    private static int slot;
    private static BlockPos root, current;
    private static final java.util.BitSet completed=new java.util.BitSet();
    private static boolean rendered, started, running;

    private static boolean enabled;
    private static net.minecraft.core.Direction face;
    private static int nextRequest;

    static void clear() {
        enabled=false;
        nextRequest=0;
        reset();
    }

    private static void reset() {
        preview = null;
        tool = null;
        root = current = null;
        completed.clear();
        request = 0;
        rendered = started = running = false;
    }

    private static boolean ready(Minecraft mc) {
        return mc.player!=null && mc.level!=null && mc.screen==null && mc.isWindowActive()
                && !mc.options.hideGui && !mc.player.isShiftKeyDown();
    }

    private static void cancel(Minecraft mc) {
        if (mc.player!=null && mc.player.connection.hasChannel(Action.TYPE))
            PacketDistributor.sendToServer(new Action(0,BlockPos.ZERO,false));
        reset();
    }

    private static boolean sameTool(Minecraft mc) {
        return mc.player.getInventory().selected==slot && mc.player.getMainHandItem().is(tool);
    }

    static void tick(Minecraft mc) {
        boolean press = PrincipiaClient.chain.consumeClick();
        if (mc.player==null || mc.level==null || !mc.player.connection.hasChannel(Action.TYPE)) {
            clear();
            return;
        }
        if (press && mc.screen==null) {
            enabled=!enabled;
            mc.player.displayClientMessage(Component.translatable(enabled?"insight.chain_on":"insight.chain_off"),true);
            if (!enabled && request!=0) cancel(mc);
        }
        if (!enabled) return;
        // Never retarget a confirmed job, including its server-side pause window.
        if (started) {
            if (mc.player.isShiftKeyDown() || (!running && !ready(mc))) cancel(mc);
            return;
        }
        if (!ready(mc) || !(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType()!=HitResult.Type.BLOCK || mc.player.getMainHandItem().isEmpty()
                || mc.player.isCreative() || mc.player.isSpectator()) {
            if (request!=0) cancel(mc);
            return;
        }
        int now=mc.player.tickCount;
        if (request!=0) {
            if (matches(hit) && sameTool(mc) && now-start<95) return;
            cancel(mc);
        }
        if (now<nextRequest) return;
        nextRequest=now+5;
        face=hit.getDirection();
        if (++serial==0) serial++;
        request = serial;
        root = hit.getBlockPos();
        tool = mc.player.getMainHandItem().getItem();
        slot = mc.player.getInventory().selected;
        start = mc.player.tickCount;
        PacketDistributor.sendToServer(new Action(request,root,false));
    }

    private static boolean matches(BlockHitResult hit) {
        return hit.getType()==HitResult.Type.BLOCK && root.equals(hit.getBlockPos()) && face==hit.getDirection();
    }

    static void receive(Action.Preview reply) {
        if (request==0 || reply.id()!=request) return;
        if (reply.targets().isEmpty()) {
            var p = Minecraft.getInstance().player;
            if (p!=null && preview==null) nextRequest=Math.max(nextRequest,p.tickCount+10);
            reset();
        } else if (started && reply.targets().size()==1 && preview!=null) {
            var pos=reply.targets().getFirst();
            if (root.equals(pos)) {
                running=true;
                completed.set(0);
            } else if (running && preview.targets().contains(pos)) {
                if (current!=null && !current.equals(pos)) completed.set(preview.targets().indexOf(current));
                current=pos;
            }
        } else if (!running && reply.targets().getFirst().equals(root)) preview=reply;
    }

    static void attack(LeftClickBlock e) {
        if (!e.getEntity().level().isClientSide || request==0 || started || e.getAction()!=LeftClickBlock.Action.START) return;
        var mc = Minecraft.getInstance();
        if (!rendered || !ready(mc) || e.getEntity()!=mc.player || !sameTool(mc)
                || !(mc.hitResult instanceof BlockHitResult hit) || !matches(hit) || mc.player.tickCount-start>=100 || !root.equals(e.getPos())) {
            cancel(mc);
            return;
        }
        started = true;
        PacketDistributor.sendToServer(new Action(request,root,true));
    }

    static void render(RenderLevelStageEvent e) {
        if (preview==null || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        if (!ready(mc)) return;
        if (PrincipiaClient.throughBlocks.get()) outlines(e,mc,OCCLUDED,true);
        outlines(e,mc,RenderType.lines(),false);
    }

    private static void outlines(RenderLevelStageEvent e,Minecraft mc,RenderType type,boolean hidden) {
        var camera = e.getCamera().getPosition();
        var buffers=mc.renderBuffers().bufferSource();
        var lines=buffers.getBuffer(type);
        int i=0;
        for (var pos : preview.targets()) {
            boolean leaf = preview.logs()>0 && i>=preview.logs();
            i++;
            if (completed.get(i-1) || !mc.level.isLoaded(pos)) continue;
            if (mc.level.isEmptyBlock(pos)) {
                if (running) completed.set(i-1);
                continue;
            }
            boolean active=pos.equals(current);
            var box = new AABB(pos).inflate(0.003).move(-camera.x,-camera.y,-camera.z);
            if (active) {
                LevelRenderer.renderLineBox(e.getPoseStack(),lines,box.inflate(.008),.55f,.98f,1f,hidden?.85f:1f);
                continue;
            }
            LevelRenderer.renderLineBox(e.getPoseStack(),lines,box,i==1 ? 1f : 0.2f,
                    leaf ? 1f : 0.82f,i==1 ? 0.15f : leaf ? 0.4f : 1f,hidden ? (i==1 ? .46f : leaf ? .12f : .24f) : .95f);
            if (!hidden && i==1) rendered=true;
        }
        if (hidden) buffers.endBatch(type);
    }

    static void hud(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (preview==null || running || !ready(mc)) return;
        var text = started ? Component.translatable("insight.working",PrincipiaClient.chain.getTranslatedKeyMessage())
                : Component.translatable("insight.preview",preview.targets().size());
        g.drawCenteredString(mc.font,text,g.guiWidth()/2,g.guiHeight()/2+18,0xffdc98);
    }
}
