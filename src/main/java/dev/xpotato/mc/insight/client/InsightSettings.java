package dev.xpotato.mc.insight.client;

import dev.xpotato.mc.insight.Inspection;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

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
        connected=connection!=null && connection.hasChannel(Inspection.TYPE);
        if (connected) {
            waiting=80;
            PacketDistributor.sendToServer(new Inspection(Inspection.SETTINGS));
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

    private Button button(int x, int y, int w, Component label, Runnable action) {
        return addRenderableWidget(Button.builder(label, b -> action.run()).bounds(width/2+x,height/2+y,w,history ? 18 : 14).build());
    }

    private static Component colored(Component label,boolean on) {
        return label.copy().withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private void toggle(int x,int y,String key,ModConfigSpec.BooleanValue setting) {
        toggle(x,y,108,key,setting);
    }

    private void toggle(int x,int y,int size,String key,ModConfigSpec.BooleanValue setting) {
        boolean on=setting.get();
        button(x,y,size,colored(text(key+(on?".on":".off")),on),()->{
            setting.set(!on);
            setting.save();
            rebuildWidgets();
        });
    }

    @Override protected void init() {
        if (history) {
            var recent = PrincipiaClient.history.get();
            for (int i = start; i < Math.min(start+5,recent.size()); i++) {
                String value = recent.get(i);
                button(-138,-56+20*(i-start),276,Component.literal(font.plainSubstrByWidth(value,260)),
                        () -> { if (parent instanceof RecipeBrowser browser) browser.search(value); onClose(); });
            }
            if (start > 0) button(-138,55,42,Component.literal("<"), () -> { start -= 5; rebuildWidgets(); });
            if (start+5 < recent.size()) button(96,55,42,Component.literal(">"), () -> { start += 5; rebuildWidgets(); });
            button(-92,55,80,text("clear"), () -> {
                PrincipiaClient.history.set(java.util.List.of());
                PrincipiaClient.history.save();
                start = 0;
                rebuildWidgets();
            });
        } else {
            toggle(-110,-58,"block",PrincipiaClient.blockHud);
            toggle(2,-58,"mob",PrincipiaClient.mobHud);
            button(-110,-42,108,PerformanceHud.label(),()->{ PerformanceHud.cycle(); rebuildWidgets(); });
            toggle(2,-42,"sort",PrincipiaClient.sorting);
            if (flags!=null) {
                for (int i=0;i<Inspection.KEYS.size();i++) {
                    String key=Inspection.KEYS.get(i);
                    boolean on=(flags.active() & (1<<i))!=0;
                    boolean allowed=(flags.allowed() & (1<<i))!=0;
                    var label=text(key).copy().append(" ").append(allowed ? Component.literal(on?"ON":"OFF"):text("locked"));
                    button(i%2==0?-110:2,-12+16*(i/2),108,colored(label,on),()->{
                        if (minecraft.getConnection()==null) return;
                        flags=null;
                        waiting=80;
                        minecraft.getConnection().sendCommand("insight "+key+" "+!on);
                        rebuildWidgets();
                    }).active=allowed;
                }
            } else if (connected && waiting==0) {
                button(-54,3,108,text("retry"),()->{request(); rebuildWidgets();});
            }
            toggle(-110,54,66,"through",PrincipiaClient.throughBlocks);
            button(-42,54,54,text("keys.open"),()->minecraft.setScreen(new KeyAtlas(this)));
            button(14,54,49,KeyAtlas.layoutName(),()->{ KeyAtlas.switchLayout(); rebuildWidgets(); });
            button(65,54,45,text("back"),this::onClose);
            return;
        }
        button(-7,55,98,text("back"),this::onClose);
    }

    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        int x=width/2,y=height/2;
        if (history) {
            TargetHud.frame(g,x-147,y-99,294,180);
            g.drawCenteredString(font,title,x,y-91,0xffdc98);
            if (PrincipiaClient.history.get().isEmpty()) g.drawCenteredString(font,text("empty"),x,y,0xffffff);
            return;
        }
        TargetHud.frame(g,x-118,y-76,236,152);
        g.drawCenteredString(font,Component.literal("Insight  /  ").append(title),x,y-71,0xffdc98);
        g.drawCenteredString(font,text("world"),x,y-24,0x80dbce);
        if (!connected) g.drawCenteredString(font,text("no_server"),x,y+5,0xd2dce3);
        else if (flags!=null) g.drawCenteredString(font,Component.translatable("insight.preview_key",
                PrincipiaClient.chain.getTranslatedKeyMessage()),x+56,y+39,0xb2dedb);
        else if (waiting>0) g.drawCenteredString(font,text("waiting"),x,y+5,0xd2dce3);
    }
}
