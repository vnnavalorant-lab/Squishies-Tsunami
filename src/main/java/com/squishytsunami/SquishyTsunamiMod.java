package com.squishytsunami;

import com.squishytsunami.registry.ModFluids;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(SquishyTsunamiMod.MODID)
public class SquishyTsunamiMod {
    public static final String MODID = "squishytsunami";

    public SquishyTsunamiMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModFluids.register(modBus);
        modBus.addListener(this::addCreative);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            ModFluids.ALL.forEach(f -> event.accept(f.bucket));
        }
    }
}
