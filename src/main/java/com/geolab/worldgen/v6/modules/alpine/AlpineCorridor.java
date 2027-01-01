// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.RangeNetwork;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.*;
import static com.geolab.worldgen.v6.modules.alpine.AlpineSituation.*;
import static com.geolab.worldgen.v6.spi.V6ColumnProfile.NO_WATER;

/** One bed for the dry season, active flow, riparian belt and the receiving low. */
final class AlpineCorridor {
    private AlpineCorridor() {}

    static V6ColumnProfile column(FoundationFieldBus bus,RangeNetwork ranges,RangeNetwork.Section p,
                                  int x,int z,int rock,ScientificRockType basal,ScientificRockType surface,
                                  double slope,double geothermal,LithologyProvenanceVector cargo,
                                  AlpineSlopeTransfers transfers) {
        var route=AlpineRunoff.region(bus,ranges,p);
        var a=p.axis();
        int datum=V6WorldIdentity.SEA_LEVEL_Y+(int)Math.floor(p.gradeM());
        // Gravel and fine overbank deposits occupy the inherited trough whether wet or dry.
        int depth=p.sediment(rock,datum);
        int floor=rock+depth;
        boolean channel=floor<datum;
        boolean open=route.supply().sustained() && p.sourceDistance()>60;
        boolean pond=!p.branch() && p.hollow()>0 && datum==(int)Math.floor(a.bottom())+V6WorldIdentity.SEA_LEVEL_Y;
        boolean wet=channel && open;
        boolean reworked=p.thalweg()<=p.halfWidth()*1.24;
        boolean bar=p.bar()>p.halfWidth() && p.thalweg()>p.halfWidth() && !wet
                && p.across()>0 && p.across()<p.bar()*1.9;
        boolean fines=!bar && !reworked && p.floodWidth()>9 && slope<0.32 || pond && !reworked;
        var material=depth==0 ? null : fines ? ScientificDepositType.ALLUVIAL_SILT : ScientificDepositType.ALLUVIAL_GRAVEL;
        boolean moist=open && fines && (p.thalweg()<p.halfWidth()+5 || route.confluence()
                || p.hollow()>0.12) && floor<=datum+1;
        var site=wet ? (pond ? STRUCTURAL_POOL : p.branch() ? VALLEY_TRIBUTARY
                : p.bar()>p.halfWidth() ? RANGE_BRAID : RANGE_RIVER)
                : bar ? GRAVEL_BAR : channel ? EPHEMERAL_BED : moist ? WET_FLOOD_PLAIN : FLOOD_PLAIN;
        var kind=wet ? (route.frozen() ? SurfaceWaterKind.ICE_COVERED :
                pond ? SurfaceWaterKind.STANDING : SurfaceWaterKind.FLOWING) : SurfaceWaterKind.NONE;
        int flow=kind==SurfaceWaterKind.FLOWING && p.thalweg()>p.halfWidth()*0.72 ? 1 : 0;
        var climate=transfers.cover(x,z);
        int snow=wet ? 0 : Math.clamp((int)Math.round(8*climate.snowM()),0,reworked ? 2 : 12);
        var soil=wet || !fines || snow>=8 ? Cover.NONE
                : AlpineHabitat.choose(site,material,slope,climate,snow,0,0,moist);
        soil=AlpineHabitat.moistureLimit(soil,bus.climateAt(x,z).moistureIndexIm(),moist);
        var plant=AlpineHabitat.plant(bus.worldSeed(),x,z,soil,depth,slope,climate,snow,reworked);
        int ice=wet || moist || !fines ? 0 : AlpineHabitat.groundIce(climate,transfers.at(x,z).soil(),material,depth,slope);
        return new V6ColumnProfile(x,z,GlaciatedAlpineModule.ID,site.subsystemId(),site.situationId(),
                rock,basal,surface,material,depth,null,0,IcePhase.NONE,0,0,wet ? datum : NO_WATER,
                snow/8,snow%8,cargo,slope,geothermal,kind,soil,flow,NO_WATER,plant,ice);
    }
}
