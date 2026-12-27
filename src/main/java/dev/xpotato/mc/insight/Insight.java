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

@Mod("principia_insight")
public final class Insight {
    public static final String ID = "principia_insight";
    private static final String FLAGS = ID + "_settings";
    private static final TagKey<Block> DIG = tag("dig"), STONES = tag("stones"), ORES = tag("ores"), LOGS = tag("logs"), DENY = tag("excluded");
    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(ID, path));
    }
    private final ModConfigSpec.BooleanValue names;
    private final ModConfigSpec.IntValue limit, radius, wideLimit;
    private final Map<String, ModConfigSpec.BooleanValue> allowed = new LinkedHashMap<>();
    private final Map<ServerPlayer, Batch> work = new WeakHashMap<>();

    private final Map<ServerPlayer,Integer> requests = new WeakHashMap<>();
    private final Map<ServerPlayer,Integer> lastTreeHint=new WeakHashMap<>();
    private static Insight runtime;
    private final Map<ServerPlayer,Integer> lastSort = new WeakHashMap<>();
    private final ModConfigSpec.BooleanValue sortEnabled;

    private void sort(ServerPlayer player, SortInventory.Chest chest,SortInventory inventory) {
        if (!sortEnabled.get() || work.containsKey(player)) return;
        Integer last = lastSort.get(player);
        // A single hovered slot may move once per tick. Bulk operations remain throttled.
        int delay=chest!=null && chest.operation()>0 ? 1 : 5;
        if (last!=null && player.tickCount-last<delay) return;
        lastSort.put(player, player.tickCount);
        if (chest==null) SortInventory.apply(player,inventory.order(),inventory.locks());
        else chest.apply(player);
    }

    private void handle(ServerPlayer p, Action a) {
        if (a.id()==0) { stop(p); return; }
        if (a.confirm()) {
            confirm(p,a.id(),a.root());
            return;
        }
        var last = requests.get(p);
        if (last!=null && p.tickCount-last<4) {
            if (p.connection.hasChannel(Action.Preview.TYPE))
                PacketDistributor.sendToPlayer(p,new Action.Preview(a.id(),List.of(),0));
            return;
        }
        requests.put(p,p.tickCount);
        stop(p);
        if (!p.connection.hasChannel(Action.Preview.TYPE)) return;
        var hit = p.pick(Math.min(6,p.blockInteractionRange()),1,false);
        if (hit instanceof net.minecraft.world.phys.BlockHitResult block && hit.getType()==HitResult.Type.BLOCK
                && block.getBlockPos().equals(a.root())) {
            PacketDistributor.sendToPlayer(p,select(p,a.id(),a.root(),block.getDirection()));
        } else PacketDistributor.sendToPlayer(p,new Action.Preview(a.id(),List.of(),0));
    }

    // Entry point for server-side integrations. Clients supply no list or block states.
    public static Action.Preview select(ServerPlayer p, int id, BlockPos root) {
        return select(p,id,root,p.getDirection());
    }

    public static Action.Preview select(ServerPlayer p,int id,BlockPos root,Direction face) {
        return runtime.plan(p,id,root.immutable(),face);
    }

    private Action.Preview plan(ServerPlayer p, int id, BlockPos root,Direction normal) {
        stop(p);
        var none = new Action.Preview(id,List.of(),0);
        var level = p.serverLevel();
        if (id==0 || !survival(p) || p.isShiftKeyDown() || !p.canInteractWithBlock(root,0)
                || !level.isLoaded(root) || limit.get()<2) return none;
        var state = level.getBlockState(root);
        var key = kind(state);
        if (key.isEmpty() || !enabled(p,key) || !suitable(p.getMainHandItem(),key)) return none;
        var batch = new Batch(p,key,root,state,id,normal);
        if (!batch.accepts(p,root,state) || !batch.prepare(p)) {
            if (batch.tree && p.connection!=null && p.tickCount-lastTreeHint.getOrDefault(p,-100)>=100) {
                lastTreeHint.put(p,p.tickCount);
                p.displayClientMessage(Component.translatable("insight.tree."+batch.reason,batch.cap),true);
            }
            return none;
        }
        work.put(p,batch);
        return new Action.Preview(id,List.copyOf(batch.targets.keySet()),batch.height);
    }

    public static void confirm(ServerPlayer p, int id, BlockPos root) {
        var b = runtime.work.get(p);
        if (b!=null && b.id==id && !b.running && !b.confirmed && b.root.equals(root) && b.waiting(p)) {
            b.confirmed=true;
            b.confirmedAt=p.tickCount;
        }
    }

    public static void cancel(ServerPlayer p) { runtime.stop(p); }

    public Insight(ModContainer container, net.neoforged.bus.api.IEventBus bus) {
        runtime = this;
        Placed.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> Inspection.register(e.registrar("1").optional(),this::sendFlags));
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional()
                .playToServer(SortInventory.TYPE, SortInventory.CODEC, (a,c) -> sort((ServerPlayer)c.player(),null,a))
                .playToServer(SortInventory.Chest.TYPE, SortInventory.Chest.CODEC, (a,c) -> sort((ServerPlayer)c.player(),a,null))
                .playToServer(Action.TYPE, Action.CODEC, (a,c) -> handle((ServerPlayer)c.player(),a))
                .playToClient(Performance.TYPE, Performance.CODEC, (s,c) -> Performance.receive.accept(s))
                .playToClient(Action.Preview.TYPE, Action.Preview.CODEC, (f,c) -> Action.Preview.display.accept(f))
                .playToClient(Action.Fall.TYPE, Action.Fall.CODEC, (f,c) -> Action.Fall.display.accept(f)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel l) || !(e.getEntity() instanceof Player)) return;
            if (e instanceof BlockEvent.EntityMultiPlaceEvent multi) {
                for (var snap : multi.getReplacedBlockSnapshots())
                    Placed.mark(l,snap.getPos(),!kind(snap.getCurrentState()).isEmpty());
            } else Placed.mark(l,e.getPos(),!kind(e.getPlacedBlock()).isEmpty());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent e) -> {
            if (e.getLevel() instanceof ServerLevel l && e.getPlayer().isCreative()) Placed.mark(l,e.getPos(),false);
            if (!(e.getPlayer() instanceof ServerPlayer p)) return;
            var b = work.get(p);
            if (b!=null && !b.running && b.confirmed && b.root.equals(e.getPos())
                    && b.waiting(p) && !b.equip(p)) {
                e.setCanceled(true);
                stop(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) { stop(p); requests.remove(p); lastSort.remove(p); lastTreeHint.remove(p); }
        });
        var config = new ModConfigSpec.Builder();
        for (String name : Inspection.KEYS) allowed.put(name, config.define(name, true));
        Performance.register(config.define("sharePerformance",true));
        sortEnabled = config.define("inventorySort", true);
        names = config.define("moddedNameFallback", true);
        wideLimit = config.defineInRange("wideTreeLogs",128,0,128);
        limit = config.defineInRange("blocksIncludingFirst", 32, 1, 64);
        radius = config.defineInRange("pickupRadius", 4, 1, 8);
        container.registerConfig(ModConfig.Type.SERVER, config.build());
        NeoForge.EVENT_BUS.addListener((LeftClickBlock e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            var b = work.get(p);
            if (b==null || b.running || !b.confirmed) return;
            if (e.getAction()==LeftClickBlock.Action.ABORT) b.interrupted=true;
            if (e.getAction()==LeftClickBlock.Action.START) {
                if (!b.root.equals(e.getPos())) stop(p);
                else b.interrupted=false;
            }
        });
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::drops);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private boolean enabled(ServerPlayer p, String key) {
        var data = p.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG)) return false;
        var saved = data.getCompound(Player.PERSISTED_NBT_TAG);
        return saved.contains(FLAGS) && saved.getCompound(FLAGS).getBoolean(key)
                && allowed.get(key).get();
    }

    private void sendFlags(ServerPlayer p) {
        if (p.connection==null || !p.connection.getConnection().isConnected() || !p.connection.hasChannel(Inspection.Flags.TYPE)) return;
        int permitted=0,active=0;
        for (int i=0;i<Inspection.KEYS.size();i++) {
            String key=Inspection.KEYS.get(i);
            if (allowed.get(key).get()) permitted |= 1<<i;
            if (enabled(p,key)) active |= 1<<i;
        }
        PacketDistributor.sendToPlayer(p,new Inspection.Flags(permitted,active));
    }

    private void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("insight");
        for (var key : allowed.keySet()) {
            root.then(Commands.literal(key).executes(c -> {
                var p = c.getSource().getPlayerOrException();
                p.sendSystemMessage(Component.literal("Insight " + key + " = " + enabled(p,key)));
                return 1;
            }).then(Commands.argument("enabled", BoolArgumentType.bool()).executes(c -> {
                var p = c.getSource().getPlayerOrException();
                boolean on = BoolArgumentType.getBool(c,"enabled");
                if (on && !allowed.get(key).get()) {
                    sendFlags(p);
                    p.sendSystemMessage(Component.literal("Insight " + key + " disabled by server"));
                    return 0;
                }
                var data = p.getPersistentData();
                var saved = data.getCompound(Player.PERSISTED_NBT_TAG);
                CompoundTag flags = saved.getCompound(FLAGS);
                flags.putBoolean(key, on);
                saved.put(FLAGS, flags);
                data.put(Player.PERSISTED_NBT_TAG, saved);
                if (!on && !key.equals("pickup")) stop(p);
                sendFlags(p);
                p.sendSystemMessage(Component.literal("Insight " + key + " = " + on));
                return 1;
            })));
        }
        event.getDispatcher().register(root);
    }

    private String kind(BlockState state) {
        if (state.is(DENY) || state.hasBlockEntity()) return "";
        if (state.is(Tags.Blocks.ORES) || state.is(ORES)) return "ore";
        if (state.is(BlockTags.LOGS) || state.is(LOGS)) return "tree";
        if (state.is(STONES) || state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE)
                || state.is(Blocks.ANDESITE) || state.is(Blocks.DIORITE) || state.is(Blocks.GRANITE)
                || state.is(Blocks.TUFF)) return "stone";
        if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)
                || state.is(DIG) && state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return "dig";
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!names.get() || id.getNamespace().equals("minecraft")) return "";
        String path = id.getPath();
        if (path.endsWith("_ore") && state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return "ore";
        if ((path.endsWith("_log") || path.endsWith("_stem")) && state.is(BlockTags.MINEABLE_WITH_AXE)) return "tree";
        return "";
    }

    private static boolean survival(ServerPlayer p) {
        return p.isAlive() && !p.isRemoved() && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL;
    }

    private static boolean suitable(ItemStack tool, String key) {
        return !tool.isEmpty() && tool.canPerformAction(key.equals("tree") ? ItemAbilities.AXE_DIG
                : key.equals("dig") ? ItemAbilities.SHOVEL_DIG : ItemAbilities.PICKAXE_DIG);
    }

    private void drops(BlockDropsEvent event) {
        if (event.isCanceled()) return;
        var l = event.getLevel();
        if (Placed.has(l,event.getPos())) {
            Placed.mark(l,event.getPos(),false);
            return;
        }
        if (!(event.getBreaker() instanceof ServerPlayer p)) return;
        var batch = work.get(p);
        if (batch==null || batch.running) return;
        if (batch.confirmed && batch.fresh(p) && batch.root.equals(event.getPos()) && l==p.level()
                && batch.original==event.getState() && batch.tool.is(event.getTool().getItem())
                && !underfoot(p,batch.root) && p.canInteractWithBlock(batch.root,0)) {
            batch.running=true;
            if (p.connection!=null && p.connection.getConnection().isConnected() && p.connection.hasChannel(Action.Preview.TYPE))
                PacketDistributor.sendToPlayer(p,new Action.Preview(batch.id,List.of(batch.root),0));
        } else stop(p);
    }

    private static boolean underfoot(ServerPlayer p, BlockPos pos) {
        return pos.getY() < p.getY() && p.getBoundingBox().move(0,pos.getY()-p.getY(),0)
                .intersects(new net.minecraft.world.phys.AABB(pos));
    }

    private void stop(ServerPlayer p) {
        var batch = work.remove(p);
        if (batch != null) {
            batch.finishFall(p);
            batch.clear(p);
            if (p.connection!=null && p.connection.getConnection().isConnected() && p.connection.hasChannel(Action.Preview.TYPE))
                PacketDistributor.sendToPlayer(p,new Action.Preview(batch.id,List.of(),0));
        }
    }

    private void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var batch = work.get(p);
        if (batch != null && !batch.step(p)) stop(p);
        if (survival(p) && (p.tickCount + p.getId()) % 5 == 0 && enabled(p,"pickup")) pickup(p);
    }

    private void pickup(ServerPlayer p) {
        var level = p.serverLevel();
        int r = radius.get();
        var items = new ArrayList<ItemEntity>(16);
        level.getEntities(EntityType.ITEM, p.getBoundingBox().inflate(r),
                it -> it.isAlive() && !it.hasPickUpDelay() && it.distanceToSqr(p) <= r*r, items, 16);
        for (var it : items) {
            if (!it.isAlive() || !level.hasChunksAt(BlockPos.min(p.blockPosition(),it.blockPosition()), BlockPos.max(p.blockPosition(),it.blockPosition()))) continue;
            var ray = new ClipContext(p.getEyePosition(), it.getBoundingBox().getCenter(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p);
            if (level.clip(ray).getType() == HitResult.Type.MISS) it.playerTouch(p);
        }
    }

    private static int grade(ItemStack tool) {
        if (!(tool.getItem() instanceof TieredItem t)) return 1;
        var tier = t.getTier();
        if (tier == Tiers.NETHERITE) return 4;
        if (tier == Tiers.DIAMOND) return 3;
        if (tier == Tiers.IRON) return 2;
        if (tier == Tiers.WOOD || tier == Tiers.GOLD) return 0;
        return tier.getUses() >= 1500 ? 3 : tier.getUses() >= 250 ? 2 : 1;
    }

    private static boolean foliage(BlockState state) {
        return state.is(BlockTags.LEAVES) && !state.is(DENY) && !state.hasBlockEntity()
                && state.hasProperty(LeavesBlock.PERSISTENT) && !state.getValue(LeavesBlock.PERSISTENT)
                && state.hasProperty(LeavesBlock.DISTANCE);
    }

    private final class Batch {
        final String key;
        final boolean tree;
        final BlockState original;
        final BlockPos root;
        ItemStack tool;
        final int slot;
        final net.minecraft.resources.ResourceKey<Level> dimension;
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        final Set<BlockPos> seen = new HashSet<>();
        final Map<BlockPos,BlockState> targets = new LinkedHashMap<>();
        final int cap, reach, id, created;
        final Direction normal;
        int paused;
        boolean interrupted;
        boolean confirmed, running;
        int confirmedAt;
        int broken = 1, stage, height;
        BlockPos pending;
        BlockPos base;
        boolean wide;
        String reason="protected";
        boolean reject(String key) {
            reason=key;
            return false;
        }
        int leafLimit() { return wide ? Action.MAX_LEAVES : 128; }
        Direction falling;
        List<Action.Part> crown;
        void broadcast(ServerLevel level,boolean moving,List<Action.Part> leaves) {
            var fall=new Action.Fall(base,original,0,falling,moving,List.copyOf(leaves));
            for (var viewer:level.players())
                if (root.closerToCenterThan(viewer.position(),48) && viewer.connection!=null
                        && viewer.connection.getConnection().isConnected() && viewer.connection.hasChannel(Action.Fall.TYPE))
                    PacketDistributor.sendToPlayer(viewer,fall);
        }

        void finishFall(ServerPlayer p) {
            if (falling==null) return;
            if (broken<height) crown.clear();
            var level=p.serverLevel().getServer().getLevel(dimension);
            if (level!=null) broadcast(level,true,crown);
            falling=null;
        }

        Batch(ServerPlayer p, String key, BlockPos root, BlockState state, int id, Direction normal) {
            this.normal=normal;
            this.id = id;
            created = p.tickCount;
            this.key = key;
            tree = key.equals("tree");
            original = state;
            this.root = root;
            base = root;
            tool = p.getMainHandItem();
            slot = p.getInventory().selected;
            dimension = p.level().dimension();
            int g = grade(tool);
            reach = tree ? 6+2*g : plane() ? 7 : 3+g;
            int size = switch (key) {
                case "tree" -> switch(g) { case 0 -> 5; case 1 -> 9; case 2 -> 16; case 3 -> 32; default -> 48; };
                case "dig", "stone" -> g>=3 && enabled(p,"deep") ? 18 : 9;
                default -> Math.min(16,4<<g);
            };
            cap = Math.min(limit.get(),size);
            seen.add(root);
            targets.put(root,state);
        }

        // Only search at the durability boundary. The worn stack goes into the spare's slot.
        boolean equip(ServerPlayer p) {
            if (p.getMainHandItem()!=tool || p.getInventory().selected!=slot) return false;
            if (!tool.isDamageableItem() || tool.getMaxDamage()-tool.getDamageValue()>1) return true;
            var inventory = p.getInventory();
            if (enabled(p,"swap") && p.containerMenu==p.inventoryMenu && tool.getCount()==1) {
                var enchantments = p.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
                var silk = enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH);
                var fortune = enchantments.getHolderOrThrow(Enchantments.FORTUNE);
                boolean hasSilk = tool.getEnchantmentLevel(silk)>0;
                boolean hasFortune = tool.getEnchantmentLevel(fortune)>0;
                int best = -1, bestLevel = -1;
                for (int i=0;i<inventory.items.size();i++) {
                    var candidate = inventory.getItem(i);
                    if (i==slot || !candidate.is(tool.getItem()) || candidate.getCount()!=1
                            || !suitable(candidate,key) || candidate.isDamageableItem()
                            && candidate.getMaxDamage()-candidate.getDamageValue()<=1) continue;
                    int level = candidate.getEnchantmentLevel(fortune);
                    if ((candidate.getEnchantmentLevel(silk)>0)!=hasSilk || (level>0)!=hasFortune) continue;
                    // No component equality: wear, custom data and utility enchantments may differ.
                    if (level>bestLevel) {
                        best=i;
                        bestLevel=level;
                        if (!hasFortune) break;
                    }
                }
                if (best>=0) {
                    var spare = inventory.getItem(best);
                    inventory.setItem(best,tool);
                    inventory.setItem(slot,spare);
                    tool = spare;
                    inventory.setChanged();
                    p.inventoryMenu.broadcastChanges();
                    p.displayClientMessage(Component.translatable("insight.swapped"),true);
                    return true;
                }
            }
            p.displayClientMessage(Component.translatable("insight.worn"),true);
            return false;
        }

        private boolean plane() {
            return key.equals("stone") || key.equals("dig");
        }

        boolean accepts(ServerPlayer p, BlockPos pos, BlockState state) {
            var l = p.serverLevel();
            if (!safe(p,pos) || !kind(state).equals(key) || !state.canHarvestBlock(l,pos,p)
                    || state.getDestroySpeed(l,pos)<0) return false;
            return key.equals("dig") || state.is(original.getBlock());
        }

        boolean prepare(ServerPlayer p) {
            var l = p.serverLevel();
            if (tree) {
                if (!trunk(p)) return false;
                seen.addAll(targets.keySet());
                for (var pos : targets.keySet()) expand(pos);
            } else expand(root);
            int max = tree ? height+leafLimit() : cap;
            while (!queue.isEmpty() && targets.size()<max) {
                var pos = queue.remove();
                if (!l.isLoaded(pos)) continue;
                var state = l.getBlockState(pos);
                if (tree) {
                    if (!foliage(state) || !safe(p,pos) || !state.canHarvestBlock(l,pos,p) || state.getDestroySpeed(l,pos)<0) continue;
                } else if (!accepts(p,pos,state)) continue;
                targets.put(pos,state);
                expand(pos);
            }
            if (plane() && cap>9) {
                // Only the cell immediately behind an accepted front cell can join layer two.
                for (var front:List.copyOf(targets.keySet())) {
                    if (targets.size()>=cap) break;
                    var back=front.relative(normal.getOpposite());
                    if (!l.isLoaded(back)) continue;
                    var state=l.getBlockState(back);
                    if (accepts(p,back,state)) targets.put(back,state);
                }
            }
            queue.clear();
            seen.clear();
            if (tree) {
                var supported=new Canopy(l,targets.keySet().stream().limit(height).toList()).supported(targets.keySet());
                targets.keySet().removeAll(supported);
            }
            queue.addAll(targets.keySet());
            queue.remove();
            return !queue.isEmpty();
        }

        private boolean upright(BlockState state) {
            return state.is(original.getBlock()) && (!state.hasProperty(BlockStateProperties.AXIS)
                    || state.getValue(BlockStateProperties.AXIS)==Direction.Axis.Y);
        }

        // Find the lowest unambiguous upright in the downward-connected component.
        // Only use this fallback off the main column. The forward pass must still
        // reach the click and validate every block, permission and exposed tip.
        private BlockPos findStem(ServerLevel l) {
            var visited=new HashSet<BlockPos>();
            var frontier=new ArrayDeque<BlockPos>();
            frontier.add(root);
            visited.add(root);
            BlockPos best=null;
            boolean tie=false;
            BlockPos grounded=null;
            while (!frontier.isEmpty()) {
                var pos=frontier.remove();
                if (upright(l.getBlockState(pos))) {
                    int gap=0;
                    var below=pos.below();
                    while (gap<3 && l.isLoaded(below) && cutSpace(l.getBlockState(below))) {
                        below=below.below();
                        gap++;
                    }
                    if (l.isLoaded(below) && l.getBlockState(below).is(BlockTags.DIRT)) {
                        if (gap==0) {
                            if (grounded!=null) return null;
                            grounded=pos;
                        }
                        if (best==null || pos.getY()<best.getY()) {
                            best=pos;
                            tie=false;
                        } else if (pos.getY()==best.getY()) tie=true;
                    }
                }
                for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) for (int dy=-1;dy<=0;dy++) {
                    var next=pos.offset(dx,dy,dz);
                    if (visited.contains(next) || !l.isLoaded(next)
                            || !l.getBlockState(next).is(original.getBlock())) continue;
                    // A far limb can extend beyond the click-centred search window.
                    // Only the forward pass from the stem validates the full span.
                    if (root.getY()-next.getY()>reach || radius(next)>Math.min(6,reach)) continue;
                    if (visited.size()>=cap || Placed.has(l,next)) return null;
                    visited.add(next);
                    frontier.add(next);
                }
            }
            return tie || (grounded!=null && !grounded.equals(best)) ? null : best;
        }

        boolean trunk(ServerPlayer p) {
            var l=p.serverLevel();
            while (l.isLoaded(base.below()) && upright(l.getBlockState(base.below()))) {
                if (root.getY()-base.getY()>=31) return false;
                base=base.below();
            }
            if (!upright(l.getBlockState(base)) || !l.isLoaded(base.below())
                    || !l.getBlockState(base.below()).is(BlockTags.DIRT)) {
                // A cut giant has several equally plausible bases. Keep the clicked corner.
                if (!upright(original) || !squareAt(l,base)) {
                    var found=findStem(l);
                    if (found==null) return reject("stem");
                    base=found;
                }
            }
            var stem=l.getBlockState(base);
            var ground=base.below();
            int gap=0;
            while (gap<3 && l.isLoaded(ground) && cutSpace(l.getBlockState(ground))) {
                ground=ground.below();
                gap++;
            }
            if (!l.isLoaded(ground) || !l.getBlockState(ground).is(BlockTags.DIRT)) return reject("stem");
            // A single manually cut corner can leave the first intact square above the pivot.
            for (int lift=0;lift<=3-gap;lift++) {
                var corner=base.above(lift);
                if (!l.isLoaded(corner) || l.getBlockState(corner)!=original) break;
                if (squareAt(l,corner)) return wideTrunk(p,corner,ground.above());
            }
            if (!accepts(p,base,stem)) return false;
            targets.put(base,stem);
            var logs=new ArrayDeque<BlockPos>();
            var visited=new HashSet<BlockPos>();
            var natural=new HashSet<BlockPos>();
            logs.add(base);
            visited.add(base);
            int highest=base.getY(),highestLeaf=Integer.MIN_VALUE;
            while (!logs.isEmpty()) {
                var pos=logs.remove();
                int y=pos.getY();
                highest=Math.max(highest,y);
                boolean leafy=false,continues=false;
                int span=radius(pos);
                // Acacia bends one level at a time. Cherry forks can run horizontally.
                // Never follow a limb down into a neighbouring tree.
                for (int dy=-1;dy<=1;dy++) for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                    int steps=Math.abs(dx)+Math.abs(dy)+Math.abs(dz);
                    if (steps==0 || (dy<0 && steps>1)) continue;
                    var next=pos.offset(dx,dy,dz);
                    if (!l.isLoaded(next)) return false;
                    var state=l.getBlockState(next);
                    if (steps==1) {
                        if (state.is(BlockTags.PLANKS)) return reject("structure");
                        if (foliage(state)) {
                            natural.add(next);
                            highestLeaf=Math.max(highestLeaf,next.getY());
                            leafy=true;
                        }
                    }
                    if (!state.is(original.getBlock())) {
                        if (steps==1 && kind(state).equals("tree")) return reject("structure");
                        continue;
                    }
                    if (dy<0) continue;
                    if (radius(next)>0 && independentStem(l,next)) {
                        if (steps==1) return reject("structure");
                        continue;
                    }
                    if (dy>0 || radius(next)>span) continues=true;
                    if (!visited.add(next)) continue;
                    if (visited.size()>cap) return reject("limit");
                    if (!accepts(p,next,state)) return false;
                    targets.put(next,state);
                    logs.add(next);
                }
                // A bare bridge within a fork is valid, but an exposed beam end is not.
                if (span>0 && !continues && !leafy) return reject("branch");
            }
            height=targets.size();
            reason="crown";
            return visited.contains(root) && highest-base.getY()+gap>=2
                    && highestLeaf>=highest && natural.size()>=4;
        }

        private int radius(BlockPos pos) {
            return Math.max(Math.abs(pos.getX()-base.getX()),Math.abs(pos.getZ()-base.getZ()));
        }

        private boolean independentStem(ServerLevel l,BlockPos pos) {
            var below=pos.below();
            while (below.getY()>=base.getY() && l.isLoaded(below)
                    && l.getBlockState(below).is(original.getBlock())) below=below.below();
            return !l.isLoaded(below) || l.getBlockState(below).is(BlockTags.DIRT)
                    || l.getBlockState(below).is(original.getBlock());
        }

        private boolean cutSpace(BlockState state) {
            return state.isAir() || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.SNOW)
                    || state.is(Blocks.FERN) || state.is(Blocks.TALL_GRASS);
        }

        private boolean squareAt(ServerLevel l,BlockPos corner) {
            for (int dx:new int[]{-1,1}) for (int dz:new int[]{-1,1}) {
                var cells=List.of(corner.offset(dx,0,0),corner.offset(0,0,dz),corner.offset(dx,0,dz));
                if (cells.stream().allMatch(pos->l.isLoaded(pos) && l.getBlockState(pos)==original)) return true;
            }
            return false;
        }

        boolean wideTrunk(ServerPlayer p,BlockPos corner,BlockPos floor) {
            var l=p.serverLevel();
            if (wideLimit.get()==0) return false;
            List<BlockPos> bases=null;
            for (int dx:new int[]{-1,1}) for (int dz:new int[]{-1,1}) {
                var square=List.of(corner,corner.offset(dx,0,0),corner.offset(0,0,dz),corner.offset(dx,0,dz));
                if (!square.stream().allMatch(b->l.isLoaded(b) && l.getBlockState(b)==original)) continue;
                if (bases!=null) return false;
                bases=square;
            }
            if (bases==null) return false;
            wide=true;
            base=floor;
            int shortest=35,tallest=0;
            for (var column:bases) {
                var bottom=new BlockPos(column.getX(),floor.getY(),column.getZ());
                int gap=0;
                while (gap<3 && l.isLoaded(bottom) && cutSpace(l.getBlockState(bottom))) {
                    gap++;
                    bottom=bottom.above();
                }
                var soil=bottom.below(gap+1);
                if (!l.isLoaded(soil) || !l.getBlockState(soil).is(BlockTags.DIRT)) return false;
                int n=0;
                while (true) {
                    var pos=bottom.above(n);
                    if (!l.isLoaded(pos)) return false;
                    var state=l.getBlockState(pos);
                    if (state!=original) break;
                    if (n>=32 || !accepts(p,pos,state)) return false;
                    targets.put(pos,state);
                    n++;
                }
                if (n<3 || bottom.getY()+n<=column.getY()) return false;
                shortest=Math.min(shortest,n+gap);
                tallest=Math.max(tallest,n+gap);
            }
            if (shortest<3 || tallest-shortest>2 || targets.size()>wideLimit.get()) return false;
            var natural=new HashSet<BlockPos>();
            boolean top=false;
            for (var pos:targets.keySet()) for (var side:Direction.values()) {
                var near=pos.relative(side);
                if (targets.containsKey(near)) continue;
                if (!l.isLoaded(near)) return false;
                var state=l.getBlockState(near);
                if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || kind(state).equals("tree")) return false;
                if (foliage(state)) {
                    natural.add(near);
                    if (near.getY()>=base.getY()+tallest) top=true;
                }
            }
            height=targets.size();
            return top && natural.size()>=4;
        }

        private boolean horizontalReach(ServerPlayer p,BlockPos pos) {
            double dx=pos.getX()+.5-p.getX(),dz=pos.getZ()+.5-p.getZ();
            return dx*dx+dz*dz<=reach*reach;
        }

        boolean safe(ServerPlayer p, BlockPos pos) {
            var l = p.serverLevel();
            return !underfoot(p,pos) && (running || (wide
                    ? radius(pos)<=7 && pos.getY()>=base.getY() && pos.getY()<=base.getY()+37
                    : tree ? horizontalReach(p,pos)
                            && radius(pos)<=Math.min(9,reach) && pos.getY()>=base.getY()-1
                            && pos.getY()<=base.getY()+reach+5
                    : pos.closerToCenterThan(p.position(),reach)))
                    && l.isLoaded(pos) && l.shouldTickBlocksAt(pos) && !Placed.has(l,pos) && l.mayInteract(p,pos);
        }

        void expand(BlockPos pos) {
            if (key.equals("ore")) {
                for (int dy=-1;dy<=1;dy++)
                    for (int dx=-1;dx<=1;dx++)
                        for (int dz=-1;dz<=1;dz++) offer(pos.offset(dx,dy,dz));
            } else if (plane()) {
                // Face-adjacent cells enter the queue first. Corners require a connected path.
                for (var side:Direction.values()) {
                    if (side.getAxis()==normal.getAxis()) continue;
                    var next=pos.relative(side);
                    if (Math.abs(next.getX()-root.getX())<=1 && Math.abs(next.getY()-root.getY())<=1
                            && Math.abs(next.getZ()-root.getZ())<=1) offer(next);
                }
            } else for (var d : Direction.values()) offer(pos.relative(d));
        }

        void offer(BlockPos next) {
            if (seen.add(next)) queue.add(next);
        }

        void clear(ServerPlayer p) {
            if (pending == null) return;
            var level = p.serverLevel().getServer().getLevel(dimension);
            if (level!=null) level.destroyBlockProgress(~p.getId(),pending,-1);
            pending = null;
        }

        boolean mine(ServerPlayer p) {
            var l = p.serverLevel();
            if (plane() && cap>9 && !enabled(p,"deep")) return false;
            if (pending == null) {
                if (queue.isEmpty()) return false;
                pending = queue.remove();
                stage = 0;
            }
            var pos = pending;
            var state = targets.get(pos);
            if (!l.isLoaded(pos) || l.getBlockState(pos)!=state) return false;

            if (!accepts(p,pos,state) || !equip(p)) return false;
            float speed = state.getDestroyProgress(p,l,pos);
            if (!(speed>0)) return false;
            int duration = Math.max(4,(int)Math.ceil(1.0/speed));
            if (stage==0) {
                // A single position moves the highlight without resending the plan.
                if (p.connection!=null && p.connection.getConnection().isConnected() && p.connection.hasChannel(Action.Preview.TYPE))
                    PacketDistributor.sendToPlayer(p,new Action.Preview(id,List.of(pos),0));
                l.playSound(null,pos,state.getSoundType(l,pos,p).getHitSound(),SoundSource.BLOCKS,0.55f,1.1f);
                l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),
                        pos.getX()+0.5,pos.getY()+0.5,pos.getZ()+0.5,6,0.35,0.35,0.35,0.03);
            }
            if (++stage<duration) {
                l.destroyBlockProgress(~p.getId(),pos,(int)(10.0*stage/duration));
                return true;
            }
            clear(p);
            if (!p.gameMode.destroyBlock(pos) || l.getBlockState(pos).is(state.getBlock())) return false;
            return ++broken<Math.min(cap,limit.get()) && !queue.isEmpty();
        }

        boolean dropLeaf(ServerPlayer p, BlockPos pos, BlockState state, boolean silk) {
            var l = p.serverLevel();
            if (silk) return p.gameMode.destroyBlock(pos);
            // Ordinary decay uses empty-tool loot, only after NeoForge and area protection agree.
            return !CommonHooks.fireBlockBreak(l,p.gameMode.getGameModeForPlayer(),p,pos,state).isCanceled()
                    && valid(p) && l.getBlockState(pos)==state && l.destroyBlock(pos,true,p);
        }

        boolean fell(ServerPlayer p) {
            var l = p.serverLevel();
            int firstPart=0;
            if (falling==null) {
                falling=p.getDirection();
                crown=new ArrayList<>();
                crown.add(new Action.Part(root.subtract(base),original));
            } else firstPart=crown.size();
            if (broken<height) {
                if (height>(wide ? wideLimit.get() : limit.get())) return false;
                for (int n=0;n<4 && broken<height;n++) {
                    var pos=queue.remove();
                    if (!l.isLoaded(pos)) return false;
                    var expected=targets.get(pos);
                    if (!valid(p) || !accepts(p,pos,expected) || l.getBlockState(pos)!=expected
                            || !equip(p) || !p.gameMode.destroyBlock(pos) || l.getBlockState(pos).is(expected.getBlock())) return false;
                    crown.add(new Action.Part(pos.subtract(base),expected));
                    broken++;
                }
                broadcast(l,false,crown.subList(firstPart,crown.size()));
                return true;
            }
            // Recheck actual support after cutting, independent of scheduled distance updates.
            if (++stage==1) {
                var supported=new Canopy(l,List.of()).supported(queue);
                queue.removeIf(supported::contains);
            }
            int first=firstPart;
            int attempts = 0;
            for (int i=0;i<64 && !queue.isEmpty() && attempts<6;i++) {
                var pos = queue.remove();
                if (!l.isLoaded(pos)) return false;
                var s = l.getBlockState(pos);
                if (!s.is(targets.get(pos).getBlock()) || !foliage(s)
                        || !safe(p,pos) || !s.canHarvestBlock(l,pos,p) || s.getDestroySpeed(l,pos)<0) continue;
                if (!valid(p)) return false;
                boolean silk = tool.getEnchantmentLevel(l.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(Enchantments.SILK_TOUCH))>0;
                if (silk && !equip(p)) return false;
                attempts++;
                if (dropLeaf(p,pos,s,silk) && !l.getBlockState(pos).is(s.getBlock())) {
                    crown.add(new Action.Part(pos.subtract(base),s));
                    if (++broken>=height+leafLimit()) return false;
                }
            }
            if (!queue.isEmpty() && crown.size()>first) broadcast(l,false,crown.subList(first,crown.size()));
            return !queue.isEmpty();
        }

        boolean fresh(ServerPlayer p) {
            return (confirmed ? p.tickCount-confirmedAt<600 : p.tickCount-created<100) && allowed(p);
        }

        boolean waiting(ServerPlayer p) {
            var l = p.serverLevel();
            return fresh(p) && l.isLoaded(root) && l.getBlockState(root)==original
                    && p.canInteractWithBlock(root,0) && !underfoot(p,root) && !Placed.has(l,root);
        }

        boolean allowed(ServerPlayer p) {
            return survival(p) && !p.isShiftKeyDown() && p.level().dimension()==dimension
                    && enabled(p,key) && p.getInventory().selected==slot && p.getMainHandItem()==tool && suitable(tool,key);
        }

        boolean valid(ServerPlayer p) {
            var l = p.serverLevel();
            return allowed(p) && l.isLoaded(root) && !l.getBlockState(root).is(original.getBlock());
        }

        boolean pause(ServerPlayer p) {
            if (++paused==1) p.displayClientMessage(Component.translatable("insight.paused"),true);
            if (paused<40) return true;
            p.displayClientMessage(Component.translatable("insight.timeout"),true);
            return false;
        }

        void resume(ServerPlayer p) {
            if (paused>0) p.displayClientMessage(Component.translatable("insight.resumed"),true);
            paused=0;
        }

        boolean step(ServerPlayer p) {
            if (!running) {
                if (!fresh(p) || !p.serverLevel().isLoaded(root)
                        || p.serverLevel().getBlockState(root)!=original || underfoot(p,root)) return false;
                if (interrupted || !p.canInteractWithBlock(root,0)) return pause(p);
                resume(p);
                return true;
            }
            return valid(p) && (tree ? fell(p) : broken<limit.get() && mine(p));
        }
    }
}
