package dev.xpotato.mc.insight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;

record WorldFrame(Camera camera,PoseStack matrixStack,DeltaTracker tickCounter) {
    void draw() {
        Selection.render(this);
        FieldTools.draw(this);
        Felling.render(this);
        StorageMemory.outline(this);
    }
}
