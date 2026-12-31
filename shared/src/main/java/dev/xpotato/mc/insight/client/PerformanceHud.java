package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class PerformanceHud {
    private static ClientPlatform.Mode mode;
    private static final String[] MODES = {"off","left","right","fps"};
    private static final int OK=0x83ebbd, FAIR=0xffcf75, LOW=0xff8585, NONE=0xaebdcc;
    private static int fps=-1, tickColor, timeColor;
    private static String frames="—", ticks="—", time="—";
    private static long received;
    private static boolean available;

    static void configure(ClientPlatform.Mode value) {
        mode=value;
        Performance.receive=PerformanceHud::update;
    }

    static Component label() { return Component.translatable("insight.perf."+MODES[mode.get()]); }
    static void cycle() {
        mode.set((mode.get()+1)%MODES.length);
        mode.save();
    }
    static void clear() { available=false; fps=-1; frames="—"; }

    private static String decimal(float value) {
        return Float.toString(Math.round(value*10)/10f);
    }
    private static void update(Performance sample) {
        float rate=sample.tps(), ms=sample.mspt(), target=sample.target();
        if (!Float.isFinite(rate) || !Float.isFinite(ms) || !Float.isFinite(target)
                || rate<0 || ms<0 || target<=0) { available=false; return; }
        ticks=decimal(rate);
        time=decimal(ms);
        tickColor=rate>=target*.95f ? OK : rate>=target*.8f ? FAIR : LOW;
        timeColor=ms*target<800 ? OK : ms*target<1000 ? FAIR : LOW;
        received=System.nanoTime();
        available=true;
    }

    static void draw(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        if (mc.player==null || mc.options.hideGui || mc.screen!=null || mc.getDebugOverlay().showDebugScreen()) return;
        panel(g,mode.get(),mc.getFps(),System.nanoTime());
    }

    static boolean fresh(long now) { return available && now-received<5_000_000_000L; }

    static int panelY(int width,int style,boolean demo,
                      Iterable<net.minecraft.world.effect.MobEffectInstance> effects) {
        int base=width<390 ? 70 : 6;
        if (style!=2) return base;
        // Vanilla uses two 24px rows starting at y=1 and y=27, shifted down in demo mode.
        int bottom=0;
        for (var effect:effects) {
            if (!effect.showIcon()) continue;
            if (!effect.getEffect().value().isBeneficial()) { bottom=51; break; }
            bottom=25;
        }
        return bottom==0 ? base : Math.max(base,bottom+6+(demo?15:0));
    }

    static void panel(GuiGraphics g,int style,int measuredFps,long now) {
        if (style==0) return;
        if (fps!=measuredFps) {
            fps=measuredFps;
            frames=Integer.toString(fps);
        }
        int x=style==2 ? g.guiWidth()-85 : 5;
        var mc=Minecraft.getInstance();
        int y=panelY(g.guiWidth(),style,mc.isDemo(),
                mc.player==null ? java.util.List.of() : mc.player.getActiveEffects());
        boolean fresh=fresh(now);
        g.fill(x,y,x+80,y+(style==3 ? 15 : 39),0xcf101923);
        row(g,x,y,"FPS",frames,fps>=60 ? OK : fps>=30 ? FAIR : LOW);
        if (style!=3) {
            row(g,x,y+12,"TPS",fresh ? ticks : "—",fresh ? tickColor : NONE);
            row(g,x,y+24,"MSPT",fresh ? time : "—",fresh ? timeColor : NONE);
        }
    }
    private static void row(GuiGraphics g,int x,int y,String label,String value,int color) {
        var f=Minecraft.getInstance().font;
        g.fill(x,y+2,x+2,y+13,0xff000000|color);
        g.drawString(f,label,x+6,y+4,0xd0dce9);
        g.drawString(f,value,x+75-f.width(value),y+4,color);
    }
}
