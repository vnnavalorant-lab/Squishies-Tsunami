package com.squishytsunami.registry;

import net.minecraft.world.level.material.Fluid;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class ModFluids {
    public static final List<SquishyFluid> ALL = new ArrayList<>();

    public static final SquishyFluid PINK = add(new SquishyFluid("pink", new Vector3f(0.98F, 0.68F, 0.82F)));
    public static final SquishyFluid YELLOW = add(new SquishyFluid("yellow", new Vector3f(1.00F, 0.92F, 0.45F)));
    public static final SquishyFluid BLUE = add(new SquishyFluid("blue", new Vector3f(0.50F, 0.80F, 1.00F)));
    public static final SquishyFluid RAINBOW = add(new SquishyFluid("rainbow", new Vector3f(0.86F, 0.76F, 1.00F)));

    private static SquishyFluid add(SquishyFluid f) {
        ALL.add(f);
        return f;
    }

    public static SquishyFluid byKey(String key) {
        for (SquishyFluid f : ALL) {
            if (f.key.equals(key)) return f;
        }
        return null;
    }

    /** @return the squishy fluid this (source or flowing) fluid belongs to, or null */
    public static SquishyFluid byFluid(Fluid fluid) {
        for (SquishyFluid f : ALL) {
            if (f.is(fluid)) return f;
        }
        return null;
    }

    public static List<String> keys() {
        List<String> out = new ArrayList<>();
        for (SquishyFluid f : ALL) out.add(f.key);
        return out;
    }

    public static void register() {
        ALL.forEach(SquishyFluid::register);
    }
}
