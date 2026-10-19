package com.geolab.worldgen.geology;

/** Explicit preceding exposure-year climate forcing. No thick soil, organic matter or
 * new clay minerals are inferred from cold weather or a rock's vanilla proxy. */
public final class SurfaceWeathering {
    public static final String VERSION="wet-joint-exposure-year-v2";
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
        return observed(meanC,precipitationMPerS,rock.properties(),rock.structure().connectedApertureMetres());
    }
    static Receipt observe(double meanC,double precipitationMPerS,GeologicalMaterial.Properties properties,double aperture){
        GeologicalMaterial.finite(meanC,precipitationMPerS);if(precipitationMPerS<0)throw new IllegalArgumentException("Negative weathering input");
        return observed(meanC,precipitationMPerS,properties,aperture);
    }
    private static Receipt observed(double meanC,double precipitationMPerS,GeologicalMaterial.Properties properties,double aperture){
        int index=(int)Math.round((meanC+50)*4),cycles=index<0||index>=CYCLES.length?0:CYCLES[index];
        double incoming=precipitationMPerS*SECONDS;
        double wet=properties.jointDensity()>0&&aperture>0?
                Math.min(incoming,aperture*properties.jointDensity()):0;
        return new Receipt(cycles,incoming,wet,incoming,"exposure-year[-2y,-1y)/quarter-day/0.25C-bin/annual8C-diurnal4C/uncalibrated");
    }
    public static GeologicalMaterial apply(GeologicalMaterial rock,Receipt result){
        if(!result.effective())return rock;
        return new GeologicalMaterial(rock.unitId()+"/exposure-weathered",rock.lithology(),rock.origin(),
                properties(rock,result),rock.structure(),rock.alteration()+"/"+VERSION+"/"+result);
    }
    /** Identical validated properties; carries no material identity or placement authority. */
    static GeologicalMaterial.Properties properties(GeologicalMaterial rock,Receipt result){
        return properties(rock.properties(),result);
    }
    static GeologicalMaterial.Properties properties(GeologicalMaterial.Properties p,Receipt result){
        if(!result.effective())return p;
        double weakening=Math.min(.25,result.freezeThawCycles*.002);
        // Change connectivity/strength within existing subgrid joints, not total pore volume or rock mass.
        return new GeologicalMaterial.Properties(p.grainDensityKgM3(),p.porosity(),conductivityMPerS(p,result),p.resistance()*(1-weakening),p.jointDensity(),p.calibration()+"/"+VERSION);
    }
    /** Same numerical transform without constructing material identity/receipt strings. */
    public static double conductivityMPerS(GeologicalMaterial rock,Receipt result){
        return conductivityMPerS(rock.properties(),result);
    }
    static double conductivityMPerS(GeologicalMaterial.Properties properties,Receipt result){
        if(!result.effective())return properties.conductivityMPerS();
        double weakening=Math.min(.25,result.freezeThawCycles()*.002);
        return Math.min(.01,properties.conductivityMPerS()*(1+5*weakening));
    }
}
