package dev.xpotato.mc.insight.client;

import java.util.ArrayList;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.*;

final class FieldTools {
    static ClientPlatform.Toggle xyz,biome,dark,bridge;
    static ClientPlatform.Mode guide,diameter,layer,profile;
    static KeyMapping measureKey,bridgeKey;
    private static BlockPos first,last;
    private static BlockHitResult candidate;
    private static final ArrayList<SpawnFloors.Floor> floors=new ArrayList<>();
    private static int nextUse;
    private static java.lang.ref.WeakReference<Object> world=new java.lang.ref.WeakReference<>(null);

    static void tick(Minecraft mc) {
        var p=mc.player;
        if (world.get()!=mc.level || p==null) {
            first=last=null;
            floors.clear();
            nextUse=0;
            world=new java.lang.ref.WeakReference<>(mc.level);
        }
        candidate=null;
        boolean measure=measureKey.consumeClick(),place=bridgeKey.consumeClick();
        while (measureKey.consumeClick()) {}
        while (bridgeKey.consumeClick()) {}
        if (p==null || mc.level==null || mc.screen!=null || !p.isAlive() || p.isSpectator()) return;
        if (measure) {
            if (p.isShiftKeyDown()) first=last=null;
            else if (target(mc)!=null) {
                if (guide.get()>=3 || first==null || last!=null) { first=target(mc); last=null; }
                else last=target(mc);
            }
        }
        if (!dark.get()) floors.clear();
        else if (p.tickCount%10==0) SpawnFloors.scan(mc.level,p.blockPosition(),profile.get(),floors);
        if (!bridge.get() || mc.options.hideGui || mc.gameMode==null) return;
        bridgeInput(mc,place);
    }

    static void bridgeInput(Minecraft mc,boolean place) {
        var p=mc.player;
        candidate=bridgeTarget(mc);
        if (place && candidate!=null && p.tickCount>=nextUse && !mc.options.keyUse.isDown()) {
            nextUse=p.tickCount+4;
            var result=mc.gameMode.useItemOn(p,InteractionHand.MAIN_HAND,candidate);
            if (result.shouldSwing()) p.swing(InteractionHand.MAIN_HAND);
            candidate=null;
        }
    }

