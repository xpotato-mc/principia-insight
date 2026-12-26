package dev.xpotato.mc.insight;

import java.util.function.Consumer;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record Action(int id, BlockPos root, boolean confirm) implements CustomPacketPayload {
    public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"select"));
    static final StreamCodec<FriendlyByteBuf,Action> CODEC = StreamCodec.of((b,a) -> {
        b.writeInt(a.id);
        b.writeBlockPos(a.root);
        b.writeBoolean(a.confirm);
    }, b -> new Action(b.readInt(),b.readBlockPos(),b.readBoolean()));
    public Type<Action> type() { return TYPE; }

    public record Preview(int id, List<BlockPos> targets, int logs) implements CustomPacketPayload {
        public static Consumer<Preview> display = preview -> {};
        public static final Type<Preview> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"preview"));
        static final StreamCodec<FriendlyByteBuf,Preview> CODEC = StreamCodec.of((b,f) -> {
            b.writeInt(f.id);
            b.writeByte(f.logs);
            b.writeByte(f.targets.size());
            for (var pos : f.targets) b.writeBlockPos(pos);
        }, b -> {
            int id = b.readInt(), logs = b.readUnsignedByte();
            int size = b.readUnsignedByte();
            if (size>192 || logs>size) throw new IllegalArgumentException("Invalid selection");
            var positions = new java.util.ArrayList<BlockPos>(size);
            for (int i=0;i<size;i++) positions.add(b.readBlockPos());
            return new Preview(id,positions,logs);
        });
        public Type<Preview> type() { return TYPE; }
    }

    // Only contiguous vertical trunks qualify. No entity, loot or collision is created by the client.
    public record Fall(BlockPos base, BlockState state, int height, Direction direction) implements CustomPacketPayload {
        public static Consumer<Fall> display = fall -> {};
        static final Type<Fall> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"fall"));
        static final StreamCodec<FriendlyByteBuf,Fall> CODEC = StreamCodec.of((b,f) -> {
            b.writeBlockPos(f.base);
            b.writeVarInt(Block.getId(f.state));
            b.writeByte(f.height);
            b.writeByte(f.direction.get2DDataValue());
        }, b -> new Fall(b.readBlockPos(), Block.stateById(b.readVarInt()),
                Math.min(16,b.readUnsignedByte()), Direction.from2DDataValue(b.readUnsignedByte())));
        public Type<Fall> type() { return TYPE; }
    }
}
