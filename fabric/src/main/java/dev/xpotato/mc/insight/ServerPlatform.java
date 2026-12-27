package dev.xpotato.mc.insight;

import com.mojang.brigadier.arguments.BoolArgumentType;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.core.Holder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import java.util.function.Supplier;

public final class ServerPlatform implements ModInitializer {
    private static final AttachmentType<CompoundTag> SETTINGS = AttachmentRegistry.create(
        ResourceLocation.fromNamespaceAndPath(Insight.ID,"settings"),
        b -> b.initializer(CompoundTag::new).persistent(CompoundTag.CODEC).copyOnDeath());
    private final Options config=new Options("server");
    private static Insight game;

    Supplier<Boolean> define(String key,boolean value) { return config.define(key,value); }
    Supplier<Integer> defineInRange(String key,int value,int min,int max) { return config.defineInRange(key,value,min,max); }
    void performance(Supplier<Boolean> enabled) { Performance.register(enabled); }

    static CompoundTag data(ServerPlayer p) { return p.getAttachedOrCreate(SETTINGS); }
    static final TagKey<Block> ORES=TagKey.create(Registries.BLOCK,ResourceLocation.parse("c:ores"));
    static boolean suitable(ItemStack tool,String key) {
        return tool.is(key.equals("tree") ? net.minecraft.tags.ItemTags.AXES
                : key.equals("dig") ? net.minecraft.tags.ItemTags.SHOVELS : net.minecraft.tags.ItemTags.PICKAXES);
    }
    static boolean allowLeaf(ServerLevel l,ServerPlayer p,BlockPos pos,BlockState state) {
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(l,p,pos,state,null);
    }
    static boolean harvest(BlockState state,ServerLevel l,BlockPos pos,ServerPlayer p) { return p.hasCorrectToolForDrops(state); }
    static int enchantment(ItemStack stack,Holder<Enchantment> key) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(key,stack);
    }
    static boolean connected(ServerPlayer p) { return !p.hasDisconnected(); }
    static boolean canSend(ServerPlayer p,CustomPacketPayload.Type<?> type) { return ServerPlayNetworking.canSend(p,type); }
    static void send(ServerPlayer p,CustomPacketPayload packet) { ServerPlayNetworking.send(p,packet); }

    public static void placed(ServerLevel level,BlockPos pos) {
        Placed.mark(level,pos,!game.kind(level.getBlockState(pos)).isEmpty());
    }
    public static void attack(ServerPlayer p,BlockPos pos,boolean abort) { game.attack(p,pos,abort); }

    @Override public void onInitialize() {
        Placed.init();
        game=new Insight(this);
        config.save();
        var packets=new ServerPayloads();
        Inspection.register(packets,game::sendFlags);
        packets
                .playToServer(SortInventory.TYPE, SortInventory.CODEC, (a,c) -> game.sort((ServerPlayer)c.player(),null,a))
                .playToServer(SortInventory.Chest.TYPE, SortInventory.Chest.CODEC, (a,c) -> game.sort((ServerPlayer)c.player(),a,null))
                .playToServer(Action.TYPE, Action.CODEC, (a,c) -> game.handle((ServerPlayer)c.player(),a))
                .playToClient(Performance.TYPE, Performance.CODEC, (s,c) -> Performance.receive.accept(s))
                .playToClient(Action.Preview.TYPE, Action.Preview.CODEC, (f,c) -> Action.Preview.display.accept(f))
                .playToClient(Action.Fall.TYPE, Action.Fall.CODEC, (f,c) -> Action.Fall.display.accept(f));

        CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)->game.commands(dispatcher));
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->game.logout(handler.player));
        PlayerBlockBreakEvents.BEFORE.register((level,player,pos,state,be)->
                !(player instanceof ServerPlayer p) || game.beforeBreak(p,pos));
        PlayerBlockBreakEvents.AFTER.register((level,player,pos,state,be)->{
            if(level instanceof ServerLevel l && player instanceof ServerPlayer p)
                game.drops(l,pos,state,p,p.getMainHandItem());
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var p:server.getPlayerList().getPlayers()) game.tick(p);
        });
    }
}
