package com.geolab.qa.tall;

import com.geolab.worldgen.height.TallWorldIdentityNbt;
import com.geolab.worldgen.height.TallWorldSpec;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** Fail-closed permit for the disposable, dedicated full-height QA run only. */
public final class TallWorldQaPermit {
    private static final int MARKER_VERSION = 1;
    public static final String WORLD_NAME = "geolab-tall-world-probe-20260926-r22";
    private static final String PRESET = TallWorldSpec.SCIENTIFIC_REGION_PRESET;
    private static final Path WORKSPACE = Path.of(
            "C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module");
    private static final Path QA_ROOT = WORKSPACE.resolve("run-tall-world-probe").normalize();
    private static final Path MARKER = QA_ROOT.resolve(".geolab-tall-world-qa-permit");
    private static final Path WORLD = QA_ROOT.resolve(WORLD_NAME).normalize();
    private static final Set<String> MARKER_KEYS = Set.of(
            "version", "phase", "workspace", "qa-root", "world", "preset", "fingerprint",
            "server-ip", "server-port");

    private TallWorldQaPermit() {}

    /** Validates the exact isolated launcher context for a QA startup probe. */
    public static String requireEnvironment() { return readPermit().phase(); }

    /** Called by the QA-only admission mixin before fresh dimensions are resolved. */
    public static TallWorldSpec requireCreation(String selectedPreset, TallWorldSpec spec, boolean existingWorld) {
        Permit permit = readPermit();
        if (!permit.phase().equals("fresh")) throw denied("fresh phase required for creation");
        if (existingWorld) throw denied("existing-world admission is forbidden");
        if (!PRESET.equals(selectedPreset) || !TallWorldSpec.forPreset(PRESET).equals(spec))
            throw denied("preset or recipe mismatch");
        if (Files.exists(WORLD.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS))
            throw denied("fresh phase must not reuse a saved world");
        return TallWorldSpec.scientificBareRock();
    }

    /** Called after the production identity gate, immediately before level construction. */
    public static void requireRuntime(Registry<LevelStem> dimensions) {
        Permit permit = readPermit();
        // Existing-world admission does not pass through the fresh-world hooks. Reopen
        // therefore requires an on-disk identity; fresh creation is checked in-memory by
        // the production requireConsistentIdentity hook and by the QA startup probe.
        if (permit.phase().equals("reopen")) verifySavedIdentity();
        ResourceKey<DimensionType> dimensionKey = ResourceKey.create(
                Registries.DIMENSION_TYPE, Identifier.parse("geolab:scientific_tall_overworld"));
        ResourceKey<NoiseGeneratorSettings> noiseKey = ResourceKey.create(
                Registries.NOISE_SETTINGS, Identifier.parse("geolab:scientific_tall_bare_rock"));
        LevelStem overworld = dimensions.getValue(LevelStem.OVERWORLD);
        if (overworld == null || !overworld.type().is(dimensionKey)
                || overworld.type().value().minY() != TallWorldSpec.MIN_Y
                || overworld.type().value().height() != TallWorldSpec.HEIGHT
                || overworld.type().value().logicalHeight() != TallWorldSpec.HEIGHT
                || !(overworld.generator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.generatorSettings().is(noiseKey)
                || noise.generatorSettings().value().noiseSettings().minY() != TallWorldSpec.MIN_Y
                || noise.generatorSettings().value().noiseSettings().height() != TallWorldSpec.HEIGHT)
            throw denied("effective overworld is not the canonical 8192-block recipe");
        for (var entry : dimensions.entrySet()) {
            if (!entry.getKey().equals(LevelStem.OVERWORLD)
                    && hasTallTuple(entry.getValue())) throw denied("additional tall dimension is active");
        }
    }

    private static boolean hasTallTuple(LevelStem stem) {
        if (stem.type().value().minY() == TallWorldSpec.MIN_Y
                && stem.type().value().height() == TallWorldSpec.HEIGHT) return true;
        return stem.generator() instanceof NoiseBasedChunkGenerator generator
                && generator.generatorSettings().value().noiseSettings().minY() == TallWorldSpec.MIN_Y
                && generator.generatorSettings().value().noiseSettings().height() == TallWorldSpec.HEIGHT;
    }

    private static void verifySavedIdentity() {
        Path levelDat = WORLD.resolve("level.dat");
        if (!Files.isRegularFile(levelDat, LinkOption.NOFOLLOW_LINKS)) throw denied("level.dat is missing");
        try {
            CompoundTag root = NbtIo.readCompressed(levelDat, NbtAccounter.create(1L << 20));
            CompoundTag data = root.getCompound("Data").orElseThrow(() -> denied("level.dat Data is missing"));
            TallWorldIdentityNbt.read(data).orElseThrow(() -> denied("saved scientific identity is missing"))
                    .requireMatches(TallWorldSpec.scientificBareRock());
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read QA level.dat", failure);
        }
    }

    private static Permit readPermit() {
        verifyContext();
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(MARKER)) {
            properties.load(input);
        } catch (IOException failure) {
            throw denied("cannot read QA permit: " + failure.getMessage());
        }
        if (!properties.stringPropertyNames().equals(MARKER_KEYS))
            throw denied("QA permit keys are not exact");
        require(properties.getProperty("version").equals(Integer.toString(MARKER_VERSION)), "marker version mismatch");
        require(properties.getProperty("workspace").equals(slash(WORKSPACE)), "workspace marker mismatch");
        require(properties.getProperty("qa-root").equals(slash(QA_ROOT)), "QA root marker mismatch");
        require(properties.getProperty("world").equals(WORLD_NAME), "world marker mismatch");
        require(properties.getProperty("preset").equals(PRESET), "preset marker mismatch");
        require(properties.getProperty("fingerprint").equals(TallWorldSpec.scientificBareRock().fingerprint()), "recipe fingerprint mismatch");
        require(properties.getProperty("server-ip").equals("127.0.0.1"), "server bind must be loopback");
        require(properties.getProperty("server-port").equals("0"), "QA server port must be zero");
        String phase = properties.getProperty("phase");
        if (!phase.equals(System.getProperty("geolab.tallWorldQa.phase", ""))) throw denied("phase mismatch");
        if (!phase.equals("fresh") && !phase.equals("reopen")) throw denied("unknown QA phase");
        return new Permit(phase);
    }

