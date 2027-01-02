package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.carrier.V6RuntimeChunkBudget;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.core.V6WorldNbt;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.mainbatch.V6MainGenerator;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;

/** Save identity, bounded retention, water semantics and malformed-input regression checks. */
public final class V6RuntimeSafetyVerificationTest {
    private static int checks;

    private V6RuntimeSafetyVerificationTest() {}

    public static void main(String[] args) {
        verifyIdentityVersionsAndLocale();
        verifyCompactDomainEvidenceAndInvalidation();
        verifyIntegratedChunkBudget();
        verifyProvenanceRejectsNonFiniteInputs();
        verifySurfaceWaterSemantics();
        System.out.println("V6_RUNTIME_SAFETY_OK checks=" + checks);
    }

    private static V6ModuleRegistry registry() {
        return new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    }

    private static V6WorldIdentity withVersion(V6WorldIdentity id, int version) {
        return new V6WorldIdentity(version, id.architectureMajor(), id.scopeMode(), id.designatedSystemId(),
                id.worldSeed(), id.minY(), id.height(), id.seaLevelY(), id.poleDistanceMetres(),
                id.spawnLatitudeDeg(), id.equatorZ(), id.planetWaveSeed(), id.climateThermalCode(),
                id.moistureClass(), id.seasonCode(), id.mountainSkeleton(), id.regionalMinY(), id.regionalMaxY(),
                id.moduleManifestHash());
    }

