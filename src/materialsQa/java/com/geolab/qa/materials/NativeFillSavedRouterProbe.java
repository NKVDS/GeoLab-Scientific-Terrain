package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificNativeChunkFill;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.levelgen.DensityFunctions;

/** Requires bootstrapped engine density types; never included in the product. */
public final class NativeFillSavedRouterProbe {
    private static int checks;

    public static void verify() throws Exception {
        var profile = ScientificGenerationOptions.defaultOptions().profile();
        var absent = new HornPeakDensityFunction(profile, 300, 600, 3600, 4, .85, Optional.empty(), 4);
        var on = new HornPeakDensityFunction(profile, 300, 600, 3600, 4, .85, Optional.empty(), 4, Optional.of(true));
        var off = new HornPeakDensityFunction(profile, 300, 600, 3600, 4, .85, Optional.empty(), 4, Optional.of(false));
        var zero = DensityFunctions.constant(0);
        for (var horn : List.of(absent, on, off)) {
            var wrapped = DensityFunctions.add(horn, zero);
            var selection = savedChoice(wrapped, horn);
            check(selection.consistent() && selection.choice().equals(horn.nativeFill()), "wrapped Horn retains saved tri-state");
        }
        check(savedChoice(zero, zero).consistent(), "non-Horn route keeps legacy default");
        check(!savedChoice(on, off).consistent(), "conflicting choices cannot use native writes");
        check(!savedChoice(on, absent).consistent(), "mixed explicit and legacy cannot use native writes");
        String property = "geolab.experimentalNativeFill";
        String old = System.getProperty(property);
        try {
            System.setProperty(property, "invalid");
            var selectedOn = savedChoice(DensityFunctions.add(on, zero));
            var selectedOff = savedChoice(DensityFunctions.add(off, zero));
            var enabled = Class.forName("com.geolab.worldgen.ScientificNativeFillExperiment").getDeclaredMethod("enabled", Optional.class);
            enabled.setAccessible(true);
            check((Boolean) enabled.invoke(null, selectedOn.choice()), "wrapped on ignores malformed legacy property");
            check(!(Boolean) enabled.invoke(null, selectedOff.choice()), "wrapped off ignores malformed legacy property");
        } finally {
            if (old == null) System.clearProperty(property);
            else System.setProperty(property, old);
        }
        GeoLab.LOGGER.info("NATIVE_FILL_SAVED_ROUTER_OK checks={} wrapped_tri_state=true conflicts_rejected=true world_precedence=true actual_chunk=false", checks);
    }

    private record Choice(Optional<Boolean> choice, boolean consistent) {}

    @SuppressWarnings("unchecked")
    private static Choice savedChoice(net.minecraft.world.level.levelgen.DensityFunction... roots) throws Exception {
        var method = ScientificNativeChunkFill.class.getDeclaredMethod("savedWorldChoice", net.minecraft.world.level.levelgen.DensityFunction[].class);
        method.setAccessible(true);
        var result = method.invoke(null, (Object) roots);
        var choice = result.getClass().getDeclaredMethod("choice");
        var consistent = result.getClass().getDeclaredMethod("consistent");
        choice.setAccessible(true);
        consistent.setAccessible(true);
        return new Choice((Optional<Boolean>) choice.invoke(result), (Boolean) consistent.invoke(result));
    }

    private static void check(boolean condition, String why) {
        checks++;
        if (!condition) throw new AssertionError(why);
    }
}
