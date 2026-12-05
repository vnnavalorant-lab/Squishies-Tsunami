package com.squishytsunami.registry;

import com.squishytsunami.SquishyTsunamiMod;
import com.squishytsunami.block.SquishyLiquidBlock;
import com.squishytsunami.fluid.SquishyFluidType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Vector3f;

/** Bundles fluid type + source + flowing + block + bucket for one tsunami color. */
public class SquishyFluid {
    public final String name;
    public final String key;
    public RegistryObject<FluidType> type;
    public RegistryObject<FlowingFluid> source;
    public RegistryObject<FlowingFluid> flowing;
    public RegistryObject<LiquidBlock> block;
    public RegistryObject<Item> bucket;
    private ForgeFlowingFluid.Properties props;

    /** @param key texture key, e.g. "pink" (textures: block/pink_still, block/pink_flow, misc/pink_underwater) */
    public SquishyFluid(String key, Vector3f fog) {
        this.key = key;
        this.name = key + "_squishy_tsunami";

        ResourceLocation still = new ResourceLocation(SquishyTsunamiMod.MODID, "block/" + key + "_still");
        ResourceLocation flow = new ResourceLocation(SquishyTsunamiMod.MODID, "block/" + key + "_flow");
        ResourceLocation underwater = new ResourceLocation(SquishyTsunamiMod.MODID, "textures/misc/" + key + "_underwater.png");

        type = ModFluids.FLUID_TYPES.register(name, () -> new SquishyFluidType(
                FluidType.Properties.create()
                        .descriptionId("fluid." + SquishyTsunamiMod.MODID + "." + name)
                        .density(1200)
                        .viscosity(2500) // thicker than water: slower, squishier
                        .supportsBoating(true)
                        .sound(net.minecraftforge.common.SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                        .sound(net.minecraftforge.common.SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY),
                still, flow, underwater, fog));

        source = ModFluids.FLUIDS.register(name, () -> new ForgeFlowingFluid.Source(props));
        flowing = ModFluids.FLUIDS.register(name + "_flowing", () -> new ForgeFlowingFluid.Flowing(props));

        block = ModFluids.BLOCKS.register(name, () -> new SquishyLiquidBlock(source,
                BlockBehaviour.Properties.copy(Blocks.WATER).noLootTable()));

        bucket = ModFluids.ITEMS.register(name + "_bucket", () -> new BucketItem(source,
                new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));

        props = new ForgeFlowingFluid.Properties(type, source, flowing)
                .block(block)
                .bucket(bucket)
                .slopeFindDistance(3)
                .levelDecreasePerBlock(2)
                .tickRate(10);
    }
}
