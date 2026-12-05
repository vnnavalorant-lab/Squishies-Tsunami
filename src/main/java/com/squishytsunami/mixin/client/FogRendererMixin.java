package com.squishytsunami.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.squishytsunami.registry.ModFluids;
import com.squishytsunami.registry.SquishyFluid;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Colored, thick fog while the camera is inside a squishy tsunami. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @Shadow
    private static float fogRed;
    @Shadow
    private static float fogGreen;
    @Shadow
    private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"), require = 0)
    private static void squishytsunami$fogColor(Camera camera, float partialTick, ClientLevel level,
                                                int renderDistance, float darkenWorldAmount, CallbackInfo ci) {
        if (camera.getFluidInCamera() != FogType.WATER) return;
        SquishyFluid f = ModFluids.byFluid(level.getFluidState(BlockPos.containing(camera.getPosition())).getType());
        if (f == null) return;
        fogRed = f.fog.x();
        fogGreen = f.fog.y();
        fogBlue = f.fog.z();
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
    }

    @Inject(method = "setupFog", at = @At("TAIL"), require = 0)
    private static void squishytsunami$fogDistance(Camera camera, FogRenderer.FogMode mode, float farPlaneDistance,
                                                   boolean thickFog, float partialTick, CallbackInfo ci) {
        if (camera.getFluidInCamera() != FogType.WATER) return;
        if (!(camera.getEntity().level() instanceof ClientLevel level)) return;
        if (ModFluids.byFluid(level.getFluidState(BlockPos.containing(camera.getPosition())).getType()) == null) return;
        // Thick and close, like being inside jelly.
        RenderSystem.setShaderFogStart(0.25F);
        RenderSystem.setShaderFogEnd(Math.min(farPlaneDistance, 6.0F));
    }
}
