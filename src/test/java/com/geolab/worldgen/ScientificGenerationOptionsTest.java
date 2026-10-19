package com.geolab.worldgen;

import com.geolab.worldgen.contract.LayerAvailability;
import com.geolab.worldgen.contract.PlanningLayer;
import com.geolab.worldgen.contract.WorldScope;

import java.io.*;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Dependency-free contract checks for the generation-options value model. */
public final class ScientificGenerationOptionsTest {
    public static void main(String[] args) {
        planningActivationRetainsSavedProfiles();
        var defaults = ScientificGenerationOptions.defaultOptions();
        require(defaults.revision() == 4, "V4 must be the default revision");
        require(defaults.enabled().equals(EnumSet.allOf(ScientificGenerationOptions.Module.class)),
                "All current V4 modules must be enabled by default");
        require(ScientificGenerationOptions.decode(defaults.encode()).equals(defaults), "Default round trip");
        require(defaults.profile().equals("seeded-world/" + defaults.encode()), "Stable profile format");

        var custom = new ScientificGenerationOptions(3,
                Set.of(ScientificGenerationOptions.Module.REGIONAL, ScientificGenerationOptions.Module.LAKES));
        require(ScientificGenerationOptions.decode(custom.encode()).equals(custom), "Custom round trip");
        require(ScientificGenerationOptions.fromProfile(custom.profile()).equals(custom), "Profile round trip");
        require(custom.enabled(ScientificGenerationOptions.Module.LAKES), "Enabled module lookup");
        require(!custom.enabled(ScientificGenerationOptions.Module.FLUVIAL), "Disabled module lookup");
        require(custom.fingerprint().equals(ScientificGenerationOptions.decode(custom.encode()).fingerprint()),
                "Fingerprint must be stable");
        try {
            custom.enabled().clear();
            throw new AssertionError("Options set must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }

        reject("v2:REGIONAL");
        reject("v4:REGIONAL,");
        reject("v4:REGIONAL,REGIONAL");
        reject("v4:UNKNOWN");
        reject("v4:regional");
        var selected = new ScientificGenerationOptions.ModuleSelection("test:sharp_peak", Map.of("width", 41.0));
        var natural = ScientificGenerationOptions.natural(Map.of("geolab:mountain", selected,
                "test:moraine", ScientificGenerationOptions.ModuleSelection.defaults()), "1".repeat(64));
        require(natural.isNatural() && natural.revision() == 4, "Explicit natural identity");
        require(natural.enabled(ScientificGenerationOptions.Module.MOUNTAIN), "Legacy adapter maps namespace id");
        require(natural.moduleIds().contains("test:moraine"), "New modules do not expand a core enum");
        require(ScientificGenerationOptions.fromProfile(natural.profile()).equals(natural), "Natural profile round trip");
        require(natural.naturalSelections().get("geolab:mountain").parameters().get("width") == 41,
                "Private controls survive saved profile");
        reject(natural.encode() + "=");
        reject("natural:broken");
        require(!natural.fingerprint().equals(ScientificGenerationOptions.natural(natural.naturalSelections(),
                "2".repeat(64)).fingerprint()), "Definition versions isolate identities");
        var selections=Map.of("geolab:ancient_ice",ScientificGenerationOptions.ModuleSelection.defaults());
        var models=java.util.List.of(
                ScientificGenerationOptions.natural(selections,"3".repeat(64)),
                ScientificGenerationOptions.regionalAlpine(selections,"3".repeat(64)),
                ScientificGenerationOptions.regionalAlpineWater(selections,"3".repeat(64)),
                ScientificGenerationOptions.regionalAlpineLake(selections,"3".repeat(64)),
                ScientificGenerationOptions.regionalAlpineMaterials(selections,"3".repeat(64)));
        var savedIds=java.util.List.of("v4-natural-1m-v1","v4-regional-alpine-bare-rock-1m-v1",
                "v4-regional-alpine-bare-rock-1m-v2","v4-regional-alpine-bare-rock-1m-v3",
                "v4-regional-alpine-geological-materials-1m-experiment-v2");
        for(int i=0;i<models.size();i++){
            require(models.get(i).modelId().equals(savedIds.get(i)),"Existing profile identity changed");
            require(ScientificGenerationOptions.fromProfile(models.get(i).profile()).equals(models.get(i)),
                    "Profile selection must survive save/reopen decoding");
            if (i > 0) models.get(i).requireFreshWorldCreation();
        }
        defaults.requireFreshWorldCreation();
        custom.requireFreshWorldCreation();
        try {
            models.getFirst().requireFreshWorldCreation();
            throw new AssertionError("Diagnostic natural model admitted to fresh-world creation");
        } catch (IllegalStateException expected) {
            require(expected.getMessage().contains("diagnostics-only"), "Diagnostic rejection retained");
        }
        System.out.println("FRESH_WORLD_PROFILE_ADMISSION_OK regionalModels=4 legacyModels=2 diagnosticDenied=true");
        var v2=models.getLast();
        try {
            ScientificGenerationOptions.decode(originalExperimentProfile(v2.encode()));
            throw new AssertionError("Original experiment silently migrated");
        } catch(IllegalArgumentException expected) {
            require(expected.getMessage().contains("original build"),"Original experiment rejection needs its recovery reason");
        }
        System.out.println("GENERATION_PROFILE_COMPATIBILITY_OK namespacedModels=5 legacy_unchanged=true");
        try {
            ScientificGenerationOptions.fromProfile("other/v4:REGIONAL");
            throw new AssertionError("Invalid profile prefix was accepted");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void planningActivationRetainsSavedProfiles() {
        var ids = java.util.List.of("legacy-v3", "legacy-v4", ScientificGenerationOptions.NATURAL_MODEL,
                ScientificGenerationOptions.REGIONAL_ALPINE_MODEL, ScientificGenerationOptions.REGIONAL_ALPINE_WATER_MODEL,
                ScientificGenerationOptions.REGIONAL_ALPINE_LAKE_MODEL, ScientificGenerationOptions.REGIONAL_ALPINE_MATERIAL_MODEL,
                ScientificGenerationOptions.REGIONAL_ALPINE_DEDICATED_ROCK_MODEL, ScientificGenerationOptions.REGIONAL_ALPINE_REMEDIATION_MODEL);
        // Captured before layer activation was introduced; these hashes pin the exact encoded bytes.
        var fingerprints = java.util.List.of(
                "5efb6ee65cabe2e9fc9f9b0b2a1cfa8c77843f8c1b804291cf48ea692375e8e3",
                "fa217e1274e589041c87bc85be5b58a046c0ef3e71f54fa62ad4eee0e1e57e6f",
                "c183e0f00ac9bd910aa948a837d0ec1de0af687602ec559687d85f1a877bde14",
                "b95694b46004bb0c9003f74c370a4037a67acf5f314f61d522021e897fd03349",
                "13fef62f509da277717fd371ce02314b98335040760c0f40f64a3ff979b01647",
                "4400037db43e33f4bc7fa150f19eaedcb468d4c04faf80a9764cd7eff6630580",
                "ec0225505620bd1dffea6c895bfdce4863a810f6725d354ca440c0124a698d50",
                "1507917c42a523751fea097a3f62784f91283a90468518f7f8170a33a91a027e",
                "e75cfe892360bda50210a4bf9141ba54695ac5079d953f5dff40498f94392143");
        var regionalLayers = EnumSet.of(PlanningLayer.L1, PlanningLayer.L2, PlanningLayer.L3,
                PlanningLayer.L4, PlanningLayer.L5);
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            boolean legacy = id.startsWith("legacy-");
            var options = new ScientificGenerationOptions(id.equals("legacy-v3") ? 3 : 4,
                    Set.of(ScientificGenerationOptions.Module.ANCIENT_ICE), id,
                    legacy ? Map.of() : Map.of("geolab:ancient_ice",
                            new ScientificGenerationOptions.ModuleSelection("test:ice", Map.of("depth", 2.5))),
                    legacy ? "" : "3".repeat(64));
            require(options.fingerprint().equals(fingerprints.get(i)), "Saved encoded bytes changed for " + id);
            String encoded = options.encode();
            boolean regional = options.isRegionalAlpine();
            var savedScope = regional ? WorldScope.REGIONAL_ALPINE : WorldScope.GLOBAL;
            var oppositeScope = regional ? WorldScope.GLOBAL : WorldScope.REGIONAL_ALPINE;
            var reopened = ScientificGenerationOptions.fromProfile(options.profile());
            for (var value : java.util.List.of(options, reopened)) {
                require(value.planningScope() == savedScope, "Existing model route scope changed");
                require(value.activationProfile().declaredProfile().equals(id), "Saved model identity was replaced");
                require(value.activePlanningLayers().equals(regionalLayers), "Regional active layers changed");
                require(value.activationProfile(savedScope).layers().size() == 7,
                        "Each planning layer needs an explicit availability state");
                for (PlanningLayer layer : PlanningLayer.values()) {
                    require(value.planningLayerAvailability(layer) == (layer.number() <= 5
                                    ? LayerAvailability.ACTIVE : regional ? LayerAvailability.UNAVAILABLE : LayerAvailability.UNKNOWN),
                            "Saved model availability changed for " + layer);
                }
                try {
                    value.activationProfile(oppositeScope);
                    throw new AssertionError("Old model silently changed its saved scope");
                } catch (IllegalArgumentException expected) {
                    require(expected.getMessage().contains(id), "Scope mismatch lost saved model identity");
                }
                try {
                    value.activePlanningLayers().clear();
                    throw new AssertionError("Active layer set must be immutable");
                } catch (UnsupportedOperationException expected) {
                    // Expected.
                }
                require(value.encode().equals(encoded) && value.fingerprint().equals(fingerprints.get(i)),
                        "Activation queries altered the saved recipe");
            }
        }
        require(new ScientificGenerationOptions(4, Set.of()).activePlanningLayers().equals(regionalLayers),
                "Module toggles must not remove required regional planning responsibilities");
        try {
            ScientificGenerationOptions.defaultOptions().activationProfile(null);
            throw new AssertionError("Missing saved scope accepted");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
        System.out.println("GENERATION_LAYER_ACTIVATION_OK savedModels=9 active=L1-L5 regional_L6_L7=UNAVAILABLE legacy_L6_L7=UNKNOWN encoded_bytes_unchanged=true");
    }

    private static String originalExperimentProfile(String encoded) {
        try {
            var input=new DataInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(encoded.substring("natural:".length()))));
            var bytes=new ByteArrayOutputStream();var output=new DataOutputStream(bytes);
            output.writeInt(input.readInt());input.readUTF();
            output.writeUTF("v4-regional-alpine-geological-materials-1m-experiment-v1");
            output.write(input.readAllBytes());output.flush();
            return "natural:"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch(IOException impossible){throw new AssertionError(impossible);}
    }

    private static void reject(String encoded) {
        try {
            ScientificGenerationOptions.decode(encoded);
            throw new AssertionError("Malformed options were accepted: " + encoded);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
