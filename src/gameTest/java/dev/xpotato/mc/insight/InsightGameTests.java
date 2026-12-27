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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("principia_insight")
@PrefixGameTestTemplate(false)
public final class InsightGameTests {
    @GameTest(templateNamespace="minecraft", template="bastion/mobs/empty")
    public static void utilities(GameTestHelper h) {
        UtilityChecks.run(h);
    }
}
