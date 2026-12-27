package dev.xpotato.mc.insight.client;

import com.mojang.math.Axis;
import dev.xpotato.mc.insight.Action;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class Felling {
    private record Motion(Action.Fall fall, long start, int duration) {}
    private static final ArrayDeque<Motion> motions = new ArrayDeque<>();
    static int duration(Action.Fall fall) {
        int height=fall.height(), radius=0;
        for (var part:fall.parts()) {
            var pos=part.offset();
            height=Math.max(height,pos.getY()+1);
            radius=Math.max(radius,Math.max(Math.abs(pos.getX()),Math.abs(pos.getZ())));
        }
        double ticks=14*Math.sqrt(Math.max(1,height)/5.0)+Math.min(5,radius*.6)+Math.min(4,fall.parts().size()/60.0);
        return Math.clamp(Math.round(ticks),12,42);
    }

    static void clear() {
        motions.clear();
        Selection.clear();
    }

    static void input(Minecraft mc) {
        if (mc.level == null || mc.player == null) { clear(); return; }
        if (!motions.isEmpty()) motions.removeIf(m -> mc.level.getGameTime()-m.start >= m.duration);
    }

    static void show(Action.Fall fall) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.isLoaded(fall.base())) return;
        for (var it=motions.iterator();it.hasNext();) {
            var old=it.next().fall;
            if (!old.base().equals(fall.base())) continue;
            it.remove();
            if (!fall.moving() && !old.moving() && !fall.parts().isEmpty()) {
                var combined=new java.util.ArrayList<>(old.parts());
                if (combined.size()+fall.parts().size()<=Action.MAX_PARTS) combined.addAll(fall.parts());
                fall=new Action.Fall(fall.base(),fall.state(),fall.height(),fall.direction(),false,combined);
            }
            break;
        }
        if (motions.size() >= 8) motions.remove();
        motions.add(new Motion(fall,level.getGameTime(),fall.moving()?duration(fall):60));
    }

    static void render(RenderLevelStageEvent e) {
        if (motions.isEmpty() || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        var camera = e.getCamera().getPosition();
        var pose = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (var motion : motions) {
            var f = motion.fall;
            var base = f.base();
            if (!mc.level.isLoaded(base)) continue;
            float t = (mc.level.getGameTime()-motion.start+e.getPartialTick().getGameTimeDeltaPartialTick(false))/motion.duration;
            if (!f.moving()) t=0;
            if (t < 0 || t >= 1) continue;
            float angle = 90*t*t;
            int light = LevelRenderer.getLightColor(mc.level,base);
            pose.pushPose();
            pose.translate(base.getX()+0.5+0.5*f.direction().getStepX()-camera.x,base.getY()-camera.y,
                    base.getZ()+0.5+0.5*f.direction().getStepZ()-camera.z);
            pose.mulPose(Axis.ZP.rotationDegrees(-angle*f.direction().getStepX()));
            pose.mulPose(Axis.XP.rotationDegrees(angle*f.direction().getStepZ()));
            pose.translate(-0.5-0.5*f.direction().getStepX(),0,-0.5-0.5*f.direction().getStepZ());
            for (int i=0;i<f.height();i++) {
                mc.getBlockRenderer().renderSingleBlock(f.state(),pose,buffers,light,OverlayTexture.NO_OVERLAY);
                pose.translate(0,1,0);
            }
            pose.translate(0,-f.height(),0);
            for (var leaf:f.parts()) {
                var offset=leaf.offset();
                pose.pushPose();
                pose.translate(offset.getX(),offset.getY(),offset.getZ());
                mc.getBlockRenderer().renderSingleBlock(leaf.state(),pose,buffers,light,OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            pose.popPose();
        }
    }
}
