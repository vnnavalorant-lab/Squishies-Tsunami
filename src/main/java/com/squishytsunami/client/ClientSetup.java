package com.squishytsunami.client;

import com.squishytsunami.SquishyTsunamiMod;
import com.squishytsunami.registry.ModFluids;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = SquishyTsunamiMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ModFluids.ALL.forEach(f -> {
            // Translucent so you can see the squishies inside the jelly.
            ItemBlockRenderTypes.setRenderLayer(f.source.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(f.flowing.get(), RenderType.translucent());
            // Fallback for the 3D squishy model (models also declare render_type in their json).
            ItemBlockRenderTypes.setRenderLayer(f.block.get(), RenderType.translucent());
        }));
    }
}
