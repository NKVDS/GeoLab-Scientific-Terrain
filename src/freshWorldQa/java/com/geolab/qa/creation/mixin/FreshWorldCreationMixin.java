package com.geolab.qa.creation.mixin;

import com.geolab.GeoLab;
import com.geolab.qa.creation.FreshWorldQaMod;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.height.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Main;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.dedicated.DedicatedServerSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.LevelDataAndDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe after the product hook, then exit before Main saves data or starts a server. */
@Mixin(value = Main.class, priority = 900)
abstract class FreshWorldCreationMixin {
    @Inject(method = "createNewWorldData", at = @At("RETURN"), order = 1100)
    private static void geolabqa$observe(DedicatedServerSettings settings, WorldLoader.DataLoadContext context,
            Registry<LevelStem> dimensions, boolean demo, boolean bonus,
            CallbackInfoReturnable<WorldLoader.DataLoadOutput<LevelDataAndDimensions.WorldDataAndGenSettings>> callback) {
        try {
            FreshWorldQaMod.requireIsolatedLaunch();
            Path artifact = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!Files.isRegularFile(artifact) || !artifact.toString().endsWith(".jar"))
                throw new IllegalStateException("Fresh-world probe must load the packaged product");
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(artifact)));
            if (!hash.equals(System.getProperty("geolab.freshWorldProductSha256")))
                throw new IllegalStateException("Fresh-world probe loaded a stale product JAR");
            var output = callback.getReturnValue();
            var data = output.cookie().data();
            var identity = (TallWorldIdentityAccess) data;
            if (identity.geolab$readFromSave()) throw new IllegalStateException("Probe loaded existing world data");
            identity.geolab$tallIdentity().orElseThrow(() -> new IllegalStateException(
                    "Product did not identify fresh scientific data; selected="
                            + ((DedicatedWorldSelection) settings.getProperties()).geolab$selectedPreset()))
                    .requireMatches(TallWorldSpec.scientificBareRock());
            var lifecycle = ((ScientificPlanningAccess) data).geolab$scientificPlanningLifecycle()
                    .orElseThrow(() -> new IllegalStateException("Product did not attach fresh scientific planning"));
            if (!lifecycle.usable()) throw new IllegalStateException("Real creation data has no approved planning");
            var overworld = output.finalDimensions().lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
            String profile = ScientificChunkMapRuntimeBinder.profileFor((NoiseBasedChunkGenerator) overworld.generator());
            var options = ScientificGenerationOptions.fromProfile(profile);
            long seed = ScientificPlanningBootstrap.requireSeed(output.cookie().genSettings());
            if (!options.isRegionalAlpineMaterials() || seed != 73 || demo)
                throw new IllegalStateException("Probe did not select the exact material model and seed: model="
                        + options.modelId() + " seed=" + seed + " demo=" + demo);
            if (!profile.equals(Files.readString(Path.of("expected-profile.txt")).trim()))
                throw new IllegalStateException("Actual creation profile differs from the staged menu defaults");
            GeoLab.LOGGER.info("GEOLAB_FRESH_WORLD_CREATION_OK sha256={} seed={} model={} state={} recipe={} approval={} scope=actual_Main_createNewWorldData_return chunks_generated=false graphical_client=false",
                    hash, seed, options.modelId(), lifecycle.state(), lifecycle.recipeFingerprint(), lifecycle.approvalFingerprint());
            System.exit(0);
        } catch (Throwable failure) {
            GeoLab.LOGGER.error("GEOLAB_FRESH_WORLD_CREATION_FAILED", failure);
            System.exit(1);
        }
    }
}
