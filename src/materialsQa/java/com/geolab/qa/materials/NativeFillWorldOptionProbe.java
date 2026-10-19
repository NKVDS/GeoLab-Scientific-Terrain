package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Noises;

/** Registered engine codecs and noise-holder mapping, not actual world save/reopen or NOISE execution. */
public final class NativeFillWorldOptionProbe {
    private static final String FIELD = "experimental_native_fill";
    private static int checks;

    private NativeFillWorldOptionProbe() {}

    public static void verify() {
        checks = 0;
        var lookup = VanillaRegistries.createLookup();
        var ops = lookup.createSerializationContext(JsonOps.INSTANCE);
        var noises = lookup.lookupOrThrow(Registries.NOISE);
        var originalNoise = new DensityFunction.NoiseHolder(noises.getOrThrow(Noises.TEMPERATURE));
        var replacementNoise = new DensityFunction.NoiseHolder(noises.getOrThrow(Noises.VEGETATION));
        var options = ScientificGenerationOptions.defaultOptions();
        String profile = options.profile();
        String profileFingerprint = options.fingerprint();

        var legacy = new HornPeakDensityFunction(profile, 300, 600, 3600, 4, .85, Optional.of(originalNoise), 4);
        check(legacy.nativeFill().isEmpty(), "Old eight-argument constructor did not retain absent override");
        var legacyJson = HornPeakDensityFunction.MAP_CODEC.codec().encodeStart(ops, legacy).getOrThrow().getAsJsonObject();
        check(!legacyJson.has(FIELD), "Absent legacy override was serialized as an explicit choice");
        var legacyRestored = HornPeakDensityFunction.MAP_CODEC.codec().parse(ops, legacyJson).getOrThrow();
        sameConfiguration(legacy, legacyRestored);
        check(legacyRestored.nativeFill().isEmpty(), "Old field-missing payload did not default to empty");

        for (var option : List.of(Optional.<Boolean>empty(), Optional.of(true), Optional.of(false))) {
            var source = new HornPeakDensityFunction(profile, 300, 600, 3600, 4, .85,
                    Optional.of(originalNoise), 4, option);
            check(source.nativeFill().equals(option), "Constructor lost native-fill tri-state");

            var encoded = HornPeakDensityFunction.MAP_CODEC.codec().encodeStart(ops, source).getOrThrow().getAsJsonObject();
            encodedChoice(encoded, option);
            var restored = HornPeakDensityFunction.MAP_CODEC.codec().parse(ops, encoded).getOrThrow();
            sameConfiguration(source, restored);
            check(restored.nativeFill().equals(option), "MAP_CODEC changed native-fill choice");
            if (option.isEmpty()) check(encoded.equals(legacyJson), "New absent override changed old encoded density fields");

            var dispatchedJson = DensityFunctions.DIRECT_CODEC.encodeStart(ops, source).getOrThrow().getAsJsonObject();
            check(dispatchedJson.get("type").getAsString().equals("geolab:horn_peak_height"), "Engine dispatch selected another density codec");
            encodedChoice(dispatchedJson, option);
            var dispatched = DensityFunctions.DIRECT_CODEC.parse(ops, dispatchedJson).getOrThrow();
            check(dispatched instanceof HornPeakDensityFunction, "Registered engine codec restored another density type");
            var engineRestored = (HornPeakDensityFunction) dispatched;
            sameConfiguration(source, engineRestored);
            check(engineRestored.nativeFill().equals(option), "Registered engine codec lost tri-state");

            var mapped = source.mapChildren(new DensityFunction.Visitor() {
                @Override public DensityFunction apply(DensityFunction input) { return input; }
                @Override public DensityFunction.NoiseHolder visitNoise(DensityFunction.NoiseHolder noise) {
                    check(noise == originalNoise, "Mapping did not visit original noise holder");
                    return replacementNoise;
                }
            });
            check(mapped instanceof HornPeakDensityFunction && mapped != source, "Noise replacement did not rebuild Horn density");
            var mappedHorn = (HornPeakDensityFunction) mapped;
            check(mappedHorn.regionalSeed().orElseThrow() == replacementNoise, "Mapped density retained the old noise holder");
            check(mappedHorn.nativeFill().equals(option), "mapChildren dropped native-fill choice");
            sameParameters(source, mappedHorn);
            var mappedJson = HornPeakDensityFunction.MAP_CODEC.codec().encodeStart(ops, mappedHorn).getOrThrow().getAsJsonObject();
            encodedChoice(mappedJson, option);
            var mappedRestored = HornPeakDensityFunction.MAP_CODEC.codec().parse(ops, mappedJson).getOrThrow();
            sameConfiguration(mappedHorn, mappedRestored);
            check(mappedRestored.nativeFill().equals(option), "Mapped codec restoration dropped native-fill choice");

            for (var density : List.of(source, restored, engineRestored, mappedHorn, mappedRestored)) {
                check(density.profile().equals(profile), "Native-fill choice changed saved world profile");
                check(ScientificGenerationOptions.fromProfile(density.profile()).fingerprint().equals(profileFingerprint),
                        "Native-fill choice changed generation-profile fingerprint");
            }
            var missing = dispatchedJson.deepCopy();
            missing.remove(FIELD);
            var absent = (HornPeakDensityFunction) DensityFunctions.DIRECT_CODEC.parse(ops, missing).getOrThrow();
            check(absent.nativeFill().isEmpty(), "Engine field-missing payload did not preserve old default");
            sameConfiguration(legacy, absent);
        }
        GeoLab.LOGGER.info("NATIVE_FILL_WORLD_OPTION_OK checks={} tri_state_codec=true legacy_missing_empty=true noise_holder_mapping=true profile_fingerprint_unchanged=true registered_engine_codec=true actual_world_save=false", checks);
    }

    private static void encodedChoice(JsonObject json, Optional<Boolean> option) {
        check(json.has(FIELD) == option.isPresent(), "Optional-field presence differs from choice");
        if (option.isPresent()) {
            check(json.get(FIELD).isJsonPrimitive() && json.getAsJsonPrimitive(FIELD).isBoolean(), "Native-fill option is not a JSON boolean");
            check(json.get(FIELD).getAsBoolean() == option.orElseThrow(), "Explicit false/true was not preserved");
        }
    }

    private static void sameConfiguration(HornPeakDensityFunction expected, HornPeakDensityFunction actual) {
        sameParameters(expected, actual);
        check(actual.regionalSeed().equals(expected.regionalSeed()), "Codec changed regional noise holder");
    }

    private static void sameParameters(HornPeakDensityFunction expected, HornPeakDensityFunction actual) {
        check(actual.profile().equals(expected.profile()) && actual.generationRevision() == expected.generationRevision()
                && actual.cellSize() == expected.cellSize() && actual.baseHeight() == expected.baseHeight()
                && actual.peakHeight() == expected.peakHeight() && actual.cirqueCount() == expected.cirqueCount()
                && Double.compare(actual.variation(), expected.variation()) == 0, "Native-fill option changed other density fields");
    }

    private static void check(boolean condition, String why) {
        checks++;
        if (!condition) throw new AssertionError(why);
    }
}
