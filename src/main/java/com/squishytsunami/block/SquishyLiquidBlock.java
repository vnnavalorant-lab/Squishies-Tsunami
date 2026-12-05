package com.squishytsunami.block;

import com.squishytsunami.wave.WaveManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FlowingFluid;

/**
 * A fluid block that also renders a baked 3D model (the mini squishy floating inside).
 * Vanilla draws the fluid and the block model independently (like waterlogged blocks),
 * so the model from the blockstate JSON is drawn in addition to the fluid surface.
 *
 * Tsunami wave cells are "static": they never schedule fluid ticks (no spreading), and most of
 * them are {@link #PLAIN} (no 3D model, not even sent to the model renderer) so a 50-block-tall
 * wave stays light for the server and the client.
 */
public class SquishyLiquidBlock extends LiquidBlock {
    /** true = plain jelly cell without the 3D squishy model (used for most wave cells). */
    public static final BooleanProperty PLAIN = BooleanProperty.create("plain");

    public SquishyLiquidBlock(FlowingFluid fluid, BlockBehaviour.Properties properties) {
        super(fluid, properties);
        registerDefaultState(this.stateDefinition.any().setValue(LEVEL, 0).setValue(PLAIN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PLAIN);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(PLAIN) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    /** Jelly lets light through like air: swapping air <-> wave cells never triggers light updates. */
    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (WaveManager.isWaveCell(pos.asLong())) return; // wave cells never spread
        super.onPlace(state, level, pos, oldState, moving);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        if (WaveManager.isWaveCell(pos.asLong())) return;
        super.neighborChanged(state, level, pos, block, fromPos, moving);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                  LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (WaveManager.isWaveCell(pos.asLong())) return state;
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }
}
