package com.geolab.qa.throughput;

import java.nio.file.Files;
import java.nio.file.Path;

/** Synthetic directories only; never opens a saved Minecraft world. */
public final class SavedWorldStoragePathTest {
    public static void main(String[] args) throws Exception {
        Path temporary = Files.createTempDirectory("geolab-26-2-storage-path-");
        Path oldLayout = temporary.resolve("old-layout");
        Files.createDirectories(oldLayout.resolve("region"));
        reject(() -> SavedWorldReopenProof.overworldRegionDirectory(oldLayout));
        Path world = temporary.resolve("new-layout");
        Path expected = world.resolve("dimensions/minecraft/overworld/region");
        Files.createDirectories(expected);
        if (!SavedWorldReopenProof.overworldRegionDirectory(world).equals(expected.toAbsolutePath().normalize()))
            throw new AssertionError("Pinned overworld storage location mismatch");
        Files.createDirectories(world.resolve("region"));
        if (SavedWorldReopenProof.overworldRegionDirectory(world).equals(world.resolve("region")))
            throw new AssertionError("Old-layout fallback must never be selected");
        reject(() -> SavedWorldReopenProof.overworldRegionDirectory(temporary.resolve("absent")));
        System.out.println("GEOLAB_PINNED_OVERWORLD_STORAGE_PATH_OK synthetic_cases=4 path=" + expected);
    }
    private static void reject(Checked work) throws Exception {
        try { work.run(); } catch (IllegalStateException expected) { return; }
        throw new AssertionError("Unsafe/missing layout was accepted");
    }
    private interface Checked { void run() throws Exception; }
}
