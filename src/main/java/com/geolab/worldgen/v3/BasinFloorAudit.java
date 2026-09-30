package com.geolab.worldgen.v3;

import java.util.List;
import java.util.function.IntPredicate;

/** Audit-only distinction between nominal basin surface and declared wet opening. */
public final class BasinFloorAudit {
    public record Opening(int minY, int maxY, boolean water) {
        public Opening { if (minY > maxY) throw new IllegalArgumentException("Inverted opening"); }
        boolean contains(int y) { return y >= minY && y <= maxY; }
    }
    public record Floor(int nominalY, int supportY, int waterVoxels) {}
    private BasinFloorAudit() {}
    public static Floor verify(int nominalY, int minimumY, List<Opening> openings,
                               IntPredicate actualWater, IntPredicate actualSolid) {
        if (nominalY <= minimumY) throw new IllegalArgumentException("Invalid floor range");
        int support = nominalY, count = 0;
        while (true) {
            Opening found = null;
            for (var opening : openings) if (opening.contains(support)) {
                if (found != null) throw new IllegalStateException("Ambiguous overlapping openings");
                found = opening;
            }
            if (found == null) break;
            if (!found.water()) throw new IllegalStateException("Non-water opening at wet basin floor");
            if (found.minY() <= minimumY) throw new IllegalStateException("No bounded support under opening");
            for (int y = found.minY(); y <= found.maxY(); y++) {
                if (!actualWater.test(y)) throw new IllegalStateException("Missing declared basin passage water at y=" + y);
                count++;
            }
            support = found.minY() - 1;
        }
        if (!actualSolid.test(support)) throw new IllegalStateException("Missing actual basin support at y=" + support);
        return new Floor(nominalY, support, count);
    }
}
