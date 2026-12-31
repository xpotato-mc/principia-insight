package dev.xpotato.mc.insight.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

// Doubled center coordinates support even diameters without rounding the center.
final class BuildShell {
    private static BlockPos anchor;
    private static int mode,size,slice;
    private static List<AABB> cached=List.of();

    static List<AABB> boxes(BlockPos center,int shape,int diameter,int layer) {
        if (!center.equals(anchor) || mode!=shape || size!=diameter || slice!=layer) {
            cached=generate(shape,diameter,layer).stream()
                    .map(p->new AABB(center.offset(p)).deflate(.018)).toList();
            anchor=center;
            mode=shape;
            size=diameter;
            slice=layer;
        }
        return cached;
    }

    static List<BlockPos> generate(int shape,int d,int layer) {
        var cells=new ArrayList<BlockPos>();
        boolean sphere=shape==6;
        int mid=(d-1)/2;
        for (int j=0;j<(sphere?d:1);j++) {
            if (sphere && layer!=0 && j!=layer-1) continue;
            int y=sphere?2*j+1-d:0;
            for (int i=0;i<d;i++) for (int k=0;k<d;k++) {
                int x=2*i+1-d,z=2*k+1-d;
                int r2=x*x+y*y+z*z;
                int max=Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)));
                // The outward face neighbor with the greatest radius must be outside.
                if (r2>d*d || r2+4*max+4<=d*d) continue;
                int a=i-mid,b=k-mid;
                cells.add(switch(shape) {
                    case 4 -> new BlockPos(a,b,0);
                    case 5 -> new BlockPos(0,b,a);
                    case 6 -> new BlockPos(a,j-mid,b);
                    default -> new BlockPos(a,0,b);
                });
            }
        }
        return cells;
    }
}
