package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.natural.SparseRockModel;
import com.geolab.worldgen.natural.StratifiedNativeSectionCompiler;
import com.geolab.worldgen.natural.StratifiedNativeSectionStatePlan;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Blocks;

/** State projection and cross-section continuity QA; no native section mutation. */
public final class StratifiedNativeSectionStatePlanProbe {
    private static int checks;

    public static void run() {
        if (!Boolean.getBoolean("geolab.materialsSectionVerification"))
            throw new IllegalStateException("State projection probe requires the isolated FML materials launch");
        checks = 0;
        var mud = material("mud", GeologicalMaterial.Lithology.MUDSTONE, 1, false);
        var schist = material("schist", GeologicalMaterial.Lithology.SCHIST_PROXY, 1, true);
        var profiles = new java.util.TreeMap<String, SparseRockModel.Profile>();
        var input = new ArrayList<StratifiedNativeSectionCompiler.ColumnInput>();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            String id = "n" + (z * 16 + x);
            var profile = new SparseRockModel.Profile(id, List.of(
                    new SparseRockModel.Segment(-32, -8, mud),
                    new SparseRockModel.Segment(-8, 16, schist)));
            profiles.put(id, profile);
            input.add(new StratifiedNativeSectionCompiler.ColumnInput(x, z, id, -20, 16, profile));
        }
        var binding = StratifiedNativeSectionCompiler.Binding.of("execution", "rock-model", "provenance");
        var lower = StratifiedNativeSectionCompiler.compile(binding, profiles, input, 0, -1, 0);
        var upper = StratifiedNativeSectionCompiler.compile(binding, profiles, input, 0, 0, 0);
        var lowerPlan = StratifiedNativeSectionStatePlan.map(lower);
        var upperPlan = StratifiedNativeSectionStatePlan.map(upper);
        check(lowerPlan.columns().size() == 256 && upperPlan.columns().size() == 256,
                "both adjacent sections retain complete support");
        var lowerColumn = lowerPlan.columns().getFirst();
        var upperColumn = upperPlan.columns().getFirst();
        check(lowerColumn.intervals().size() == 2 && upperColumn.intervals().size() == 1,
                "section slicing retains strata rather than flattening the boundary");
        var lowerLast = lowerColumn.intervals().getLast();
        var upperFirst = upperColumn.intervals().getFirst();
        check(lowerLast.source().maxYExclusive() == upperFirst.source().minY(),
                "adjacent section intervals are half-open and contiguous");
        check(lowerLast.source().sourceSegmentIndex() == upperFirst.source().sourceSegmentIndex(),
                "source segment identity crosses section boundary");
        check(lowerLast.source().rock().equals(upperFirst.source().rock()),
                "material identity crosses section boundary");
        check(lowerLast.state().equals(upperFirst.state()),
                "state projection is deterministic across section boundary");
        check(lowerLast.source().foliated() && lowerLast.source().dominantNormalAxis() == 1,
                "orientation metadata survives state projection");
        check(lowerPlan.sourceFingerprint().equals(lower.fingerprint()),
                "mapped plan binds the compiled section fingerprint");
        var custom = StratifiedNativeSectionStatePlan.map(lower, ignored -> Blocks.DEEPSLATE.defaultBlockState());
        check(custom.columns().getFirst().intervals().getFirst().state().is(Blocks.DEEPSLATE),
                "resolver is explicit and does not mutate geological provenance");
        check(!custom.fingerprint().equals(lowerPlan.fingerprint()),
                "state resolver participates in mapped plan identity");
        check(lowerPlan.fingerprint().equals(StratifiedNativeSectionStatePlan.map(lower).fingerprint()),
                "repeat mapping retains state fingerprint");
        for (int i = 0; i < 256; i++) {
            verifyColumn(lower.columns().get(i), lowerPlan.columns().get(i));
            verifyColumn(upper.columns().get(i), upperPlan.columns().get(i));
            var lowerEdge = lowerPlan.columns().get(i).intervals().getLast();
            var upperEdge = upperPlan.columns().get(i).intervals().getFirst();
            check(lowerEdge.source().maxYExclusive() == 0 && upperEdge.source().minY() == 0
                    && lowerEdge.state() == upperEdge.state(), "every column is continuous across Y=0");
        }
        try {
            StratifiedNativeSectionStatePlan.map(lower, ignored -> null);
            throw new AssertionError("Null state resolver was accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        GeoLab.LOGGER.info("STRATIFIED_NATIVE_SECTION_STATE_PLAN_OK checks={} sections=2 columns=512 cross_section=true actual_registry=true production=false native_write=false", checks);
    }

    private static void verifyColumn(StratifiedNativeSectionCompiler.ColumnOutput source,
                                     StratifiedNativeSectionStatePlan.MappedColumn mapped) {
        check(mapped.x() == source.x() && mapped.z() == source.z()
                && mapped.nodeId().equals(source.nodeId()), "mapped column retains source position and node");
        for (int j = 0; j < source.intervals().size(); j++)
            check(mapped.intervals().get(j).source() == source.intervals().get(j),
                    "every interval retains exact material, boundaries, role, orientation and provenance");
    }

    private static GeologicalMaterial material(String id, GeologicalMaterial.Lithology lithology,
                                               int normalY, boolean foliated) {
        return new GeologicalMaterial(id, lithology, "qa", new GeologicalMaterial.Properties(
                2650, .1, 1e-10, .7, .1, "section-state-qa"),
                new GeologicalMaterial.Structure(0, normalY, 0, foliated, .0001, "qa-normal"), "unmodified");
    }

    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
