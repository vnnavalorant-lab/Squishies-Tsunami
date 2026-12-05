package com.squishytsunami.block;

import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

import java.util.function.Supplier;

/**
 * A fluid block that also renders a baked 3D model (the mini squishy floating inside).
 * Vanilla draws the fluid and the block model independently (like waterlogged blocks),
 * so the model from the blockstate JSON is drawn in addition to the fluid surface.
 */
public class SquishyLiquidBlock extends LiquidBlock {
    public SquishyLiquidBlock(Supplier<? extends FlowingFluid> fluid, BlockBehaviour.Properties properties) {
        super(fluid, properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
