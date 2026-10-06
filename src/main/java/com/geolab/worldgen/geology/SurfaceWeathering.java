package com.geolab.worldgen.geology;

/** Explicit preceding exposure-year climate forcing. No thick soil, organic matter or
 * new clay minerals are inferred from cold weather or a rock's vanilla proxy. */
public final class SurfaceWeathering {
    public static final String VERSION="wet-joint-exposure-year-v1";
    public static final double SECONDS=365.25*86400,DEPTH_METRES=1;
    public record Receipt(int freezeThawCycles,double precipitationWaterM3,double jointWaterM3,
            double returnedWaterM3,String model) {
        public Receipt {if(freezeThawCycles<0||precipitationWaterM3<0||jointWaterM3<0||jointWaterM3>precipitationWaterM3
                ||Math.abs(returnedWaterM3-precipitationWaterM3)>1e-12)throw new IllegalArgumentException("Unclosed weathering water account");}
        public boolean effective(){return freezeThawCycles>0&&jointWaterM3>0;}
    }
    private static final int[] CYCLES=cyclesTable();
    private SurfaceWeathering(){}
    private static int[] cyclesTable(){int[] counts=new int[401];for(int i=0;i<counts.length;i++){
        double mean=-50+i*.25;boolean frozen=false;int cycles=0;
        for(int step=0;step<1461;step++){double day=step*.25,t=mean+8*Math.sin(2*Math.PI*day/365.25)+4*Math.sin(2*Math.PI*day);
            if(t<-.5)frozen=true;else if(t>.5&&frozen){cycles++;frozen=false;}}
        counts[i]=cycles;
    }return counts;}
    public static Receipt observe(double meanC,double precipitationMPerS,GeologicalMaterial rock){
        GeologicalMaterial.finite(meanC,precipitationMPerS);if(precipitationMPerS<0)throw new IllegalArgumentException("Negative weathering input");
        int index=(int)Math.round((meanC+50)*4),cycles=index<0||index>=CYCLES.length?0:CYCLES[index];
        double incoming=precipitationMPerS*SECONDS;
        double wet=rock.properties().jointDensity()>0&&rock.structure().connectedApertureMetres()>0?
                Math.min(incoming,rock.structure().connectedApertureMetres()*rock.properties().jointDensity()):0;
        return new Receipt(cycles,incoming,wet,incoming,"preceding-exposure-year/quarter-day/0.25C-bin/annual8C-diurnal4C/uncalibrated");
    }
    public static GeologicalMaterial apply(GeologicalMaterial rock,Receipt result){
        if(!result.effective())return rock;
        var p=rock.properties();double weakening=Math.min(.25,result.freezeThawCycles*.002);
        // Change connectivity/strength within existing subgrid joints, not total pore volume or rock mass.
        var properties=new GeologicalMaterial.Properties(p.grainDensityKgM3(),p.porosity(),Math.min(.01,p.conductivityMPerS()*(1+5*weakening)),p.resistance()*(1-weakening),p.jointDensity(),p.calibration()+"/"+VERSION);
        return new GeologicalMaterial(rock.unitId()+"/exposure-weathered",rock.lithology(),rock.origin(),properties,rock.structure(),rock.alteration()+"/"+VERSION+"/"+result);
    }
}
