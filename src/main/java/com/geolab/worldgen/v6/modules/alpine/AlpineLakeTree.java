// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.Budget;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.Forcing;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin.State;

/** Static lake decisions. All heads are block Y, fluxes are m3 per climate-normal year. */
public final class AlpineLakeTree {
    private AlpineLakeTree() {}

    public enum Storage { SPILL, SUBSILL, WET_FLOOR, DRY, ICE, FILLED, OPEN }
    public enum Control {
        SILL("岩槛控制"), SEEPAGE("透水底床下渗"), EVAPORATION("暖季蒸发强、补给弱"),
        INTERMITTENT("季节补给不足"), FROST("融季短、冰封保水");
        public final String label;
        Control(String label) { this.label=label; }
    }
    public record Stage(Storage storage, int waterY, int floodedArea, int waterVolume, int depth,
                        Budget flux, int sillY,Control control,AlpineRunoff.Supply supply) {
        Stage(Storage storage,int waterY,int floodedArea,int waterVolume,int depth,Budget flux,int sillY) {
            this(storage,waterY,floodedArea,waterVolume,depth,flux,sillY,null,null);
        }
        public boolean spills() {
            return control==null ? overflow()>0 : storage==Storage.SPILL && control!=Control.FROST
                    && supply.sustained();
        }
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

    /** Classify the catchment once. The measured depth distribution only projects the selected stage. */
    static Stage byEvidence(Patch[] bed,int sill,int bottom,Budget catchment,boolean frozen) {
        int porous=0,karst=0,thaw=0;
        for (var patch:bed) {
            var f=patch.forcing;
            if (f.permeabilityLog10()>-12.6) porous++;
            if (f.karst() && f.permeabilityLog10()>-13.5) karst++;
            if (f.precipitationM()>0) thaw++;
        }
        var climate=bed[0].forcing;
        boolean fed=catchment.runoffAreaM2()>bed.length/2 && climate.moistureIndex()>-30;
        boolean leaky=porous*3>=bed.length || karst*5>=bed.length;
        boolean hot=climate.temperatureC()+climate.annualAmplitudeC()>9 && climate.moistureIndex()<0;
        var source=thaw==0 || climate.moistureIndex()<-45 ? AlpineRunoff.Supply.DRY
                : climate.moistureIndex()<-20 ? AlpineRunoff.Supply.PULSE
                : fed && climate.moistureIndex()>24 ? AlpineRunoff.Supply.STREAM : AlpineRunoff.Supply.BROOK;
        Control reason=frozen ? Control.FROST : leaky ? Control.SEEPAGE :
                hot ? Control.EVAPORATION : !source.sustained() ? Control.INTERMITTENT : Control.SILL;
        int capacity=sill-bottom;
        int drop=switch (reason) {
            case SILL,FROST -> 0;
            case SEEPAGE -> Math.max(1,capacity/(fed ? 4 : 2));
            case EVAPORATION -> Math.max(1,capacity/(fed ? 3 : 2));
            case INTERMITTENT -> capacity;
        };
        boolean openDrain=karst*2>bed.length || porous*5>bed.length*4 && catchment.runoffAreaM2()<bed.length;
        if (source==AlpineRunoff.Supply.DRY || !frozen && leaky && (openDrain || !fed && !source.sustained())) drop=capacity;
        int stage=sill-drop,area=0,volume=0;
        for (var p:bed) {
            if (p.floorY>=stage) continue;
            area++;
            volume+=stage-p.floorY;
        }
        Storage storage=area==0 ? (source==AlpineRunoff.Supply.DRY ? Storage.DRY : Storage.WET_FLOOR)
                : stage<sill ? Storage.SUBSILL : Storage.SPILL;
        return new Stage(storage,area==0 ? Integer.MIN_VALUE : stage,area,volume,stage-bottom,
                Budget.EMPTY,sill,reason,source);
    }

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
