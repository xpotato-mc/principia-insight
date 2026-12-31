package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Inspection;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class InsightSettings extends Screen {
    private final Screen parent;
    private final boolean history;
    private int start;
    private Inspection.Flags flags;
    private boolean connected;
    private int waiting;

    static void accept(Inspection.Flags state) {
        if (Minecraft.getInstance().screen instanceof InsightSettings screen && !screen.history) {
            screen.connected=true;
            screen.flags=state;
            screen.waiting=0;
            screen.rebuildWidgets();
        }
    }

    private void request() {
        flags=null;
        var connection=Minecraft.getInstance().getConnection();
        connected=connection!=null && ClientPlatform.canSend(Inspection.TYPE);
        if (connected) {
            waiting=80;
            ClientPlatform.send(new Inspection(Inspection.SETTINGS));
        }
    }

    @Override public void tick() {
        if (waiting>0 && --waiting==0) rebuildWidgets();
    }

    @Override public void added() {
        if (!history) request();
        if (!history && !children().isEmpty()) rebuildWidgets();
    }

    InsightSettings(Screen parent) { this(parent,false); }

    InsightSettings(Screen parent, boolean history) {
        super(text(history ? "history" : "settings"));
        this.parent = parent;
        this.history = history;
    }

    private static Component text(String key) { return Component.translatable("insight." + key); }
    @Override public boolean isPauseScreen() { return !(parent instanceof RecipeBrowser); }
    @Override public void onClose() { minecraft.setScreen(parent); }

    private int visibleRows,top,limit;
    private int y(int row) { return top+28+22*(row-start); }
    private boolean shown(int row) { return row>=start && row<start+visibleRows; }

    private Button fixed(int x,int y,int w,Component label,Runnable action) {
        return addRenderableWidget(Button.builder(label,b->action.run()).bounds(width/2+x,y,w,20).build());
    }

    private Button button(int x,int row,int w,Component label,Runnable action) {
        var b=fixed(x,y(row),w,label,action);
        b.visible=shown(row);
        return b;
    }

    private void scroll(int amount) {
        int next=Math.clamp(start+amount,0,limit);
        if (next!=start) { start=next; rebuildWidgets(); }
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        if (dy==0 || limit==0) return super.mouseScrolled(mx,my,dx,dy);
        scroll(dy<0?1:-1);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (key==266 || key==267) { scroll(key==266?-visibleRows:visibleRows); return true; }
        return super.keyPressed(key,scan,modifiers);
    }

    private static Component colored(Component label,boolean on) {
        return label.copy().withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private void toggle(int x,int row,String key,ClientPlatform.Toggle setting) {
        boolean on=setting.get();
        button(x,row,132,colored(text(key+(on?".on":".off")),on),()->{
            setting.set(!on);
            setting.save();
            rebuildWidgets();
        });
    }

    private void remove(String entry) {
        var recent=new java.util.ArrayList<String>(PrincipiaClient.history.get());
        if (entry==null) recent.clear(); else recent.remove(entry);
        PrincipiaClient.history.set(java.util.List.copyOf(recent));
        PrincipiaClient.history.save();
        if (parent instanceof RecipeBrowser browser) browser.forgetCurrent();
        rebuildWidgets();
    }

    @Override protected void init() {
        var recent=PrincipiaClient.history.get();
        int total=history?recent.size():21;
        visibleRows=Math.clamp((height-72)/22,1,history?14:21);
        top=(height-22*visibleRows-62)/2;
        limit=Math.max(0,total-visibleRows);
        start=Math.min(start,limit);
        int footer=top+32+22*visibleRows;
        fixed(-136,footer,30,Component.literal("▲"),()->scroll(-visibleRows)).active=start>0;
        fixed(-103,footer,30,Component.literal("▼"),()->scroll(visibleRows)).active=start<limit;
        fixed(56,footer,80,text("back"),this::onClose);
        if (history) {
            for (int i=start;i<Math.min(start+visibleRows,total);i++) {
                String value=recent.get(i);
                boolean items=value.startsWith(RecipeBrowser.ITEMS_PREFIX);
                String term=items?value.substring(RecipeBrowser.ITEMS_PREFIX.length()):value;
                String label=text(items?"item_mode":"recipe_mode").getString()+"  /  "+term;
                button(-136,i,244,Component.literal(font.plainSubstrByWidth(label,232)),()->{
                    if (parent instanceof RecipeBrowser browser) browser.recall(value);
                    onClose();
                }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(term)));
                button(112,i,24,Component.literal("×"),()->remove(value))
                        .setTooltip(net.minecraft.client.gui.components.Tooltip.create(text("delete")));
            }
            fixed(-62,footer,108,text("clear"),()->remove(null)).active=total>0;
        } else {
            toggle(-136,1,"block",ClientPlatform.toggle(PrincipiaClient.blockHud));
            toggle(4,1,"mob",ClientPlatform.toggle(PrincipiaClient.mobHud));
            button(-136,2,132,PerformanceHud.label(),()->{ PerformanceHud.cycle(); rebuildWidgets(); });
            toggle(4,2,"sort",ClientPlatform.toggle(PrincipiaClient.sorting));
            toggle(-136,3,"through",ClientPlatform.toggle(PrincipiaClient.throughBlocks));
            if (flags!=null) {
                for (int i=0;i<Inspection.KEYS.size();i++) {
                    String key=Inspection.KEYS.get(i);
                    boolean on=(flags.active() & (1<<i))!=0;
                    boolean allowed=(flags.allowed() & (1<<i))!=0;
                    var label=text(key).copy().append(" ").append(allowed ? Component.literal(on?"ON":"OFF"):text("locked"));
                    button(i%2==0?-136:4,5+i/2,132,colored(label,on),()->{
                        if (minecraft.getConnection()==null) return;
                        flags=null;
                        waiting=80;
                        minecraft.getConnection().sendCommand("insight "+key+" "+!on);
                        rebuildWidgets();
                    }).active=allowed;
                }
            } else if (connected && waiting==0) {
                button(-54,5,108,text("retry"),()->{request(); rebuildWidgets();});
            }
            button(4,3,132,text("layout"),()->minecraft.setScreen(new HudLayout(this)));
            field(-136,13,"xyz",FieldTools.xyz);
            field(4,13,"biome",FieldTools.biome);
            field(-136,14,"dark",FieldTools.dark);
            field(4,14,"bridge",FieldTools.bridge);
            button(-136,15,272,text("guide"+FieldTools.guide.get()),()->{
                FieldTools.guide.set((FieldTools.guide.get()+1)%7);
                FieldTools.guide.save();
                rebuildWidgets();
            });
            int d=FieldTools.diameter.get();
            int slice=Math.min(d,FieldTools.layer.get());
            adjust(16,FieldTools.diameter,d,3,64,Component.translatable("insight.diameter",d),FieldTools.guide.get()>=3);
            adjust(17,FieldTools.layer,slice,0,d,slice==0?text("all_layers"):
                    Component.translatable("insight.layer",slice,d),FieldTools.guide.get()==6);
            button(-136,18,272,Component.translatable("insight.spawn_target",
                    SpawnFloors.TYPES.get(FieldTools.profile.get()).getDescription()),()->{
                FieldTools.profile.set((FieldTools.profile.get()+1)%SpawnFloors.TYPES.size());
                FieldTools.profile.save();
                rebuildWidgets();
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(text("spawn_help")));
            button(-136,11,272,text("keys.menu"),()->minecraft.setScreen(new KeyAtlas(this)));
        }
    }

    private void adjust(int row,ClientPlatform.Mode setting,int value,int min,int max,Component label,boolean enabled) {
        button(-100,row,200,label,()->{}).active=false;
        for (int delta:new int[]{-1,1}) {
            button(delta<0?-136:104,row,32,Component.literal(delta<0?"−":"+"),()->{
                int next=Math.clamp(value+delta*(hasShiftDown()?8:1),min,max);
                setting.set(next);
                if (setting==FieldTools.diameter && FieldTools.layer.get()>next) FieldTools.layer.set(next);
                setting.save();
                rebuildWidgets();
            }).active=enabled && (delta<0?value>min:value<max);
        }
    }

    private void field(int x,int row,String key,ClientPlatform.Toggle setting) {
        boolean on=setting.get();
        button(x,row,132,colored(text(key).copy().append(on?" ON":" OFF"),on),()->{
            setting.set(!on);
            setting.save();
            rebuildWidgets();
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(text(key+"_help")));
    }

    private void heading(GuiGraphics g,int row,Component label) {
        if (shown(row)) g.drawCenteredString(font,label,width/2,y(row)+6,0x80dbce);
    }

    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        int x=width/2;
        TargetHud.frame(g,x-149,top,298,62+22*visibleRows);
        g.drawCenteredString(font,title,x,top+10,0xffdc98);
        if (limit>0) {
            int span=visibleRows*22;
            int thumb=span*visibleRows/(visibleRows+limit);
            int pos=top+28+(span-thumb)*start/limit;
            g.fill(x+140,top+28,x+143,top+28+span,0xff384555);
            g.fill(x+140,pos,x+143,pos+thumb,0xff80dbce);
        }
        if (history) {
            if (PrincipiaClient.history.get().isEmpty()) heading(g,0,text("empty"));
            return;
        }
        heading(g,0,text("display"));
        heading(g,4,text("world"));
        if (!connected) heading(g,5,text("no_server"));
        else if (flags!=null) heading(g,9,Component.translatable("insight.preview_key",
                PrincipiaClient.chain.getTranslatedKeyMessage()));
        else if (waiting>0) heading(g,5,text("waiting"));
        heading(g,10,text("controls"));
        heading(g,12,text("field"));
        heading(g,19,Component.translatable("insight.measure_hint",FieldTools.measureKey.getTranslatedKeyMessage()));
        heading(g,20,Component.translatable("insight.bridge_hint",minecraft.options.keyUse.getTranslatedKeyMessage()));
    }
}
