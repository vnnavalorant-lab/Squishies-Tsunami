package com.squishytsunami.wave;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shelter detection. A position is "covered" when a solid block lies above it (up to a bit over the
 * wave height). The shelter region of a covered player is every covered, passable cell connected to
 * the player's cell (a flood fill, capped in size and radius). Tsunamis never enter that region.
 */
public final class ShelterScan {
    private static final int MAX_CELLS = 4000;
    private static final int RADIUS = 24;
    private static final int VRANGE = 16;

    private ShelterScan() {}

    /** True if a solid block is above {@code pos}, within wave height + 2. */
    public static boolean covered(ServerLevel level, BlockPos pos, int waveHeight) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy <= waveHeight + 2; dy++) {
            m.set(pos.getX(), pos.getY() + dy, pos.getZ());
            if (m.getY() >= level.getMaxBuildHeight() || !level.hasChunkAt(m)) return false;
            BlockState st = level.getBlockState(m);
            if (!st.getCollisionShape(level, m).isEmpty()) return true;
        }
        return false;
    }

    /** All covered, passable cells connected to {@code start} (the shelter the player is in). */
    public static LongOpenHashSet region(ServerLevel level, BlockPos start, int waveHeight) {
        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(start.asLong());
        queue.enqueue(start.asLong());
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty() && seen.size() < MAX_CELLS) {
            BlockPos c = BlockPos.of(queue.dequeueLong());
            for (Direction d : Direction.values()) {
                int nx = c.getX() + d.getStepX();
                int ny = c.getY() + d.getStepY();
                int nz = c.getZ() + d.getStepZ();
                if (Math.abs(nx - start.getX()) > RADIUS || Math.abs(nz - start.getZ()) > RADIUS
                        || Math.abs(ny - start.getY()) > VRANGE) {
                    continue;
                }
                m.set(nx, ny, nz);
                long l = m.asLong();
                if (seen.contains(l) || !level.hasChunkAt(m)) continue;
                BlockState st = level.getBlockState(m);
                if (!st.getCollisionShape(level, m).isEmpty()) continue; // wall, floor or roof
                if (!covered(level, m, waveHeight)) continue;
                seen.add(l);
                queue.enqueue(l);
            }
        }
        return seen;
    }
}
