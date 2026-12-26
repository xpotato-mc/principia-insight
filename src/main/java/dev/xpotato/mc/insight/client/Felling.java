package dev.xpotato.mc.insight.client;

import com.mojang.math.Axis;
import dev.xpotato.mc.insight.Action;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

final class Felling {
    private record Motion(Action.Fall fall, long start) {}
    private static final ArrayDeque<Motion> motions = new ArrayDeque<>();
    private static final int DURATION = 14;

    static void clear() {
        motions.clear();
        Selection.clear();
    }

    static void input(Minecraft mc) {
        if (mc.level == null || mc.player == null) { clear(); return; }
        while (!motions.isEmpty() && mc.level.getGameTime()-motions.peek().start >= DURATION) motions.remove();
    }

    static void show(Action.Fall fall) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.isLoaded(fall.base())) return;
        if (motions.size() >= 8) motions.remove();
        motions.add(new Motion(fall,level.getGameTime()));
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
            float t = (mc.level.getGameTime()-motion.start+e.getPartialTick().getGameTimeDeltaPartialTick(false))/DURATION;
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
            pose.popPose();
        }
    }
}