    private static void verifyIdentityVersionsAndLocale() {
        var id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(73L, registry());
        var old = withVersion(id, V6WorldIdentity.ORIGINAL_FORMAT_VERSION);
        check(id.usesRevisedTerrain() && !old.usesRevisedTerrain(), "Terrain versions must select separate geometry");
        var revised = withVersion(id, V6WorldIdentity.REVISED_FORMAT_VERSION);
        check(revised.generationIdentity().equals(old.generationIdentity() + "/terrain-2")
                        && revised.usesRevisedTerrain() && !revised.usesAlpineReaches(),
                "First revised worlds must keep their original channels");
        var reaches = withVersion(id, V6WorldIdentity.ALPINE_REACHES_VERSION);
        check(reaches.generationIdentity().equals(old.generationIdentity() + "/terrain-3")
                        && reaches.usesAlpineReaches() && !reaches.usesSculptedCrowns(),
                "Existing format 3 worlds must retain their original summits");
        var crowns = withVersion(id, V6WorldIdentity.SCULPTED_CROWNS_VERSION);
        check(crowns.generationIdentity().equals(old.generationIdentity() + "/terrain-4")
                        && crowns.usesSculptedCrowns() && !crowns.usesValleyFacets(),
                "Format 4 keeps the original valley floor");
        var valley = withVersion(id, V6WorldIdentity.VALLEY_FACETS_VERSION);
        check(valley.generationIdentity().equals(old.generationIdentity() + "/terrain-5")
                        && valley.usesAlpineReaches() && valley.usesSculptedCrowns() && valley.usesValleyFacets()
                        && !valley.usesDiverseAlpineGeometry(),
                "Format 5 keeps the archived valley-facet geometry");
        var diverse = withVersion(id, V6WorldIdentity.DIVERSE_ALPINE_GEOMETRY_VERSION);
        check(diverse.generationIdentity().equals(old.generationIdentity() + "/terrain-6")
                        && diverse.usesDiverseAlpineGeometry() && !diverse.usesStructuralCrownErosion(),
                "Format 6 enables diverse alpine geometry without changing earlier identities");
        var structural = withVersion(id, V6WorldIdentity.STRUCTURAL_CROWN_EROSION_VERSION);
        check(structural.generationIdentity().equals(old.generationIdentity() + "/terrain-7")
                        && structural.usesAlpineReaches() && structural.usesSculptedCrowns() && structural.usesValleyFacets()
                        && structural.usesDiverseAlpineGeometry() && structural.usesStructuralCrownErosion() && !structural.usesCirqueBasins()
                        && com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.forWorld(structural)
                        == com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.STRUCTURAL,
                "Format 7 adds structural crown erosion while preserving the format-6 route");
        var basin = withVersion(id, V6WorldIdentity.CIRQUE_BASINS_VERSION);
        check(basin.generationIdentity().equals(old.generationIdentity() + "/terrain-8")
                        && basin.usesStructuralCrownErosion() && basin.usesCirqueBasins() && !basin.usesValleyIceProfile()
                        && com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.forWorld(basin)
                        == com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS,
                "Format 8 resolves ice-cut hollows and their spillways");
        var valleyIce = withVersion(id, V6WorldIdentity.VALLEY_ICE_PROFILE_VERSION);
        check(valleyIce.generationIdentity().equals(old.generationIdentity() + "/terrain-9")
                        && valleyIce.usesValleyIceProfile() && !valleyIce.usesBasalOpenings(),
                "Format 9 preserves the parabolic ice section and its original thermal response");
        var basal = withVersion(id, V6WorldIdentity.BASAL_OPENINGS_VERSION);
        check(basal.generationIdentity().equals(old.generationIdentity() + "/terrain-10")
                        && basal.usesBasalOpenings() && !basal.usesIceMarginSupport(),
                "Format 10 keeps its original ice margins");
        var margins = withVersion(id, V6WorldIdentity.ICE_MARGIN_SUPPORT_VERSION);
        check(margins.generationIdentity().equals(old.generationIdentity() + "/terrain-11")
                        && margins.usesIceMarginSupport() && !margins.usesRegionalLandforms(),
                "Format 11 preserves the standalone glacier margin rule");
        var regional = withVersion(id, V6WorldIdentity.REGIONAL_LANDFORMS_VERSION);
        check(regional.generationIdentity().equals(old.generationIdentity() + "/terrain-12")
                        && regional.usesRegionalLandforms() && !regional.usesAlpineSurface()
                        && regional.usesIceMarginSupport() && regional.usesBasalOpenings()
                        && regional.usesValleyIceProfile() && regional.usesCirqueBasins(),
                "Format 12 preserves regional terrain before surface coupling");
        var surface = withVersion(id, V6WorldIdentity.ALPINE_SURFACE_VERSION);
        check(surface.generationIdentity().equals(old.generationIdentity() + "/terrain-13")
                        && surface.usesAlpineSurface() && !surface.usesAlpineTransfers(),
                "Format 13 retains its first slope transfer rules");
        var transfers = withVersion(id, V6WorldIdentity.ALPINE_TRANSFER_VERSION);
        check(transfers.generationIdentity().equals(old.generationIdentity() + "/terrain-14")
                        && transfers.usesAlpineTransfers() && !transfers.usesAlpineWatersheds(),
                "Format 14 preserves the original slope budgets");
        var watersheds = withVersion(id, V6WorldIdentity.ALPINE_WATERSHED_VERSION);
        check(watersheds.generationIdentity().equals(old.generationIdentity() + "/terrain-15")
                && watersheds.usesAlpineWatersheds() && !watersheds.usesHydrography(),
                "Format 15 preserves its first watershed geometry");
        var hydrography=withVersion(id,V6WorldIdentity.HYDROGRAPHY_VERSION);
        check(hydrography.generationIdentity().equals(old.generationIdentity() + "/terrain-16")
                && hydrography.usesHydrography() && !hydrography.usesRangeNetwork(),"Format 16 water and exposure");
        var ranges=withVersion(id,V6WorldIdentity.RANGE_NETWORK_VERSION);
        check(ranges.generationIdentity().equals(old.generationIdentity() + "/terrain-17")
                && ranges.usesRangeNetwork() && !ranges.usesCatchmentJudgment(),
                "Format 17 range network and vegetation");
        check(id.generationIdentity().equals(old.generationIdentity()+"/terrain-18") && id.usesCatchmentJudgment(),
                "Format 18 shared catchment decisions");
        for (var version : new V6WorldIdentity[]{old, revised, reaches, crowns, valley, diverse, structural, basin, valleyIce, basal, margins, regional, surface, transfers, watersheds, hydrography, ranges, id}) {
            var data = new CompoundTag();
            V6WorldNbt.write(data, version);
            check(V6WorldNbt.read(data).orElseThrow().equals(version), "NBT must preserve the exact terrain version");
            var saved = (CompoundTag) data.get(V6WorldNbt.KEY);
            saved.putString("generation_identity", "tampered");
            expectIllegalState(() -> V6WorldNbt.read(data), "Tampered generation identity must be rejected");
        }
        expectIllegalState(() -> withVersion(id, V6WorldIdentity.FORMAT_VERSION + 1), "Unknown future geometry cannot silently fall back");
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            var lowerCaseSkeleton = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", id.designatedSystemId(), "Dc",
                    42.5, "Im-C", "w", "deeply_incised_range");
            check(lowerCaseSkeleton.resolveIdentity(73L, registry()).equals(id),
                    "World identity must be independent of the host language");
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static void verifyCompactDomainEvidenceAndInvalidation() {
        for (int version = 1; version <= V6WorldIdentity.FORMAT_VERSION; version++) {
            var reg = registry();
            var id = withVersion(V6ClimateDraftSpec.DEFAULT.resolveIdentity(73L, reg), version);
            var engine = new V6PipelineEngine(id, reg);
            var tile = engine.preBatchTileForBlock(0, 0);
            var frozen = engine.situationDomainAt(0, 0);
            var candidate = V6MainGenerator.generateDomainCandidate(id, reg, tile, 0, 0, frozen.acceptedAttempt());
            for (int i = 0; i < FrozenSituationDomain.TOTAL_NODES; i++) {
                var original = candidate.witnessColumnAtNode(i);
                check(original.equals(frozen.witnessColumnAtNode(i)), "Compact evidence must reconstruct exact columns");
                check(candidate.portAtNode(i).equals(frozen.portAtNode(i)), "Compact evidence must preserve accepted ports");
                var observation = frozen.observationAtNode(i);
                check(observation.topY() == original.topY()
                                && observation.situationId().equals(original.situationId())
                                && observation.hasStandingWater() == original.hasStandingWater()
                                && observation.netIceM() == original.iceThicknessBlocks() - original.subglacialCavityBlocks(),
                        "Observation search must consume the audited compact witness");
            }
            var metrics = engine.mainDomainCacheMetrics();
            check(metrics.retainedEntries() == 1 && metrics.retainedBytes() == frozen.estimatedBytes(),
                    "Cache accounting must include the complete compact-domain weight");
            check(frozen.estimatedBytes() >= 96L * 1024 && metrics.retainedBytes() <= metrics.budgetBytes(),
                    "Domain cache must retain conservative finite weights within its budget");
            var before = engine.projectColumn(7, 9);
            engine.invalidateCaches();
            check(engine.preBatchCacheMetrics().retainedBytes() == 0
                            && engine.mainDomainCacheMetrics().retainedBytes() == 0,
                    "World cache invalidation must release both retained tiers");
            check(before.equals(engine.projectColumn(7, 9)), "Cache eviction cannot change generated terrain");
        }
    }

