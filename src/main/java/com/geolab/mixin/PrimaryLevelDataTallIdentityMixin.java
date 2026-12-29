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
import com.geolab.worldgen.v5.S2WorldAccess;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.V5S1Archive;
import com.geolab.worldgen.v5.V5S1Scene;
import com.geolab.worldgen.v5.V5S1WorldAccess;
import com.geolab.worldgen.v5.V5S1WorldNbt;
import com.geolab.worldgen.v5.V5S1PlayableContinuation;
import com.geolab.worldgen.v6.core.V6WorldAccess;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.core.V6WorldNbt;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import java.util.OptionalLong;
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
abstract class PrimaryLevelDataTallIdentityMixin implements TallWorldIdentityAccess, ScientificPlanningAccess, V5S1WorldAccess, S2WorldAccess, V6WorldAccess {
    @Unique private TallWorldWorldMetadata geolab$identity;
    @Unique private ScientificPlanningLifecycle geolab$planning;
    @Unique private boolean geolab$loaded;
    @Unique private boolean geolab$saveStarted;
    @Unique private V5S1Scene geolab$v5Scene;
    @Unique private String geolab$v5GenerationIdentity;
    @Unique private V5S1Archive.Prepared geolab$v5Archive;
    @Unique private S2WorldNbt.Identity geolab$s2Identity;
    @Unique private V6WorldIdentity geolab$v6Identity;

    @Override public Optional<V5S1Scene> geolab$v5Scene() { return Optional.ofNullable(geolab$v5Scene); }

    @Override public Optional<String> geolab$v5GenerationIdentity() {
        return Optional.ofNullable(geolab$v5GenerationIdentity);
    }

    @Override public OptionalLong geolab$s2Seed() {
        return geolab$s2Identity == null ? OptionalLong.empty() : OptionalLong.of(geolab$s2Identity.seed());
    }

    @Override public Optional<String> geolab$s2Model() {
        return geolab$s2Identity == null ? Optional.empty() : Optional.of(geolab$s2Identity.model());
    }

    @Override public Optional<String> geolab$s2GenerationIdentity() {
        return geolab$s2Identity == null ? Optional.empty() : Optional.of(geolab$s2Identity.generationIdentity());
    }

    @Override public Optional<S2WorldNbt.Identity> geolab$s2Identity() {
        return Optional.ofNullable(geolab$s2Identity);
    }

    @Override public Optional<V6WorldIdentity> geolab$v6Identity() {
        return Optional.ofNullable(geolab$v6Identity);
    }

