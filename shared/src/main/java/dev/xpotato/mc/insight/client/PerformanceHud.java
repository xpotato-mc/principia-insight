package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class PerformanceHud {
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
    static int style() { return mode.get(); }
    static void cycle() {
        HudLayout.resetPerf();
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
        if (!visible(mc)) return;
        panel(g,mode.get(),mc.getFps(),System.nanoTime());
    }

    static boolean fresh(long now) { return available && now-received<5_000_000_000L; }

    private static boolean visible(Minecraft mc) {
        return mc.player!=null && !mc.options.hideGui && mc.screen==null && !mc.getDebugOverlay().showDebugScreen();
    }

    private static final int HEIGHT=39;
    static int panelY(int width) { return width<390 ? 70 : 6; }

    static int effectOffset(int width,int style,boolean shown) {
        // Vanilla begins at y=1. Keep five clear pixels below the fixed panel.
        return shown && style==2 ? panelY(width)+HEIGHT+4 : 0;
    }

    public static int effectOffset(int width) {
        var mc=Minecraft.getInstance();
        if (mode==null || !visible(mc) || mode.get()==0) return 0;
        if (HudLayout.positions[0].get()<0) return effectOffset(width,mode.get(),true);
        var rect=HudLayout.perf(width,mc.getWindow().getGuiScaledHeight(),mode.get());
        return rect.x()+rect.w()>width-104 && rect.y()<56 ? rect.y()+rect.h()+4 : 0;
    }

    static void panel(GuiGraphics g,int style,int measuredFps,long now) {
        if (style==0) return;
        if (fps!=measuredFps) {
            fps=measuredFps;
            frames=Integer.toString(fps);
        }
        var rect=HudLayout.perf(g.guiWidth(),g.guiHeight(),style);
        int x=rect.x(),y=rect.y();
        boolean fresh=fresh(now);
        g.fill(x,y,x+80,y+(style==3 ? 15 : HEIGHT),0xcf101923);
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
