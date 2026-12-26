package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Inspection;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

final class TargetHud {
    private static UUID target;
    private static int scopedId=-1;
    private static boolean zoom;
    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> SCOPES=
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("principia_insight","scopes"));

    static void observeFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov e) {
        if (e.usedConfiguredFov()) zoom=e.getFOV()>0 && e.getFOV()<=Minecraft.getInstance().options.fov().get()*.70;
    }

    private static boolean scoping(Minecraft mc) {
        return mc.getCameraEntity()==mc.player && mc.options.getCameraType().isFirstPerson()
                && (mc.player.isScoping() || mc.player.getUseItem().is(SCOPES)
                || zoom && (!mc.player.getMainHandItem().isEmpty() || !mc.player.getOffhandItem().isEmpty()));
    }

    // HUD only. Never replace the game's pick result or extend interaction range.
    private static Mob aimedMob(Minecraft mc) {
        scopedId=-1;
        if (!PrincipiaClient.mobHud.get()) return null;
        if (mc.hitResult instanceof EntityHitResult hit)
            return hit.getEntity() instanceof Mob mob ? mob : null;
        if (!scoping(mc)) return null;
        var player=mc.player;
        var from=player.getEyePosition();
        var to=player.pick(Inspection.RANGE,1,false).getLocation();
        var hit=net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(player,from,to,
                new AABB(from,to).inflate(1), e->e.isPickable() && !e.isSpectator(),from.distanceToSqr(to));
        if (hit==null || !(hit.getEntity() instanceof Mob mob) || !mc.level.hasChunksAt(
                net.minecraft.core.BlockPos.min(player.blockPosition(),mob.blockPosition()),
                net.minecraft.core.BlockPos.max(player.blockPosition(),mob.blockPosition()))) return null;
        scopedId=mob.getId();
        return mob;
    }

    private static Mob displayed(Minecraft mc) {
        if (scopedId!=-1) return scoping(mc) && mc.level.getEntity(scopedId) instanceof Mob mob ? mob : null;
        return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Mob mob ? mob : null;
    }
    private static Inspection.Effects effects;
    private static int age, cooldown;
    private static BlockState block;
    private static boolean correct;
    private static ItemStack icon=ItemStack.EMPTY;
    private static String name, source, detail, health;
    private static float hp, max, extra;
    private static int width;
    private static net.minecraft.locale.Language language;
    private static int revision;

    static void clear() {
        target=null;
        effects=null;
        block=null;
        icon=ItemStack.EMPTY;
        cooldown=0;
        scopedId=-1;
        zoom=false;
    }

    static void accept(Inspection.Effects update) {
        if (update.target().equals(target)) { effects=update; age=0; }
    }

    private static String mod(String namespace) {
        if (namespace.equals("minecraft")) return "Minecraft";
        return ModList.get().getModContainerById(namespace)
                .map(m->m.getModInfo().getDisplayName()).orElse(namespace);
    }

    static void tick(Minecraft mc) {
        if (cooldown>0) cooldown--;
        if (mc.level==null || mc.player==null || mc.screen!=null || mc.options.hideGui) { clear(); return; }
        var lang=net.minecraft.locale.Language.getInstance();
        if (language!=lang || revision!=PrincipiaClient.revision) {
            clear();
            language=lang;
            revision=PrincipiaClient.revision;
        }
        Mob mob=aimedMob(mc);
        if (mob!=null && mob.isAlive() && !mob.isInvisibleTo(mc.player)) {
            block=null;
            boolean changed=!mob.getUUID().equals(target);
            if (changed) {
                target=mob.getUUID();
                effects=null;
                source=mod(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace());
            }
            if (++age>30) effects=null;
            if (cooldown==0) {
                cooldown=10;
                if (mc.player.connection.hasChannel(Inspection.TYPE))
                    PacketDistributor.sendToServer(new Inspection(mob.getId()));
                else accept(Inspection.Effects.read(mob));
            }
            String label=mob.getName().getString();
            if (changed || !label.equals(name) || hp!=mob.getHealth() || max!=mob.getMaxHealth()
                    || extra!=mob.getAbsorptionAmount()) {
                name=label;
                hp=mob.getHealth();
                max=mob.getMaxHealth();
                extra=mob.getAbsorptionAmount();
                health=(int)Math.ceil(hp)+" / "+(int)Math.ceil(max)+(extra>0 ? "  +"+(int)Math.ceil(extra) : "");
                width=Math.clamp(Math.max(mc.font.width(health),Math.max(mc.font.width(name),mc.font.width(source))),92,146);
            }
            return;
        }
        effects=null;
        target=null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK
                || !PrincipiaClient.blockHud.get() || !mc.level.isLoaded(hit.getBlockPos())) { block=null; return; }
        var state=mc.level.getBlockState(hit.getBlockPos());
        boolean canMine=state.requiresCorrectToolForDrops() && mc.player.hasCorrectToolForDrops(state,mc.level,hit.getBlockPos());
        if (block==state && correct==canMine) return;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (state.isAir() || (PrincipiaClient.PAPER && id.getNamespace().equals("xpotato_paper")
                && id.getPath().equals("vat"))) { block=null; return; }
        block=state;
        correct=canMine;
        icon=new ItemStack(state.getBlock());
        name=state.getBlock().getName().getString();
        source=mod(id.getNamespace());
        String key=Inspection.tool(state);
        String spec=PrincipiaClient.CORE ? CoreBridge.exact(icon) : "";
        detail=(key.isEmpty() ? "" : Component.translatable("insight."+key).getString())
                +(state.requiresCorrectToolForDrops() ? (correct ? " ✓" : " ✗") : "");
        if (!spec.isEmpty()) detail+= (detail.isEmpty() ? "" : " · ")+spec;
        width=Math.clamp(Math.max(mc.font.width(detail),Math.max(mc.font.width(name),mc.font.width(source))),52,154);
    }

    static void frame(GuiGraphics g,int x,int y,int w,int h) {
        g.fill(x+1,y+1,x+w+1,y+h+1,0x66000000);
        g.fillGradient(x,y,x+w,y+h,0xef1c3343,0xee0a111e);
        g.renderOutline(x,y,w,h,0xff48767d);
        g.fill(x,y,x+11,y+1,0xffffd392);
        g.fill(x,y,x+1,y+6,0xffffd392);
        g.fill(x+w-11,y+h-1,x+w,y+h,0xff78dbca);
        g.fill(x+w-1,y+h-6,x+w,y+h,0xff78dbca);
    }

    static void draw(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (mc.screen!=null || mc.options.hideGui || mc.player==null || mc.level==null) return;
        var f=mc.font;
        Mob mob=target==null ? null : displayed(mc);
        if (block!=null && mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && mc.level.isLoaded(hit.getBlockPos()) && block==mc.level.getBlockState(hit.getBlockPos())) {
            int h=detail.isEmpty()?30:40;
            int x=(g.guiWidth()-width-37)/2;
            frame(g,x,6,width+37,h);
            int y=6+h/2;
            g.fill(x+4,y-11,x+26,y+11,0xaa080e19);
            g.renderOutline(x+4,y-11,22,22,0xff41626a);
            if (!icon.isEmpty()) g.renderItem(icon,x+7,y-8);
            else g.drawCenteredString(f,"?",x+15,y-4,0xffd392);
            g.drawString(f,f.plainSubstrByWidth(name,width),x+31,12,0xffedcd);
            g.drawString(f,f.plainSubstrByWidth(source,width),x+31,22,0x80dbce);
            if (!detail.isEmpty()) g.drawString(f,f.plainSubstrByWidth(detail,width),x+31,32,
                    block.requiresCorrectToolForDrops() && !correct ? 0xff9788 : 0xc3d6eb);
        } else if (target!=null && mob!=null
                && target.equals(mob.getUUID()) && mob.isAlive() && !mob.isInvisibleTo(mc.player)) {
            boolean status=effects!=null && !effects.icons().isEmpty();
            int x=(g.guiWidth()-width-49)/2;
            frame(g,x,6,width+49,status?59:45);
            g.fill(x+4,10,x+39,47,0x88070e18);
            int size=Math.clamp((int)(30/Math.max(mob.getBbHeight(),mob.getBbWidth())),1,48);
            InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+4,10,x+39,47,size,0,14+x,28,mob);
            x+=43;
            g.drawString(f,f.plainSubstrByWidth(name,width),x,11,0xffedcd);
            g.drawString(f,f.plainSubstrByWidth(source,width),x,21,0x80dbce);
            bar(g,x,width,hp,max);
            g.drawString(f,f.plainSubstrByWidth(health,width),x,39,extra>0?0xffd36c:0xffffff);
            if (status) effects(g,x,effects);
        }
    }

    static void bar(GuiGraphics g,int x,int w,float hp,float max) {
        float ratio=max>0 ? Math.clamp(hp/max,0f,1f) : 0;
        int color=ratio>.5f?0xff67d6a1:ratio>.25f?0xffffbe59:0xfffa666a;
        g.fill(x,32,x+w,37,0xff482d38);
        g.fill(x,32,x+Math.round(w*ratio),37,color);
        g.fill(x,32,x+w,33,0x38ffffff);
        for (int i=1;i<10;i++) g.fill(x+w*i/10,32,x+w*i/10+1,37,0x65081016);
    }

    static void effects(GuiGraphics g,int x,Inspection.Effects snapshot) {
        var mc=Minecraft.getInstance();
        for (var id:snapshot.icons()) {
            var effect=BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if (effect.isEmpty()) continue;
            g.blit(x,49,0,12,12,mc.getMobEffectTextures().get(effect.get()));
            x+=14;
        }
        if (snapshot.more()>0) g.drawString(mc.font,snapshot.more()>99?"+99":"+"+snapshot.more(),x,51,0xffffff);
    }
}
