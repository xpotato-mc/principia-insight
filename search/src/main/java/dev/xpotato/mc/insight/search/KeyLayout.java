package dev.xpotato.mc.insight.search;

import java.util.ArrayList;
import java.util.List;

/** GLFW key numbers. Mouse buttons use -1 through -8. Code 0 is display-only. Coordinates are quarter units. */
public final class KeyLayout {
    public record Cap(int code, String label, int x, int y, int w, int h) {}
    private final List<Cap> caps = new ArrayList<>();

    private void row(int x,int y,String spec) {
        for (String token : spec.split(" ")) {
            String[] parts = token.split(":");
            int w = parts.length>2 ? Integer.parseInt(parts[2]) : 4;
            if (!parts[0].equals("_")) {
                int code = parts.length==1 ? token.charAt(0) : Integer.parseInt(parts[0]);
                caps.add(new Cap(code,parts.length==1 ? token : parts[1],x,y,w,parts.length>3 ? 2 : 1));
            }
            x+=w;
        }
    }

    public static List<Cap> page(boolean extra, boolean jis) {
        var board = new KeyLayout();
        if (!extra) {
            board.row(0,0,"256:Esc:6 290:F1 291:F2 292:F3 293:F4 _:_:2 294:F5 295:F6 296:F7 297:F8 _:_:2 298:F9 299:F10 300:F11 301:F12");
            if (jis) {
                board.row(0,1,"96:半/全 1 2 3 4 5 6 7 8 9 0 - 61:^ 0:¥ 259:BS");
                board.row(0,2,"258:Tab:6 Q W E R T Y U I O P 91:@ 93:[ 257:Enter:6:2");
                board.row(0,3,"280:英数:6 A S D F G H J K L ; 39:： 92:]");
                board.row(0,4,"340:Shift:9 Z X C V B N M , . / 0:ろ 344:Shift:7");
                board.row(0,5,"341:Ctrl:6 343:Win:5 342:Alt:5 0:無変換:6 32:Space:10 0:変換:5 0:かな:5 346:Alt:4 347:Win:4 348:Menu:5 345:Ctrl:5");
            } else {
                board.row(0,1,"96:` 1 2 3 4 5 6 7 8 9 0 - = 259:Back:8");
                board.row(0,2,"258:Tab:6 Q W E R T Y U I O P [ ] 92:\\:6");
                board.row(0,3,"280:Caps:7 A S D F G H J K L ; ' 257:Enter:9");
                board.row(0,4,"340:Shift:9 Z X C V B N M , . / 344:Shift:11");
                board.row(0,5,"341:Ctrl:6 343:Win:5 342:Alt:5 32:Space:22 346:Alt:5 347:Win:5 348:Menu:6 345:Ctrl:6");
            }
        } else {
            board.row(0,0,"283:Prt:6 281:Scr:6 284:Pause:7");
            board.row(0,1,"260:Ins:6 268:Home:6 266:PgUp:7");
            board.row(0,2,"261:Del:6 269:End:6 267:PgDn:7");
            board.row(6,4,"265:↑:6");
            board.row(0,5,"263:←:6 264:↓:6 262:→:6");
            board.row(22,0,"302:F13:6 303:F14:6 304:F15:6");
            board.row(22,1,"305:F16:6 306:F17:6 307:F18:6");
            board.row(22,2,"308:F19:6 309:F20:6 310:F21:6");
            board.row(22,3,"311:F22:6 312:F23:6 313:F24:6");
            board.row(22,4,"314:F25:6 161:W1:6 162:W2:6");
            board.row(43,0,"336:=");
            board.row(43,1,"282:Num 331:/ 332:* 333:-");
            board.row(43,2,"327:7 328:8 329:9 334:+:4:2");
            board.row(43,3,"324:4 325:5 326:6");
            board.row(43,4,"321:1 322:2 323:3 335:Ent:4:2");
            board.row(43,5,"320:0:8 330:.");
        }
        board.row(62,0,"-1:L:5:2 -3:M:4:2 -2:R:5:2");
        board.row(62,2,"-4:4:5 -5:5:4 -6:6:5");
        board.row(62,3,"-7:7:7 -8:8:7");
        return List.copyOf(board.caps);
    }
}
