package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldIdentityNbt;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.ScientificPlanningLifecycleNbt;
import com.geolab.worldgen.v5.V5S1Checks;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1WorldAccess;
import com.geolab.worldgen.v5.V5S1WorldNbt;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pinned 26.2 PrimaryLevelData.parse/createTag: identity survives the real level-data codec. */
@Mixin(PrimaryLevelData.class)
abstract class PrimaryLevelDataTallIdentityMixin implements TallWorldIdentityAccess, ScientificPlanningAccess, V5S1WorldAccess {
    @Unique private TallWorldWorldMetadata geolab$identity;
    @Unique private ScientificPlanningLifecycle geolab$planning;
    @Unique private boolean geolab$loaded;
    @Unique private boolean geolab$saveStarted;
    @Unique private V5S1Scene geolab$v5Scene;
    @Unique private String geolab$v5GenerationIdentity;

    @Override public Optional<V5S1Scene> geolab$v5Scene() { return Optional.ofNullable(geolab$v5Scene); }

    @Override public Optional<String> geolab$v5GenerationIdentity() {
        return Optional.ofNullable(geolab$v5GenerationIdentity);
    }

    @Override public void geolab$attachFreshV5Scene(V5S1Scene scene, String generationIdentity) {
        V5S1Checks.requireC1(Objects.requireNonNull(scene, "scene"));
        V5S1WorldNbt.requireGenerationIdentity(generationIdentity);
        if (geolab$identity == null || geolab$loaded || geolab$saveStarted || geolab$v5Scene != null
                || geolab$planning != null)
            throw new IllegalStateException("V5 scene requires a fresh, identified, unplanned world");
        geolab$v5Scene = scene;
        geolab$v5GenerationIdentity = generationIdentity;
    }

    @Override public Optional<TallWorldWorldMetadata> geolab$tallIdentity() {
        return Optional.ofNullable(geolab$identity);
    }

    @Override public boolean geolab$readFromSave() { return geolab$loaded; }

    @Override public Optional<ScientificPlanningLifecycle> geolab$scientificPlanningLifecycle() {
        return Optional.ofNullable(geolab$planning);
    }

    @Override public void geolab$setScientificPlanningLifecycle(ScientificPlanningLifecycle lifecycle) {
        Objects.requireNonNull(lifecycle, "lifecycle");
        if (geolab$identity == null)
            throw new IllegalStateException("Scientific planning requires an existing tall-world identity");
        if (geolab$loaded)
            throw new IllegalStateException("Scientific planning cannot be changed on a loaded world");
        if (geolab$saveStarted)
            throw new IllegalStateException("Scientific planning cannot be changed after the first save");
        if (geolab$planning != null)
            throw new IllegalStateException("Scientific planning lifecycle is immutable once set");
        if (geolab$v5Scene != null)
            throw new IllegalStateException("V4 planning cannot be attached to a V5 world");
        ScientificPlanningLifecycleNbt.requirePlanningRecipeDiffers(geolab$identity, lifecycle);
        geolab$planning = lifecycle;
    }

    @Override public void geolab$approveScientificPlanning(String recipeFingerprint, String approvalFingerprint) {
        Objects.requireNonNull(recipeFingerprint, "recipeFingerprint");
        Objects.requireNonNull(approvalFingerprint, "approvalFingerprint");
        if (geolab$identity == null)
            throw new IllegalStateException("Scientific planning approval requires an existing tall-world identity");
        if (geolab$loaded)
            throw new IllegalStateException("Scientific planning cannot be approved on a loaded world");
        if (geolab$saveStarted)
            throw new IllegalStateException("Scientific planning cannot be approved after the first save");
        if (geolab$planning == null || geolab$planning.state() != ScientificPlanningLifecycle.State.PLANNING)
            throw new IllegalStateException("Scientific planning approval requires a PLANNING marker");
        if (!geolab$planning.matchesRecipe(recipeFingerprint))
            throw new IllegalStateException("Scientific planning approval changes the frozen recipe");
        if (approvalFingerprint.isBlank() || approvalFingerprint.startsWith("pending/"))
            throw new IllegalArgumentException("Scientific planning approval requires a concrete approval fingerprint");
        geolab$planning = ScientificPlanningLifecycle.approved(recipeFingerprint, approvalFingerprint);
    }
    @Override public void geolab$identifyNewScientificWorld(String selectedPreset, TallWorldCapabilities capabilities) {
        if (geolab$identity != null) throw new IllegalStateException("Scientific world identity is immutable");
        TallWorldSpec spec = TallWorldAdmission.requireCommit(selectedPreset,
                TallWorldSpec.scientificBareRock(), capabilities, geolab$loaded);
        geolab$identity = TallWorldWorldMetadata.from(spec);
    }

    @Inject(method = "parse", at = @At("RETURN"))
    private static <T> void geolab$restoreScientificIdentity(Dynamic<T> input, LevelSettings settings,
            PrimaryLevelData.SpecialWorldProperty special, Lifecycle lifecycle,
            CallbackInfoReturnable<PrimaryLevelData> callback) {
        PrimaryLevelDataTallIdentityMixin data = (PrimaryLevelDataTallIdentityMixin) (Object) callback.getReturnValue();
        data.geolab$loaded = true;
        if (!(input.convert(NbtOps.INSTANCE).getValue() instanceof CompoundTag tag))
            throw new IllegalStateException("Level data is not a compound");
        // Missing is legacy/ordinary; present-but-invalid is fatal, never treated as absent.
        data.geolab$identity = TallWorldIdentityNbt.read(tag).orElse(null);
        data.geolab$planning = ScientificPlanningLifecycleNbt.read(tag, data.geolab$identity).orElse(null);
        data.geolab$v5Scene = V5S1WorldNbt.read(tag).orElse(null);
        var generation = V5S1WorldNbt.readGenerationIdentity(tag);
        // Legacy finite fixtures predate the mode stamp; playable never inherits it.
        data.geolab$v5GenerationIdentity = data.geolab$v5Scene == null ? null
                : generation.orElse(com.geolab.worldgen.v5.V5S1ChunkGenerator.GENERATION_IDENTITY);
        if (data.geolab$v5Scene != null && (data.geolab$identity == null || data.geolab$planning != null))
            throw new IllegalStateException("V5 identity requires its tall envelope and forbids V4 planning");
    }

    @Inject(method = "createTag", at = @At("RETURN"))
    private void geolab$saveScientificIdentity(UUID singlePlayer, CallbackInfoReturnable<CompoundTag> callback) {
        geolab$saveStarted = true;
        if (geolab$identity != null) TallWorldIdentityNbt.write(callback.getReturnValue(), geolab$identity);
        if (geolab$planning != null)
            ScientificPlanningLifecycleNbt.write(callback.getReturnValue(), geolab$identity, geolab$planning);
        if (geolab$v5Scene != null) {
            V5S1WorldNbt.write(callback.getReturnValue(), geolab$v5Scene);
            callback.getReturnValue().putString(V5S1WorldNbt.GENERATION_KEY,
                    V5S1WorldNbt.requireGenerationIdentity(geolab$v5GenerationIdentity));
        }
    }
}
