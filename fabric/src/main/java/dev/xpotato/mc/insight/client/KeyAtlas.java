package dev.xpotato.mc.insight.client;
import dev.xpotato.mc.insight.Options;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import dev.xpotato.mc.insight.search.KeyLayout;
import java.util.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class KeyAtlas extends Screen {
    private static Component tr(String name,Object... args) {
        return Component.translatable("insight.keys."+name,args);
    }
    static void attach(net.minecraft.client.gui.screens.Screen event) {
        if (event instanceof KeyBindsScreen parent) {
            net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(event).add(Button.builder(tr("open"), b -> net.minecraft.client.Minecraft.getInstance()
                    .setScreen(new KeyAtlas(parent))).bounds(5,4,74,18).build());
        }
    }

    private static final int[] COLORS = {0x254c44,0x304966,0x725528,0x813d49};
    private static final String[] STATUS = {"free","used","shared","conflict"};
    private record Tile(Key key,String name,int x,int y,int w,int h) {
        boolean inside(double mx,double my) { return mx>=x && mx<x+w && my>=y && my<y+h; }
    }
    private final Screen parent;
    private final Map<Key,List<KeyMapping>> index = new HashMap<>();
    private final Map<KeyMapping,String> labels = new IdentityHashMap<>();
    private final Set<Key> conflicts = new HashSet<>();
    private final List<Tile> tiles = new ArrayList<>();
    private Key selected = InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_W);
    private KeyMapping moving;
    private boolean extra, plain;
    private int left,span,top,rows,offset;
    private Button accept,back,prev,next,modifier;
    static Component layoutName() {
        return tr(PrincipiaClient.jis.get() ? "jis" : "us");
    }
    static void switchLayout() {
        PrincipiaClient.jis.set(!PrincipiaClient.jis.get());
        PrincipiaClient.jis.save();
    }
    KeyAtlas(Screen parent) { super(tr("title")); this.parent=parent; }

    private String owner(KeyMapping m) {
        if (m==PrincipiaClient.chain || m==PrincipiaClient.guideKey() || m.getName().equals("key.principia_insight.sort"))
            return "Insight";
        String category = Component.translatable(m.getCategory()).getString();
        for (String token : m.getName().split("[.:]")) {
            if (token.equals("key")) continue;
            var mod=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(token);
            if (mod.isPresent()) return "~"+mod.get().getMetadata().getName();
            break;
        }
        return category;
    }

    private void scan() {
        index.clear();
        labels.clear();
        conflicts.clear();
        var modifiers = new ArrayList<KeyMapping>();
        for (var m : minecraft.options.keyMappings) {
            Key k=net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(m);
            var group=index.computeIfAbsent(k,unused -> new ArrayList<>());
            if (!m.isUnbound()) {
                for (var other : group) if (m.same(other) || other.same(m)) {
                    conflicts.add(k);
                    break;
                }
                if (modifierKey(k)) modifiers.add(m);
            }
            group.add(m);
            labels.put(m,owner(m)+"  /  "+Component.translatable(m.getName()).getString());
        }
        for (var mod : modifiers) for (var m : minecraft.options.keyMappings) {
            if (m!=mod && !m.isUnbound() && (m.same(mod) || mod.same(m))) {
                conflicts.add(net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(mod));
                conflicts.add(net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(m));
            }
        }
    }
    private List<KeyMapping> bindings(Key k) { return index.getOrDefault(k,List.of()); }
    private int status(Key k) {
        if (conflicts.contains(k)) return 3;
        return Math.min(2,bindings(k).size());
    }
    private Button button(int x,int y,int w,Component text,Runnable action) {
        return addRenderableWidget(Button.builder(text,b -> action.run()).bounds(x,y,w,17).build());
    }
    @Override protected void init() {
        scan();
        span=Math.min(width-10,608);
        left=(width-span)/2;
        int pitch=Math.min((height-137)/6,Math.min(30,span/19+2));
        pitch=Math.max(13,pitch);
        top=36+6*pitch+18;
        rows=Math.max(1,(height-26-top)/19);
        tiles.clear();
        button(left+span-63,1,63,layoutName(),() -> {switchLayout(); rebuildWidgets();});
        for (var cap : KeyLayout.page(extra,PrincipiaClient.jis.get())) {
            int x=cap.x()*span/76;
            int n=cap.code();
            Key k=n==0 ? null : n<0 ? InputConstants.Type.MOUSE.getOrCreate(-1-n) : InputConstants.Type.KEYSYM.getOrCreate(n);
            tiles.add(new Tile(k,cap.label(),left+x,36+cap.y()*pitch,
                    (cap.x()+cap.w())*span/76-x-1,pitch*cap.h()-1));
        }
        int mouse=left+62*span/76;
        modifier=button(mouse,top-44,left+span-mouse,tr("keep"),() -> { plain=!plain; refresh(); });
        int y=height-22;
        button(left,y,66,tr(extra?"main":"pad"),() -> {extra=!extra; rebuildWidgets();});
        button(left+68,y,63,tr("unbound"),() -> select(InputConstants.UNKNOWN));
        prev=button(left+134,y,19,Component.literal("<"),() -> {offset-=rows; refresh();});
        next=button(left+154,y,19,Component.literal(">"),() -> {offset+=rows; refresh();});
        accept=button(left+176,y,56,tr("apply"),this::apply);
        back=button(left+span-65,y,65,tr("back"),this::onClose);
        refresh();
    }
    private void refresh() {
        int size=bindings(selected).size();
        offset=Math.max(0,Math.min(offset,Math.max(0,(size-1)/rows*rows)));
        prev.active=offset>0;
        next.active=offset+rows<size;
        modifier.visible=false;
        modifier.setMessage(tr(plain?"plain":"keep"));
        back.setMessage(tr(moving==null?"back":"cancel"));
        accept.active=moving!=null && !selected.equals(InputConstants.UNKNOWN)
                && status(selected)==0 && !modifierKey(selected)
                && !selected.equals(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_ESCAPE));
    }
    private static boolean modifierKey(Key key) {
        return key.getType()==InputConstants.Type.KEYSYM && key.getValue()>=340 && key.getValue()<=347;
    }
    private void apply() {
        if (moving==null) return;
        scan();
        refresh();
        if (!accept.active) return;
        moving.setKey(selected);
        KeyMapping.resetMapping();
        minecraft.options.save();
        for (var child : parent.children())
            if (child instanceof KeyBindsList list) list.resetMappingAndUpdateButtons();
        moving=null;
        scan();
        refresh();
    }
    private void select(Key k) { selected=k; offset=0; refresh(); }
    @Override public void onClose() {
        if (moving!=null) {select(net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(moving)); moving=null; refresh();}
        else minecraft.setScreen(parent);
    }
    @Override public boolean keyPressed(int code,int scan,int mods) {
        if (code==GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        select(InputConstants.getKey(code,scan));
        return true;
    }
    @Override public boolean mouseClicked(double x,double y,int b) {
        if (b!=0) { select(InputConstants.Type.MOUSE.getOrCreate(b)); return true; }
        for (var tile:tiles) if (tile.inside(x,y)) { if (tile.key!=null) select(tile.key); return true; }
        if (moving==null && x>=left && x<left+span && y>=top && y<top+19*rows) {
            int i=offset+(int)(y-top)/19;
            if (i<bindings(selected).size()) { moving=bindings(selected).get(i); plain=false; refresh(); return true; }
        }
        return super.mouseClicked(x,y,b);
    }

    private String fit(String s,int pixels) {
        return font.width(s)<=pixels ? s : font.plainSubstrByWidth(s,Math.max(1,pixels-7))+"…";
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        super.render(g,mx,my,dt);
        g.drawString(font,fit(moving==null ? title.getString() : tr("move",labels.get(moving)).getString(),span-68),left,5,0xffdc98);
        for (int i=0;i<4;i++) {
            int x=left+i*span/4;
            g.fill(x,19,x+10,29,0xff000000|COLORS[i]);
            g.drawString(font,tr(STATUS[i]),x+13,20,0xe6eff7);
        }
        int mouse=left+62*span/76;
        g.fill(mouse-2,34,left+span+1,modifier.visible?top-45:top-23,0xff141d29);
        if (!modifier.visible) g.drawCenteredString(font,tr("mouse"),mouse+(left+span-mouse)/2,top-40,0xb7c6d9);
        Tile hover=null;
        for (var t : tiles) {
            int state=t.key==null ? -1 : status(t.key);
            boolean over=t.inside(mx,my);
            if (over) hover=t;
            g.fill(t.x,t.y,t.x+t.w,t.y+t.h,state<0 ? 0xff44464c : 0xff000000|COLORS[state]);
            if (selected.equals(t.key) || over)
                g.renderOutline(t.x,t.y,t.w,t.h,selected.equals(t.key)?0xffffda86:0xffeefaff);
            if (state>=2) g.fill(t.x+2,t.y+t.h-3,t.x+t.w-2,t.y+t.h-2,state==3?0xffff8694:0xffffce65);
            float scale=Math.min(1F,(t.w-2F)/Math.max(1,font.width(t.name)));
            g.pose().pushPose();
            g.pose().translate(t.x+t.w/2F,t.y+t.h/2F,0);
            g.pose().scale(scale,scale,1);
            g.drawCenteredString(font,t.name,0,-4,0xffffff);
            g.pose().popPose();
        }
        var entries=bindings(selected);
        var header=selected.equals(InputConstants.UNKNOWN)?tr("unbound"):selected.getDisplayName();
        var prompt=tr(moving==null?"pick":accept.active?"ready":"choose");
        g.drawString(font,fit(header.getString()+"   "+entries.size()+"   /   "+prompt.getString(),span),left,top-13,0xbfe1f4);
        KeyMapping detail=null;
        for (int i=0;i<rows && offset+i<entries.size();i++) {
            var m=entries.get(offset+i);
            int y=top+i*19;
            boolean over=mx>=left && mx<left+span && my>=y && my<y+18;
            if (over) detail=m;
            g.fill(left,y,left+span,y+18,over?0xff374b60:0xe0192430);
            String key=fit(m.getTranslatedKeyMessage().getString(),span/4);
            g.drawString(font,fit(labels.get(m),span-font.width(key)-16),left+5,y+5,0xf5f7fa);
            g.drawString(font,key,left+span-font.width(key)-5,y+5,0xffda86);
        }
        if (hover!=null && hover.key==null) {
            g.renderTooltip(font,tr("ime"),mx,my);
        } else if (hover!=null) {
            var list=bindings(hover.key);
            var lines=new ArrayList<Component>();
            lines.add(hover.key.getDisplayName().copy().append("  ").append(tr(STATUS[status(hover.key)])));
            for (int i=0;i<Math.min(4,list.size());i++)
                lines.add(Component.literal(fit(labels.get(list.get(i)),width-32)));
            if (list.size()>4) lines.add(Component.literal("+"+(list.size()-4)));
            g.renderComponentTooltip(font,lines,mx,my);
        } else if (detail!=null) {
            g.renderComponentTooltip(font,List.of(Component.translatable(detail.getName()),
                    Component.translatable(detail.getCategory()),Component.literal(detail.getName())),mx,my);
        }
    }
}
