package com.geolab.worldgen;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

public final class NativeNoiseSectionPlanTest {
    private static int checks;
    private static void check(boolean result, String why) { checks++; if (!result) throw new AssertionError(why); }

    public static void main(String[] args) {
        for (int sea : new int[]{-1024, -54, 0, 63}) {
            var columns = new ArrayList<NativeMetreColumnSource.Column>();
            for (int i = 0; i < 256; i++) {
                int top = -11 + i % 53;
                List<GeologicalHistory.RockInterval> rocks = switch (i % 4) {
                    case 0 -> List.of();
                    case 1 -> List.of(new GeologicalHistory.RockInterval(-80, top, material(GeologicalMaterial.Lithology.QUARTZITE_PROXY, 0)));
                    case 2 -> List.of(new GeologicalHistory.RockInterval(-80, -30, material(GeologicalMaterial.Lithology.MUDSTONE, 0)),
                            new GeologicalHistory.RockInterval(-29, top, material(GeologicalMaterial.Lithology.HORNFELS_PROXY, 0)));
                    default -> List.of(new GeologicalHistory.RockInterval(-80, -30, material(GeologicalMaterial.Lithology.BASALT, i % 3)),
                            new GeologicalHistory.RockInterval(-29, top, material(GeologicalMaterial.Lithology.GRANITIC_INTRUSIVE, 0)));
                };
                columns.add(column(top, rocks));
            }
            verify(columns, -64, 64, sea);
        }
        var sameState = column(63, List.of(
                new GeologicalHistory.RockInterval(-64, -31, material(GeologicalMaterial.Lithology.MUDSTONE, 0)),
                new GeologicalHistory.RockInterval(-30, 63, material(GeologicalMaterial.Lithology.HORNFELS_PROXY, 0))));
        var repeated = java.util.Collections.nCopies(256, sameState);
        var plan = NativeNoiseSectionPlan.compile(repeated, -64, 64, -1024);
        check(plan.statistics().uniformOccupiedSections() == 8 && plan.statistics().runs() == 256, "Equivalent block states did not merge");
        check(sameState.rocks().size() == 2 && sameState.rocks().getFirst().material().lithology() == GeologicalMaterial.Lithology.MUDSTONE,
                "Visual run merge changed geological evidence");
        verify(repeated, -64, 64, -1024);
        var air = java.util.Collections.nCopies(256, column(-100, List.of()));
        check(NativeNoiseSectionPlan.compile(air, -64, 64, -1024).statistics().airSections() == 8, "Exact AIR section identification");
        reject(() -> plan.uniformMaterial(-63));
        reject(() -> plan.uniformMaterial(64));
        reject(() -> NativeNoiseSectionPlan.compile(repeated.subList(0, 255), -64, 64, 0));
        reject(() -> NativeNoiseSectionPlan.compile(repeated, -63, 64, 0));
        var missing = java.util.Collections.nCopies(256, column(63, List.of(
                new GeologicalHistory.RockInterval(-63, 63, material(GeologicalMaterial.Lithology.MUDSTONE, 0)))));
        reject(() -> NativeNoiseSectionPlan.compile(missing, -64, 64, 0));
        var cursor = plan.cursor(0);
        cursor.at(63); cursor.at(-64);
        reject(() -> cursor.at(-63));
        reject(() -> plan.cursor(0).at(64));
        System.out.println("NATIVE_NOISE_SECTION_PLAN_OK checks=" + checks + " exact_selection=true geology_unchanged=true bulk_palette=false");
    }

    private static void verify(List<NativeMetreColumnSource.Column> columns, int min, int max, int sea) {
        var plan = NativeNoiseSectionPlan.compile(columns, min, max, sea);
        var stats = plan.statistics();
        check(stats.airSections() + stats.uniformOccupiedSections() + stats.mixedSections() == (max - min) / 16, "Section classification not exhaustive");
        for (int i = 0; i < 256; i++) {
            var cursor = plan.cursor(i);
            for (int y = max - 1; y >= min; y--) check(cursor.at(y) == reference(columns.get(i), y, sea), "NOISE run differs at " + i + "," + y);
        }
        for (int first = min; first < max; first += 16) {
            var same = reference(columns.getFirst(), first, sea);
            boolean allSame = true;
            for (int y = first; y < first + 16; y++) for (var column : columns)
                if (reference(column, y, sea) != same) allSame = false;
            check(plan.uniformMaterial(first) == (allSame ? same : null), "Uniform classification accepted a mixed section");
        }
    }

    static ScientificNativeChunkFill.NoiseMaterial reference(NativeMetreColumnSource.Column column, int y, int sea) {
        return column.rocks().isEmpty() ? ScientificNativeChunkFill.noiseMaterial(column.solidTopY(), y, sea)
                : y > column.solidTopY() ? ScientificNativeChunkFill.NoiseMaterial.AIR
                : y > column.substrateTopY() ? ScientificNativeChunkFill.NoiseMaterial.STONE
                : ScientificNativeChunkFill.rockMaterial(column.rockAt(y));
    }

    private static NativeMetreColumnSource.Column column(int top, List<GeologicalHistory.RockInterval> rocks) {
        return new NativeMetreColumnSource.Column(top + .25, top, OptionalInt.empty(), "fixture", "fixture-approval", top, List.of(), 0, rocks);
    }

    private static GeologicalMaterial material(GeologicalMaterial.Lithology lithology, int axis) {
        return new GeologicalMaterial("fixture/" + lithology, lithology, "selection fixture",
                new GeologicalMaterial.Properties(2700, .02, 1e-9, .7, .1, "fixture, not a calibration"),
                new GeologicalMaterial.Structure(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0, false, 0, "fixture normal"), "unchanged");
    }

    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError("Invalid plan accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
}
