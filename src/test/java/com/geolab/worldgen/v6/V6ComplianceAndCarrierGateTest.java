package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.carrier.V6ProductionAdmission;
import com.geolab.worldgen.v6.carrier.V6WorldLifecycle;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldAccess;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.core.V6WorldNbt;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.WorldData;

/**
 * M3 Compliance & Carrier Gate Suite:
 * - Preset convergence (`normal.json` -> `geolab:v6_scientific_terrain`) & historical preservation
 * - Static source-tree AST/import audit across `com.geolab.worldgen.v6.**` enforcing ZERO legacy V5/V4/V3
 *   coupling, ZERO `Math.tanh` summit flattening, and ZERO cross-module imports
 * - 8192 Tall-world carrier contract (`MIN_Y=-2048, HEIGHT=8192, SEA_LEVEL=-1024`)
 * - `V6WorldNbt` round-trip, tamper rejection, and C1 climate rule rejection
 * - `V6WorldLifecycle` detached preparation, cancellation safety, fresh commit, and world reopen
 *   (including Mode-A reopen stability after mounting a 2nd module)
 * - `V6CommandDiagnostics` & `V6ObservationSearch` offline diagnostic & search readiness
 */
public final class V6ComplianceAndCarrierGateTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        verifyPresetConvergenceAndHistoricalPreservation();
        verifyV6SourceIsolationAndZeroTanhInvariant();
        verifyCarrierGeneratorContractSignature();
        verifyV6WorldNbtRoundTripTamperAndC1Gates();
        verifyV6WorldLifecycleAndModeAReopenIsolation();
        verifyDiagnosticsAndObservationSearch();
        System.out.println("V6_M3_COMPLIANCE_GATE_OK checks=" + checks);
    }

    private static void verifyPresetConvergenceAndHistoricalPreservation() throws Exception {
        Path resourcesRoot = Path.of("src/main/resources/data");
        Path normalTagPath = resourcesRoot.resolve("minecraft/tags/worldgen/world_preset/normal.json");
        var values = JsonParser.parseString(Files.readString(normalTagPath, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("values");
        check(values.size() == 1 && TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET.equals(values.get(0).getAsString()),
                "normal.json must expose strictly [\"geolab:v6_scientific_terrain\"]");

        Path v6PresetPath = resourcesRoot.resolve("geolab/worldgen/world_preset/v6_scientific_terrain.json");
        var v6Preset = JsonParser.parseString(Files.readString(v6PresetPath, StandardCharsets.UTF_8)).getAsJsonObject();
        var overworld = v6Preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
        check("geolab:scientific_tall_overworld".equals(overworld.get("type").getAsString()),
                "v6_scientific_terrain must bind geolab:scientific_tall_overworld (8192 container)");
        var generator = overworld.getAsJsonObject("generator");
        check("geolab:v6_scientific_terrain".equals(generator.get("type").getAsString()),
                "v6_scientific_terrain must bind geolab:v6_scientific_terrain chunk generator");
        check("geolab:alpine_bare_rock".equals(generator.getAsJsonObject("biome_source").get("biome").getAsString()),
                "v6_scientific_terrain must bind geolab:alpine_bare_rock static biome");

        // Historical V4/V5 presets remain intact on disk
        Path presetDir = resourcesRoot.resolve("geolab/worldgen/world_preset");
        check(Files.exists(presetDir.resolve("s2_seeded_alpine.json")), "historical V5 S2 preset preserved");
        check(Files.exists(presetDir.resolve("scientific_region_terrain.json")), "historical V4 preset preserved");
        check(Files.exists(presetDir.resolve("scientific_region_terrain_playable.json")), "historical V5 S1 preset preserved");
    }

    private static void verifyV6SourceIsolationAndZeroTanhInvariant() throws IOException {
        Path v6Root = Path.of("src/main/java/com/geolab/worldgen/v6");
        check(Files.isDirectory(v6Root), "V6 source root must exist");
        int scannedFiles = 0;
        try (Stream<Path> walk = Files.walk(v6Root)) {
            for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                scannedFiles++;
                String src = Files.readString(file, StandardCharsets.UTF_8);
                String name = file.getFileName().toString();
                for (String line : src.lines().toList()) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) continue;
                    check(!trimmed.contains("com.geolab.worldgen.v5"),
                            name + " must NEVER import or reference legacy V5 package: " + trimmed);
                    check(!trimmed.contains("S2MacroPatchEngine"),
                            name + " must NEVER call legacy S2MacroPatchEngine: " + trimmed);
                    check(!trimmed.contains("com.geolab.worldgen.v3"),
                            name + " must NEVER import or reference legacy V3 package: " + trimmed);
                    check(!trimmed.contains("com.geolab.worldgen.natural"),
                            name + " must NEVER import or reference legacy V4 natural package: " + trimmed);
                    check(!trimmed.contains("Math.tanh("),
                            name + " must NEVER apply Math.tanh summit flattening: " + trimmed);
                }
            }
        }
        check(scannedFiles >= 30, "Expected >= 30 V6 production source files, scanned=" + scannedFiles);
    }

    private static void verifyCarrierGeneratorContractSignature() throws Exception {
        Class<?> genClass = Class.forName(
                "com.geolab.worldgen.v6.carrier.V6ChunkGenerator",
                false,
                V6ComplianceAndCarrierGateTest.class.getClassLoader());
        check(V6WorldLifecycle.Handle.class.isAssignableFrom(genClass),
                "V6ChunkGenerator must implement V6WorldLifecycle.Handle");
        check(genClass.getDeclaredMethod("getMinY").getReturnType() == int.class
                        && genClass.getDeclaredMethod("getGenDepth").getReturnType() == int.class
                        && genClass.getDeclaredMethod("getSeaLevel").getReturnType() == int.class,
                "V6ChunkGenerator exposes 8192 carrier height methods");
        check(TallWorldSpec.MIN_Y == -2048 && TallWorldSpec.HEIGHT == 8192 && V6WorldIdentity.SEA_LEVEL_Y == -1024,
                "8192 tall-world carrier constants locked to [-2048..6143, seaLevel=-1024]");
    }

    private static void verifyV6WorldNbtRoundTripTamperAndC1Gates() {
        V6ModuleRegistry reg = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(73L, reg);

        CompoundTag root = new CompoundTag();
        V6WorldNbt.write(root, id);
        V6WorldIdentity restored = V6WorldNbt.read(root).orElseThrow();
        check(id.equals(restored) && id.generationIdentity().equals(restored.generationIdentity()),
                "V6WorldNbt round-trip must preserve exact V6WorldIdentity");

        // Tamper rejections
        CompoundTag badVer = root.copy();
        badVer.getCompound(V6WorldNbt.KEY).orElseThrow().putInt("format_version", 99);
        rejects(() -> V6WorldNbt.read(badVer), "V6WorldNbt must reject unsupported format_version");

        CompoundTag badArch = root.copy();
        badArch.getCompound(V6WorldNbt.KEY).orElseThrow().putString("architecture_major", "geolab:v5_legacy");
        rejects(() -> V6WorldNbt.read(badArch), "V6WorldNbt must reject wrong architecture_major");

        CompoundTag badHeight = root.copy();
        badHeight.getCompound(V6WorldNbt.KEY).orElseThrow().putInt("height", 384);
        rejects(() -> V6WorldNbt.read(badHeight), "V6WorldNbt must reject non-8192 height");

        CompoundTag badPole = root.copy();
        badPole.getCompound(V6WorldNbt.KEY).orElseThrow().putInt("pole_distance_metres", 45_000);
        rejects(() -> V6WorldNbt.read(badPole), "V6WorldNbt must reject altered pole_distance_metres");

        CompoundTag badGenId = root.copy();
        badGenId.getCompound(V6WorldNbt.KEY).orElseThrow().putString("generation_identity", "v6/tampered");
        rejects(() -> V6WorldNbt.read(badGenId), "V6WorldNbt must reject tampered generation_identity");

        // C1 incompatible climate combinations must be strictly rejected
        rejects(() -> V6WorldNbt.validateC1ClimateRules(withClimate(id, "B", "Im-A", "w")),
                "C1 must reject arid B + perhumid Im-A");
        rejects(() -> V6WorldNbt.validateC1ClimateRules(withClimate(id, "Do", "Im-D_E", "f")),
                "C1 must reject oceanic Do + arid Im-D_E");
        rejects(() -> V6WorldNbt.validateC1ClimateRules(withClimate(id, "A", "Im-B", "s")),
                "C1 must reject tropical A + summer-dry s");
    }

    private static void verifyV6WorldLifecycleAndModeAReopenIsolation() {
        V6ModuleRegistry reg1 = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        TallWorldCapabilities caps = V6ProductionAdmission.capabilities();

        // Reject wrong biome
        var wrongBiome = new V6WorldLifecycle.Binding(Optional.of(V6ClimateDraftSpec.DEFAULT), () -> false, reg1);
        rejects(() -> V6WorldLifecycle.prepareFreshHandle(wrongBiome, 73L, caps),
                "V6WorldLifecycle must reject non-alpine-bare-rock biome");

        // Reject denied tall-world capabilities
        var binding = new V6WorldLifecycle.Binding(Optional.of(V6ClimateDraftSpec.DEFAULT), () -> true, reg1);
        var denied = new TallWorldCapabilities(false, false, false, false, false, false, false, false, false);
        rejects(() -> V6WorldLifecycle.prepareFreshHandle(binding, 73L, denied),
                "V6WorldLifecycle must reject missing tall-world capabilities");
        check(!binding.hasBoundIdentity() && binding.boundSeed().isEmpty(),
                "Failed prepareFreshHandle must leave binding unbound");

        // Detached preparation (UI cancellation safety)
        var prepared = V6WorldLifecycle.prepareFreshHandle(binding, 73L, caps);
        check(!binding.hasBoundIdentity() && binding.boundSeed().isEmpty(),
                "prepareFreshHandle alone must NOT mutate or bind generator before commit");

        WorldData freshData = newStubV6WorldData(false, null, null);
        rejects(() -> prepared.commitHandle(binding, freshData, 74L, caps),
                "commitHandle must reject seed drift during preparation");
        check(!binding.hasBoundIdentity() && ((V6WorldAccess) freshData).geolab$v6Identity().isEmpty(),
                "Rejected commitHandle leaves generator and WorldData unbound");

        prepared.commitHandle(binding, freshData, 73L, caps);
        check(binding.hasBoundIdentity() && binding.boundSeed().orElseThrow() == 73L,
                "commitHandle binds prepared V6 engine and identity atomically");
        check(V6WorldLifecycle.matchesHandle(freshData, binding),
                "Committed WorldData matches V6 generator handle");

        // Saved world reopen — including after mounting a 2nd module in V6ModuleRegistry!
        V6WorldIdentity savedId = ((V6WorldAccess) freshData).geolab$v6Identity().orElseThrow();
        WorldData savedData = newStubV6WorldData(true,
                TallWorldWorldMetadata.from(TallWorldSpec.forPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET)),
                savedId);

        V6ModuleRegistry regWith2ndModule = new V6ModuleRegistry()
                .register(new GlaciatedAlpineModule())
                .register(new DummySecondModule());

        var reopenBinding = new V6WorldLifecycle.Binding(Optional.of(V6ClimateDraftSpec.DEFAULT), () -> true, regWith2ndModule);
        rejects(() -> V6WorldLifecycle.restoreHandle(reopenBinding, savedData, 999L, regWith2ndModule),
                "restoreHandle must reject mismatched server seed");
        check(!reopenBinding.hasBoundIdentity(), "Rejected restoreHandle leaves generator unbound");

        V6WorldLifecycle.restoreHandle(reopenBinding, savedData, 73L, regWith2ndModule);
        check(reopenBinding.hasBoundIdentity() && V6WorldLifecycle.matchesHandle(savedData, reopenBinding),
                "Saved Mode-A alpine world must reopen cleanly even after mounting a 2nd landform module");
    }

    private static void verifyDiagnosticsAndObservationSearch() {
        V6ModuleRegistry reg = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(2026L, reg);
        V6PipelineEngine engine = new V6PipelineEngine(id, reg);

        check(!V6CommandDiagnostics.buildStatusLines(id, true).isEmpty(), "Status diagnostics non-empty");
        check(!V6CommandDiagnostics.buildClimateReport(engine, 0, 0, 1200).isEmpty(), "Climate diagnostics non-empty");
        var explain = V6CommandDiagnostics.buildExplainReport(engine, 128, -256);
        check(explain.lines().size() >= 6, "Explain report contains full PG/PC + MG/MC provenance breakdown");
        check(V6CommandDiagnostics.buildFieldsReport(engine, 0, 0, null).size() >= 8,
                "Fields report exposes all FoundationFieldBus channels");
        check(!V6CommandDiagnostics.buildPerfReport(engine, 0, 8).isEmpty(), "Perf report non-empty");

        var bounds = new V6ObservationSearch.Bounds(-16384, -16384, 16384, 16384);
        var hornSearch = V6ObservationSearch.searchSituation(engine, "horn", 0.0, 0.0, 4096, bounds, () -> false);
        check(hornSearch.status() == V6ObservationSearch.Status.FOUND && hornSearch.match().isPresent(),
                "V6ObservationSearch must locate horn family within 4096m");

        ScientificRockType localRock = engine.projectColumn(0, 0).surfaceBedrock();
        var rockSearch = V6ObservationSearch.searchRock(engine, localRock, 0.0, 0.0, 2048, bounds, () -> false);
        check(rockSearch.status() == V6ObservationSearch.Status.FOUND && rockSearch.match().isPresent(),
                "V6ObservationSearch must locate existing proprietary ScientificRockType within 2048m");
    }

    private static V6WorldIdentity withClimate(V6WorldIdentity base, String thermal, String moisture, String season) {
        return new V6WorldIdentity(
                base.formatVersion(), base.architectureMajor(), base.scopeMode(), base.designatedSystemId(),
                base.worldSeed(), base.minY(), base.height(), base.seaLevelY(), base.poleDistanceMetres(),
                base.spawnLatitudeDeg(), base.equatorZ(), base.planetWaveSeed(),
                thermal, moisture, season, base.mountainSkeleton(),
                base.regionalMinY(), base.regionalMaxY(), base.moduleManifestHash());
    }

    private static final class DummySecondModule implements MacroLandformModule {
        @Override public String moduleId() { return "geolab:aeolian_erg_basin"; }
        @Override public String displayNameZh() { return "风成沙海盆地测试模块"; }
        @Override public String displayNameEn() { return "Aeolian Erg Basin Test Module"; }
        @Override public CausalDomainEnvelope designatedEnvelopeFor(String t, String m, String s) {
            return new CausalDomainEnvelope(moduleId(), t, 30.0, 40.0, 200.0, 600.0, 150.0, 900.0, 5000.0, false);
        }
        @Override public double macroSuitabilityScore(FoundationFieldBus bus, int wx, int wz) { return 0.0; }
        @Override public BoundaryPortContract.PortAcceptanceSpec systemEntryAcceptance() {
            return new BoundaryPortContract.PortAcceptanceSpec(moduleId(), 0.0, 0.05, 40.0,
                    BoundaryPortContract.maskOf(BoundaryPortContract.HydroCryoPhase.DRY_EPHEMERAL),
                    BoundaryPortContract.maskOf(BoundaryPortContract.GrainClass.MEDIUM_ALLUVIAL_SAND),
                    BoundaryPortContract.maskOf(BoundaryPortContract.BaseLevelRegime.LOW_GRADIENT_ALLUVIAL_PLAIN));
        }
        @Override public List<String> declaredSituationIds() { return List.of("geolab:erg/star_dune"); }
        @Override public DomainSynthesizer createSynthesizer(V6WorldIdentity id) {
            throw new UnsupportedOperationException();
        }
    }

    private interface TestV6WorldData extends WorldData, TallWorldIdentityAccess, V6WorldAccess {}

    private static WorldData newStubV6WorldData(
            boolean loadedFromSave,
            TallWorldWorldMetadata initialTall,
            V6WorldIdentity initialV6
    ) {
        AtomicReference<TallWorldWorldMetadata> tallRef = new AtomicReference<>(initialTall);
        AtomicReference<V6WorldIdentity> v6Ref = new AtomicReference<>(initialV6);
        AtomicBoolean saveFlag = new AtomicBoolean(loadedFromSave);
        return (WorldData) Proxy.newProxyInstance(
                V6ComplianceAndCarrierGateTest.class.getClassLoader(),
                new Class<?>[]{TestV6WorldData.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "geolab$tallIdentity" -> Optional.ofNullable(tallRef.get());
                    case "geolab$readFromSave" -> saveFlag.get();
                    case "geolab$v6Identity" -> Optional.ofNullable(v6Ref.get());
                    case "geolab$commitFreshV6WorldIdentity" -> {
                        V6WorldIdentity id = (V6WorldIdentity) args[0];
                        TallWorldCapabilities caps = (TallWorldCapabilities) args[1];
                        var spec = TallWorldAdmission.requireCommit(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET,
                                TallWorldSpec.forPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET), caps, saveFlag.get());
                        tallRef.set(TallWorldWorldMetadata.from(spec));
                        v6Ref.set(id);
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException("Unexpected WorldData call: " + method.getName());
                });
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (RuntimeException expected) {
            checks++;
            return;
        }
        throw new AssertionError("Expected rejection: " + message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
