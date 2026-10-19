package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Isolated interval compiler QA; it does not create a Minecraft world or write sections. */
public final class StratifiedNativeSectionCompilerTest {
    private static int checks;
    public static void main(String[] args) {
        var mud = material("mud", GeologicalMaterial.Lithology.MUDSTONE, 1, false);
        var schist = material("schist", GeologicalMaterial.Lithology.SCHIST_PROXY, 1, true);
        var profile0 = new SparseRockModel.Profile("n0", List.of(
                new SparseRockModel.Segment(-32, -8, mud),
                new SparseRockModel.Segment(-8, 16, schist)));
        var profiles = new java.util.TreeMap<String, SparseRockModel.Profile>();
        var input = new ArrayList<StratifiedNativeSectionCompiler.ColumnInput>();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            String id = "n" + (z * 16 + x);
            var profile = new SparseRockModel.Profile(id, profile0.segments());
            profiles.put(id, profile);
            input.add(new StratifiedNativeSectionCompiler.ColumnInput(x, z, id, -20, 0, profile));
        }
        var binding = StratifiedNativeSectionCompiler.Binding.of("execution", "rock-model", "provenance");
        var section = StratifiedNativeSectionCompiler.compile(binding, profiles, input, 0, -1, 0);
        check(section.columns().size() == 256, "complete 16x16 support compiled");
        var first = section.columns().getFirst();
        check(first.intervals().size() == 2, "section preserves two source intervals");
        check(first.intervals().get(0).rock().equals(mud), "lower interval retains source rock");
        check(first.intervals().get(1).rock().equals(schist), "upper interval retains source rock");
        check(first.intervals().get(1).role() == StratifiedNativeSectionCompiler.SurfaceRole.TOP_BOUNDARY,
                "final top is carried as a semantic boundary");
        check(first.intervals().get(1).foliated() && first.intervals().get(1).dominantNormalAxis() == 1,
                "orientation/foliation survives quantization");
        reject(() -> StratifiedNativeSectionCompiler.compile(binding, profiles, input.subList(0, 255), 0, -1, 0));
        var bad = new ArrayList<>(input);
        bad.set(0, new StratifiedNativeSectionCompiler.ColumnInput(0, 0, "n0", -20, 8,
                new SparseRockModel.Profile("n0", List.of(new SparseRockModel.Segment(-32.5, 16, mud)))));
        reject(() -> StratifiedNativeSectionCompiler.compile(binding, profiles, bad, 0, -1, 0));
        var foreign = new java.util.TreeMap<>(profiles);
        foreign.put("n0", new SparseRockModel.Profile("n0", List.of(new SparseRockModel.Segment(-32, 16, mud))));
        reject(() -> StratifiedNativeSectionCompiler.compile(binding, foreign, input, 0, -1, 0));
        var wrongBinding = StratifiedNativeSectionCompiler.Binding.of("other-execution", "rock-model", "provenance");
        var other = StratifiedNativeSectionCompiler.compile(wrongBinding, profiles, input, 0, -1, 0);
        check(!section.fingerprint().equals(other.fingerprint()), "execution binding participates in section identity");
        System.out.println("STRATIFIED_NATIVE_SECTION_COMPILER_OK checks=" + checks
                + " columns=256 intervals=2 metre_aligned=true production=false native_write=false");
    }

    private static GeologicalMaterial material(String id, GeologicalMaterial.Lithology lithology,
                                               int normalY, boolean foliated) {
        return new GeologicalMaterial(id, lithology, "qa", new GeologicalMaterial.Properties(
                2650, .1, 1e-10, .7, .1, "section-qa"),
                new GeologicalMaterial.Structure(0, normalY, 0, foliated, .0001, "qa-normal"), "unmodified");
    }

    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError("Invalid strata accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
}
