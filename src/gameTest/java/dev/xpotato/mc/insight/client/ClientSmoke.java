package dev.xpotato.mc.insight.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="principia_insight",value=Dist.CLIENT)
public final class ClientSmoke {
    private static int step;
    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        if (!"1".equals(System.getenv("INSIGHT_CLIENT_SMOKE"))) return;
        var mc=Minecraft.getInstance();
        if (mc.getOverlay()!=null || (step==0 && !(mc.screen instanceof TitleScreen))) return;
        if (step==0) mc.setScreen(new InsightSettings(mc.screen));
        if (step==20) {
            if (!(mc.screen instanceof InsightSettings)) throw new AssertionError("settings");
            var before=PerformanceHud.label().getString();
            PerformanceHud.cycle();
            if (PerformanceHud.label().getString().equals(before)) throw new AssertionError("metrics");
            mc.setScreen(new KeyAtlas(mc.screen));
        }
        if (step==40) {
            if (!(mc.screen instanceof KeyAtlas)) throw new AssertionError("atlas");
            KeyAtlas.switchLayout();
            mc.setScreen(new KeyAtlas(mc.screen));
        }
        if (step==60) {
            com.mojang.logging.LogUtils.getLogger().info("INSIGHT_CLIENT_OK");
            mc.stop();
        }
        step++;
    }
}