    private static BlockPos target(Minecraft mc) {
        return mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    static boolean aligned(double edge,double lateral,float pitch,double dot) {
        return edge>=.25 && edge<=.8 && Math.abs(lateral)<.43 && pitch>=45 && pitch<=85 && dot>.94;
    }

    static BlockHitResult bridgeTarget(Minecraft mc) {
        var p=mc.player;
        var level=mc.level;
        var stack=p.getMainHandItem();
        if (!p.isShiftKeyDown() || !p.onGround() || p.isPassenger() || p.isUsingItem() || p.getAbilities().flying
                || !p.mayBuild() || p.getCooldowns().isOnCooldown(stack.getItem())
                || !(stack.getItem() instanceof BlockItem item) || item.getBlock().getClass()!=Block.class
                || mc.hitResult==null || mc.hitResult.getType()!=HitResult.Type.MISS) return null;
        var dir=p.getDirection();
        var base=BlockPos.containing(p.getX(),p.getY()-.01,p.getZ());
        if (level.isEmptyBlock(base)) base=base.relative(dir.getOpposite());
        var out=base.relative(dir);
        var normal=Vec3.atLowerCornerOf(dir.getNormal());
        var delta=p.position().subtract(Vec3.atCenterOf(base));
        var view=p.getLookAngle().multiply(1,0,1).normalize();
        if (!aligned(delta.dot(normal),delta.x*normal.z-delta.z*normal.x,p.getXRot(),view.dot(normal))
                || !level.isLoaded(out) || !level.getWorldBorder().isWithinBounds(out)
                || !level.isEmptyBlock(out) || !level.isEmptyBlock(out.above())
                || !level.getBlockState(base).isCollisionShapeFullBlock(level,base)
                || level.getBlockState(base).hasBlockEntity()
                || !item.getBlock().defaultBlockState().isCollisionShapeFullBlock(level,out)
                || !level.noCollision(p,new AABB(out))) return null;
        var point=Vec3.atCenterOf(base).add(normal.scale(.5)).add(0,.45,0);
        if (p.getEyePosition().distanceTo(point)>p.blockInteractionRange()) return null;
        return new BlockHitResult(point,dir,base,false);
    }

    private static java.util.List<AABB> shell() {
        int d=diameter.get();
        return BuildShell.boxes(first,guide.get(),d,guide.get()==6?Math.min(layer.get(),d):0);
    }

    static String dimensions(BlockPos a,BlockPos b) {
        long x=Math.abs(a.getX()-b.getX())+1L,y=Math.abs(a.getY()-b.getY())+1L,z=Math.abs(a.getZ()-b.getZ())+1L;
        return x+" × "+y+" × "+z+"  |  "+String.format(java.util.Locale.ROOT,"%.1f m",Math.sqrt(a.distSqr(b)));
    }

    private static BlockPos end(Minecraft mc) {
        return last!=null ? last : target(mc)!=null ? target(mc) : first;
    }

    static void hud(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.level==null || mc.screen!=null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        if (!xyz.get() && !biome.get() && !dark.get() && first==null) return;
        var pos=mc.player.blockPosition();
        var lines=new ArrayList<String>(4);
        if (!mc.showOnlyReducedInfo()) {
            if (xyz.get()) lines.add("XYZ  "+pos.toShortString());
            if (biome.get()) mc.level.getBiome(pos).unwrapKey().ifPresent(k->{
                var id=k.location();
                lines.add(Component.translatableWithFallback(id.toLanguageKey("biome"),id.toString()).getString());
            });
        }
        if (first!=null && guide.get()>=3) {
            int d=diameter.get();
            String slice=guide.get()==6 && layer.get()>0?" Y "+Math.min(layer.get(),d)+"/"+d:"";
            lines.add(Component.translatable("insight.shell_hint",d,shell().size()).getString()+slice);
        } else if (first!=null) lines.add(dimensions(first,end(mc)));
        if (dark.get()) lines.add(Component.translatable("insight.light_hint",SpawnFloors.TYPES.get(profile.get()).getDescription()).getString());
        if (lines.isEmpty()) return;
        int w=Math.min(g.guiWidth()-12,Math.max(100,lines.stream().mapToInt(mc.font::width).max().orElse(0)+12));
        int h=lines.size()*12+6;
        var rect=HudLayout.info(g.guiWidth(),g.guiHeight(),w,h,PerformanceHud.style());
        TargetHud.frame(g,rect.x(),rect.y(),w,h);
        for (int i=0;i<lines.size();i++)
            g.drawString(mc.font,mc.font.plainSubstrByWidth(lines.get(i),w-10),rect.x()+5,rect.y()+4+i*12,0xe5faf6);
    }

    static void draw(WorldFrame frame) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.options.hideGui || mc.screen!=null || mc.player.isSpectator()
                || (first==null && candidate==null && floors.isEmpty())) return;
        var pose=frame.matrixStack();
        var camera=frame.camera().getPosition();
        pose.pushPose();
        pose.translate(-camera.x,-camera.y,-camera.z);
        var lines=mc.renderBuffers().bufferSource().getBuffer(RenderType.lines());
        for (var floor:floors) {
            float green=floor.mark()==SpawnFloors.Mark.LATER?.85f:.28f;
            float blue=floor.mark()==SpawnFloors.Mark.SPECIAL?1f:.12f;
            LevelRenderer.renderLineBox(pose,lines,floor.box(),1f,green,blue,.9f);
        }
        if (candidate!=null) LevelRenderer.renderLineBox(pose,lines,new AABB(candidate.getBlockPos().relative(candidate.getDirection())).deflate(.01),.3f,1f,.55f,1f);
        if (first!=null && guide.get()>=3) {
            for (var cell:shell()) {
                if (cell.getCenter().distanceToSqr(camera)>96*96) continue;
                LevelRenderer.renderLineBox(pose,lines,cell,.23f,.88f,1f,.8f);
            }
            LevelRenderer.renderLineBox(pose,lines,new AABB(first).inflate(.005),1f,.78f,.21f,1f);
        } else if (first!=null) {
            var box=new AABB(first).minmax(new AABB(end(mc))).inflate(.005);
            if (guide.get()==0) {
                LevelRenderer.renderLineBox(pose,lines,new AABB(first).inflate(.005),1f,.8f,.25f,1f);
                LevelRenderer.renderLineBox(pose,lines,new AABB(end(mc)).inflate(.005),.25f,.85f,1f,1f);
            } else {
                LevelRenderer.renderLineBox(pose,lines,box,.25f,.85f,1f,1f);
                if (guide.get()==2) {
                    var c=box.getCenter();
                    LevelRenderer.renderLineBox(pose,lines,new AABB(c.x-.01,box.minY,c.z-.01,c.x+.01,box.maxY,c.z+.01),1f,.8f,.2f,1f);
                    LevelRenderer.renderLineBox(pose,lines,new AABB(box.minX,box.minY,c.z-.01,box.maxX,box.minY+.02,c.z+.01),1f,.8f,.2f,1f);
                    LevelRenderer.renderLineBox(pose,lines,new AABB(c.x-.01,box.minY,box.minZ,c.x+.01,box.minY+.02,box.maxZ),1f,.8f,.2f,1f);
                }
            }
        }
        pose.popPose();
    }
}
