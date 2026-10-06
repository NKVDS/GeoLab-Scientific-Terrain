package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.MetreRegionalEnvironment;

/** Piecewise work integral through rocks reached by a vertical cut. Teaching energy inputs. */
public final class GeologicalErosion {
    private GeologicalErosion(){}
    public record Cut(double depthMetres,double spentJPerM2,double unspentJPerM2,int materialSteps) {}
    public static Cut spend(MetreRegionalEnvironment e,int x,int z,double startingY,double energyJPerM2,double specificJPerM3,double maximumDepth){
        return spend(e,x,z,startingY,energyJPerM2,specificJPerM3,maximumDepth,false);
    }
    private static Cut spend(MetreRegionalEnvironment e,int x,int z,double startingY,double energyJPerM2,double specificJPerM3,double maximumDepth,boolean beforeExposure){
        GeologicalMaterial.finite(startingY,energyJPerM2,specificJPerM3,maximumDepth);
        if(energyJPerM2<0||specificJPerM3<=0||maximumDepth<=0)throw new IllegalArgumentException("Invalid erosion work");
        if(e.geology().isEmpty()){
            double cost=specificJPerM3*(1+e.sample(x,z).rockResistance()),depth=Math.min(energyJPerM2/cost,maximumDepth),spent=depth*cost;
            return new Cut(depth,spent,energyJPerM2-spent,1);
        }
        double energy=energyJPerM2,y=startingY,depth=0;int steps=0;
        while(energy>1e-12&&depth<maximumDepth){
            if(++steps>8193)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: geological erosion work");
            double below=Math.nextDown(y),boundary=Math.floor(below),span=Math.min(y-boundary,maximumDepth-depth);
            double cost=specificJPerM3*(1+(beforeExposure?e.sampleBeforeExposureAtHeight(x,below,z):e.sampleAtHeight(x,below,z)).rockResistance()),cut=Math.min(span,energy/cost);if(cut<=0)break;
            y-=cut;depth+=cut;energy=Math.max(0,energy-cut*cost);if(cut<span)break;
        }
        return new Cut(depth,energyJPerM2-energy,energy,steps);
    }
    /** Ancient ice predates the explicitly late exposure-year weathering. */
    public static double proposedBeforeExposure(MetreRegionalEnvironment e,int x,int z,double startingY,double proposedMetres){
        if(e.geology().isEmpty()||proposedMetres==0)return proposedMetres;
        double work=proposedMetres*(1+e.sampleBeforeExposureAtHeight(x,startingY,z).rockResistance());
        return spend(e,x,z,startingY,work,1,proposedMetres,true).depthMetres();
    }
    /** Extent-limited geometric proxy; unused work is not extra source stock. */
    public static double proposed(MetreRegionalEnvironment e,int x,int z,double startingY,double proposedMetres){
        if(e.geology().isEmpty()||proposedMetres==0)return proposedMetres;
        double work=proposedMetres*(1+e.sampleAtHeight(x,startingY,z).rockResistance());
        return spend(e,x,z,startingY,work,1,proposedMetres).depthMetres();
    }
}
