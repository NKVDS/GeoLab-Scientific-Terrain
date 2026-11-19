package com.geolab.worldgen;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;

public final class DedicatedRockNoisePaletteTest {
    private static int checks;
    public static void main(String[] args) {
        var columns = new ArrayList<NativeMetreColumnSource.Column>();
        var rocks = ScientificRockType.values();
        for (int i = 0; i < 256; i++) {
            var rock = material(rocks[i % rocks.length].lithology(), i % 3);
            columns.add(column(63, List.of(new GeologicalHistory.RockInterval(-64, 63, rock))));
        }
        verify(columns);
        var mud = material(GeologicalMaterial.Lithology.MUDSTONE, 1);
        var hornfels = material(GeologicalMaterial.Lithology.HORNFELS_PROXY, 1);
        var merged = Collections.nCopies(256, column(63, List.of(
                new GeologicalHistory.RockInterval(-64, -31, mud), new GeologicalHistory.RockInterval(-30, 63, hornfels))));
        var old = NativeNoiseSectionPlan.compile(merged, -64, 80, -1024);
        var palette = DedicatedRockNoisePalette.compile(merged);
        check(old.uniformMaterial(-32) == ScientificNativeChunkFill.NoiseMaterial.STONE, "Saved v2 equivalence changed");
        check(palette.uniformMaterial(-32, old.uniformMaterial(-32)) == null, "Different v3 lithologies bulk-merged");
        check(palette.uniformMaterial(-16, old.uniformMaterial(-16)) == ScientificNativeChunkFill.NoiseMaterial.HORNFELS,
                "Uniform dedicated section lost");
        verify(merged);
        var directional = new ArrayList<NativeMetreColumnSource.Column>();
        for (int i = 0; i < 256; i++) directional.add(column(63, List.of(new GeologicalHistory.RockInterval(-64, 63,
                material(GeologicalMaterial.Lithology.SCHIST_PROXY, i % 3)))));
        var directionalOld = NativeNoiseSectionPlan.compile(directional, -64, 80, -1024);
        check(directionalOld.uniformMaterial(0) == ScientificNativeChunkFill.NoiseMaterial.DEEPSLATE, "Saved schist proxy changed");
        check(DedicatedRockNoisePalette.compile(directional).uniformMaterial(0, directionalOld.uniformMaterial(0)) == null,
                "Distinct dedicated AXIS states bulk-merged");
        verify(directional);
        var unsupported = Collections.nCopies(256, column(63, List.of(new GeologicalHistory.RockInterval(-64, 63,
                material(GeologicalMaterial.Lithology.VOLCANIC_GLASS, 2)))));
        verify(unsupported);
        check(ScientificNativeChunkFill.rockMaterial(unsupported.getFirst().rockAt(0), true)
                == ScientificNativeChunkFill.NoiseMaterial.OBSIDIAN, "Unsupported rock fallback changed");
        var cursor = palette.cursor(0);
        check(cursor.at(64, ScientificNativeChunkFill.NoiseMaterial.STONE) == ScientificNativeChunkFill.NoiseMaterial.STONE,
                "Above-substrate deposit/snow placeholder remapped");
        cursor.at(-64, ScientificNativeChunkFill.NoiseMaterial.STONE);
        try { cursor.at(0, ScientificNativeChunkFill.NoiseMaterial.STONE); throw new AssertionError("Cursor moved upward"); }
        catch (IllegalArgumentException expected) { checks++; }
        System.out.println("DEDICATED_ROCK_NOISE_PALETTE_OK checks=" + checks + " v2_unchanged=true no_registry_required=true");
    }

    private static void verify(List<NativeMetreColumnSource.Column> columns) {
        var old = NativeNoiseSectionPlan.compile(columns, -64, 80, -1024);
        var palette = DedicatedRockNoisePalette.compile(columns);
        for (int i = 0; i < 256; i++) {
            var oldCursor = old.cursor(i); var cursor = palette.cursor(i);
            for (int y = 79; y >= -64; y--) {
                var legacy = oldCursor.at(y);
                var expected = y > columns.get(i).substrateTopY() ? legacy
                        : ScientificNativeChunkFill.rockMaterial(columns.get(i).rockAt(y), true);
                check(cursor.at(y, legacy) == expected, "NOISE/rock identity mismatch " + i + "," + y);
            }
        }
        for (int firstY = -64; firstY < 80; firstY += 16) {
            var legacy = old.uniformMaterial(firstY);
            if (legacy == null || legacy == ScientificNativeChunkFill.NoiseMaterial.AIR) continue;
            var uniform = palette.uniformMaterial(firstY, legacy);
            if (uniform == null) continue;
            for (int y = firstY; y < firstY + 16; y++) for (var column : columns)
                check(uniform == (y > column.substrateTopY() ? legacy
                        : ScientificNativeChunkFill.rockMaterial(column.rockAt(y), true)), "Mixed rock section marked uniform");
        }
    }

    private static NativeMetreColumnSource.Column column(int top, List<GeologicalHistory.RockInterval> rocks) {
        return new NativeMetreColumnSource.Column(top + .25, top, OptionalInt.empty(), "fixture", "approval", top, List.of(), 0, rocks);
    }
    private static GeologicalMaterial material(GeologicalMaterial.Lithology lithology, int axis) {
        return new GeologicalMaterial("fixture/" + lithology, lithology, "palette fixture",
                new GeologicalMaterial.Properties(2700, .02, 1e-9, .7, .1, "fixture, not calibration"),
                new GeologicalMaterial.Structure(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0,
                        lithology == GeologicalMaterial.Lithology.SCHIST_PROXY || lithology == GeologicalMaterial.Lithology.GNEISS_PROXY,
                        0, "fixture normal"), "unchanged");
    }
    private static void check(boolean value, String why) { checks++; if (!value) throw new AssertionError(why); }
}
