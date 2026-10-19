package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositLayer;
import java.util.Optional;

/** Existing sediment receipts retain a unit/proxy, not the allocated full material variant.
 * Resolve only an unambiguous visual identity; do not sample a new clast or invent its orientation. */
public final class IntactClastIdentity {
    private IntactClastIdentity() {}

    public static Optional<GeologicalMaterial> resolve(DepositLayer layer) {
        var sediment = layer.sediment();
        if (sediment == null || sediment.clastUnitId().isEmpty() || sediment.grains().blocks() != 1)
            return Optional.empty();
        return resolve(sediment.clastUnitId(), layer.material(), sediment.source().components());
    }

    static Optional<GeologicalMaterial> resolve(String unit,
            com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial proxy,
            java.util.List<SourcedRockInventory.Endmember> components) {
        GeologicalMaterial chosen = null;
        for (var component : components) {
            var rock = component.rock();
            if (!rock.unitId().equals(unit) || SedimentMaterial.rockProxy(rock.proxy()) != proxy) continue;
            if (chosen != null && !samePresentation(chosen, rock)) return Optional.empty();
            chosen = rock;
        }
        return Optional.ofNullable(chosen);
    }

    private static boolean samePresentation(GeologicalMaterial a, GeologicalMaterial b) {
        if (a.lithology() != b.lithology()) return false;
        var type = ScientificRockType.forLithology(a.lithology());
        boolean oriented = type.map(ScientificRockType::oriented).orElse(a.proxy() == GeologicalMaterial.Proxy.BASALT);
        return !oriented || dominantNormalAxis(a.structure()) == dominantNormalAxis(b.structure());
    }

    /** Y, then X, then Z tie priority matches the saved vanilla basalt adapter. */
    public static int dominantNormalAxis(GeologicalMaterial.Structure normal) {
        double x = Math.abs(normal.normalX()), y = Math.abs(normal.normalY()), z = Math.abs(normal.normalZ());
        return y >= x && y >= z ? 1 : x >= z ? 0 : 2;
    }
}
