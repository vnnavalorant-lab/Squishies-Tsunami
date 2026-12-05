package com.squishytsunami;

import com.squishytsunami.command.TsunamiCommands;
import com.squishytsunami.registry.ModFluids;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.world.item.CreativeModeTabs;

public class SquishyTsunamiMod implements ModInitializer {
    public static final String MODID = "squishytsunami";

    @Override
    public void onInitialize() {
        ModFluids.register();
        TsunamiCommands.register();

        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> ModFluids.ALL.forEach(f -> entries.accept(f.bucket)));
    }
}
