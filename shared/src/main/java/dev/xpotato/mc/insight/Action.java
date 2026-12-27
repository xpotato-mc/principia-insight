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
    public static final int MAX_LOGS=128, MAX_LEAVES=384, MAX_PARTS=MAX_LOGS+MAX_LEAVES;
    public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"select_v2"));
    static final StreamCodec<FriendlyByteBuf,Action> CODEC = StreamCodec.of((b,a) -> {
        b.writeInt(a.id);
        b.writeBlockPos(a.root);
        b.writeBoolean(a.confirm);
    }, b -> new Action(b.readInt(),b.readBlockPos(),b.readBoolean()));
    public Type<Action> type() { return TYPE; }

    public record Preview(int id, List<BlockPos> targets, int logs) implements CustomPacketPayload {
        public static Consumer<Preview> display = preview -> {};
        public static final Type<Preview> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"preview_v2"));
        static final StreamCodec<FriendlyByteBuf,Preview> CODEC = StreamCodec.of((b,f) -> {
            b.writeInt(f.id);
            b.writeByte(f.logs);
            b.writeShort(f.targets.size());
            for (var pos : f.targets) b.writeBlockPos(pos);
        }, b -> {
            int id = b.readInt(), logs = b.readUnsignedByte();
            int size = b.readUnsignedShort();
            if (size>MAX_PARTS || logs>MAX_LOGS || logs>size) throw new IllegalArgumentException("Invalid selection");
            var positions = new java.util.ArrayList<BlockPos>(size);
            for (int i=0;i<size;i++) positions.add(b.readBlockPos());
            return new Preview(id,positions,logs);
        });
        public Type<Preview> type() { return TYPE; }
    }

    // No entity, loot or collision is created by the client.
    public record Part(BlockPos offset,BlockState state) {}
    public record Fall(BlockPos base, BlockState state, int height, Direction direction, boolean moving, List<Part> parts) implements CustomPacketPayload {
        public Fall {
            if (parts.size()>MAX_PARTS) throw new IllegalArgumentException("Crown too large");
        }
        public static Consumer<Fall> display = fall -> {};
        static final Type<Fall> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,"fall_crown_v2"));
        static final StreamCodec<FriendlyByteBuf,Fall> CODEC = StreamCodec.of((b,f) -> {
            b.writeBlockPos(f.base);
            b.writeVarInt(Block.getId(f.state));
            b.writeByte(f.height);
            b.writeByte(f.direction.get2DDataValue());
            b.writeBoolean(f.moving);
            b.writeShort(f.parts.size());
            for (var leaf:f.parts) {
                b.writeByte(leaf.offset.getX());
                b.writeByte(leaf.offset.getY());
                b.writeByte(leaf.offset.getZ());
                b.writeVarInt(Block.getId(leaf.state));
            }
        }, b -> {
            var base=b.readBlockPos();
            var state=Block.stateById(b.readVarInt());
            int height=Math.min(16,b.readUnsignedByte());
            var direction=Direction.from2DDataValue(b.readUnsignedByte());
            boolean moving=b.readBoolean();
            int count=b.readUnsignedShort();
            if (count>MAX_PARTS) throw new IllegalArgumentException("Crown too large");
            var parts=new java.util.ArrayList<Part>(count);
            for (int i=0;i<count;i++) parts.add(new Part(new BlockPos(b.readByte(),b.readByte(),b.readByte()),
                    Block.stateById(b.readVarInt())));
            return new Fall(base,state,height,direction,moving,parts);
        });
        public Type<Fall> type() { return TYPE; }
    }
}
