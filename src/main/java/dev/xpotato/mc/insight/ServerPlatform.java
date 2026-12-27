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
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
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
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.core.Holder;
@Mod("principia_insight")
public final class ServerPlatform {
    private final ModConfigSpec.Builder config=new ModConfigSpec.Builder();
    ModConfigSpec.BooleanValue define(String key,boolean value) { return config.define(key,value); }
    ModConfigSpec.IntValue defineInRange(String key,int value,int min,int max) { return config.defineInRange(key,value,min,max); }
    void performance(ModConfigSpec.BooleanValue enabled) { Performance.register(enabled); }

    static CompoundTag data(ServerPlayer p) { return p.getPersistentData(); }
    static final TagKey<Block> ORES=Tags.Blocks.ORES;
    static boolean suitable(ItemStack tool,String key) {
        return !tool.isEmpty() && tool.canPerformAction(key.equals("tree") ? ItemAbilities.AXE_DIG
                : key.equals("dig") ? ItemAbilities.SHOVEL_DIG : ItemAbilities.PICKAXE_DIG);
    }
    static boolean allowLeaf(ServerLevel l,ServerPlayer p,BlockPos pos,BlockState state) {
        return !CommonHooks.fireBlockBreak(l,p.gameMode.getGameModeForPlayer(),p,pos,state).isCanceled();
    }
    static boolean harvest(BlockState state,ServerLevel l,BlockPos pos,ServerPlayer p) { return state.canHarvestBlock(l,pos,p); }
    static int enchantment(ItemStack stack,Holder<Enchantment> key) { return stack.getEnchantmentLevel(key); }
    static boolean connected(ServerPlayer p) { return p.connection.getConnection().isConnected(); }
    static boolean canSend(ServerPlayer p,CustomPacketPayload.Type<?> type) { return p.connection.hasChannel(type); }
    static void send(ServerPlayer p,CustomPacketPayload packet) { PacketDistributor.sendToPlayer(p,packet); }

    public ServerPlatform(ModContainer container,net.neoforged.bus.api.IEventBus bus) {
        var game=new Insight(this);
        Placed.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> Inspection.register(new ServerPayloads(e.registrar("1").optional()),game::sendFlags));
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional()
                .playToServer(SortInventory.TYPE, SortInventory.CODEC, (a,c) -> game.sort((ServerPlayer)c.player(),null,a))
                .playToServer(SortInventory.Chest.TYPE, SortInventory.Chest.CODEC, (a,c) -> game.sort((ServerPlayer)c.player(),a,null))
                .playToServer(Action.TYPE, Action.CODEC, (a,c) -> game.handle((ServerPlayer)c.player(),a))
                .playToClient(Performance.TYPE, Performance.CODEC, (s,c) -> Performance.receive.accept(s))
                .playToClient(Action.Preview.TYPE, Action.Preview.CODEC, (f,c) -> Action.Preview.display.accept(f))
                .playToClient(Action.Fall.TYPE, Action.Fall.CODEC, (f,c) -> Action.Fall.display.accept(f)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel l) || !(e.getEntity() instanceof Player)) return;
            if (e instanceof BlockEvent.EntityMultiPlaceEvent multi) {
                for (var snap : multi.getReplacedBlockSnapshots())
                    Placed.mark(l,snap.getPos(),!game.kind(snap.getCurrentState()).isEmpty());
            } else Placed.mark(l,e.getPos(),!game.kind(e.getPlacedBlock()).isEmpty());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent e) -> {
            if (e.getLevel() instanceof ServerLevel l && e.getPlayer().isCreative()) Placed.mark(l,e.getPos(),false);
            if (!(e.getPlayer() instanceof ServerPlayer p)) return;
            if (!game.beforeBreak(p,e.getPos())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e)->{
            if(e.getEntity() instanceof ServerPlayer p) game.logout(p);
        });
        container.registerConfig(ModConfig.Type.SERVER, config.build());
        NeoForge.EVENT_BUS.addListener((LeftClickBlock e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            if(e.getAction()==LeftClickBlock.Action.START || e.getAction()==LeftClickBlock.Action.ABORT)
                game.attack(p,e.getPos(),e.getAction()==LeftClickBlock.Action.ABORT);
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e)->game.commands(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(BlockDropsEvent e)->{
            if(!e.isCanceled()) game.drops(e.getLevel(),e.getPos(),e.getState(),e.getBreaker() instanceof ServerPlayer p?p:null,e.getTool());
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e)->{
            if(e.getEntity() instanceof ServerPlayer p) game.tick(p);
        });
    }
}
