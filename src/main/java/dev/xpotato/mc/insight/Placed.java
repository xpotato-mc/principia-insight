package dev.xpotato.mc.insight;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;

final class Placed {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Insight.ID);
    private static final Supplier<AttachmentType<IntOpenHashSet>> MARKS = TYPES.register("placed",
            () -> AttachmentType.builder(() -> new IntOpenHashSet())
                    .serialize(Codec.INT_STREAM.xmap(stream -> new IntOpenHashSet(stream.toArray()),
                            (IntOpenHashSet set) -> java.util.Arrays.stream(set.toIntArray())), set -> !set.isEmpty()).build());

    static void register(IEventBus bus) { TYPES.register(bus); }

    private static int key(BlockPos pos) {
        return pos.getY()<<8 | (pos.getZ()&15)<<4 | pos.getX()&15;
    }

    static boolean has(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk == null || chunk.hasData(MARKS.get()) && chunk.getData(MARKS.get()).contains(key(pos));
    }

    static void mark(ServerLevel level, BlockPos pos, boolean placed) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk == null || !placed && !chunk.hasData(MARKS.get())) return;
        var set = chunk.getData(MARKS.get());
        if (placed ? set.add(key(pos)) : set.remove(key(pos))) chunk.setUnsaved(true);
    }
}
