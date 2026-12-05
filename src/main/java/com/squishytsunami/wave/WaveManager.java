package com.squishytsunami.wave;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class WaveManager {
    private static final List<TsunamiWave> WAVES = new ArrayList<>();

    public static void add(TsunamiWave wave) {
        WAVES.add(wave);
    }

    public static void tick() {
        if (WAVES.isEmpty()) return;
        Iterator<TsunamiWave> it = WAVES.iterator();
        while (it.hasNext()) {
            TsunamiWave w = it.next();
            w.tick();
            if (w.isDone()) it.remove();
        }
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
        return n;
    }
}
