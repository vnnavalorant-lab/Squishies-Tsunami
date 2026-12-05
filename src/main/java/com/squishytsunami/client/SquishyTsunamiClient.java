package com.squishytsunami.client;

import com.squishytsunami.registry.ModFluids;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.minecraft.client.renderer.RenderType;

public class SquishyTsunamiClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModFluids.ALL.forEach(f -> {
            // White tint: the colors live in the textures themselves.
            SimpleFluidRenderHandler handler = new SimpleFluidRenderHandler(f.stillTexture, f.flowingTexture);
            FluidRenderHandlerRegistry.INSTANCE.register(f.source, handler);
            FluidRenderHandlerRegistry.INSTANCE.register(f.flowing, handler);

            // Translucent so you can see the squishies inside the jelly.
            BlockRenderLayerMap.INSTANCE.putFluids(RenderType.translucent(), f.source, f.flowing);
            // Layer for the 3D squishy model (Fabric sets it per block, not per model json).
            BlockRenderLayerMap.INSTANCE.putBlock(f.block, RenderType.translucent());
        });
    }
}
