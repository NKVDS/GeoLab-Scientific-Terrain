package com.geolab.worldgen.height;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServerProperties;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;

/** Actual transformed level-data read/write, but never a live high ServerLevel. */
public final class TallWorldIdentityRuntimeProbe {
    public record Result(int assertions, Path evidenceDirectory) {}
    private int assertions;
    private final MinecraftServer host;

    private TallWorldIdentityRuntimeProbe(MinecraftServer host) { this.host = host; }

    public static Result run(MinecraftServer host) throws IOException {
        Path work = Path.of("").toAbsolutePath().normalize();
        if (!Boolean.getBoolean("geolab.tallRegistryProbe") || !work.getFileName().toString().equals("run-tall-registry-probe"))
            throw new IllegalStateException("Identity probe requires its isolated QA host");
        Path directory = Files.createTempDirectory(Files.createDirectories(work.resolve("qa-evidence")), "identity-roundtrip-");
        TallWorldIdentityRuntimeProbe probe = new TallWorldIdentityRuntimeProbe(host);
        probe.verify(directory);
        return new Result(probe.assertions, directory);
    }

    private void verify(Path directory) throws IOException {
        CompoundTag ordinaryTag = host.getWorldData().createTag(null);
        check(!ordinaryTag.contains(TallWorldIdentityNbt.KEY), "Ordinary host must not acquire scientific identity");
        PrimaryLevelData ordinary = parse(ordinaryTag);
        TallWorldIdentityAccess ordinaryAccess = (TallWorldIdentityAccess) ordinary;
        check(ordinaryAccess.geolab$readFromSave(), "Actual parse marks a loaded object");
        check(ordinaryAccess.geolab$tallIdentity().isEmpty(), "Missing marker remains legacy/ordinary");
        check(!ordinary.createTag(null).contains(TallWorldIdentityNbt.KEY), "Ordinary resave stays unmarked");
        expectRejected(() -> ordinaryAccess.geolab$identifyNewScientificWorld(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, TallWorldCapabilities.contractOnly()), "Old save cannot be stamped");

        PrimaryLevelData fresh = new PrimaryLevelData(host.getWorldData().getLevelSettings(),
                PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable());
        TallWorldIdentityAccess freshAccess = (TallWorldIdentityAccess) fresh;
        check(!freshAccess.geolab$readFromSave(), "Fresh object is not confused with a reloaded save");
        expectRejected(() -> freshAccess.geolab$identifyNewScientificWorld(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, TallWorldCapabilities.contractOnly()), "Incomplete adapter cannot stamp a new world");
        expectRejected(() -> freshAccess.geolab$identifyNewScientificWorld(
                "minecraft:normal", TallWorldCapabilities.contractOnly()), "Ordinary preset cannot stamp a new world");
        check(freshAccess.geolab$tallIdentity().isEmpty(), "Refused creation leaves no partial marker");

        // This is deliberately a synthetic saved identity fixture, NOT authorization to create a world.
        CompoundTag scientificTag = ordinaryTag.copy();
        TallWorldIdentityNbt.write(scientificTag, TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()));
        PrimaryLevelData scientific = parse(scientificTag);
        check(((TallWorldIdentityAccess) scientific).geolab$tallIdentity().orElseThrow()
                .matches(TallWorldSpec.scientificBareRock()), "Actual parse restores exact recipe metadata");
        CompoundTag root = new CompoundTag();
        root.put("Data", scientific.createTag(null));
        Path file = directory.resolve("level.dat");
        NbtIo.writeCompressed(root, file);
        CompoundTag reopened = NbtIo.readCompressed(file, NbtAccounter.create(1L << 20)).getCompound("Data").orElseThrow();
        PrimaryLevelData loaded = parse(reopened);
        check(((TallWorldIdentityAccess) loaded).geolab$tallIdentity().equals(
                ((TallWorldIdentityAccess) scientific).geolab$tallIdentity()), "File close/reopen preserves exact identity");
        check(loaded.createTag(null).getCompound(TallWorldIdentityNbt.KEY).orElseThrow()
                .equals(scientificTag.getCompound(TallWorldIdentityNbt.KEY).orElseThrow()), "Resave preserves metadata fields");
        expectRejected(() -> ((TallWorldIdentityAccess) loaded).geolab$identifyNewScientificWorld(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, TallWorldCapabilities.contractOnly()), "Saved identity cannot be overwritten");

        corrupt(scientificTag, t -> t.putInt("format_version", 99));
        corrupt(scientificTag, t -> t.putString("preset", "minecraft:normal"));
        corrupt(scientificTag, t -> t.putString("recipe_fingerprint", "wrong"));
        corrupt(scientificTag, t -> t.putInt("min_y", -64));
        corrupt(scientificTag, t -> t.putInt("height", 384));
        corrupt(scientificTag, t -> t.remove("height"));
        corrupt(scientificTag, t -> t.putByte("format_version", (byte) 1));
        CompoundTag wrongType = scientificTag.copy();
        wrongType.putString(TallWorldIdentityNbt.KEY, "not a compound");
        expectRejected(() -> parse(wrongType), "Malformed marker is not treated as absent");

