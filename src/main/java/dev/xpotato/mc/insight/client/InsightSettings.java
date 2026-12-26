package dev.xpotato.mc.insight.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;

final class InsightSettings extends Screen {
    private final Screen parent;
    private final boolean history;
    private int start;
    @Override public void added() {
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

    private void button(int x, int y, int w, Component label, Runnable action) {
        addRenderableWidget(Button.builder(label, b -> action.run()).bounds(width/2+x,height/2+y,w,history ? 18 : 14).build());
    }

    private void toggle(int x, String key, ModConfigSpec.BooleanValue setting) {
        button(x,-76,136,text(key + (setting.get() ? ".on" : ".off")),() -> {
            setting.set(!setting.get());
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
            button(-139,55,90,text("keys.open"),() -> minecraft.setScreen(new KeyAtlas(this)));
            button(-45,55,90,KeyAtlas.layoutName(),() -> { KeyAtlas.switchLayout(); rebuildWidgets(); });
            toggle(-139,"block",PrincipiaClient.blockHud);
            toggle(3,"mob",PrincipiaClient.mobHud);
            button(-139,-59,136,PerformanceHud.label(),() -> {PerformanceHud.cycle(); rebuildWidgets();});
            button(3,-59,136,text("sort."+(PrincipiaClient.sorting.get() ? "on":"off")),() -> {
                PrincipiaClient.sorting.set(!PrincipiaClient.sorting.get());
                PrincipiaClient.sorting.save();
                rebuildWidgets();
            });
            var connection = minecraft.getConnection();
            if (connection != null && connection.getCommands().getRoot().getChild("insight") != null) {
                int y = -42;
                for (String key : new String[]{"ore","stone","dig","tree","pickup","swap"}) {
                    button(-139,y,152,text(key),() -> send(key));
                    button(17,y,58,text("on"),() -> send(key+" true"));
                    button(80,y,59,text("off"),() -> send(key+" false"));
                    y += 14;
                }
            }
        }
        button(history ? -7 : 49,55,history ? 98 : 90,text("back"),this::onClose);
    }

    private void send(String args) {
        if (minecraft.getConnection() != null) minecraft.getConnection().sendCommand("insight " + args);
    }

    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        int x = width/2, y = height/2;
        g.fill(x-147,y-99,x+147,y+81,0xf0161b22);
        g.drawCenteredString(font,title,x,y-91,0xffdc98);
        if (!history) {
            if (minecraft.getConnection()==null || minecraft.getConnection().getCommands().getRoot().getChild("insight")==null)
                g.drawCenteredString(font,text("no_server"),x,y,0xffffff);
            else g.drawCenteredString(font,Component.translatable("insight.select",PrincipiaClient.chain.getTranslatedKeyMessage()),x,y+44,0xb2dedb);
        } else if (PrincipiaClient.history.get().isEmpty())
            g.drawCenteredString(font,text("empty"),x,y,0xffffff);
    }
}
