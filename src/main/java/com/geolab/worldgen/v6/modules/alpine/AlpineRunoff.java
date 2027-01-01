// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.prebatch.RangeNetwork;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;

/** Ordinal evidence for the mapping season. Grades are neither discharges nor annual volumes. */
public final class AlpineRunoff {
    private AlpineRunoff() {}

    public enum Supply {
        DRY("干涸"), PULSE("季节来水"), BROOK("小溪"), STREAM("溪流"), RIVER("汇流河段");
        public final String label;
        Supply(String label) { this.label=label; }
        public boolean sustained() { return ordinal()>=BROOK.ordinal(); }
        public Supply merge(Supply other) {
            if (this!=other) return ordinal()>other.ordinal() ? this : other;
            return switch (this) {
                case BROOK -> STREAM;
                case STREAM -> RIVER;
                default -> this;
            };
        }
    }

    public record Route(Supply supply, boolean spring, boolean infiltration, boolean sediment,
                        boolean frozen, boolean confluence) {}

    static double summer(PlanetaryClimateSample c,double height) {
        return c.meanSeaLevelTempC()+c.seasonalAmpC()-height*c.lapseRateCPerM();
    }

    static Supply source(PlanetaryClimateSample c, double altitude, boolean melt) {
        double wet=c.moistureIndexIm();
        if (summer(c,altitude)<=0 && !melt) return Supply.DRY;
        if (wet < -38 && !melt) return Supply.DRY;
        if (wet < -18 || c.seasonCode().equals("s") && wet<8) return melt ? Supply.BROOK : Supply.PULSE;
        if (wet>35 || wet>8 && melt) return Supply.STREAM;
        return Supply.BROOK;
    }

    private static Supply head(FoundationFieldBus bus,RangeNetwork ranges,int s,int t,double h) {
        int x=ranges.x(s,t), z=ranges.z(s,t);
        var c=bus.climateAt(x,z);
        boolean melt=c.moistureIndexIm()>-25 && h+300>=bus.localElaElevationM(x,z)
                && summer(c,h)>-1.5 && c.annualPrecipMm()>340;
        return source(c,h,melt);
    }

    private static Supply tributary(FoundationFieldBus bus,RangeNetwork ranges,RangeNetwork.Junction j,
                                    double mouth) {
        double r=j.length()-80;
        return head(bus,ranges,(int)Math.round(j.centre(r)),(int)Math.round(j.origin()+j.side()*r),
                mouth+0.16*r);
    }

    public static Route region(FoundationFieldBus bus,RangeNetwork ranges,RangeNetwork.Section p) {
        var a=p.axis();
        var j=p.junction();
        var mouth=ranges.axis(a.belt(),j.station());
        var start=ranges.axis(a.belt(),a.divide());
        var source=head(bus,ranges,start.station(),(int)Math.round(start.centre()),start.gradeM());
        var trib=tributary(bus,ranges,j,mouth.gradeM());
        boolean confluence=p.junctionWeight()>0.1 && trib.sustained() && source.sustained();
        if (p.branch()) source=trib;
        else {
            // Inspect only the named tributaries between this section and its divide.
            // A half-basin cannot exceed 1.6 times the structural half-spacing.
            int first=ranges.forkIndex(a.divide()), last=ranges.forkIndex(a.station());
            for (int k=first; ; k+=Integer.signum(last-first)) {
                var inlet=ranges.junction(a.belt(),k);
                if (inlet.station()>=Math.min(a.divide(),a.station())
                        && inlet.station()<=Math.max(a.divide(),a.station())) {
                    source=source.merge(tributary(bus,ranges,inlet,ranges.axis(a.belt(),inlet.station()).gradeM()));
                }
                if (k==last || source==Supply.RIVER) break;
            }
        }
        int s=p.branch() ? j.station() : a.station();
        int t=(int)Math.round(p.branch() ? j.origin()+p.along()*j.side() : a.centre());
        var c=bus.climateAt(ranges.x(s,t),ranges.z(s,t));
        boolean frozen=summer(c,p.gradeM())<=0;
        if (!frozen && !source.sustained() && p.sourceDistance()>160)
            source=source.merge(source(c,p.gradeM(),false));
        return new Route(source,false,false,p.floodWidth()>10,frozen,confluence);
    }

    static Route local(FoundationFieldBus bus,ValleyNetwork.Node n,AlpineSlopeTransfers.Cell patch) {
        var net=RegionalLandscape.from(bus).network();
        var r=net.reach(n.x(),n.z());
        var climate=bus.climateAt(n.worldX(),n.worldZ());
        var src=patch.source();
        boolean thaw=patch.soil().iceFraction()<0.25;
        boolean melt=patch.water().melt()>120 && src.season().thawIndex()>60;
        var supply=source(climate,src.elevation(),melt);
        boolean permeable=thaw && src.permeability()>-13.2;
        boolean returning=false;
        for (int dz=-1;dz<=1;dz++) for (int dx=-1;dx<=1;dx++) {
            if (dx==0 && dz==0) continue;
            var donor=net.node(n.x()+dx,n.z()+dz);
            if (donor.nextX()!=n.x() || donor.nextZ()!=n.z()) continue;
            var upper=bus.climateAt(donor.worldX(),donor.worldZ());
            var inflow=source(upper,donor.elevationM(),melt && donor.elevationM()>src.elevation());
            if (net.reach(donor.x(),donor.z()).localAreaCells()>=2) supply=supply.merge(inflow);
            if (thaw && !permeable && n.grade()<0.35 && inflow.sustained()
                    && bus.lithologyAt(donor.worldX(),(int)donor.elevationM(),donor.worldZ())
                    .permeabilityLog10()>-12.8) returning=true;
        }
        return new Route(supply,returning,permeable || src.joints()>0.45,
                patch.rockInput()>0 || src.rockDepth()>0 || r.tributaryCells()>=2,
                summer(climate,src.elevation())<=0,r.inletCount()>=2);
    }
}
