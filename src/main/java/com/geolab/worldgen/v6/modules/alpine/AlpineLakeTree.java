// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.Budget;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.Forcing;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.State;

/** Static lake decisions. All heads are block Y, fluxes are m3 per climate-normal year. */
public final class AlpineLakeTree {
    private AlpineLakeTree() {}

    public enum Storage { SPILL, SUBSILL, WET_FLOOR, DRY, ICE, FILLED, OPEN }
    public record Stage(Storage storage, int waterY, int floodedArea, int waterVolume, int depth,
                        Budget flux, int sillY) {
        public double overflow() { return storage == Storage.SPILL ? Math.max(0, flux.net()) : 0; }
        // A one-block stage is the lower bound of the balance interval.
        public double unresolvedStorageM3() { return storage == Storage.SUBSILL ? flux.net() : 0; }
    }

    static Storage classify(State state) {
        return switch (state) {
            case TARN -> Storage.SPILL;
            case GLACIER_FILLED, ICE_BOUND -> Storage.ICE;
            case INFILLED -> Storage.FILLED;
            case WATER_DEFICIT, PERMEABLE, ARID -> Storage.DRY;
            default -> Storage.OPEN;
        };
    }

    static double loss(double logPermeability, int head) {
        return Math.pow(10.0, logPermeability) * (1000 * 9.81 / 0.0015) * 31_557_600.0 * head / (20.0 + head);
    }

    record Patch(int floorY, Forcing forcing, double evaporation, double runoff) {}

    /** Evaluate admissible stages high to low. An exposed strip contributes runoff only,
     * while an inundated strip receives direct precipitation and loses water under its actual head. */
    static Stage select(Patch[] bed, int spill, int minimum, Budget catchment) {
        // The minimax sill controls storage even when no monotonically descending
        // surface path beyond it can be proved at metre resolution.
        for (int y = spill; y > minimum; y--) {
            double rain = 0, evaporation = 0, seepage = 0, shore = 0;
            int count = 0, depth = 0, volume = 0, exposed = 0;
            for (var patch : bed) {
                int head = y - patch.floorY;
                if (head <= 0) {
                    shore += patch.runoff;
                    if (patch.runoff > 0) exposed++;
                    continue;
                }
                count++;
                depth = Math.max(depth, head);
                volume += head;
                rain += patch.forcing.precipitationM();
                evaporation += patch.evaporation;
                seepage += loss(patch.forcing.permeabilityLog10(), head);
            }
            var budget = new Budget(rain, catchment.bankRunoff() + shore, evaporation, seepage,
                    catchment.contributingBankM2() + exposed, catchment.uplandRunoff(), catchment.contributingUplandM2());
            if (count == 0 || budget.net() < 0) continue;
            return new Stage(y == spill ? Storage.SPILL : Storage.SUBSILL, y, count, volume, depth, budget, spill);
        }
        boolean wet = catchment.runoff() > 0 || catchment.precipitation() > catchment.evaporation();
        return new Stage(wet ? Storage.WET_FLOOR : Storage.DRY, Integer.MIN_VALUE, 0, 0, 0, Budget.EMPTY, spill);
    }
}
