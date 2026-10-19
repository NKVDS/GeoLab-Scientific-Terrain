package com.geolab.worldgen;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalField;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import java.util.List;
import java.util.OptionalInt;

public final class NativeMaterialSectionWorkTest {
    public static void main(String[] args) {
        var granite = new GeologicalField(73, GeologicalField.Mode.MINIMAL_CROSS_SECTION)
                .history(2048, 2048).intrusions().getFirst().rock();
        var rocks = List.of(new GeologicalHistory.RockInterval(-2048, 700, granite));
        var dry = new NativeMetreColumnSource.Column(700, 700, OptionalInt.empty(), "plan", "approval", 700, List.of(), 0, rocks);
        var wet = new NativeMetreColumnSource.Column(700, 700, OptionalInt.of(705), "plan", "approval", 700, List.of(), 3, rocks);
        var snow = com.geolab.worldgen.geology.CryosphereMaterial.allocate(.001, 100, -5, 0, 1, 0, false, "fixture-prior-season");
        var snowy = new NativeMetreColumnSource.Column(701 + snow.snowHeightMetres(), 701, OptionalInt.empty(),
                "plan", "approval", 700, List.of(), 0, rocks, snow);
        var resource = new com.geolab.worldgen.exhibit.ExhibitSelection.Resource("fixture-solid-source",
                com.geolab.worldgen.exhibit.ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        var deposit = new com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositLayer(701, 720,
                com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial.CLAY, resource, "deposit", "fixture-geometry");
        var deposited = new NativeMetreColumnSource.Column(720, 720, OptionalInt.empty(), "plan", "approval", 700,
                List.of(deposit), 0, rocks);
        int checks = 0, nativeSections = 0, vanillaSections = 0;
        for (int y = -2048; y < 6144; y += 16) {
            boolean nativeWork = NativeMaterialSectionWork.needed(dry, true, y, y + 15, -2048);
            boolean vanillaWork = NativeMaterialSectionWork.needed(dry, false, y, y + 15, -2048);
            check(nativeWork == (y == -2048), "fully verified native rock only needs bedrock writes");
            check(vanillaWork == (y <= 700), "all vanilla placeholders still get geology realization");
            check(NativeMaterialSectionWork.needed(wet, true, y, y + 15, -2048)
                    == (y == -2048 || y <= 704 && y + 15 >= 701), "approved water intervals retained");
            check(NativeMaterialSectionWork.needed(snowy, true, y, y + 15, -2048)
                    == (y == -2048 || y <= 701 && y + 15 >= 701), "partial seasonal snow retained");
            check(NativeMaterialSectionWork.needed(deposited, true, y, y + 15, -2048)
                    == (y == -2048 || y <= 720 && y + 15 >= 701), "deposit crossing three sections retained");
            nativeSections += nativeWork ? 1 : 0;
            vanillaSections += vanillaWork ? 1 : 0;
            checks += 5;
        }
        check(nativeSections == 1 && vanillaSections == 172, "section count is not a reduced world height");
        System.out.println("NATIVE_MATERIAL_SECTION_WORK_OK checks=" + (checks + 1) + " native_sections=1 placeholder_sections=172 actual_game=false");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
