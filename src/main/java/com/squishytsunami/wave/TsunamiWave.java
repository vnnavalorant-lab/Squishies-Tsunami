package com.squishytsunami.wave;

import com.squishytsunami.SquishyTsunamiMod;
import com.squishytsunami.block.SquishyLiquidBlock;
import com.squishytsunami.registry.SquishyFluid;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A tsunami: a tall, steep wave that rolls across the world, floods the area around its destination
 * and then drains away.
 *
 * Shape (in the wave's own frame, per lateral column and height): a steep, slightly concave front face,
 * a crest that curls forward over the front (a thin tongue with a hollow underneath), and a long sloping
 * back. The front edge is a little ragged and the sides taper, so it does not look like a perfect wall.
 *
 * Phases: ADVANCE (rises out of the ground, then rolls toward the destination), HOLD (it stops and the
 * area stays flooded for a moment), DRAIN (the water level drops from the top down, fast, as if drained).
 *
 * Cells are static (no fluid spreading). Block changes are queued and executed with a per-tick budget
 * ({@link WaveManager#TIME_BUDGET_MS}), so a huge wave slows down instead of lagging the server.
 * Obstacles cast a "shadow": a solid block stops the wave behind it at that height (it still rolls over
 * if it is tall enough). Solid blocks and existing fluids are never destroyed.
 * The wave never enters the shelter of a covered player (see {@link ShelterScan}), and players inside
 * the wave take damage once per wave, unless sheltered.
 */
public class TsunamiWave {
    private static final double PUSH = 0.28;
    /** Damage dealt once per wave to each unsheltered player it hits (6.0 = 3 hearts). */
    private static final float DAMAGE = 6.0F;
    /** Slices the wave travels while rising to full height after spawning. */
    private static final int GROW_SLICES = 16;
    /** Ticks the flood stays in place once the wave has reached its destination. */
    private static final int HOLD_TICKS = 50;
    /** Rows (horizontal layers, top first) drained per tick: the water level drops this fast. */
    private static final int DRAIN_ROWS_PER_TICK = 2;
    /** No neighbor updates, no shape updates: only tell the clients. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(SquishyTsunamiMod.MODID, "squishy_tsunami"));

    private record Op(long pos, int i, int y, int s) {}

    private enum Phase { ADVANCE, HOLD, DRAIN, FINISH }

    private final ServerLevel level;
    private final BlockPos origin;
    private final Direction dir;
    private final Direction lat;
    private final SquishyFluid fluid;
    private final int width;
    private final int height;
    /** Slice index (distance from origin) where the wave stops: its destination. */
    private final int length;
    private final int ticksPerStep;
    private final int slicesPerStep;

    /** Wave position along the travel axis, in slices from the origin. */
    private int p;
    private int cooldown = 0;
    private int effectTimer = 0;
    private int stuck = 0;
    private int phaseTimer = 0;
    private int drainRow = 0;
    private Phase phase = Phase.ADVANCE;
    private boolean done = false;

    private final double[] heightFactor;
    private final int[] ragged;
    /** Currently desired s-interval per (lateral, y); empty when lo > hi. */
    private final int[][] lo;
    private final int[][] hi;
    private final int[][] scanned;
    private final int[][] firstBlock;

    private final ArrayDeque<Op> removeQ = new ArrayDeque<>();
    private final ArrayDeque<Op> addQ = new ArrayDeque<>();
    private final LongOpenHashSet placed = new LongOpenHashSet();
    private final Set<UUID> hit = new HashSet<>();

    public TsunamiWave(ServerLevel level, BlockPos origin, Direction dir, SquishyFluid fluid,
                       int width, int height, int length, int ticksPerStep, int slicesPerStep) {
        this.level = level;
        this.origin = origin;
        this.dir = dir;
        this.lat = dir.getClockWise();
        this.fluid = fluid;
        this.width = width;
        this.height = height;
        this.length = length;
        this.ticksPerStep = Math.max(1, ticksPerStep);
        this.slicesPerStep = Math.max(1, slicesPerStep);
        this.p = -GROW_SLICES - this.slicesPerStep;

        this.heightFactor = new double[width];
        this.ragged = new int[width];
        for (int i = 0; i < width; i++) {
            double u = (i - (width - 1) / 2.0) / (width / 2.0);
            double edge = 1 - 0.95 * u * u; // lens: tall in the middle, low at the sides (fewer blocks)
            heightFactor[i] = edge * (0.94 + 0.04 * Math.sin(0.4 * i + 2) + 0.02 * Math.sin(1.3 * i));
            ragged[i] = (int) Math.round(1.3 * Math.sin(0.55 * i) + 0.9 * Math.sin(1.7 * i + 1.1));
        }
        this.lo = new int[width][height];
        this.hi = new int[width][height];
        this.scanned = new int[width][height];
        this.firstBlock = new int[width][height];
        for (int i = 0; i < width; i++) {
            Arrays.fill(lo[i], 1); // empty interval
            Arrays.fill(hi[i], 0);
            Arrays.fill(firstBlock[i], Integer.MAX_VALUE);
        }
    }

    public boolean isDone() {
        return done;
    }

    public boolean owns(long pos) {
        return placed.contains(pos);
    }

    public ServerLevel level() {
        return level;
    }

    public int height() {
        return height;
    }

    /** True if this wave could reach the entity (it is within the wave's travel corridor, roughly). */
    public boolean mayAffect(Entity e) {
        long reach = (long) length + 80;
        return origin.distSqr(e.blockPosition()) <= reach * reach;
    }

    /** Removes this wave's blocks from the given cells (a shelter appeared there). */
    public void evictAll(LongOpenHashSet cells) {
        for (LongIterator it = cells.iterator(); it.hasNext(); ) {
            long l = it.nextLong();
            if (!placed.contains(l)) continue;
            placed.remove(l);
            BlockPos bp = BlockPos.of(l);
            if (level.hasChunkAt(bp) && level.getBlockState(bp).is(fluid.block)) {
                level.setBlock(bp, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
    }

    public boolean hasPending() {
        return !removeQ.isEmpty() || !addQ.isEmpty();
    }

    private BlockPos pos(int slice, int lateral, int y) {
        return origin.offset(dir.getStepX() * slice + lat.getStepX() * lateral, y,
                dir.getStepZ() * slice + lat.getStepZ() * lateral);
    }

    // ------------------------------------------------------------------ shape

    /** Moves the wave one slice and queues the block changes (only what actually changes). */
    private void advance() {
        p += slicesPerStep;
        double scale = Math.min(1.0, (double) (p + GROW_SLICES) / GROW_SLICES);

        for (int i = 0; i < width; i++) {
            int h = Math.max(0, Math.min(height, (int) Math.round(height * heightFactor[i] * scale)));
            double k = Math.min(2.0, Math.max(0.12, h / 50.0));
            for (int y = 0; y < height; y++) {
                int nlo = 1;
                int nhi = 0;
                if (y < h) {
                    double eta = y / (double) h;
                    // front face: steep and concave, then the crest curls forward
                    double fBase = eta <= 0.6 ? 4 - 9 * eta : -1.4 + 17 * Math.pow((eta - 0.6) / 0.4, 1.8);
                    int front = (int) Math.round(fBase * k) + ragged[i];
                    // back slope: thick at the bottom, thinner on top
                    int back = Math.max(1, (int) Math.round((24 - 17 * Math.pow(eta, 0.7)) * k));
                    nlo = p - back;
                    nhi = p + front;
                    if (eta > 0.72) { // the crest is a thin tongue, hollow underneath
                        int lip = (int) Math.round((30 - 19 * (eta - 0.72) / 0.28) * k);
                        nlo = Math.max(nlo, nhi - lip);
                    }
                    if (nhi < nlo) {
                        nlo = 1;
                        nhi = 0;
                    }
                }
                diff(i, y, lo[i][y], hi[i][y], nlo, nhi);
                lo[i][y] = nlo;
                hi[i][y] = nhi;
            }
        }
    }

    private void diff(int i, int y, int olo, int ohi, int nlo, int nhi) {
        boolean oldEmpty = olo > ohi;
        boolean newEmpty = nlo > nhi;
        if (!newEmpty) {
            for (int s = nlo; s <= nhi; s++) {
                if (oldEmpty || s < olo || s > ohi) {
                    addQ.add(new Op(pos(s, i - width / 2, y).asLong(), i, y, s));
                }
            }
        }
        if (!oldEmpty) {
            for (int s = olo; s <= ohi; s++) {
                if (newEmpty || s < nlo || s > nhi) {
                    removeQ.add(new Op(pos(s, i - width / 2, y).asLong(), i, y, s));
                }
            }
        }
    }

    /** True if a solid block earlier on this (lateral, height) line blocks the wave at slice s. */
    private boolean shadowed(int i, int y, int s) {
        while (scanned[i][y] < s && firstBlock[i][y] == Integer.MAX_VALUE) {
            int k = scanned[i][y];
            BlockPos bp = pos(k, i - width / 2, y);
            if (level.hasChunkAt(bp)) {
                BlockState st = level.getBlockState(bp);
                if (!st.getCollisionShape(level, bp).isEmpty()) {
                    firstBlock[i][y] = k;
                }
            }
            scanned[i][y]++;
        }
        return firstBlock[i][y] < s;
    }

    /** About 1 in 32 cells shows the 3D squishy model; the rest is plain jelly. */
    private static boolean showsSquishy(long pos) {
        return ((pos * -7046029254386353131L) >>> 59) == 0;
    }

    // ------------------------------------------------------------- execution

    /** Executes up to {@code budget} queued block changes. @return how many were consumed. */
    public int process(int budget) {
        int used = 0;
        while (used < budget && !removeQ.isEmpty()) {
            removeCell(removeQ.poll());
            used++;
        }
        while (used < budget && !addQ.isEmpty()) {
            addCell(addQ.poll());
            used++;
        }
        return used;
    }

    private void removeCell(Op op) {
        long l = op.pos();
        if (!placed.contains(l)) return;
        if (WaveManager.claimedByOther(l, this)) { // another wave still needs this block
            placed.remove(l);
            return;
        }
        BlockPos bp = BlockPos.of(l);
        if (!level.hasChunkAt(bp)) return; // stays owned; cleaned up later
        if (level.getBlockState(bp).is(fluid.block)) {
            level.setBlock(bp, Blocks.AIR.defaultBlockState(), FLAGS);
        }
        placed.remove(l);
    }

    private void addCell(Op op) {
        long l = op.pos();
        if (placed.contains(l)) return;
        BlockPos bp = BlockPos.of(l);
        if (!level.hasChunkAt(bp)) return;
        if (WaveManager.isProtected(l)) return; // the wave never enters a shelter
        if (shadowed(op.i(), op.y(), op.s())) return;
        BlockState cur = level.getBlockState(bp);
        // Never replace water or other fluids (removing the wave later would leave a hole).
        boolean free = cur.isAir() || cur.is(fluid.block)
                || (cur.canBeReplaced() && cur.getFluidState().isEmpty());
        if (!free) return;
        placed.add(l); // own it BEFORE placing so the block knows it is a static wave cell
        level.setBlock(bp, fluid.block.defaultBlockState().setValue(SquishyLiquidBlock.PLAIN, !showsSquishy(l)), FLAGS);
    }

    public void tick() {
        if (done) return;
        if (phase == Phase.ADVANCE) {
            if (cooldown > 0) cooldown--; // the step timer runs even while blocks are still being built
            if (++effectTimer >= 4) {
                effectTimer = 0;
                if (!placed.isEmpty()) affectEntities();
            }
        }
        if (hasPending()) return; // still building/draining the previous step: the wave waits

        switch (phase) {
            case ADVANCE -> {
                if (cooldown > 0) return;
                cooldown = ticksPerStep;
                if (p >= length) { // destination reached: the area stays flooded for a moment
                    phase = Phase.HOLD;
                    phaseTimer = HOLD_TICKS;
                    return;
                }
                advance();
            }
            case HOLD -> {
                if (--phaseTimer <= 0) {
                    phase = Phase.DRAIN;
                    drainRow = height - 1;
                }
            }
            case DRAIN -> {
                // the water level drops from the top down, like a drain
                for (int n = 0; n < DRAIN_ROWS_PER_TICK && drainRow >= 0; n++) {
                    drainRowCells(drainRow--);
                }
                if (drainRow < 0) phase = Phase.FINISH;
            }
            case FINISH -> {
                if (placed.isEmpty()) {
                    done = true;
                } else if (++stuck > 400) { // e.g. blocks left in a chunk that never loads
                    clear();
                }
            }
        }
    }

    /** Queues the removal of every block of one horizontal layer. */
    private void drainRowCells(int y) {
        for (int i = 0; i < width; i++) {
            int olo = lo[i][y];
            int ohi = hi[i][y];
            for (int s = olo; s <= ohi; s++) {
                removeQ.add(new Op(pos(s, i - width / 2, y).asLong(), i, y, s));
            }
            lo[i][y] = 1;
            hi[i][y] = 0;
        }
    }

    // ---------------------------------------------------------------- entities

    /** Sheltered = a solid block above the head, up to a bit over the wave height. */
    private boolean isSheltered(Entity e) {
        return ShelterScan.covered(level, e.blockPosition(), height);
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
        double kmax = Math.min(2.0, Math.max(0.12, height / 50.0));
        int backMax = (int) Math.ceil(24 * kmax) + 2;
        int frontMax = (int) Math.ceil(16 * kmax) + 4;
        BlockPos a = pos(p - backMax, -width / 2, 0);
        BlockPos b = pos(p + frontMax, width - width / 2, height);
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
        addQ.clear();
        removeQ.clear();
        for (long l : placed.toLongArray()) {
            if (WaveManager.claimedByOther(l, this)) continue;
            BlockPos bp = BlockPos.of(l);
            if (level.hasChunkAt(bp) && level.getBlockState(bp).is(fluid.block)) {
                level.setBlock(bp, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
        placed.clear();
        done = true;
    }
}
