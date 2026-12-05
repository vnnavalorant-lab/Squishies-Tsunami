package com.squishytsunami.fluid;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.FogShape;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.fluids.FluidType;
import org.joml.Vector3f;

import java.util.function.Consumer;

/** Fluid type with soft, thick, jelly-like client rendering. */
public class SquishyFluidType extends FluidType {
    private final ResourceLocation still;
    private final ResourceLocation flowing;
    private final ResourceLocation underwaterOverlay;
    private final Vector3f fogColor;

    public SquishyFluidType(Properties properties, ResourceLocation still, ResourceLocation flowing,
                            ResourceLocation underwaterOverlay, Vector3f fogColor) {
        super(properties);
        this.still = still;
        this.flowing = flowing;
        this.underwaterOverlay = underwaterOverlay;
        this.fogColor = fogColor;
    }

    @Override
    public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
        consumer.accept(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return still;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return flowing;
            }

            @Override
            public ResourceLocation getOverlayTexture() {
                return still;
            }

            @Override
            public ResourceLocation getRenderOverlayTexture(Minecraft mc) {
                return underwaterOverlay;
            }

            @Override
            public int getTintColor() {
                // White: the colors live in the textures themselves.
                return 0xFFFFFFFF;
            }

            @Override
            public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level,
                                           int renderDistance, float darkenWorldAmount, Vector3f fluidFogColor) {
                return new Vector3f(fogColor);
            }

            @Override
            public void modifyFogRender(Camera camera, FogRenderer.FogMode mode, float renderDistance,
                                        float partialTick, float nearDistance, float farDistance, FogShape shape) {
                // Thick and close, like being inside jelly.
                RenderSystem.setShaderFogStart(0.25F);
                RenderSystem.setShaderFogEnd(Math.min(farDistance, 6.0F));
            }
        });
    }
}
