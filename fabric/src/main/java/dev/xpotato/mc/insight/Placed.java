package dev.xpotato.mc.insight;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.resources.ResourceLocation;

final class Placed {
    private static final AttachmentType<IntOpenHashSet> MARKS=AttachmentRegistry.create(
        ResourceLocation.fromNamespaceAndPath(Insight.ID,"placed"),
        b->b.initializer(()->new IntOpenHashSet()).persistent(Codec.INT_STREAM.xmap(
            stream -> new IntOpenHashSet(stream.toArray()),set -> java.util.Arrays.stream(set.toIntArray()))));
    static void init() {}

    private static int key(BlockPos pos) {
        return pos.getY()<<8 | (pos.getZ()&15)<<4 | pos.getX()&15;
    }

    static boolean has(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk == null || chunk.hasAttached(MARKS) && chunk.getAttachedOrCreate(MARKS).contains(key(pos));
    }

    static void mark(ServerLevel level, BlockPos pos, boolean placed) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk == null || !placed && !chunk.hasAttached(MARKS)) return;
        var set = chunk.getAttachedOrCreate(MARKS);
        if (placed ? set.add(key(pos)) : set.remove(key(pos))) chunk.setUnsaved(true);
    }
}
