package com.geolab.worldgen.v3;

/** Per-column chronological partition. Compose spatial overlaps FIRST, then
 * partition successive surfaces; never add individual requested cut volumes. */
public final class ErosionChronology {
    public record Column(double original,double inherited,double afterIce){
        public Column {
            for(double h:new double[]{original,inherited,afterIce})if(!Double.isFinite(h))throw new IllegalArgumentException("Nonfinite erosion stage");
            if(inherited>original+1e-8||afterIce>inherited+1e-8)throw new IllegalArgumentException("Erosion stage adds rock");
        }
        public double historicalExport(){return Math.max(0,original-inherited);}
        public double iceSupply(){return Math.max(0,inherited-afterIce);}
        public double total(){return Math.max(0,original-afterIce);}
    }
    /** Only the disjoint columns actually booked by this owner, not world totals. */
    public record Budget(int columns,double historicalExport,double iceSupply,double total){
        public Budget {
            if(columns<0||!Double.isFinite(historicalExport)||!Double.isFinite(iceSupply)||!Double.isFinite(total)
                    ||historicalExport<0||iceSupply<0||total<0||Math.abs(total-historicalExport-iceSupply)>1e-7*Math.max(1,total))throw new IllegalArgumentException("Erosion partition does not close");
        }
    }
    private ErosionChronology(){}
}
