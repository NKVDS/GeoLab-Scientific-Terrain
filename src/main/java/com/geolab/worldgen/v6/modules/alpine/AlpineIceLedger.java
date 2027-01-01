// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;

/** Static, annual water-equivalent accounting. Ice volume and climatic
 * balance are independent quantities. No velocity or front trend is observed. */
public final class AlpineIceLedger {
    private AlpineIceLedger() {}

    public record Balance(int netIceM, double accumulationMm, double surfaceLossMm, double basalLossMm,
                          double pressureMeltingC, boolean warmBed, boolean glacier) {
        public double changeMm() { return accumulationMm - surfaceLossMm - basalLossMm; }
    }

    public static boolean glacier(V6ColumnProfile c) {
        if (c.iceThicknessBlocks() <= c.subglacialCavityBlocks()) return false;
        String id = c.situationId();
        return !id.endsWith("relict_rock_glacier_tongue") && !id.endsWith("hanging_tributary_mouth");
    }

    /** Require a shared vertical interval and a lower connected ice surface.
     * Geometry alone cannot establish velocity or the sign of terminus change. */
    public static boolean downhillContact(V6PipelineEngine engine, V6ColumnProfile c) {
        if (!glacier(c)) return false;
        int top = c.mineralGroundTopY() + c.iceThicknessBlocks();
        int base = c.mineralGroundTopY() + c.subglacialCavityBlocks();
        for (int i = 0; i < 4; i++) {
            int step = (i & 1) == 0 ? -1 : 1;
            var next = engine.projectColumn(c.worldX() + (i < 2 ? step : 0), c.worldZ() + (i < 2 ? 0 : step));
            if (!glacier(next)) continue;
            int adjacent = next.mineralGroundTopY() + next.iceThicknessBlocks();
            if (adjacent > base && adjacent < top) return true;
        }
        return false;
    }

    public static Balance account(V6PipelineEngine engine, V6ColumnProfile c) {
        int x = c.worldX(), z = c.worldZ();
        int ice = c.iceThicknessBlocks() - c.subglacialCavityBlocks();
        var domain = engine.situationDomainForBlock(x, z);
        var transfers = GlaciatedAlpineModule.transfers(domain);
        if (transfers == null) throw new IllegalArgumentException("Balance requires format 13 or later");
        var cover = transfers.cover(x,z);
        var climate = domain.fieldBus().climateAt(x,z);
        double elevation = V6WorldIdentity.toTrueElevationMetres(c.mineralGroundTopY() + c.iceThicknessBlocks());
        var basal = AlpineSurface.basal(climate.meanSeaLevelTempC() - elevation * climate.lapseRateCPerM(),
                c.geothermalFluxMwM2(), ice);
        boolean glacier = glacier(c);
        double rock = c.icePhase() == V6ColumnProfile.IcePhase.DEBRIS_MANTLED_ICE_CORE
                ? c.depositThicknessBlocks() : 0;
        double supply = glacier ? cover.persistedMm() : 0;
        double maximum = glacier ? ice * 910.0 : 0;
        double surface = Math.min(maximum, cover.iceDemandMm() * AlpineSurface.debrisMeltFactor(rock));
        double bottom = Math.min(maximum - surface, 0.91 * basal.meltLimitMm());
        return new Balance(ice, supply, surface, bottom, basal.pressureMeltingC(), basal.temperate(), glacier);
    }
}
