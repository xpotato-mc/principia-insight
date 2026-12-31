package dev.xpotato.mc.insight.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class HudLayout extends Screen {
    static final String[] names={"perfX","perfY","fieldX","fieldY"};
    static final ClientPlatform.Mode[] positions=new ClientPlatform.Mode[4];
    private final Screen parent;
    private final int[] old=new int[4];
    private int drag=-1,dx,dy;
    private Rect a,b;
    record Rect(int x,int y,int w,int h) {
        boolean contains(double mx,double my) { return mx>=x && mx<x+w && my>=y && my<y+h; }
        boolean intersects(Rect r) { return x<r.x+r.w+4 && x+w+4>r.x && y<r.y+r.h+4 && y+h+4>r.y; }
    }
    HudLayout(Screen parent) {
        super(Component.translatable("insight.drag"));
        this.parent=parent;
        for (int i=0;i<4;i++) old[i]=positions[i].get();
    }
    static void resetPerf() {
        positions[0].set(-1);
        positions[1].set(-1);
    }
    static int axis(int i,int space,int fallback) {
        int n=positions[i].get();
        return Math.clamp(n<0?fallback:(int)Math.round(space*n/10000.0),0,Math.max(0,space));
    }
    static Rect perf(int w,int h,int style) {
        int height=style==3?15:39;
        return new Rect(axis(0,w-80,style==2?w-85:5),axis(1,h-height,PerformanceHud.panelY(w)),80,height);
    }
    static Rect info(int w,int h,int width,int height,int style) {
        var panel=perf(w,h,style);
        int x=axis(2,w-width,5),y=axis(3,h-height,Math.max(70,panel.y()+panel.h()+5));
        var box=new Rect(x,y,width,height);
        if (style!=0 && box.intersects(panel)) {
            int below=panel.y()+panel.h()+5;
            y=below+height<=h?below:Math.max(0,panel.y()-height-5);
        }
        // Reserve the central target card and the two vanilla effect rows.
        if (y<70 && x<w/2+102 && x+width>w/2-102) y=70;
        if (x+width>w-104 && y<56) y=56;
        box=new Rect(x,y,width,height);
        if (style!=0 && box.intersects(panel))
            box=new Rect(x,panel.y()+panel.h()+height+5<=h?panel.y()+panel.h()+5:panel.y()-height-5,width,height);
        return box;
    }
    private void action(int offset,String label,Runnable run) {
        addRenderableWidget(Button.builder(Component.translatable(label),b->run.run()).bounds(width/2+offset,height-25,78,20).build());
    }
    @Override protected void init() {
        action(-120,"controls.reset",()->{for(var pos:positions) pos.set(-1);});
        action(-39,"gui.cancel",this::onClose);
        action(42,"gui.done",()->{positions[0].save();minecraft.setScreen(parent);});
    }
    @Override public void onClose() {
        for (int i=0;i<4;i++) positions[i].set(old[i]);
        minecraft.setScreen(parent);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        super.render(g,mx,my,dt);
        int style=PerformanceHud.style();
        a=perf(width,height,style);
        b=info(width,height,136,30,style==0?1:style);
        g.drawCenteredString(font,title,width/2,height-40,0xffdc98);
        TargetHud.frame(g,a.x,a.y,a.w,a.h);
        g.drawString(font,"FPS",a.x+5,a.y+4,0x80dbce);
        if (a.h>15) {
            g.drawString(font,"TPS",a.x+5,a.y+16,0x80dbce);
            g.drawString(font,"MSPT",a.x+5,a.y+28,0x80dbce);
        }
        TargetHud.frame(g,b.x,b.y,b.w,b.h);
        g.drawString(font,"XYZ  128, 64, -32",b.x+5,b.y+4,0xffffff);
        g.drawString(font,Component.translatable("insight.biome"),b.x+5,b.y+16,0x80dbce);
    }
    @Override public boolean mouseClicked(double mx,double my,int key) {
        if (super.mouseClicked(mx,my,key)) return true;
        if (key!=0 || a==null) return false;
        drag=a.contains(mx,my)?0:b.contains(mx,my)?2:-1;
        if (drag<0) return false;
        var r=drag==0?a:b;
        dx=(int)mx-r.x; dy=(int)my-r.y;
        return true;
    }
    @Override public boolean mouseDragged(double mx,double my,int key,double sx,double sy) {
        if (drag<0) return super.mouseDragged(mx,my,key,sx,sy);
        var r=drag==0?a:b;
        positions[drag].set(Math.clamp((int)((mx-dx)*10000/Math.max(1,width-r.w)),0,10000));
        positions[drag+1].set(Math.clamp((int)((my-dy)*10000/Math.max(1,height-r.h)),0,10000));
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int key) {
        drag=-1;
        return super.mouseReleased(mx,my,key);
    }
}
