package com.squishytsunami.wave;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class WaveManager {
    /**
     * Max milliseconds per server tick spent changing wave blocks (all waves together). When the budget is
     * used up the waves simply slow down instead of lagging the server, so the speed adapts to the machine.
     * Raise it on a strong server, lower it if ticks get slow.
     */
    public static final int TIME_BUDGET_MS = 12;
    /** Hard cap of block changes per tick, whatever the time budget says. */
    public static final int MAX_OPS_PER_TICK = 6000;
    /** Block changes done per wave before the next wave gets its turn (keeps all waves in step). */
    private static final int OPS_SLICE = 64;

    /** How often (ticks) the shelter of every player near a wave is recomputed. */
    private static final int SHELTER_INTERVAL = 10;

    private static final List<TsunamiWave> WAVES = new ArrayList<>();
    /** Shelter region per sheltered player: cells no tsunami may occupy. */
    private static final Map<UUID, LongOpenHashSet> SHELTERS = new HashMap<>();
    private static int shelterTimer = 0;

    public static void add(TsunamiWave wave) {
        WAVES.add(wave);
    }

    public static void tick() {
        if (WAVES.isEmpty()) {
            SHELTERS.clear();
            return;
        }
        if (++shelterTimer >= SHELTER_INTERVAL) {
            shelterTimer = 0;
            updateShelters();
        }
        for (TsunamiWave w : WAVES) w.tick();

        long deadline = System.nanoTime() + TIME_BUDGET_MS * 1_000_000L;
        int budget = MAX_OPS_PER_TICK;
        boolean out = false;
        boolean progress = true;
        while (!out && progress) {
            progress = false;
            for (TsunamiWave w : WAVES) {
                if (w.isDone() || !w.hasPending()) continue;
                int used = w.process(Math.min(budget, OPS_SLICE));
                if (used > 0) {
                    budget -= used;
                    progress = true;
                }
                if (budget <= 0 || System.nanoTime() > deadline) {
                    out = true;
                    break;
                }
            }
        }
        WAVES.removeIf(TsunamiWave::isDone);
    }

    /** Recomputes the shelter region of every player a wave could reach, and evicts wave blocks from it. */
    private static void updateShelters() {
        SHELTERS.clear();
        Map<ServerLevel, Integer> heights = new HashMap<>();
        for (TsunamiWave w : WAVES) {
            if (!w.isDone()) heights.merge(w.level(), w.height(), Math::max);
        }
        for (Map.Entry<ServerLevel, Integer> e : heights.entrySet()) {
            ServerLevel level = e.getKey();
            int h = e.getValue();
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || !p.isAlive() || !mayBeReached(level, p)) continue;
                BlockPos feet = p.blockPosition();
                if (!ShelterScan.covered(level, feet, h)) continue;
                LongOpenHashSet region = ShelterScan.region(level, feet, h);
                SHELTERS.put(p.getUUID(), region);
                for (TsunamiWave w : WAVES) {
                    if (w.level() == level) w.evictAll(region);
                }
            }
        }
    }

    private static boolean mayBeReached(ServerLevel level, ServerPlayer p) {
        for (TsunamiWave w : WAVES) {
            if (w.level() == level && w.mayAffect(p)) return true;
        }
        return false;
    }

    /** True if the position is inside the shelter of a covered player: waves never enter it. */
    public static boolean isProtected(long pos) {
        if (SHELTERS.isEmpty()) return false;
        for (LongOpenHashSet s : SHELTERS.values()) {
            if (s.contains(pos)) return true;
        }
        return false;
    }

    /** True if any wave currently owns the fluid block at this position (static, non-spreading). */
    public static boolean isWaveCell(long pos) {
        for (TsunamiWave w : WAVES) {
            if (w.owns(pos)) return true;
        }
        return false;
    }

    /** True if another wave also placed fluid at this position (overlap where waves meet). */
    public static boolean claimedByOther(long pos, TsunamiWave self) {
        for (TsunamiWave w : WAVES) {
            if (w != self && w.owns(pos)) return true;
        }
        return false;
    }

    /** @return how many waves were stopped */
    public static int stopAll() {
        int n = WAVES.size();
        for (TsunamiWave w : WAVES) w.clear();
        WAVES.clear();
        SHELTERS.clear();
        return n;
    }
}
