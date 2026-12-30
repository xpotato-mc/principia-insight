package dev.xpotato.mc.insight;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerPlayer;

final class UtilityChecks {
    static void run(GameTestHelper h) {
        var level = h.getLevel();
        h.assertTrue(Inspection.tool(Blocks.SHORT_GRASS.defaultBlockState()).isEmpty()
                && Inspection.tool(Blocks.STONE.defaultBlockState()).equals("pickaxe"),"tool hints");
        var creativeSorter=TestPlatform.player(level,new GameProfile(UUID.randomUUID(),"CreativeSort"),true);
        var creativeBag=creativeSorter.getInventory();
        creativeBag.setItem(0,new ItemStack(Items.STONE,3));
        creativeBag.setItem(30,new ItemStack(Items.APPLE,4));
        creativeBag.setItem(35,new ItemStack(Items.APPLE,5));
        creativeSorter.inventoryMenu.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!SortInventory.apply(creativeSorter),"creative cursor guard");
        creativeSorter.inventoryMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(SortInventory.apply(creativeSorter) && creativeBag.getItem(0).getCount()==3
                && creativeBag.getItem(9).getCount()==9 && creativeBag.getItem(35).isEmpty(),"creative backpack");
        var sorter = TestPlatform.player(level, new GameProfile(UUID.randomUUID(), "SortTest"),false);
        var bag = sorter.getInventory();
        var named = new ItemStack(Items.APPLE,2);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("A"));
        bag.setItem(0,new ItemStack(Items.APPLE,3));
        bag.setItem(9,new ItemStack(Items.STONE));
        bag.setItem(16,new ItemStack(Items.APPLE,60));
        bag.setItem(19,named);
        bag.setItem(35,new ItemStack(Items.APPLE,6));
        sorter.inventoryMenu.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!SortInventory.apply(sorter) && bag.getItem(9).is(Items.STONE),"cursor blocks sorting");
        sorter.inventoryMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(SortInventory.apply(sorter) && bag.getItem(0).getCount()==3
                && bag.getItem(9).is(Items.APPLE) && bag.getItem(9).getCount()==64
                && ItemStack.matches(bag.getItem(10),named) && bag.getItem(11).getCount()==2
                && bag.getItem(12).is(Items.STONE) && bag.getItem(35).isEmpty()
                && !SortInventory.apply(sorter),"sort, merge, preserve components, idempotence");
        var pos = h.absolutePos(new BlockPos(0, 1, 0));
        sorter.setPos(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var chest=(net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(pos);
        creativeSorter.setPos(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5);
        var creativeMenu=net.minecraft.world.inventory.ChestMenu.threeRows(17,creativeBag,chest);
        creativeSorter.containerMenu=creativeMenu;
        chest.setItem(23,new ItemStack(Items.BREAD,7));
        creativeBag.setItem(35,new ItemStack(Items.APPLE,4));
        h.assertTrue(new SortInventory.Chest(17,creativeMenu.getStateId()).apply(creativeSorter)
                && chest.getItem(0).getCount()==7 && creativeBag.getItem(35).getCount()==4,"creative chest only");
        int creativeState=creativeMenu.getStateId();
        var sortBag=new SortInventory.Chest(17,creativeState,SortOrder.DEFAULT,3,SortInventory.Chest.BACKPACK);
        creativeMenu.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!sortBag.apply(creativeSorter),"chest cursor blocks backpack");
        creativeMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(!new SortInventory.Chest(17,creativeState+1,SortOrder.DEFAULT,3,SortInventory.Chest.BACKPACK)
                .apply(creativeSorter),"stale backpack request");
        h.assertTrue(sortBag.apply(creativeSorter) && creativeBag.getItem(9).getCount()==9
                && creativeBag.getItem(10).isEmpty() && creativeBag.getItem(11).getCount()==4
                && creativeBag.getItem(35).isEmpty() && creativeBag.getItem(0).getCount()==3
                && chest.getItem(0).getCount()==7,"creative backpack respects occupied and empty locks");
        h.assertTrue(!new SortInventory.Chest(17,creativeMenu.getStateId(),SortOrder.DEFAULT,0,
                SortInventory.Chest.move(0,true)).apply(creativeSorter),"no creative transfer");
        creativeMenu.removed(creativeSorter);
        creativeSorter.containerMenu=creativeSorter.inventoryMenu;
        chest.clearContent();
        chest.setItem(20,new ItemStack(Items.STONE,3));
        chest.setItem(24,new ItemStack(Items.STONE,4));
        var menu=net.minecraft.world.inventory.ChestMenu.threeRows(7,bag,chest);
        sorter.containerMenu=menu;
        int state=menu.getStateId();
        h.assertTrue(!new SortInventory.Chest(8,state).apply(sorter)
                && !new SortInventory.Chest(7,state+1).apply(sorter)
                && chest.getItem(20).getCount()==3,"stale chest requests");
        h.assertTrue(new SortInventory.Chest(7,state).apply(sorter)
                && chest.getItem(0).getCount()==7 && chest.getItem(24).isEmpty()
                && bag.getItem(0).getCount()==3,"only sort chest");
        var rows=new SortOrder(SortOrder.Group.GENRE,SortOrder.Layout.ROWS);
        chest.setItem(2,new ItemStack(Items.APPLE,2));
        chest.setItem(3,new ItemStack(Items.BREAD,2));
        h.assertTrue(new SortInventory.Chest(7,menu.getStateId(),rows).apply(sorter)
                && chest.getItem(0).is(Items.STONE) && chest.getItem(9).is(Items.APPLE)
                && chest.getItem(10).is(Items.BREAD) && chest.getItem(1).isEmpty(),"chest rows by genre");
        var cols=new SortOrder(SortOrder.Group.GENRE,SortOrder.Layout.COLUMNS);
        h.assertTrue(new SortInventory.Chest(7,menu.getStateId(),cols).apply(sorter)
                && chest.getItem(1).is(Items.APPLE) && chest.getItem(10).is(Items.BREAD),"vertical genre");
        for (var grouping:SortOrder.Group.values()) for (var layout:SortOrder.Layout.values()) {
            var order=new SortOrder(grouping,layout);
            var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                var request=new SortInventory.Chest(5,8,order,1<<26,SortInventory.Chest.move(80,true));
                SortInventory.Chest.CODEC.encode(buf,request);
                h.assertTrue(SortInventory.Chest.CODEC.decode(buf).equals(request),"sort request round trip");
                var backpack=new SortInventory(order,1<<26);
                SortInventory.CODEC.encode(buf,backpack);
                h.assertTrue(SortInventory.CODEC.decode(buf).equals(backpack),"backpack lock round trip");
            } finally { buf.release(); }
            for (int size:new int[]{27,54}) {
                var input=new java.util.ArrayList<ItemStack>();
                for (int n=0;n<size;n++) input.add(new ItemStack(n%2==0?Items.STONE:Items.APPLE,n+1));
                var output=order.arrange(input,size);
                h.assertTrue(java.util.Arrays.stream(output).noneMatch(ItemStack::isEmpty)
                        && java.util.Arrays.asList(output).containsAll(input),"full grid preserves stacks "+order);
            }
        }
        chest.clearContent();
        chest.setItem(0,new ItemStack(Items.APPLE,63));
        int mask=1<<2;
        var deposit=new SortInventory.Chest(7,menu.getStateId(),rows,mask,-1);
        h.assertTrue(deposit.apply(sorter)
                && chest.getItem(0).getCount()==64 && chest.getItem(1).getCount()==63
                && bag.getItem(9).isEmpty() && ItemStack.matches(bag.getItem(10),named)
                && bag.getItem(11).getCount()==2 && bag.getItem(12).is(Items.STONE)
                && bag.getItem(0).getCount()==3,"matching deposit, empty overflow, lock, name and hotbar");
        for (int invalid:new int[]{-3,Integer.MAX_VALUE,SortInventory.Chest.move(54,false),SortInventory.Chest.move(29,true)})
            h.assertTrue(!new SortInventory.Chest(7,menu.getStateId(),rows,mask,invalid).apply(sorter),
                    "reject invalid, hotbar or locked source");
        h.assertTrue(!new SortInventory.Chest(7,menu.getStateId(),rows,1<<27,-1).apply(sorter),"bad lock mask");
        h.assertTrue(new SortInventory.Chest(7,menu.getStateId(),rows,mask,SortInventory.Chest.move(1,true)).apply(sorter)
                && chest.getItem(1).getCount()==62 && bag.getItem(9).getCount()==1
                && bag.getItem(11).getCount()==2,"withdraw one, skip locked target");
        h.assertTrue(new SortInventory.Chest(7,menu.getStateId(),rows,mask,SortInventory.Chest.move(30,false)).apply(sorter)
                && bag.getItem(12).isEmpty() && chest.getItem(2).is(Items.STONE),"hovered unmatched stack");
        menu.removed(sorter);
        sorter.containerMenu=sorter.inventoryMenu;
        bag.setItem(35,new ItemStack(Items.STONE,4));
        h.assertTrue(SortInventory.apply(sorter,SortOrder.DEFAULT,mask | 1 | (1<<3))
                && bag.getItem(9).getCount()==1 && bag.getItem(11).getCount()==2
                && bag.getItem(12).isEmpty() && bag.getItem(13).getCount()==4
                && bag.getItem(35).isEmpty(),"locked empty and occupied backpack slots");
        var ender=sorter.getEnderChestInventory();
        ender.setItem(25,new ItemStack(Items.STONE,2));
        var enderMenu=net.minecraft.world.inventory.ChestMenu.threeRows(12,bag,ender);
        sorter.containerMenu=enderMenu;
        h.assertTrue(new SortInventory.Chest(12,enderMenu.getStateId(),rows).apply(sorter)
                && ender.getItem(0).getCount()==2 && ender.getItem(25).isEmpty(),"own ender chest");
        enderMenu.removed(sorter);
        var half=chest;
        half.clearContent();
        half.setItem(26,new ItemStack(Items.STONE,5));
        var alias=net.minecraft.world.inventory.ChestMenu.sixRows(13,bag,
                new net.minecraft.world.CompoundContainer(half,half));
        sorter.containerMenu=alias;
        h.assertTrue(!new SortInventory.Chest(13,alias.getStateId()).apply(sorter)
                && !new SortInventory.Chest(13,alias.getStateId(),rows,0,-1).apply(sorter)
                && half.getItem(26).getCount()==5 && half.getItem(0).isEmpty(),"reject aliased double chest");
        half.clearContent();
        h.assertTrue(!new SortInventory.Chest(13,alias.getStateId(),rows,0,SortInventory.Chest.move(54,true)).apply(sorter)
                && half.isEmpty() && bag.getItem(9).is(Items.APPLE),"reject empty aliased halves");
        half.setItem(26,new ItemStack(Items.STONE,5));
        alias.removed(sorter);
        var restricted=new net.minecraft.world.SimpleContainer(27) {
            @Override public boolean canPlaceItem(int i,ItemStack stack) { return false; }
        };
        h.assertTrue(!SortInventory.accepts(new net.minecraft.world.inventory.Slot(restricted,0,0,0),
                new ItemStack(Items.APPLE)),"respect container placement rule");
        var separate=net.minecraft.world.inventory.ChestMenu.sixRows(14,bag,
                new net.minecraft.world.CompoundContainer(restricted,half));
        sorter.containerMenu=separate;
        h.assertTrue(!new SortInventory.Chest(14,separate.getStateId()).apply(sorter)
                && restricted.isEmpty() && half.getItem(26).getCount()==5,"reject foreign chest half");
        h.assertTrue(!new SortInventory.Chest(14,separate.getStateId(),rows,0,SortInventory.Chest.move(54,true)).apply(sorter)
                && restricted.isEmpty() && half.getItem(0).isEmpty(),"reject foreign container during transfer");
        separate.removed(sorter);
        level.setBlockAndUpdate(pos.east(),Blocks.CHEST.defaultBlockState());
        var secondChest=(net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(pos.east());
        var full=net.minecraft.world.inventory.ChestMenu.sixRows(15,bag,
                new net.minecraft.world.CompoundContainer(half,secondChest));
        sorter.containerMenu=full;
        h.assertTrue(new SortInventory.Chest(15,full.getStateId(),rows,0,SortInventory.Chest.move(54,true)).apply(sorter)
                && half.getItem(0).is(Items.APPLE) && bag.getItem(9).isEmpty(),"transfer to two distinct chests");
        bag.setItem(35,new ItemStack(Items.STONE,3));
        h.assertTrue(new SortInventory.Chest(15,full.getStateId(),SortOrder.DEFAULT,1,SortInventory.Chest.BACKPACK)
                .apply(sorter) && bag.getItem(9).isEmpty() && bag.getItem(35).isEmpty()
                && half.getItem(0).is(Items.APPLE) && half.getItem(26).getCount()==5
                && secondChest.isEmpty(),"only sort backpack with large chest open");
        full.removed(sorter);

        var cart=net.minecraft.world.entity.EntityType.CHEST_MINECART.create(level);
        cart.setPos(sorter.getX(),sorter.getY(),sorter.getZ());
        cart.setItem(26,new ItemStack(Items.STONE,2));
        var cartMenu=net.minecraft.world.inventory.ChestMenu.threeRows(16,bag,cart);
        sorter.containerMenu=cartMenu;
        h.assertTrue(new SortInventory.Chest(16,cartMenu.getStateId(),rows).apply(sorter)
                && cart.getItem(0).getCount()==2 && cart.getItem(26).isEmpty(),"chest minecart sort");
        bag.clearContent();
        bag.setItem(35,new ItemStack(Items.APPLE,4));
        h.assertTrue(new SortInventory.Chest(16,cartMenu.getStateId(),rows,0,SortInventory.Chest.BACKPACK)
                .apply(sorter) && bag.getItem(9).getCount()==4 && bag.getItem(35).isEmpty()
                && cart.getItem(0).getCount()==2,"backpack sort with chest minecart");
        cart.setPos(sorter.getX()+32,sorter.getY(),sorter.getZ());
        cart.setItem(26,new ItemStack(Items.STONE,1));
        h.assertTrue(!new SortInventory.Chest(16,cartMenu.getStateId(),rows).apply(sorter)
                && cart.getItem(26).getCount()==1,"distant chest minecart");
        cartMenu.removed(sorter);
        level.removeBlock(pos.east(),false);
        sorter.containerMenu=sorter.inventoryMenu;
        chest.clearContent();
        level.removeBlock(pos,false);
        var p = TestPlatform.player(level, new GameProfile(UUID.randomUUID(), "InsightTest"),false);
        p.setPos(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5);
        p.setOnGround(true);
        p.setShiftKeyDown(true);
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        p.setItemInHand(InteractionHand.MAIN_HAND,pick);
        Runnable tick = () -> TestPlatform.tick(p);
        java.util.function.Consumer<String> command = option -> level.getServer().getCommands()
                .performPrefixedCommand(p.createCommandSourceStack(), "insight " + option);
        level.setBlockAndUpdate(pos,Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(),Blocks.IRON_ORE.defaultBlockState());
        chain(p,pos);
        tick.run();
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.IRON_ORE), "default opt-out");
        command.accept("ore true");
        java.util.function.IntConsumer advance = n -> { for (int i=0;i<n;i++) tick.run(); };
        level.setBlockAndUpdate(pos,Blocks.IRON_ORE.defaultBlockState());
        chain(p,pos);
        advance.accept(40);
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.IRON_ORE),"sneaking veto");
        p.setShiftKeyDown(false);
        level.setBlockAndUpdate(pos,Blocks.IRON_ORE.defaultBlockState());
        chain(p,pos);
        advance.accept(2);
        Insight.cancel(p);
        advance.accept(40);
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.IRON_ORE),"release cancels cracking");
        level.setBlockAndUpdate(pos,Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(2),Blocks.GOLD_ORE.defaultBlockState());
        chain(p,pos);
        tick.run();
        h.assertTrue(!level.isEmptyBlock(pos.above()),"delayed crack");
        advance.accept(40);
        h.assertTrue(level.isEmptyBlock(pos.above()) && pick.getDamageValue()==5, "chain and normal durability");
        h.assertTrue(level.getBlockState(pos.above(2)).is(Blocks.GOLD_ORE), "mixed ore");
        tick.run();
        command.accept("stone true");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        chain(p,pos);
        advance.accept(8);
        h.assertTrue(level.getBlockState(pos.below()).is(Blocks.STONE),"never chain into footing");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
        var expiry = Insight.select(p,41,pos);
        h.assertTrue(expiry.targets().size()==2,"preview excludes footing");
        p.tickCount += 100;
        Insight.confirm(p,41,pos);
        p.gameMode.destroyBlock(pos);
        advance.accept(40);
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.STONE),"expired preview");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        Insight.select(p,42,pos);
        p.gameMode.destroyBlock(pos);
        advance.accept(40);
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.STONE),"no confirmation");
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        Insight.select(p,43,pos);
        Insight.confirm(p,43,pos);
        p.tickCount+=105; // A slow first block may finish after preview expiry.
        level.setBlockAndUpdate(pos.above(2),Blocks.STONE.defaultBlockState());
        p.gameMode.destroyBlock(pos);
        advance.accept(40);
        h.assertTrue(level.isEmptyBlock(pos.above()) && !level.isEmptyBlock(pos.above(2)),"fixed selection");
        var center=pos.above();
        for (var cell:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,1,1)))
            level.setBlock(cell,Blocks.STONE.defaultBlockState(),2);
        for (var material : new Item[]{Items.WOODEN_PICKAXE,Items.GOLDEN_PICKAXE,Items.STONE_PICKAXE,Items.IRON_PICKAXE,Items.DIAMOND_PICKAXE,Items.NETHERITE_PICKAXE}) {
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(material));
            for (var face:net.minecraft.core.Direction.values()) {
                var plane=Insight.select(p,46,center,face);
                h.assertTrue(plane.targets().size()==9,"plane size "+face);
                for (var cell:plane.targets()) {
                    var v=cell.subtract(center);
                    h.assertTrue(v.getX()*face.getStepX()+v.getY()*face.getStepY()+v.getZ()*face.getStepZ()==0,
                            "stone depth "+face);
                }
            }
        }
        command.accept("deep true");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(Insight.select(p,47,center,net.minecraft.core.Direction.UP).targets().size()==9,"iron stays shallow");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        for (var face:net.minecraft.core.Direction.values()) {
            var deep=Insight.select(p,48,center,face);
            h.assertTrue(deep.targets().size()==18 && deep.targets().contains(center.relative(face.getOpposite()))
                    && !deep.targets().contains(center.relative(face)),"back layer "+face);
        }
        level.removeBlock(center.north(),false);
        var hole=Insight.select(p,49,center,net.minecraft.core.Direction.UP);
        h.assertTrue(hole.targets().size()==16 && !hole.targets().contains(center.north().below()),"do not drill through gaps");
        command.accept("deep false");
        Insight.cancel(p);
        for (var cell:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,1,1))) level.removeBlock(cell,false);
        var home=p.position();
        level.setBlock(pos,Blocks.STONE.defaultBlockState(),2);
        level.setBlock(pos.above(),Blocks.STONE.defaultBlockState(),2);
        chain(p,pos);
        advance.accept(2);
        int beforeAway=p.getMainHandItem().getDamageValue();
        p.setPos(home.x+12,home.y,home.z);
        advance.accept(60);
        h.assertTrue(level.isEmptyBlock(pos.above()) && p.getMainHandItem().getDamageValue()==beforeAway+1,
                "finish the original plan after leaving reach");
        p.setPos(home.x,home.y,home.z);
        command.accept("dig true");
        command.accept("deep true");
        for (var cell:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,1,1)))
            level.setBlock(cell,Blocks.DIRT.defaultBlockState(),2);
        for (var face:net.minecraft.core.Direction.values()) {
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_SHOVEL));
            var soil=Insight.select(p,53,center,face).targets();
            h.assertTrue(soil.size()==18 && soil.contains(center.relative(face.getOpposite()))
                    && !soil.contains(center.relative(face)),"deep shovel "+face);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WOODEN_SHOVEL));
            var shallow=Insight.select(p,54,center,face).targets();
            h.assertTrue(shallow.size()==9 && !shallow.contains(center.relative(face.getOpposite()))
                    && !shallow.contains(center.relative(face)),"shallow shovel "+face);
        }
        for (var cell:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,1,1)))
            level.removeBlock(cell,false);
        command.accept("deep false");
        var shovel = new ItemStack(Items.IRON_SHOVEL);
        p.setItemInHand(InteractionHand.MAIN_HAND,shovel);
        var ground = new net.minecraft.world.level.block.Block[]{Blocks.SAND,Blocks.GRAVEL,Blocks.GRASS_BLOCK,Blocks.DIRT};
        int soilIndex=0;
        for (var column : BlockPos.betweenClosed(pos.offset(-1,0,-1),pos.offset(1,0,1))) {
            level.setBlock(column.below(),Blocks.DIRT.defaultBlockState(),2);
            level.setBlock(column,ground[soilIndex++%4].defaultBlockState(),2);
            level.setBlock(column.above(),Blocks.AIR.defaultBlockState(),2);
        }
        level.setBlock(pos.north().above(),Blocks.STONE.defaultBlockState(),2);
        var dig = Insight.select(p,55,pos,net.minecraft.core.Direction.UP);
        h.assertTrue(dig.targets().size()==9 && dig.targets().contains(pos.north()),"shovel plane under cover");
        Insight.confirm(p,55,pos);
        p.gameMode.destroyBlock(pos);
        advance.accept(80);
        h.assertTrue(shovel.getDamageValue()==9 && !level.isEmptyBlock(pos.north().above()),"dig durability");
        for (var column : BlockPos.betweenClosed(pos.offset(-1,0,-1),pos.offset(1,0,1))) {
            h.assertTrue(level.isEmptyBlock(column)==dig.targets().contains(column)
                    && level.getBlockState(column.below()).is(Blocks.DIRT),"surface selection");
            level.removeBlock(column,false);
            level.removeBlock(column.above(),false);
        }
        var axe = new ItemStack(Items.DIAMOND_AXE);
        axe.enchant(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH),1);
        p.setItemInHand(InteractionHand.MAIN_HAND,axe);
        command.accept("tree true");
        level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
        for (int i=0;i<3;i++) level.setBlockAndUpdate(pos.above(i),Blocks.OAK_LOG.defaultBlockState());
        chain(p,pos);
        advance.accept(40);
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.OAK_LOG), "bare post");
        var top = pos.above(2);
        var leaf = Blocks.OAK_LEAVES.defaultBlockState();
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) level.setBlock(top.relative(d),leaf,2);
        level.setBlock(top.above(),leaf,2);
        level.setBlock(top.east(),leaf.setValue(LeavesBlock.PERSISTENT,true),2);
        TestPlatform.place(level,pos,p);
        chain(p,pos);
        advance.accept(25);
        h.assertTrue(level.getBlockState(top).is(Blocks.OAK_LOG),"placed trunk with canopy");
        int beforeSilk = axe.getDamageValue();
        level.setBlockAndUpdate(pos,Blocks.OAK_LOG.defaultBlockState());
        var other=top.north(2);
        level.setBlock(other,Blocks.BIRCH_LOG.defaultBlockState(),2);
        h.assertTrue(!Insight.select(p,18,pos).targets().contains(top.north()),"adjacent supported leaves excluded");
        level.removeBlock(other,false);
        level.setBlock(top.north(),leaf.setValue(LeavesBlock.DISTANCE,1),2);
        h.assertTrue(Insight.select(p,19,pos).targets().contains(top.north()),"stale distance is not a support");
        chain(p,pos);
        advance.accept(25);
        h.assertTrue(level.isEmptyBlock(pos.above()) && level.isEmptyBlock(top.above()),"natural trunk and crown");
        h.assertTrue(axe.getDamageValue()-beforeSilk==7,"silk touch pays for three logs and four leaves");
        h.assertTrue(level.getBlockState(top.east()).is(Blocks.OAK_LEAVES),"persistent foliage");
        h.assertTrue(!level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(top).inflate(2),
                it -> it.getItem().is(Items.OAK_LEAVES)).isEmpty(),"silk touch leaves");
        level.removeBlock(top.east(),false);
        for (var type : new Item[]{Items.WOODEN_AXE,Items.DIAMOND_AXE}) {
            var plain = new ItemStack(type);
            p.setItemInHand(InteractionHand.MAIN_HAND,plain);
            for (int i=0;i<6;i++) level.setBlock(pos.above(i),Blocks.OAK_LOG.defaultBlockState(),2);
            var tip = pos.above(5);
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) level.setBlock(tip.relative(d),leaf,2);
            level.setBlock(tip.above(),leaf,2);
            chain(p,pos);
            advance.accept(30);
            if (type==Items.WOODEN_AXE) h.assertTrue(level.getBlockState(tip).is(Blocks.OAK_LOG),"axe height cap");
            else h.assertTrue(level.isEmptyBlock(tip.above()) && plain.getDamageValue()==6,"decay costs no durability");
        }
        var cut=pos.above();
        var limb=top.east();
        for (var block:java.util.List.of(cut,top)) level.setBlock(block,Blocks.OAK_LOG.defaultBlockState(),2);
        level.setBlock(limb,Blocks.OAK_LOG.defaultBlockState().setValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,net.minecraft.core.Direction.Axis.X),2);
        for (var block:java.util.List.of(top.above(),top.north(),top.south(),top.west(),limb.above())) level.setBlock(block,leaf,2);
        level.setBlock(limb.east(),Blocks.OAK_PLANKS.defaultBlockState(),2);
        h.assertTrue(Insight.select(p,20,cut).targets().isEmpty(),"do not follow a building beam");
        level.removeBlock(limb.east(),false);
        var plan=Insight.select(p,21,cut);
        h.assertTrue(plan.logs()==3 && plan.targets().contains(limb),"resume above stump and include horizontal branch");
        chain(p,cut);
        advance.accept(25);
        for (var block:plan.targets()) h.assertTrue(level.isEmptyBlock(block),"preview and harvest agree at "+block);
        treeShapes(h,p,pos,advance);
        generatedTrees(h,p,pos.above(9));
        var wideAxe=new ItemStack(Items.DIAMOND_AXE);
        p.setItemInHand(InteractionHand.MAIN_HAND,wideAxe);
        var bases=java.util.List.of(pos,pos.east(),pos.south(),pos.east().south());
        var expectedTree=new java.util.HashSet<BlockPos>();
        for (var base:bases) {
            level.setBlock(base.below(),Blocks.PODZOL.defaultBlockState(),2);
            for (int i=0;i<(base.equals(pos)?25:24);i++) {
                expectedTree.add(base.above(i));
                level.setBlock(base.above(i),Blocks.SPRUCE_LOG.defaultBlockState(),2);
            }
        }
        for (var cell:BlockPos.betweenClosed(pos.offset(-3,21,-3),pos.offset(4,25,4)))
            if (level.isEmptyBlock(cell)) {
                expectedTree.add(cell.immutable());
                level.setBlock(cell,Blocks.SPRUCE_LEAVES.defaultBlockState(),2);
            }
        var beam=pos.west().above(3);
        level.setBlock(beam,Blocks.SPRUCE_PLANKS.defaultBlockState(),2);
        h.assertTrue(Insight.select(p,80,pos).targets().isEmpty(),"reject a 2x2 building");
        level.removeBlock(beam,false);
        var adjacent=pos.west().above(4);
        level.setBlock(adjacent,Blocks.SPRUCE_LOG.defaultBlockState(),2);
        h.assertTrue(Insight.select(p,81,pos).targets().isEmpty(),"no adjacent trunk");
        level.removeBlock(adjacent,false);
        for (var base:bases) {
            var giant=Insight.select(p,82,base);
            h.assertTrue(giant.logs()==97 && giant.targets().size()==expectedTree.size() && expectedTree.containsAll(giant.targets()) && giant.targets().getFirst().equals(base),
                    "tapered spruce from "+base+" logs="+giant.logs()+" total="+giant.targets().size());
            var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            try {
                Action.Preview.CODEC.encode(buf,giant);
                h.assertTrue(Action.Preview.CODEC.decode(buf).equals(giant),"large preview round trip");
                var parts=giant.targets().stream().skip(1).map(b->new Action.Part(b.subtract(base),level.getBlockState(b))).toList();
                var fall=new Action.Fall(base,level.getBlockState(base),1,net.minecraft.core.Direction.NORTH,true,parts);
                Action.Fall.CODEC.encode(buf,fall);
                h.assertTrue(Action.Fall.CODEC.decode(buf).equals(fall),"large tree round trip");
            } finally { buf.release(); }
        }
        level.removeBlock(pos,false);
        h.assertTrue(Insight.select(p,83,pos.above(2)).logs()==96 && Insight.select(p,84,pos.east()).logs()==96,
                "partial 2x2 stump");
        level.setBlock(pos,Blocks.SPRUCE_LOG.defaultBlockState(),2);
        chain(p,pos.east().south());
        p.setPos(home.x+16,home.y,home.z);
        advance.accept(95);
        h.assertTrue(wideAxe.getDamageValue()==97 && expectedTree.stream().allMatch(level::isEmptyBlock),"giant felling from afar");
        p.setPos(home.x,home.y,home.z);
        var worn = new ItemStack(Items.DIAMOND_PICKAXE);
        var spare = new ItemStack(Items.DIAMOND_PICKAXE);
        var special = spare.copy();
        special.enchant(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH),1);
        p.setItemInHand(InteractionHand.MAIN_HAND,worn);
        p.getInventory().setItem(2,special);
        p.getInventory().setItem(12,spare);
        Runnable vein = () -> {
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
            chain(p,pos);
            advance.accept(40);
        };
        worn.setDamageValue(worn.getMaxDamage()-2);
        vein.run();
        h.assertTrue(!level.isEmptyBlock(pos.above()) && worn.getDamageValue()==worn.getMaxDamage()-1
                && p.getMainHandItem()==worn && p.getInventory().getItem(12)==spare,"default stop at one");
        vein.run();
        h.assertTrue(!level.isEmptyBlock(pos) && !worn.isEmpty(),"protect first when confirmed");
        command.accept("swap true");
        worn.setDamageValue(worn.getMaxDamage()-2);
        vein.run();
        h.assertTrue(level.isEmptyBlock(pos.above()) && p.getMainHandItem()==spare
                && spare.getDamageValue()==1 && p.getInventory().getItem(12)==worn
                && p.getInventory().getItem(2)==special && special.getDamageValue()==0,"mid-chain equivalent swap");
        spare.setDamageValue(spare.getMaxDamage()-1);
        vein.run();
        h.assertTrue(!level.isEmptyBlock(pos) && p.getMainHandItem()==spare,"reject mismatched enchantment");
        worn.setDamageValue(10);
        vein.run();
        h.assertTrue(level.isEmptyBlock(pos.above()) && p.getMainHandItem()==worn && worn.getDamageValue()==12
                && p.getInventory().getItem(12)==spare,"swap before first");
        var registry = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var fortune = registry.getHolderOrThrow(Enchantments.FORTUNE);
        var efficiency = registry.getHolderOrThrow(Enchantments.EFFICIENCY);
        var unbreaking = registry.getHolderOrThrow(Enchantments.UNBREAKING);
        var lucky = new ItemStack(Items.DIAMOND_PICKAXE);
        lucky.enchant(fortune,2);
        lucky.enchant(unbreaking,3);
        lucky.setDamageValue(lucky.getMaxDamage()-1);
        p.setItemInHand(InteractionHand.MAIN_HAND,lucky);
        var plain = new ItemStack(Items.DIAMOND_PICKAXE);
        p.getInventory().setItem(3,plain);
        var wrongItem = new ItemStack(Items.IRON_PICKAXE);
        wrongItem.enchant(fortune,3);
        p.getInventory().setItem(4,wrongItem);
        vein.run();
        h.assertTrue(!level.isEmptyBlock(pos) && p.getMainHandItem()==lucky,"fortune must match and item ID must match");
        var lesser = new ItemStack(Items.DIAMOND_PICKAXE);
        lesser.enchant(fortune,1);
        p.getInventory().setItem(5,lesser);
        var greater = new ItemStack(Items.DIAMOND_PICKAXE);
        greater.enchant(fortune,3);
        greater.enchant(efficiency,4);
        greater.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("spare"));
        p.getInventory().setItem(18,greater);
        vein.run();
        h.assertTrue(level.isEmptyBlock(pos.above()) && p.getMainHandItem()==greater && p.getInventory().getItem(18)==lucky
                && ServerPlatform.enchantment(greater,efficiency)==4 && ServerPlatform.enchantment(lucky,unbreaking)==3,
                "prefer high fortune regardless of name, efficiency or unbreaking");
        greater.setDamageValue(greater.getMaxDamage()-1);
        vein.run();
        h.assertTrue(level.isEmptyBlock(pos.above()) && p.getMainHandItem()==lesser,"fortune level fallback");
        var silkOnly = new ItemStack(Items.DIAMOND_PICKAXE);
        silkOnly.enchant(registry.getHolderOrThrow(Enchantments.SILK_TOUCH),1);
        silkOnly.enchant(unbreaking,2);
        silkOnly.setDamageValue(silkOnly.getMaxDamage()-1);
        p.setItemInHand(InteractionHand.MAIN_HAND,silkOnly);
        vein.run();
        h.assertTrue(level.isEmptyBlock(pos.above()) && p.getMainHandItem()==special,"silk to silk");
        command.accept("swap false");
        var item = new ItemEntity(level,p.getX(),p.getY()+2.4,p.getZ(),new ItemStack(Items.APPLE));
        item.setNoPickUpDelay();
        level.addFreshEntity(item);
        p.tickCount = Math.floorMod(-p.getId(),5);
        tick.run();
        h.assertTrue(item.isAlive(), "pickup default off");
        command.accept("pickup true");
        item.setPickUpDelay(5);
        tick.run();
        h.assertTrue(item.isAlive(), "delay");
        item.setNoPickUpDelay();
        item.setTarget(UUID.randomUUID());
        tick.run();
        h.assertTrue(item.isAlive(), "other owner");
        item.setTarget(null);
        level.setBlockAndUpdate(pos.above(2),Blocks.STONE.defaultBlockState());
        tick.run();
        h.assertTrue(item.isAlive(), "wall");
        level.removeBlock(pos.above(2),false);
        tick.run();
        h.assertTrue(item.isRemoved() && p.getInventory().countItem(Items.APPLE)==1, "pickup alive="+item.isAlive()+" count="+p.getInventory().countItem(Items.APPLE)+" loc="+level.isLoaded(pos));
        command.accept("ore false");
        p.setItemInHand(InteractionHand.MAIN_HAND,pick);
        p.setShiftKeyDown(false);
        for (int i=0;i<2;i++) {
            level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
            level.setBlockAndUpdate(pos.above(),Blocks.BRICKS.defaultBlockState());
            if (i==1) command.accept("ore true");
            chain(p,pos);
            advance.accept(40);
            h.assertTrue(level.isEmptyBlock(pos.above()) == (i==1), "data pack tag opt in");
            tick.run();
        }
        var observer=TestPlatform.player(level,new GameProfile(UUID.randomUUID(),"Observer"),false);
        observer.setPos(pos.getX()+.5,pos.getY()+10,pos.getZ()+.5);
        observer.setXRot(0);
        observer.setYRot(0);
        var animal=net.minecraft.world.entity.EntityType.COW.create(level);
        animal.setPos(observer.getX(),observer.getEyeY()-.5,observer.getZ()+12);
        h.assertTrue(Inspection.visible(observer,animal),"scope sees an unobstructed animal");
        var obstruction=pos.above(11).south(5);
        level.setBlock(obstruction,Blocks.STONE.defaultBlockState(),2);
        h.assertTrue(!Inspection.visible(observer,animal),"scope cannot see through stone");
        level.removeBlock(obstruction,false);
        observer.setYRot(90);
        h.assertTrue(!Inspection.visible(observer,animal),"off-axis effect request");
        observer.setYRot(0);
        animal.setPos(observer.getX(),observer.getEyeY()-.5,observer.getZ()+98);
        h.assertTrue(!Inspection.visible(observer,animal),"scope distance cap");
        if ("1".equals(System.getenv("INSIGHT_BENCH"))) {
            command.accept("pickup false");
            measure(h,p,pos,tick);
        }
        com.mojang.logging.LogUtils.getLogger().info("XP_INSIGHT_OK");
        h.succeed();
    }
    private static void generatedTrees(GameTestHelper h,ServerPlayer p,BlockPos origin) {
        var level=h.getLevel();
        var home=p.position();
        var features=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        p.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+3.5);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_AXE));
        var failures=new java.util.ArrayList<String>();
        for (var key:java.util.List.of(net.minecraft.data.worldgen.features.TreeFeatures.ACACIA,
                net.minecraft.data.worldgen.features.TreeFeatures.CHERRY,net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK)) {
            var feature=features.getHolderOrThrow(key).value();
            int count=0;
            for (int seed=0;seed<24;seed++) {
                level.setBlock(origin.below(),Blocks.DIRT.defaultBlockState(),2);
                boolean success=feature.place(level,level.getChunkSource().getGenerator(),
                        net.minecraft.util.RandomSource.create(seed),origin);
                var cells=new java.util.ArrayList<BlockPos>();
                var logs=new java.util.ArrayList<BlockPos>();
                for (var cell:BlockPos.betweenClosed(origin.offset(-11,0,-11),origin.offset(11,17,11))) {
                    var state=level.getBlockState(cell);
                    if (state.isAir()) continue;
                    cells.add(cell.immutable());
                    if (state.is(net.minecraft.tags.BlockTags.LOGS)) logs.add(cell.immutable());
                }
                if (success) {
                    count++;
                    boolean capped=logs.size()>32;
                    p.setPos(origin.getX()+.5,origin.getY()-2,origin.getZ()+3.5);
                    var slope=Insight.select(p,82,origin);
                    h.assertTrue(capped ? slope.targets().isEmpty() : slope.logs()==logs.size(),
                            "slope "+key.location()+" seed "+seed+" "+slope.logs()+"/"+logs.size());
                    Insight.cancel(p);
                    p.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+3.5);
                    for (var target:logs) {
                        if (target.getY()>origin.getY()+5 || !p.canInteractWithBlock(target,0)) continue;
                        var bent=Insight.select(p,81,target);
                        if (capped ? !bent.targets().isEmpty() : bent.logs()!=logs.size() || !bent.targets().containsAll(logs)) {
                            failures.add(key.location().getPath()+"/"+seed+"/aim "+target.subtract(origin).toShortString()+"="+bent.logs()+" of "+logs.size());
                            if (failures.size()<=3) System.out.println("TREE_FAIL "+failures.getLast()+" "+logs.stream()
                                    .map(b->b.subtract(origin).toShortString()).toList());
                        }
                        Insight.cancel(p);
                    }
                    for(int cut=0;cut<=1;cut++) {
                        var click=origin.above(cut);
                        if (!logs.contains(click)) break;
                        var plan=Insight.select(p,100+seed,click);
                        if (logs.size()>32 ? !plan.targets().isEmpty() : plan.logs()!=logs.size() || !plan.targets().containsAll(logs)) {
                            failures.add(key.location().getPath()+"/"+seed+"/"+cut+"="+plan.logs()+" of "+logs.size());
                            if (failures.size()<=3) System.out.println("TREE_FAIL "+failures.getLast()+" "+logs.stream()
                                    .map(b->b.subtract(origin).toShortString()).toList());
                        }
                        Insight.cancel(p);
                        level.removeBlock(click,false);
                        logs.remove(click);
                    }
                }
                for(var cell:cells) level.setBlock(cell,Blocks.AIR.defaultBlockState(),2);
            }
            System.out.println("TREE_SCAN "+key.location()+" count="+count+" failures="+failures.size());
            h.assertTrue(count>=20,"generated trees "+key.location());
        }
        level.removeBlock(origin.below(),false);
        p.setPos(home.x,home.y,home.z);
        h.assertTrue(failures.isEmpty(),"generated tree misses "+failures.size()+" "+failures.stream().limit(6).toList());
    }

    private static void treeShapes(GameTestHelper h,ServerPlayer p,BlockPos pos,java.util.function.IntConsumer advance) {
        var level=h.getLevel();
        for (int shape=0;shape<3;shape++) {
            var tool=new ItemStack(Items.DIAMOND_AXE);
            p.setItemInHand(InteractionHand.MAIN_HAND,tool);
            var wood=(shape==0?Blocks.OAK_LOG:shape==1?Blocks.ACACIA_LOG:Blocks.CHERRY_LOG).defaultBlockState();
            var leaves=(shape==0?Blocks.OAK_LEAVES:shape==1?Blocks.ACACIA_LEAVES:Blocks.CHERRY_LEAVES).defaultBlockState();
            var logs=new java.util.HashSet<BlockPos>();
            var tips=new java.util.ArrayList<BlockPos>();
            int top=shape==0?5:3;
            for (int y=shape==1?2:0;y<=top;y++) logs.add(pos.above(y));
            if (shape==0) {
                level.setBlock(pos.east(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                tips.add(pos.above(top));
            } else if (shape==1) {
                level.setBlock(pos,Blocks.SHORT_GRASS.defaultBlockState(),2);
                for (int sign:new int[]{-1,1}) {
                    logs.add(pos.offset(sign,4,0));
                    tips.add(pos.offset(2*sign,5,0));
                }
            } else {
                for (int sign:new int[]{-1,1}) {
                    for (int x=1;x<=4;x++) logs.add(pos.offset(sign*x,3,0));
                    tips.add(pos.offset(sign*5,4,0));
                }
            }
            logs.addAll(tips);
            for (var cell:logs) level.setBlock(cell,shape==2 && cell.getX()!=pos.getX() ?
                    wood.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,
                            net.minecraft.core.Direction.Axis.X):wood,2);
            var crown=new java.util.HashSet<BlockPos>();
            for (var tip:tips) for (var side:net.minecraft.core.Direction.values())
                if (!logs.contains(tip.relative(side))) crown.add(tip.relative(side));
            for (var cell:crown) level.setBlock(cell,leaves,2);
            var click=pos.above(2);
            if (shape>0) {
                var bend=shape==1 ? pos.offset(1,4,0) : pos.offset(2,3,0);
                h.assertTrue(Insight.select(p,76,bend).logs()==logs.size(),"trace bend "+shape);
            }
            var plan=Insight.select(p,77,click);
            h.assertTrue(plan.logs()==logs.size() && plan.targets().getFirst().equals(click)
                    && plan.targets().containsAll(logs),"stem and branches "+shape+" logs "+plan.logs());
            chain(p,click);
            advance.accept(35);
            h.assertTrue(logs.stream().allMatch(level::isEmptyBlock) && tool.getDamageValue()==logs.size(),"fell shape "+shape);
            for (var cell:crown) level.removeBlock(cell,false);
            level.removeBlock(pos.east(),false);
            level.removeBlock(pos,false);
        }
    }

    private static void chain(ServerPlayer p, BlockPos root) {
        Insight.select(p,1,root);
        Insight.confirm(p,1,root);
        p.gameMode.destroyBlock(root);
    }

    // The same event path runs in both profiles. Setup, cleanup and JVM warmup are excluded.
    private static void measure(GameTestHelper h, ServerPlayer p, BlockPos pos, Runnable tick) {
        var level = h.getLevel();
        var bean = (com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long id = Thread.currentThread().threadId();
        long[] times = new long[100], alloc = new long[100];
        for (int i=-40;i<times.length;i++) {
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            for (int n=0;n<4;n++) level.setBlock(pos.above(n),Blocks.STONE.defaultBlockState(),2);
            long before = bean.getThreadAllocatedBytes(id);
            long start = System.nanoTime();
            chain(p,pos);
            for (int n=0;n<24;n++) tick.run();
            long elapsed = System.nanoTime()-start;
            long bytes = bean.getThreadAllocatedBytes(id)-before;
            if (i>=0) { times[i]=elapsed; alloc[i]=bytes; }
            h.assertTrue(level.isEmptyBlock(pos.above(3)) && p.getMainHandItem().getDamageValue()==4,"benchmark chain");
            for (var item : level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(5)))
                if (item.getItem().is(Items.COBBLESTONE)) item.discard();
        }
        java.util.Arrays.sort(times);
        java.util.Arrays.sort(alloc);
        com.mojang.logging.LogUtils.getLogger().info("XP_PERF mods={} n=100 p50_ns={} p95_ns={} alloc50_bytes={} alloc95_bytes={}",
                TestPlatform.mods(),times[49],times[94],alloc[49],alloc[94]);
    }
}
