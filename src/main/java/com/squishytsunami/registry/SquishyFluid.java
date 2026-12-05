package com.squishytsunami.registry;

import com.squishytsunami.SquishyTsunamiMod;
import com.squishytsunami.block.SquishyLiquidBlock;
import com.squishytsunami.fluid.SquishyFlowingFluid;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.joml.Vector3f;

/** Bundles source + flowing + block + bucket for one tsunami color. */
public class SquishyFluid {
    public final String name;
    public final String key;
    /** Fog color while inside the fluid (client only uses it). */
    public final Vector3f fog;
    public final ResourceLocation stillTexture;
    public final ResourceLocation flowingTexture;
    public final ResourceLocation underwaterOverlay;

    public FlowingFluid source;
    public FlowingFluid flowing;
    public LiquidBlock block;
    public Item bucket;

    /** @param key texture key, e.g. "pink" (textures: block/pink_still, block/pink_flow, misc/pink_underwater) */
    public SquishyFluid(String key, Vector3f fog) {
        this.key = key;
        this.name = key + "_squishy_tsunami";
        this.fog = fog;
        this.stillTexture = id("block/" + key + "_still");
        this.flowingTexture = id("block/" + key + "_flow");
        this.underwaterOverlay = id("textures/misc/" + key + "_underwater.png");
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(SquishyTsunamiMod.MODID, path);
    }

    public boolean is(Fluid fluid) {
        return fluid == source || fluid == flowing;
    }

    void register() {
        source = Registry.register(BuiltInRegistries.FLUID, id(name), new SquishyFlowingFluid.Source(this));
        flowing = Registry.register(BuiltInRegistries.FLUID, id(name + "_flowing"), new SquishyFlowingFluid.Flowing(this));
        block = Registry.register(BuiltInRegistries.BLOCK, id(name),
                new SquishyLiquidBlock(source, BlockBehaviour.Properties.copy(Blocks.WATER).noLootTable()));
        bucket = Registry.register(BuiltInRegistries.ITEM, id(name + "_bucket"),
                new BucketItem(source, new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    }
}