        var running = host.registryAccess().lookupOrThrow(Registries.LEVEL_STEM);
        TallWorldRuntimeGate.requireConsistentIdentity(running, ordinary);
        check(true, "Ordinary dimensions with ordinary data remain accepted by identity check");
        expectRejected(() -> TallWorldRuntimeGate.requireConsistentIdentity(running, loaded), "Scientific identity cannot load ordinary dimensions");
        var preset = host.registryAccess().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(
                ResourceKey.create(Registries.WORLD_PRESET, Identifier.parse(TallWorldSpec.SCIENTIFIC_REGION_PRESET)));
        LevelStem tall = preset.value().createWorldDimensions().get(LevelStem.OVERWORLD).orElseThrow();
        Registry<LevelStem> tallDimensions = dimensions(tall);
        expectRejected(() -> TallWorldRuntimeGate.requireConsistentIdentity(tallDimensions, ordinary), "Tall tuple is not creation provenance");
        TallWorldRuntimeGate.requireConsistentIdentity(tallDimensions, loaded);
        check(true, "Saved recipe and exact effective dimensions agree");
        // The resource ID and height tuple alone must not allow a data pack to
        // turn on the native aquifer's lossy packed-Y center cache.
        NoiseBasedChunkGenerator tallGenerator = (NoiseBasedChunkGenerator) tall.generator();
        NoiseGeneratorSettings originalNoise = tallGenerator.generatorSettings().value();
        TallWorldRuntimeGate.requireSupportedGenerationAlgorithms(originalNoise);
        check(!originalNoise.aquifersEnabled(), "Canonical scientific recipe excludes unadapted aquifers");
        NoiseGeneratorSettings aquiferNoise = new NoiseGeneratorSettings(
                originalNoise.noiseSettings(), originalNoise.defaultBlock(), originalNoise.defaultFluid(),
                originalNoise.noiseRouter(), originalNoise.surfaceRule(), originalNoise.spawnTarget(),
                originalNoise.seaLevel(), originalNoise.disableMobGeneration(), true,
                originalNoise.oreVeinsEnabled(), originalNoise.useLegacyRandomSource());
        MappedRegistry<NoiseGeneratorSettings> replacedNoise = new MappedRegistry<>(Registries.NOISE_SETTINGS, Lifecycle.stable());
        ResourceKey<NoiseGeneratorSettings> canonicalNoiseKey = ResourceKey.create(Registries.NOISE_SETTINGS,
                Identifier.parse("geolab:scientific_tall_bare_rock"));
        Registry.register(replacedNoise, canonicalNoiseKey, aquiferNoise);
        var replacementHolder = replacedNoise.freeze().getOrThrow(canonicalNoiseKey);
        LevelStem unsafeTall = new LevelStem(tall.type(), new NoiseBasedChunkGenerator(
                tallGenerator.getBiomeSource(), replacementHolder));
        expectRejected(() -> TallWorldRuntimeGate.requireConsistentIdentity(dimensions(unsafeTall), loaded),
                "Canonical ID with re-enabled native aquifer must fail before level construction");
        TallWorldRuntimeGate.requireNoUnadmittedTallWorld(tallDimensions);
        check(true, "Canonical effective overworld has an H1b evidence report");
        expectRejected(() -> TallWorldRuntimeGate.requireConsistentIdentity(
                dimensions(new LevelStem(Holder.direct(tall.type().value()), tall.generator())), loaded), "Same-value anonymous type is not the saved recipe");

        for (String selected : new String[] {"minecraft:normal", TallWorldSpec.SCIENTIFIC_REGION_PRESET, "GEOLAB:SCIENTIFIC_REGION_TERRAIN"}) {
            Properties properties = new Properties();
            properties.setProperty("level-type", selected);
            DedicatedServerProperties settings = new DedicatedServerProperties(properties);
            check(((DedicatedWorldSelection) settings).geolab$selectedPreset().equals(selected.toLowerCase(java.util.Locale.ROOT)),
                    "Dedicated selection records explicit input, including the same normalization as vanilla");
        }
    }

    private PrimaryLevelData parse(CompoundTag tag) {
        return PrimaryLevelData.parse(new Dynamic<>(NbtOps.INSTANCE, tag), host.getWorldData().getLevelSettings(),
                PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable());
    }

    private static Registry<LevelStem> dimensions(LevelStem stem) {
        MappedRegistry<LevelStem> result = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        Registry.register(result, LevelStem.OVERWORLD, stem);
        return result.freeze();
    }

    private void corrupt(CompoundTag valid, Consumer<CompoundTag> mutation) {
        CompoundTag changed = valid.copy();
        mutation.accept(changed.getCompound(TallWorldIdentityNbt.KEY).orElseThrow());
        expectRejected(() -> parse(changed), "Invalid metadata must fail the actual level-data parser");
    }

    private void expectRejected(Runnable action, String message) {
        try { action.run(); } catch (IllegalStateException | IllegalArgumentException expected) { assertions++; return; }
        throw new IllegalStateException(message);
    }

    private void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
        assertions++;
    }
}
