package com.squishytsunami.mixin.client;

import com.squishytsunami.registry.ModFluids;
import com.squishytsunami.registry.SquishyFluid;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Uses the per-color underwater overlay texture instead of vanilla's when inside a squishy tsunami. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
    @ModifyArg(
            method = "renderWater",
            at = @At(value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderTexture(ILnet/minecraft/resources/ResourceLocation;)V"),
            index = 1,
            require = 0)
    private static ResourceLocation squishytsunami$overlay(ResourceLocation original) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return original;
        BlockPos eye = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        SquishyFluid f = ModFluids.byFluid(player.level().getFluidState(eye).getType());
        return f != null ? f.underwaterOverlay : original;
    }
}
