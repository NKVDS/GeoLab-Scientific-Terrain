package com.geolab.worldgen;

import com.geolab.worldgen.contract.ActivationProfile;
import com.geolab.worldgen.contract.LayerAvailability;
import com.geolab.worldgen.contract.PlanningLayer;
import com.geolab.worldgen.contract.WorldScope;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Immutable, Minecraft-independent generation choices for the scientific terrain. */
public record ScientificGenerationOptions(int revision, Set<Module> enabled, String modelId,
        Map<String, ModuleSelection> naturalSelections, String definitionsFingerprint) {
    public static final String PROFILE_PREFIX = "seeded-world/";
    public static final String NATURAL_MODEL = "v4-natural-1m-v1";
    public static final String REGIONAL_ALPINE_MODEL = "v4-regional-alpine-bare-rock-1m-v1";
    public static final String REGIONAL_ALPINE_WATER_MODEL = "v4-regional-alpine-bare-rock-1m-v2";
    public static final String REGIONAL_ALPINE_LAKE_MODEL = "v4-regional-alpine-bare-rock-1m-v3";
    public static final String REGIONAL_ALPINE_MATERIAL_MODEL = "v4-regional-alpine-geological-materials-1m-experiment-v2";
    public static final String REGIONAL_ALPINE_DEDICATED_ROCK_MODEL = "v4-regional-alpine-geological-materials-1m-experiment-v3";
    public static final String REGIONAL_ALPINE_REMEDIATION_MODEL = "v4-regional-alpine-terrain-remediation-1m-experiment-v1";
    private static final String NATURAL_ENCODING = "natural:";
    private static final int MAX_SELECTIONS = 256;
    private static final int MAX_PARAMETERS = 128;

    public record ModuleSelection(String variantId, Map<String, Double> parameters) {
        public ModuleSelection {
            if (variantId != null) requireId(variantId);
            if (parameters == null || parameters.size() > MAX_PARAMETERS)
                throw new IllegalArgumentException("Invalid private parameter selection");
            var frozen = new TreeMap<String, Double>();
            parameters.forEach((key, value) -> {
                if (key == null || !key.matches("[a-z][a-z0-9_.-]*") || key.length() > 128
                        || value == null || !Double.isFinite(value))
                    throw new IllegalArgumentException("Invalid private parameter");
                frozen.put(key, value);
            });
            parameters = Collections.unmodifiableMap(frozen);
        }
        public static ModuleSelection defaults() { return new ModuleSelection(null, Map.of()); }
    }

    public enum Module {
        REGIONAL,
        MOUNTAIN,
        PEAK_RIDGE,
        DEBRIS,
        LAKES,
        FLUVIAL,
        ANCIENT_ICE,
        RELICT_TONGUE
    }

    /** Preserve the saved legacy profile and constructor contract byte for byte. */
    public ScientificGenerationOptions(int revision, Set<Module> enabled) {
        this(revision, enabled, "legacy-v" + revision, Map.of(), "");
    }

    public ScientificGenerationOptions {
        if (revision != 3 && revision != 4) {
            throw new IllegalArgumentException("Unsupported generation revision: " + revision);
        }
        if (enabled == null) {
            throw new IllegalArgumentException("Enabled modules must not be null");
        }
        for (Module module : enabled) {
            if (module == null) throw new IllegalArgumentException("Enabled modules must not contain null");
        }
        enabled = Collections.unmodifiableSet(enabled.isEmpty()
                ? EnumSet.noneOf(Module.class)
                : EnumSet.copyOf(enabled));
        if (modelId == null || naturalSelections == null || definitionsFingerprint == null)
            throw new IllegalArgumentException("Missing generation model identity");
        naturalSelections = Collections.unmodifiableMap(new TreeMap<>(naturalSelections));
        if (isNamespacedModel(modelId)) {
            if (revision != 4 || naturalSelections.size() > MAX_SELECTIONS
                    || !definitionsFingerprint.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("Invalid frozen natural model selection");
            for (var entry : naturalSelections.entrySet()) {
                requireId(entry.getKey());
                if (entry.getValue() == null) throw new IllegalArgumentException("Missing module selection");
            }
            if (!enabled.equals(legacyModules(naturalSelections.keySet())))
                throw new IllegalArgumentException("Legacy adapter selection differs from namespaced modules");
        } else if (!modelId.equals("legacy-v" + revision) || !naturalSelections.isEmpty()
                || !definitionsFingerprint.isEmpty()) {
            throw new IllegalArgumentException("Unsupported generation model: " + modelId);
        }
    }

    public static ScientificGenerationOptions defaultOptions() {
        return new ScientificGenerationOptions(4, EnumSet.allOf(Module.class));
    }

    public boolean enabled(Module module) {
        return enabled.contains(module);
    }

    /** Preserve regional and pre-existing global routes without changing the saved model identity. */
    public WorldScope planningScope() {
        return isRegionalAlpine() ? WorldScope.REGIONAL_ALPINE : WorldScope.GLOBAL;
    }

    /** Derived runtime policy; it adds no fields to the saved generation profile. */
    public ActivationProfile activationProfile() {
        return activationProfile(planningScope());
    }

    /**
     * Resolve an explicit saved scope against its model identity. A future global model must
     * opt in here under its own identity; a scope override cannot expand an existing world.
     * ACTIVE describes planning responsibilities, not completed scientific evidence.
     */
    public ActivationProfile activationProfile(WorldScope savedScope) {
        if (savedScope == null) throw new IllegalArgumentException("Missing saved planning scope");
        if (savedScope != planningScope())
            throw new IllegalArgumentException("Saved model " + modelId + " does not support scope " + savedScope.id());
        if (savedScope == WorldScope.REGIONAL_ALPINE)
            return ActivationProfile.fromSavedDeclaration(savedScope.id(), modelId);
        var states = new EnumMap<PlanningLayer, LayerAvailability>(PlanningLayer.class);
        for (PlanningLayer layer : PlanningLayer.values())
            states.put(layer, layer.number() <= 5 ? LayerAvailability.ACTIVE : LayerAvailability.UNKNOWN);
        return ActivationProfile.resolved(savedScope, modelId, states);
    }

    public Set<PlanningLayer> activePlanningLayers() {
        var profile = activationProfile();
        var layers = EnumSet.noneOf(PlanningLayer.class);
        for (PlanningLayer layer : PlanningLayer.values()) if (profile.active(layer)) layers.add(layer);
        return Collections.unmodifiableSet(layers);
    }

    public LayerAvailability planningLayerAvailability(PlanningLayer layer) {
        return activationProfile().state(layer);
    }

    public boolean isNatural() { return isNamespacedModel(modelId); }
    public boolean supportsFreshWorldCreation() { return !isNatural() || isRegionalAlpine(); }
    public void requireFreshWorldCreation() {
        if (!supportsFreshWorldCreation())
            throw new IllegalStateException("Natural metre terrain is diagnostics-only; new-world creation is not certified");
    }
    public boolean isRegionalAlpine() { return REGIONAL_ALPINE_MODEL.equals(modelId) || isRegionalAlpineWater() || isRegionalAlpineLake() || isRegionalAlpineMaterials(); }
    public boolean isRegionalAlpineMaterials(){return REGIONAL_ALPINE_MATERIAL_MODEL.equals(modelId) || usesDedicatedRocks();}
    public boolean usesDedicatedRocks(){return REGIONAL_ALPINE_DEDICATED_ROCK_MODEL.equals(modelId) || isTerrainRemediation();}
    public boolean isTerrainRemediation(){return REGIONAL_ALPINE_REMEDIATION_MODEL.equals(modelId);}
    public boolean isRegionalAlpineLake() { return REGIONAL_ALPINE_LAKE_MODEL.equals(modelId); }
    public boolean isRegionalAlpineWater() { return REGIONAL_ALPINE_WATER_MODEL.equals(modelId); }
    private static boolean isNamespacedModel(String modelId) {
        return NATURAL_MODEL.equals(modelId) || REGIONAL_ALPINE_MODEL.equals(modelId)
                || REGIONAL_ALPINE_WATER_MODEL.equals(modelId) || REGIONAL_ALPINE_LAKE_MODEL.equals(modelId)
                || REGIONAL_ALPINE_MATERIAL_MODEL.equals(modelId) || REGIONAL_ALPINE_DEDICATED_ROCK_MODEL.equals(modelId)
                || REGIONAL_ALPINE_REMEDIATION_MODEL.equals(modelId);
    }

    public Set<String> moduleIds() {
        return isNatural() ? naturalSelections.keySet()
                : Collections.unmodifiableSet(new TreeSet<>(enabled.stream().map(ScientificGenerationOptions::moduleId).toList()));
    }

    public static String moduleId(Module module) {
        return "geolab:" + module.name().toLowerCase(java.util.Locale.ROOT);
    }

    public static ScientificGenerationOptions natural(Map<String, ModuleSelection> modules,
                                                       String definitionsFingerprint) {
        if (modules == null) throw new IllegalArgumentException("Missing natural module selections");
        return new ScientificGenerationOptions(4, legacyModules(modules.keySet()), NATURAL_MODEL,
                modules, definitionsFingerprint);
    }

    public static ScientificGenerationOptions regionalAlpine(Map<String, ModuleSelection> modules,
                                                              String definitionsFingerprint) {
        if (modules == null) throw new IllegalArgumentException("Missing regional module selections");
        return new ScientificGenerationOptions(4, legacyModules(modules.keySet()), REGIONAL_ALPINE_MODEL,
                modules, definitionsFingerprint);
    }
    public static ScientificGenerationOptions regionalAlpineWater(Map<String, ModuleSelection> modules,String definitionsFingerprint) {
        if(modules==null)throw new IllegalArgumentException("Missing regional module selections");
        return new ScientificGenerationOptions(4,legacyModules(modules.keySet()),REGIONAL_ALPINE_WATER_MODEL,modules,definitionsFingerprint);
    }
    public static ScientificGenerationOptions regionalAlpineLake(Map<String, ModuleSelection> modules,String definitionsFingerprint) {
        return new ScientificGenerationOptions(4,legacyModules(modules.keySet()),REGIONAL_ALPINE_LAKE_MODEL,modules,definitionsFingerprint);
    }
    public static ScientificGenerationOptions regionalAlpineMaterials(Map<String,ModuleSelection> modules,String definitionsFingerprint){
        return new ScientificGenerationOptions(4,legacyModules(modules.keySet()),REGIONAL_ALPINE_MATERIAL_MODEL,modules,definitionsFingerprint);
    }
    /** Explicit palette experiment; never selected by decoding/toggling an existing v2 profile. */
    public static ScientificGenerationOptions regionalAlpineDedicatedRocks(Map<String,ModuleSelection> modules,String definitionsFingerprint){
        return new ScientificGenerationOptions(4,legacyModules(modules.keySet()),REGIONAL_ALPINE_DEDICATED_ROCK_MODEL,modules,definitionsFingerprint);
    }
    public static ScientificGenerationOptions regionalAlpineRemediation(Map<String,ModuleSelection> modules,String definitionsFingerprint){
        return new ScientificGenerationOptions(4,legacyModules(modules.keySet()),REGIONAL_ALPINE_REMEDIATION_MODEL,modules,definitionsFingerprint);
    }

    private static Set<Module> legacyModules(Set<String> ids) {
        var result = EnumSet.noneOf(Module.class);
        for (Module module : Module.values()) if (ids.contains(moduleId(module))) result.add(module);
        return result;
    }

    public String encode() {
        if (isNatural()) return encodeNatural();
        String names = String.join(",", new TreeSet<>(enabled.stream().map(Enum::name).toList()));
        return "v" + revision + ":" + names;
    }

    public static ScientificGenerationOptions decode(String encoded) {
        if (encoded != null && encoded.startsWith(NATURAL_ENCODING)) return decodeNatural(encoded);
        if (encoded == null || !encoded.matches("v[34]:(?:[A-Z_]+(?:,[A-Z_]+)*)?")) {
            throw new IllegalArgumentException("Malformed generation options");
        }
        int revision = encoded.charAt(1) - '0';
        String names = encoded.substring(3);
        EnumSet<Module> modules = EnumSet.noneOf(Module.class);
        if (!names.isEmpty()) {
            for (String name : names.split(",", -1)) {
                Module module;
                try {
                    module = Module.valueOf(name);
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException("Unknown generation module: " + name, exception);
                }
                if (!modules.add(module)) {
                    throw new IllegalArgumentException("Duplicate generation module: " + name);
                }
            }
        }
        return new ScientificGenerationOptions(revision, modules);
    }

    public String fingerprint() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(encode().getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) result.append(String.format("%02x", value));
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public String profile() {
        return PROFILE_PREFIX + encode();
    }

    public static ScientificGenerationOptions fromProfile(String profile) {
        if (profile == null || !profile.startsWith(PROFILE_PREFIX)) {
            throw new IllegalArgumentException("Not a seeded-world generation profile");
        }
        return decode(profile.substring(PROFILE_PREFIX.length()));
    }

    private String encodeNatural() {
        try {
            var bytes = new ByteArrayOutputStream();
            try (var output = new DataOutputStream(bytes)) {
                output.writeInt(1);
                output.writeUTF(modelId);
                output.writeUTF(definitionsFingerprint);
                output.writeInt(naturalSelections.size());
                for (var entry : naturalSelections.entrySet()) {
                    output.writeUTF(entry.getKey());
                    var selection = entry.getValue();
                    output.writeBoolean(selection.variantId() != null);
                    if (selection.variantId() != null) output.writeUTF(selection.variantId());
                    output.writeInt(selection.parameters().size());
                    for (var parameter : selection.parameters().entrySet()) {
                        output.writeUTF(parameter.getKey());
                        output.writeDouble(parameter.getValue());
                    }
                }
            }
            return NATURAL_ENCODING + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch (IOException impossible) { throw new IllegalStateException(impossible); }
    }

    private static ScientificGenerationOptions decodeNatural(String encoded) {
        if (encoded.length() > 1_048_576) throw new IllegalArgumentException("Oversized natural profile");
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(encoded.substring(NATURAL_ENCODING.length()));
            try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
                if (input.readInt() != 1)
                    throw new IllegalArgumentException("Unsupported natural profile schema or model");
                String modelId = input.readUTF();
                if(modelId.equals("v4-regional-alpine-geological-materials-1m-experiment-v1"))
                    throw new IllegalArgumentException("Geological experiment v1 requires its original build; it cannot silently migrate to v2");
                if (!isNamespacedModel(modelId))
                    throw new IllegalArgumentException("Unsupported natural profile model");
                String definitions = input.readUTF();
                int count = boundedCount(input.readInt(), MAX_SELECTIONS);
                var modules = new TreeMap<String, ModuleSelection>();
                for (int i = 0; i < count; i++) {
                    String id = input.readUTF();
                    String variant = input.readBoolean() ? input.readUTF() : null;
                    int parametersCount = boundedCount(input.readInt(), MAX_PARAMETERS);
                    var parameters = new TreeMap<String, Double>();
                    for (int j = 0; j < parametersCount; j++) {
                        String key = input.readUTF();
                        if (parameters.putIfAbsent(key, input.readDouble()) != null)
                            throw new IllegalArgumentException("Duplicate private parameter");
                    }
                    if (modules.putIfAbsent(id, new ModuleSelection(variant, parameters)) != null)
                        throw new IllegalArgumentException("Duplicate natural module");
                }
                if (input.read() != -1) throw new IllegalArgumentException("Trailing natural profile bytes");
                var options = modelId.equals(REGIONAL_ALPINE_REMEDIATION_MODEL) ? regionalAlpineRemediation(modules,definitions)
                        : modelId.equals(REGIONAL_ALPINE_DEDICATED_ROCK_MODEL) ? regionalAlpineDedicatedRocks(modules,definitions)
                        : modelId.equals(REGIONAL_ALPINE_MATERIAL_MODEL) ? regionalAlpineMaterials(modules,definitions)
                        : modelId.equals(REGIONAL_ALPINE_LAKE_MODEL) ? regionalAlpineLake(modules,definitions)
                        : modelId.equals(REGIONAL_ALPINE_WATER_MODEL) ? regionalAlpineWater(modules,definitions)
                        : modelId.equals(REGIONAL_ALPINE_MODEL) ? regionalAlpine(modules, definitions) : natural(modules, definitions);
                if (!options.encode().equals(encoded)) throw new IllegalArgumentException("Noncanonical natural profile");
                return options;
            }
        } catch (IOException exception) { throw new IllegalArgumentException("Malformed natural profile", exception); }
    }

    private static int boundedCount(int count, int maximum) {
        if (count < 0 || count > maximum) throw new IllegalArgumentException("Unbounded profile collection");
        return count;
    }

    private static void requireId(String id) {
        if (id == null || id.length() > 256 || !id.matches("[a-z][a-z0-9_.-]*:[a-z][a-z0-9_./-]*"))
            throw new IllegalArgumentException("Expected a stable namespaced module or variant id");
    }
}
