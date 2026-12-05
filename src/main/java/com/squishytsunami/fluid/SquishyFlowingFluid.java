package com.squishytsunami.fluid;

import com.squishytsunami.registry.SquishyFluid;
import com.squishytsunami.wave.WaveManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import java.util.Optional;

/**
 * Vanilla-style flowing fluid backed by a {@link SquishyFluid} holder (source/flowing/block/bucket).
 * Tuning matches the Forge version: slope distance 3, level decrease 2, tick rate 10.
 * (Viscosity/density of the old Forge FluidType do not exist on Fabric; the fluids are in the
 * minecraft:water tag instead, so entities swim/float like in water.)
 */
public abstract class SquishyFlowingFluid extends FlowingFluid {
    private final SquishyFluid holder;

    protected SquishyFlowingFluid(SquishyFluid holder) {
        this.holder = holder;
    }

    @Override
    public Fluid getFlowing() {
        return holder.flowing;
    }

    @Override
    public Fluid getSource() {
        return holder.source;
    }

    @Override
    protected boolean canConvertToSource(Level level) {
        return false;
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        BlockEntity be = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        Block.dropResources(state, level, pos, be);
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level) {
        return 3;
    }

    @Override
    protected int getDropOff(LevelReader level) {
        return 2;
    }

    /** Tsunami wave cells are static: no spreading, no decay. */
    @Override
    public void tick(Level level, BlockPos pos, FluidState state) {
        if (WaveManager.isWaveCell(pos.asLong())) return;
        super.tick(level, pos, state);
    }

    @Override
    public Item getBucket() {
        return holder.bucket;
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid fluid, Direction direction) {
        return direction == Direction.DOWN && !isSame(fluid);
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 10;
    }

    @Override
    protected float getExplosionResistance() {
        return 100.0F;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        return holder.block.defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }

    @Override
    public Optional<SoundEvent> getPickupSound() {
        return Optional.of(SoundEvents.BUCKET_FILL);
    }

    public static class Source extends SquishyFlowingFluid {
        public Source(SquishyFluid holder) {
            super(holder);
        }

        @Override
        public int getAmount(FluidState state) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState state) {
            return true;
        }
    }

    public static class Flowing extends SquishyFlowingFluid {
        public Flowing(SquishyFluid holder) {
            super(holder);
        }

        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState state) {
            return false;
        }
    }
}
