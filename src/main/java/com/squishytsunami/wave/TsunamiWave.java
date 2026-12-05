package com.squishytsunami.wave;

import com.squishytsunami.SquishyTsunamiMod;
import com.squishytsunami.registry.SquishyFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A moving wall of squishy fluid. Every step the wave front advances one block: new fluid
 * source blocks are placed ahead and the tail is removed, so the wave rolls through the world
 * and then dissolves.
 *
 * - Curling profile: low front, tall crest, tapering tail, tapered edges.
 * - Obstacles cast a "shadow": solid blocks stop the wave behind them at that height
 *   (it still rolls over them if it is tall enough). Solid blocks are never destroyed.
 * - Players inside the wave take damage once per wave, unless sheltered (solid roof above).
 */
public class TsunamiWave {
    /** Height factor by distance behind the front (index 0 = front). */
    private static final double[] PROFILE = {0.45, 0.85, 1.0, 0.8, 0.55};
    private static final double PUSH = 0.28;
    /** Damage dealt once per wave to each unsheltered player it hits (6.0 = 3 hearts). */
    private static final float DAMAGE = 6.0F;

    private static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(SquishyTsunamiMod.MODID, "squishy_tsunami"));

    private record Cell(long pos, int i, int y, int s) {}

    private final ServerLevel level;
    private final BlockPos origin;
    private final Direction dir;
    private final Direction lat;
    private final SquishyFluid fluid;
    private final int width;
    private final int height;
    private final int length;
    private final int ticksPerStep;

    private int front = -1;
    private int cooldown = 0;
    private boolean done = false;
    private final Set<Long> placed = new HashSet<>();
    private final Set<UUID> hit = new HashSet<>();
    private final int[][] scanned;
    private final int[][] firstBlock;

    public TsunamiWave(ServerLevel level, BlockPos origin, Direction dir, SquishyFluid fluid,
                       int width, int height, int length, int ticksPerStep) {
        this.level = level;
        this.origin = origin;
        this.dir = dir;
        this.lat = dir.getClockWise();
        this.fluid = fluid;
        this.width = width;
        this.height = height;
        this.length = length;
        this.ticksPerStep = Math.max(1, ticksPerStep);
        this.scanned = new int[width][height];
        this.firstBlock = new int[width][height];
        for (int[] row : firstBlock) Arrays.fill(row, Integer.MAX_VALUE);
    }

    public boolean isDone() {
        return done;
    }

    public boolean owns(long pos) {
        return placed.contains(pos);
    }

    private BlockPos pos(int slice, int lateral, int y) {
        return origin.offset(dir.getStepX() * slice + lat.getStepX() * lateral, y,
                dir.getStepZ() * slice + lat.getStepZ() * lateral);
    }

    private List<Cell> computeDesired(Set<Long> positions) {
        List<Cell> out = new ArrayList<>();
        for (int d = 0; d < PROFILE.length; d++) {
            int s = front - d;
            if (s < 0 || s >= length) continue;
            for (int i = 0; i < width; i++) {
                double u = (i - (width - 1) / 2.0) / (width / 2.0);
                double edge = 1 - 0.55 * Math.pow(Math.abs(u), 3);
                int h = Math.min(height, Math.max(1, (int) Math.round(height * PROFILE[d] * edge)));
                for (int y = 0; y < h; y++) {
                    long l = pos(s, i - width / 2, y).asLong();
                    positions.add(l);
                    out.add(new Cell(l, i, y, s));
                }
            }
        }
        return out;
    }

    /** True if a solid block earlier on this (lateral, height) line blocks the wave at slice s. */
    private boolean shadowed(int i, int y, int s) {
        while (scanned[i][y] < s && firstBlock[i][y] == Integer.MAX_VALUE) {
            int k = scanned[i][y];
            BlockPos p = pos(k, i - width / 2, y);
            if (level.hasChunkAt(p)) {
                BlockState st = level.getBlockState(p);
                if (!st.getCollisionShape(level, p).isEmpty()) {
                    firstBlock[i][y] = k;
                }
            }
            scanned[i][y]++;
        }
        return firstBlock[i][y] < s;
    }

    public void tick() {
        if (done) return;
        if (--cooldown > 0) return;
        cooldown = ticksPerStep;
        front++;

        Set<Long> desiredPos = new HashSet<>();
        List<Cell> cells = computeDesired(desiredPos);

        // The wave dissolves: remove what it has left behind (only our fluid, only loaded chunks).
        Iterator<Long> it = placed.iterator();
        while (it.hasNext()) {
            long l = it.next();
            if (desiredPos.contains(l)) continue;
            if (WaveManager.claimedByOther(l, this)) { // another wave still needs this block
                it.remove();
                continue;
            }
            BlockPos p = BlockPos.of(l);
            if (!level.hasChunkAt(p)) continue; // retry on a later step
            if (level.getBlockState(p).is(fluid.block.get())) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
            it.remove();
        }

        // Advance: place new fluid where there is room and no obstacle in the way.
        for (Cell c : cells) {
            if (placed.contains(c.pos())) continue;
            BlockPos p = BlockPos.of(c.pos());
            if (!level.hasChunkAt(p)) continue;
            if (shadowed(c.i(), c.y(), c.s())) continue;
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.canBeReplaced() || s.is(fluid.block.get())) {
                level.setBlock(p, fluid.block.get().defaultBlockState(), 3);
                placed.add(c.pos());
            }
        }

        affectEntities();

        boolean finished = front - (length - 1) >= PROFILE.length && placed.isEmpty();
        if (finished || front > length + 200) { // safety timeout if some chunk never loads
            clear();
        }
    }

    /** Sheltered = a solid block above the head, up to a bit over the wave height. */
    private boolean isSheltered(Entity e) {
        BlockPos head = e.blockPosition().above(2);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= height + 1; dy++) {
            m.set(head.getX(), head.getY() + dy, head.getZ());
            if (!level.hasChunkAt(m)) break;
            BlockState st = level.getBlockState(m);
            if (!st.getCollisionShape(level, m).isEmpty()) return true;
        }
        return false;
    }

    private DamageSource damageSource() {
        try {
            return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DAMAGE_TYPE));
        } catch (Exception ex) {
            return level.damageSources().generic();
        }
    }

    private void affectEntities() {
        int tail = Math.max(front - PROFILE.length + 1, 0);
        int head = Math.min(front, length - 1);
        if (tail > head) return;
        BlockPos a = pos(tail, -width / 2, 0);
        BlockPos b = pos(head, width - width / 2, height);
        AABB box = new AABB(a).minmax(new AABB(b)).inflate(0.5);
        List<Entity> entities = level.getEntitiesOfClass(Entity.class, box, e -> !e.isSpectator());
        for (Entity e : entities) {
            BlockPos bp = e.blockPosition();
            if (!placed.contains(bp.asLong()) && !placed.contains(bp.above().asLong())) continue;

            if (e instanceof Player) {
                if (isSheltered(e)) continue; // sheltered players are neither hurt nor swept away
                if (hit.add(e.getUUID())) {
                    e.hurt(damageSource(), DAMAGE);
                }
            }
            e.setDeltaMovement(e.getDeltaMovement().add(dir.getStepX() * PUSH, 0.05, dir.getStepZ() * PUSH));
            e.hurtMarked = true; // sync velocity to players
        }
    }

    /** Removes every block this wave still has in the world. */
    public void clear() {
        for (long l : placed) {
            if (WaveManager.claimedByOther(l, this)) continue;
            BlockPos p = BlockPos.of(l);
            if (level.hasChunkAt(p) && level.getBlockState(p).is(fluid.block.get())) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        placed.clear();
        done = true;
    }
}