    private static void verifyContext() {
        Path current = Path.of(System.getProperty("user.dir", "")).toAbsolutePath().normalize();
        try {
            if (!current.toRealPath().equals(QA_ROOT.toRealPath()))
                throw denied("QA must run from the canonical isolated directory");
        } catch (IOException failure) {
            throw denied("canonical QA directory cannot be resolved: " + failure.getMessage());
        }
        rejectSymlinkEscape(WORKSPACE);
        rejectSymlinkEscape(QA_ROOT);
        rejectSymlinkEscape(MARKER);
        rejectSymlinkEscape(WORLD);
        Path properties = QA_ROOT.resolve("server.properties");
        rejectSymlinkEscape(properties);
        if (!Files.isRegularFile(properties, LinkOption.NOFOLLOW_LINKS)) throw denied("server.properties is missing");
        Properties server = new Properties();
        try (InputStream input = Files.newInputStream(properties)) {
            server.load(input);
        } catch (IOException failure) {
            throw denied("cannot read server.properties: " + failure.getMessage());
        }
        require(WORLD_NAME.equals(server.getProperty("level-name")), "level-name mismatch");
        require(PRESET.equals(server.getProperty("level-type")), "level-type mismatch");
        require("127.0.0.1".equals(server.getProperty("server-ip")), "server-ip mismatch");
        require("0".equals(server.getProperty("server-port")), "server-port mismatch");
    }

    private static void rejectSymlinkEscape(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        if (!absolute.startsWith(WORKSPACE)) throw denied("path escapes canonical workspace");
        try {
            Path realWorkspace = WORKSPACE.toRealPath();
            Path existing = absolute;
            while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS) && existing.getParent() != null)
                existing = existing.getParent();
            if (!existing.toRealPath().startsWith(realWorkspace))
                throw denied("resolved path escapes canonical workspace: " + path);
            if (Files.exists(absolute, LinkOption.NOFOLLOW_LINKS)
                    && !absolute.toRealPath().startsWith(realWorkspace))
                throw denied("resolved path escapes canonical workspace: " + path);
        } catch (IOException failure) {
            throw denied("path cannot be resolved without symlink escape: " + path);
        }
    }

    private static String slash(Path path) { return path.toString().replace('\\', '/'); }
    private static void require(boolean condition, String message) { if (!condition) throw denied(message); }
    private static IllegalStateException denied(String message) { return new IllegalStateException("Tall-world QA permit denied: " + message); }
    private record Permit(String phase) {}
}
