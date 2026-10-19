package com.geolab.qa.creation;

import net.neoforged.fml.common.Mod;
import java.nio.file.Path;

/** Isolated creation-path observer, never part of the playable product. */
@Mod("geolab_fresh_world_qa")
public final class FreshWorldQaMod {
    public FreshWorldQaMod() { requireIsolatedLaunch(); }

    public static void requireIsolatedLaunch() {
        if (!Boolean.getBoolean("geolab.freshWorldCreationProbe")
                || !Path.of("").toAbsolutePath().normalize().getFileName().toString().equals("run-fresh-world-creation-probe"))
            throw new IllegalStateException("Fresh-world QA requires its isolated launch directory");
    }
}
