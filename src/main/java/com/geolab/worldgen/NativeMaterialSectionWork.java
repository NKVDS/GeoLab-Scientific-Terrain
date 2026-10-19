package com.geolab.worldgen;

import com.geolab.worldgen.metre.NativeMetreColumnSource;

/** Select only approved material-write intervals after actual block-state validation. */
final class NativeMaterialSectionWork {
    private NativeMaterialSectionWork() {}
    static boolean needed(NativeMetreColumnSource.Column column, boolean geologyExact, int low, int high, int worldMinY) {
        if (overlaps(low, high, worldMinY, Math.min(column.substrateTopY(), worldMinY + 2))) return true;
        if (!geologyExact)
            for (var rock : column.rocks())
                if (overlaps(low, high, Math.max(rock.minY(), worldMinY + 3), rock.maxY())) return true;
        for (var deposit : column.deposits())
            if (overlaps(low, high, deposit.minY(), deposit.maxY())) return true;
        if (column.snowLayers() > 0 && column.solidTopY() >= low && column.solidTopY() <= high) return true;
        return column.waterFirstAirY().isPresent()
                && overlaps(low, high, column.solidTopY() + 1, column.waterFirstAirY().getAsInt() - 1);
    }
    private static boolean overlaps(int low, int high, int first, int last) {
        return first <= last && first <= high && last >= low;
    }
}