    private static void verifyIntegratedChunkBudget() {
        check(V6RuntimeChunkBudget.DEFAULT_INTEGRATED_DISTANCE == 16, "Default integrated distance must be explicit");
        long gib = 1024L * 1024L * 1024L;
        check(V6RuntimeChunkBudget.defaultMaximum(4L * gib) == 8, "Four GiB needs an eight-chunk budget");
        check(V6RuntimeChunkBudget.defaultMaximum(6L * gib) == 10, "Six GiB needs a ten-chunk budget");
        check(V6RuntimeChunkBudget.defaultMaximum(8L * gib) == 12, "Eight GiB needs a twelve-chunk budget");
        check(V6RuntimeChunkBudget.defaultMaximum(12L * gib) == 16, "Larger heaps keep the upper default budget");
        for (int request = 2; request <= 32; request++) {
            check(V6RuntimeChunkBudget.effectiveDistance(request, 16) == Math.min(request, 16),
                    "Integrated view and simulation distances must respect both the request and cap");
        }
        check(V6RuntimeChunkBudget.effectiveDistance(32, Integer.MIN_VALUE) == 2, "Invalid low overrides must be bounded");
        check(V6RuntimeChunkBudget.effectiveDistance(32, Integer.MAX_VALUE) == 32, "High overrides cannot exceed native range");
    }

    private static void verifyProvenanceRejectsNonFiniteInputs() {
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            double[] weights = new double[ScientificRockType.values().length];
            weights[0] = invalid;
            expectIllegalArgument(() -> LithologyProvenanceVector.fromRawWeights(weights),
                    "Non-finite source material cannot enter a normalized provenance vector");
            var rock = LithologyProvenanceVector.single(ScientificRockType.GNEISS);
            expectIllegalArgument(() -> LithologyProvenanceVector.blend(rock, invalid, rock, 1.0),
                    "Non-finite blend weights must fail before normalization");
        }
        double[] overflow = new double[ScientificRockType.values().length];
        overflow[0] = Double.MAX_VALUE;
        overflow[1] = Double.MAX_VALUE;
        expectIllegalArgument(() -> LithologyProvenanceVector.fromRawWeights(overflow),
                "An overflowing provenance sum must be rejected");
    }

    private static void verifySurfaceWaterSemantics() {
        var provenance = LithologyProvenanceVector.single(ScientificRockType.GNEISS);
        for (var kind : new V6ColumnProfile.SurfaceWaterKind[]{V6ColumnProfile.SurfaceWaterKind.STANDING,
                V6ColumnProfile.SurfaceWaterKind.FLOWING}) {
            var col = new V6ColumnProfile(0, 0, GlaciatedAlpineModule.ID, "test", "test", 100,
                    ScientificRockType.GNEISS, ScientificRockType.GNEISS, null, 0, null, 0,
                    V6ColumnProfile.IcePhase.NONE, 0, 0, 102, 3, 2, provenance, 0.05, 55.0, kind);
            check(col.hasSurfaceWater() && col.topY() == 102, "Water surface must determine the actual top");
            check(col.hasStandingWater() == (kind == V6ColumnProfile.SurfaceWaterKind.STANDING),
                    "Lake level rules must apply only to standing water");
            check(col.hasFlowingWater() == (kind == V6ColumnProfile.SurfaceWaterKind.FLOWING),
                    "Flowing channels must remain independently identifiable");
        }
    }

    private static void expectIllegalArgument(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError(message);
    }

    private static void expectIllegalState(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            checks++;
            return;
        }
        throw new AssertionError(message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
