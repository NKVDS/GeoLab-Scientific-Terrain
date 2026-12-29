package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.IcePhase;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.SurfaceWaterKind;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;

/** Exercise the shared 1 m material path, including solids and falling water below the visible surface. */
public final class V6ColumnMaterialTest {
    private V6ColumnMaterialTest() {}

    private static final V6ColumnProfile.Palette<String> NAMES = new V6ColumnProfile.Palette<>() {
        public String rock(ScientificRockType rock) { return rock.name(); }
        public String deposit(ScientificDepositType deposit) { return deposit.name(); }
        public String air() { return "air"; }
        public String blueIce() { return "blue"; }
        public String packedIce() { return "packed"; }
        public String ice() { return "ice"; }
        public String water(boolean falling) { return falling ? "falling" : "water"; }
        public String snow(int layers) { return "snow" + layers; }
    };

    public static void main(String[] args) {
        section(column(IcePhase.NONE, 0, 0, SurfaceWaterKind.STANDING),
                "SLATE", "ALLUVIAL_SILT", "ALLUVIAL_SILT", "water", "water", "water", "air");
        section(column(IcePhase.NONE, 0, 0, SurfaceWaterKind.FLOWING),
                "SLATE", "ALLUVIAL_SILT", "ALLUVIAL_SILT", "water", "falling", "falling", "air");
        section(column(IcePhase.DEBRIS_MANTLED_ICE_CORE, 7, 3, SurfaceWaterKind.NONE),
                "SLATE", "water", "air", "air", "blue", "packed", "packed", "packed", "GLACIAL_TILL",
                "GLACIAL_TILL", "QUARTZITE", "snow8", "snow3", "air");
        section(column(IcePhase.TEMPERATE_PACKED_ICE, 6, 0, SurfaceWaterKind.NONE),
                "SLATE", "ALLUVIAL_SILT", "ALLUVIAL_SILT", "blue", "blue", "packed", "packed",
                "packed", "packed", "snow8", "snow3", "air");

        var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var engine = new V6PipelineEngine(V6ClimateDraftSpec.DEFAULT.resolveIdentity(73, registry), registry);
        int count = 0;
        for (var c : engine.projectChunkColumns(-1, 0)) {
            var bus = engine.fieldBusForBlock(c.worldX(), c.worldZ());
            var prepared = bus.lithologyColumnAt(c.worldX(), c.worldZ());
            for (int y = c.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M - 1; y <= c.topY() + 1; y++) {
                String direct = c.materialAt(y, bus, NAMES);
                if (!direct.equals(c.materialWithStrata(y, prepared, NAMES))) {
                    throw new AssertionError("Direct and prepared strata disagree at " + c.worldX() + "," + y + "," + c.worldZ());
                }
                count++;
            }
        }
        System.out.println("V6_COLUMN_MATERIAL_OK checked=" + count);
    }

    private static V6ColumnProfile column(IcePhase phase, int ice, int cavity, SurfaceWaterKind water) {
        boolean dry = water == SurfaceWaterKind.NONE;
        boolean mantle = phase == IcePhase.DEBRIS_MANTLED_ICE_CORE;
        return new V6ColumnProfile(0, 0, "module", "subsystem", "situation", 0, ScientificRockType.GNEISS,
                ScientificRockType.SLATE, mantle ? ScientificDepositType.GLACIAL_TILL : ScientificDepositType.ALLUVIAL_SILT,
                2, mantle ? ScientificRockType.QUARTZITE : null, mantle ? 1 : 0, phase, ice, cavity,
                dry ? V6ColumnProfile.NO_WATER : 5, dry ? 1 : 0, dry ? 3 : 0,
                LithologyProvenanceVector.single(ScientificRockType.QUARTZITE), 0.1, 75.0, water);
    }

    private static void section(V6ColumnProfile column, String... expected) {
        if (column.topY() + 2 != expected.length) throw new AssertionError("Wrong section height");
        for (int y = 0; y < expected.length; y++) {
            String actual = column.materialAt(y, null, NAMES);
            if (!actual.equals(expected[y])) throw new AssertionError(y + " expected " + expected[y] + " got " + actual);
        }
    }
}