    @Override public void geolab$commitFreshV6WorldIdentity(V6WorldIdentity v6Identity,
                                                          TallWorldCapabilities capabilities) {
        Objects.requireNonNull(v6Identity, "v6Identity");
        if (geolab$identity != null || geolab$loaded || geolab$saveStarted || geolab$v5Scene != null
                || geolab$v5GenerationIdentity != null || geolab$v5Archive != null
                || geolab$s2Identity != null || geolab$v6Identity != null || geolab$planning != null)
            throw new IllegalStateException("V6 creation requires a fresh, unsaved, unidentified, unplanned world");
        V6WorldNbt.validateC1ClimateRules(v6Identity);
        var spec = TallWorldAdmission.requireCommit(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET,
                TallWorldSpec.forPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET), capabilities, geolab$loaded);
        var identity = TallWorldWorldMetadata.from(spec);
        PlanningCancellation.checkpoint();
        geolab$identity = identity;
        geolab$v6Identity = v6Identity;
    }

    @Override public void geolab$commitFreshS2World(long seed, String model, String generationIdentity,
                                                  TallWorldCapabilities capabilities) {
        String canonicalGeneration = S2WorldNbt.requireGenerationIdentity(
                Objects.requireNonNull(generationIdentity, "generationIdentity"),
                Objects.requireNonNull(model, "model"));
        geolab$commitFreshS2WorldIdentity(S2WorldNbt.prepare(seed, model, canonicalGeneration), capabilities);
    }

    @Override public void geolab$commitFreshS2WorldIdentity(S2WorldNbt.Identity s2Identity,
                                                          TallWorldCapabilities capabilities) {
        Objects.requireNonNull(s2Identity, "s2Identity");
        if (geolab$identity != null || geolab$loaded || geolab$saveStarted || geolab$v5Scene != null
                || geolab$v5GenerationIdentity != null || geolab$v5Archive != null
                || geolab$s2Identity != null || geolab$v6Identity != null || geolab$planning != null)
            throw new IllegalStateException("S2 creation requires a fresh, unsaved, unidentified, unplanned world");
        S2WorldNbt.requireGenerationIdentity(s2Identity.generationIdentity(), s2Identity.model());
        var spec = TallWorldAdmission.requireCommit(TallWorldSpec.S2_SEEDED_ALPINE_PRESET,
                TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET), capabilities, geolab$loaded);
        var identity = TallWorldWorldMetadata.from(spec);
        PlanningCancellation.checkpoint();
        geolab$identity = identity;
        geolab$s2Identity = s2Identity;
    }

    @Override public void geolab$commitFreshV5World(V5S1Scene scene, String generationIdentity,
                                                  TallWorldCapabilities capabilities) {
        if (geolab$identity != null || geolab$loaded || geolab$saveStarted || geolab$v5Scene != null
                || geolab$v5GenerationIdentity != null || geolab$v5Archive != null
                || geolab$s2Identity != null || geolab$v6Identity != null || geolab$planning != null)
            throw new IllegalStateException("V5 creation requires a fresh, unsaved, unidentified, unplanned world");
        var archive = V5S1WorldNbt.prepare(Objects.requireNonNull(scene, "scene"));
        String generation = V5S1WorldNbt.requireGenerationIdentity(generationIdentity);
        String model = scene.history().context().parentId();
        if (!generation.equals("finite/" + model)
                && !generation.equals("playable/" + model + "/" + V5S1PlayableContinuation.MODEL_VERSION))
            throw new IllegalStateException("V5 generation mode/version differs from its prepared scene");
        var spec = TallWorldAdmission.requireCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                TallWorldSpec.scientificBareRock(), capabilities, geolab$loaded);
        var identity = TallWorldWorldMetadata.from(spec);
        PlanningCancellation.checkpoint();
        // The creation owner calls this on the commit thread before ServerLevel exists.
        // No validation, solving, allocation or cancellation callbacks follow the first write.
        geolab$identity = identity;
        geolab$v5Scene = scene;
        geolab$v5GenerationIdentity = generation;
        geolab$v5Archive = archive;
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
        if (geolab$v5Scene != null || geolab$s2Identity != null || geolab$v6Identity != null)
            throw new IllegalStateException("V4 planning cannot be attached to a V5/S2/V6 world");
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
        if (geolab$saveStarted) throw new IllegalStateException("Scientific world identity cannot be set after the first save");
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
        if (tag.contains(V5S1WorldNbt.KEY) && (data.geolab$identity == null || data.geolab$planning != null))
            throw new IllegalStateException("V5 identity requires its tall envelope and forbids V4 planning");
        data.geolab$v5Scene = V5S1WorldNbt.read(tag).orElse(null);
        var generation = V5S1WorldNbt.readGenerationIdentity(tag);
        // Legacy finite fixtures predate the mode stamp; playable never inherits it.
        data.geolab$v5GenerationIdentity = data.geolab$v5Scene == null ? null
                : generation.orElse(com.geolab.worldgen.v5.V5S1ChunkGenerator.GENERATION_IDENTITY);
        if (data.geolab$v5Scene != null && (data.geolab$identity == null || data.geolab$planning != null))
            throw new IllegalStateException("V5 identity requires its tall envelope and forbids V4 planning");
        if (data.geolab$v5Scene != null)
            data.geolab$v5Archive = V5S1WorldNbt.prepare(data.geolab$v5Scene);
        if (tag.contains(S2WorldNbt.KEY)
                && (data.geolab$identity == null || data.geolab$planning != null || data.geolab$v5Scene != null))
            throw new IllegalStateException("S2 identity requires its tall envelope and forbids V4 planning or V5S1 identity");
        data.geolab$s2Identity = S2WorldNbt.read(tag).orElse(null);
        if (data.geolab$s2Identity != null
                && (data.geolab$identity == null || data.geolab$planning != null || data.geolab$v5Scene != null))
            throw new IllegalStateException("S2 identity requires its tall envelope and forbids V4 planning or V5S1 identity");
        if (tag.contains(V6WorldNbt.KEY)
                && (data.geolab$identity == null || data.geolab$planning != null
                    || data.geolab$v5Scene != null || data.geolab$s2Identity != null))
            throw new IllegalStateException("V6 identity requires its tall envelope and forbids V4/V5/S2 identities");
        data.geolab$v6Identity = V6WorldNbt.read(tag).orElse(null);
        if (data.geolab$v6Identity != null
                && (data.geolab$identity == null || data.geolab$planning != null
                    || data.geolab$v5Scene != null || data.geolab$s2Identity != null))
            throw new IllegalStateException("V6 identity requires its tall envelope and forbids V4/V5/S2 identities");
    }

    @Inject(method = "createTag", at = @At("RETURN"))
    private void geolab$saveScientificIdentity(UUID singlePlayer, CallbackInfoReturnable<CompoundTag> callback) {
        geolab$saveStarted = true;
        if (geolab$identity != null) TallWorldIdentityNbt.write(callback.getReturnValue(), geolab$identity);
        if (geolab$planning != null)
            ScientificPlanningLifecycleNbt.write(callback.getReturnValue(), geolab$identity, geolab$planning);
        if (geolab$v5Scene != null) {
            if (geolab$v5Archive == null) throw new IllegalStateException("V5 world lacks its prepared save recipe");
            V5S1WorldNbt.writePrepared(callback.getReturnValue(), geolab$v5Archive);
            callback.getReturnValue().putString(V5S1WorldNbt.GENERATION_KEY,
                    V5S1WorldNbt.requireGenerationIdentity(geolab$v5GenerationIdentity));
        }
        if (geolab$s2Identity != null) {
            S2WorldNbt.write(callback.getReturnValue(), geolab$s2Identity);
        }
        if (geolab$v6Identity != null) {
            V6WorldNbt.write(callback.getReturnValue(), geolab$v6Identity);
        }
    }
}
