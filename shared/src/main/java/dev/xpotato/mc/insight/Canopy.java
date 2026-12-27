package dev.xpotato.mc.insight;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;

// Trace support through leaves, ignoring precisely the trunk that is about to disappear.
// Bound world reads even in a continuous forest. Unknown boundaries count as support.
final class Canopy {
    private static final Direction[] SIDES=Direction.values();
    private final ServerLevel level;
    private final Set<BlockPos> trunk;
    private final Map<BlockPos,Integer> nodes=new HashMap<>();
    private static final int LOG=0, LEAF=1, OTHER=2;

    Canopy(ServerLevel level,Collection<BlockPos> logs) {
        this.level=level;
        trunk=new HashSet<>(logs);
    }

    private int node(BlockPos pos) {
        if (trunk.contains(pos)) return OTHER;
        Integer cached=nodes.get(pos);
        if (cached!=null) return cached;
        if (nodes.size()>=2048 || !level.isLoaded(pos)) return LOG;
        var state=level.getBlockState(pos);
        int type=state.is(BlockTags.LOGS) ? LOG : state.hasProperty(LeavesBlock.DISTANCE) ? LEAF : OTHER;
        nodes.put(pos,type);
        return type;
    }

    // Multi-source BFS out to possible supports, then propagate from those supports back.
    Set<BlockPos> supported(Collection<BlockPos> candidates) {
        var graph=new HashSet<BlockPos>();
        var frontier=new ArrayDeque<BlockPos>();
        var supported=new HashSet<BlockPos>();
        var seeds=new ArrayDeque<BlockPos>();
        for (var pos:candidates) if (!trunk.contains(pos) && graph.add(pos)) frontier.add(pos);
        for (int depth=1;depth<LeavesBlock.DECAY_DISTANCE;depth++) {
            for (int n=frontier.size();n>0;n--) {
                var pos=frontier.remove();
                for (var side:SIDES) {
                    var near=pos.relative(side);
                    int type=node(near);
                    if (type==LOG && supported.add(pos)) seeds.add(pos);
                    if (type==LEAF && depth+1<LeavesBlock.DECAY_DISTANCE && graph.add(near)) frontier.add(near);
                }
            }
        }
        for (int depth=2;depth<LeavesBlock.DECAY_DISTANCE;depth++) {
            for (int n=seeds.size();n>0;n--) {
                var pos=seeds.remove();
                for (var side:SIDES) {
                    var near=pos.relative(side);
                    if (graph.contains(near) && supported.add(near)) seeds.add(near);
                }
            }
        }
        return supported;
    }
}
