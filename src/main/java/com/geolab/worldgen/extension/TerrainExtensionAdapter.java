package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.HashMap;
import java.util.Map;

/** Read-only terrain sampling boundary; run before the caller's final hydro/classification pass. */
public final class TerrainExtensionAdapter {
    private TerrainExtensionAdapter() {}
    @FunctionalInterface public interface ColumnSampler { PhysicalState.Column sample(Cell cell); }
    public static ExtensionCompiler.Execution execute(ExtensionCompiler.Compiled compiled,
            ColumnSampler sampler, Map<String,Double> inventory, Map<String,EffectBundle.BasinHydro> basins,
            long maxSampleCells) {
        Map<Cell,PhysicalState.Column> columns = new HashMap<>();
        for (Support support : compiled.supports()) {
            if (support.cells() > maxSampleCells) throw new IllegalArgumentException("Terrain sampling budget exceeded");
            for (long x = support.minX(); x <= support.maxX(); x++) for (long z = support.minZ(); z <= support.maxZ(); z++) {
                Cell cell = new Cell((int) x, (int) z);
                if (!columns.containsKey(cell)) {
                    if (columns.size() >= maxSampleCells) throw new IllegalArgumentException("Terrain sampling budget exceeded");
                    columns.put(cell, java.util.Objects.requireNonNull(sampler.sample(cell)));
                }
            }
        }
        return compiled.execute(new PhysicalState(columns, inventory, basins));
    }
    public static double finalSurface(ExtensionCompiler.Execution execution, ColumnSampler original, Cell cell) {
        PhysicalState.Column changed = execution.finalSnapshot().columns().get(cell);
        return changed == null ? original.sample(cell).surface() : changed.surface();
    }
}
