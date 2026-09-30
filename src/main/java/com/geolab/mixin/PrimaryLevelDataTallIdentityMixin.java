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
abstract class PrimaryLevelDataTallIdentityMixin implements TallWorldIdentityAccess, ScientificPlanningAccess {
    @Unique private TallWorldWorldMetadata geolab$identity;
    @Unique private ScientificPlanningLifecycle geolab$planning;
    @Unique private boolean geolab$loaded;
    @Unique private boolean geolab$saveStarted;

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
    }

    @Inject(method = "createTag", at = @At("RETURN"))
    private void geolab$saveScientificIdentity(UUID singlePlayer, CallbackInfoReturnable<CompoundTag> callback) {
        geolab$saveStarted = true;
        if (geolab$identity != null) TallWorldIdentityNbt.write(callback.getReturnValue(), geolab$identity);
        if (geolab$planning != null)
            ScientificPlanningLifecycleNbt.write(callback.getReturnValue(), geolab$identity, geolab$planning);
    }
}
