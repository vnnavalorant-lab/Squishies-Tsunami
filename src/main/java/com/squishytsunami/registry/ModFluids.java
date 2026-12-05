package com.squishytsunami.registry;

import com.squishytsunami.SquishyTsunamiMod;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class ModFluids {
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, SquishyTsunamiMod.MODID);
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(ForgeRegistries.FLUIDS, SquishyTsunamiMod.MODID);
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, SquishyTsunamiMod.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SquishyTsunamiMod.MODID);

    public static final List<SquishyFluid> ALL = new ArrayList<>();

    public static final SquishyFluid PINK = add(new SquishyFluid("pink", new Vector3f(0.98F, 0.68F, 0.82F)));
    public static final SquishyFluid YELLOW = add(new SquishyFluid("yellow", new Vector3f(1.00F, 0.92F, 0.45F)));
    public static final SquishyFluid BLUE = add(new SquishyFluid("blue", new Vector3f(0.50F, 0.80F, 1.00F)));
    public static final SquishyFluid RAINBOW = add(new SquishyFluid("rainbow", new Vector3f(0.86F, 0.76F, 1.00F)));

    private static SquishyFluid add(SquishyFluid f) {
        ALL.add(f);
        return f;
    }

    public static SquishyFluid byKey(String key) {
        for (SquishyFluid f : ALL) {
            if (f.key.equals(key)) return f;
        }
        return null;
    }

    public static List<String> keys() {
        List<String> out = new ArrayList<>();
        for (SquishyFluid f : ALL) out.add(f.key);
        return out;
    }

    public static void register(IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }
}
