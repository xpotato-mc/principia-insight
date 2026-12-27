package dev.xpotato.mc.insight;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.*;

public class FabricTests implements FabricGameTest {
    @GameTest(template=FabricGameTest.EMPTY_STRUCTURE)
    public void utilities(GameTestHelper helper) { UtilityChecks.run(helper); }
}
