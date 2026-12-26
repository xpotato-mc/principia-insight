package dev.xpotato.mc.insight;

import java.util.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record Inspection(int entity) implements CustomPacketPayload {
    public static final List<String> KEYS = List.of("ore","stone","dig","tree","pickup","swap","deep");
    public static final int RANGE=96;

    static boolean visible(ServerPlayer player,Mob mob) {
        if (!mob.isAlive() || mob.isInvisibleTo(player)) return false;
        double distance=player.distanceToSqr(mob);
        if (distance>RANGE*RANGE) return false;
        if (distance>64) {
            var from=player.getEyePosition();
            if (mob.getBoundingBox().inflate(.35).clip(from,from.add(player.getLookAngle().scale(RANGE))).isEmpty())
                return false;
            var a=player.blockPosition();
            var b=mob.blockPosition();
            if (!player.level().hasChunksAt(net.minecraft.core.BlockPos.min(a,b),net.minecraft.core.BlockPos.max(a,b)))
                return false;
        }
        return player.hasLineOfSight(mob);
    }

    public static final int SETTINGS = -1;
    public static final Type<Inspection> TYPE = id("inspect");
    private static <T extends CustomPacketPayload> Type<T> id(String key) {
        return new Type<>(ResourceLocation.fromNamespaceAndPath(Insight.ID,key));
    }
    public Type<Inspection> type() { return TYPE; }
    public record Flags(int allowed,int active) implements CustomPacketPayload {
        public static final Type<Flags> TYPE = id("flags");
        public Type<Flags> type() { return TYPE; }
        public static Consumer<Flags> receive = f -> {};
    }
    public record Effects(UUID target,List<ResourceLocation> icons,int more) implements CustomPacketPayload {
        public static final Type<Effects> TYPE = id("effects");
        public Type<Effects> type() { return TYPE; }
        public static Consumer<Effects> receive = f -> {};

        public static Effects read(Mob mob) {
            var icons = new ArrayList<ResourceLocation>(5);
            int more = 0;
            for (var effect : mob.getActiveEffects()) {
                if (!effect.showIcon()) continue;
                if (icons.size()<5) icons.add(BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value()));
                else more++;
            }
            return new Effects(mob.getUUID(),icons,more);
        }
    }

    public static String tool(BlockState s) {
        if (!s.requiresCorrectToolForDrops()) return "";
        return s.is(BlockTags.MINEABLE_WITH_PICKAXE) ? "pickaxe" : s.is(BlockTags.MINEABLE_WITH_AXE)
                ? "axe" : s.is(BlockTags.MINEABLE_WITH_SHOVEL) ? "shovel" : s.is(BlockTags.MINEABLE_WITH_HOE) ? "hoe" : "";
    }

    static void register(PayloadRegistrar registrar,Consumer<ServerPlayer> settings) {
        var next = new WeakHashMap<ServerPlayer,Integer>();
        registrar.playToServer(TYPE, StreamCodec.<FriendlyByteBuf,Inspection>of(
                (b,q)->b.writeInt(q.entity),b->new Inspection(b.readInt())),(q,c)->{
            var p=(ServerPlayer)c.player();
            if (q.entity==SETTINGS) { settings.accept(p); return; }
            int now=p.getServer().getTickCount();
            if (!p.connection.hasChannel(Effects.TYPE) || now<next.getOrDefault(p,0)) return;
            next.put(p,now+5);
            if (p.level().getEntity(q.entity) instanceof Mob mob && visible(p,mob))
                PacketDistributor.sendToPlayer(p,Effects.read(mob));
        }).playToClient(Flags.TYPE,StreamCodec.<FriendlyByteBuf,Flags>of(
                (b,f)->{ b.writeByte(f.allowed); b.writeByte(f.active); },
                b->new Flags(b.readUnsignedByte(),b.readUnsignedByte())),(f,c)->Flags.receive.accept(f))
          .playToClient(Effects.TYPE,StreamCodec.<FriendlyByteBuf,Effects>of((b,e)->{
                b.writeUUID(e.target);
                b.writeCollection(e.icons,FriendlyByteBuf::writeResourceLocation);
                b.writeVarInt(e.more);
            },b->new Effects(b.readUUID(),b.readCollection(n->{ if (n<0 || n>5) throw new IllegalArgumentException(); return new ArrayList<ResourceLocation>(n); },
                    FriendlyByteBuf::readResourceLocation),b.readVarInt())),(e,c)->Effects.receive.accept(e));
    }
}
