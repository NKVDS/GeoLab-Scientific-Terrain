package com.geolab.worldgen.v3;

/** Source-conditioned, generation-only display of unsorted till. Grain classes
 * are block-scale visual proxies, not literal metre-sized silt or measured
 * mineralogy. The coefficients describe a bounded comminution proxy, not a
 * calibrated erosion law. Geometry, porosity and source debits are untouched. */
public final class TillFabric {
    public enum Grain { MATRIX, GRAVEL, HOST_CLAST, BROKEN_CLAST }
    public record Fractions(double matrix,double gravel,double clasts) {
        public Fractions {
            ratio(matrix);ratio(gravel);ratio(clasts);
            if(Math.abs(matrix+gravel+clasts-1)>1e-9)throw new IllegalArgumentException("Till fractions must close");
        }
    }
    public record Recipe(String sourceId,Fractions fractions,double brokenFraction,long textureSeed) {
        public Recipe {
            if(sourceId==null||sourceId.isBlank()||fractions==null)throw new IllegalArgumentException("Missing till provenance");
            ratio(brokenFraction);
        }
    }
    /** Volume-weighted source samples use exactly the columns credited by the
     * material compiler. This accumulator neither allocates nor creates solids. */
    public static final class SourceMix {
        private double solid,matrix,gravel,clasts,broken;
        public void add(double volume,double rock,double joints,double ice) {
            if(!Double.isFinite(volume)||volume<0)throw new IllegalArgumentException("Invalid source volume");
            ratio(rock);ratio(joints);ratio(ice);
            var f=fractions(rock,joints,ice);
            solid+=volume;matrix+=volume*f.matrix;gravel+=volume*f.gravel;clasts+=volume*f.clasts;
            broken+=volume*f.clasts*(.15+.65*joints);
            if(!Double.isFinite(solid))throw new IllegalArgumentException("Source volume overflow");
        }
        public double solid(){return solid;}
        public Recipe finish(long seed,String sourceId) {
            if(solid==0)return null;
            return new Recipe(sourceId,new Fractions(matrix/solid,gravel/solid,clasts/solid),broken/clasts,mix(seed^textHash(sourceId)));
        }
    }
    public static Fractions fractions(double rock,double joints,double ice) {
        ratio(rock);ratio(joints);ratio(ice);
        double matrix=.08+.26*ice*(1-.55*rock);
        double clasts=.18+.42*rock*(1-.5*ice)*(1-.45*joints);
        return new Fractions(matrix,1-matrix-clasts,clasts);
    }
    /** Jittered 3-D nearest-cell domains keep coarse clasts spatially coherent.
     * Cell identities are global, not chunk-local. The matrix remains mixed
     * at individual-block resolution; no height bands or sorting layers occur.
     * Fractions are statistical appearance targets, not exact voxel quotas. */
    public static Grain grain(Recipe recipe,int x,int y,int z) {
        if(recipe==null)throw new IllegalArgumentException("Till needs a source recipe");
        int cx=Math.floorDiv(x,3),cy=Math.floorDiv(y,3),cz=Math.floorDiv(z,3);
        double px=(Math.floorMod(x,3)+.5)/3.0,py=(Math.floorMod(y,3)+.5)/3.0,pz=(Math.floorMod(z,3)+.5)/3.0;
        double best=Double.POSITIVE_INFINITY;long selected=0;
        for(int dz=-1;dz<=1;dz++)for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
            long h=cell(recipe.textureSeed,cx+dx,cy+dy,cz+dz);
            double ax=px-dx-(.15+.7*unit(h+1)),ay=py-dy-(.15+.7*unit(h+2)),az=pz-dz-(.15+.7*unit(h+3));
            double distance=ax*ax+ay*ay+az*az;
            if(distance<best){best=distance;selected=h;}
        }
        if(unit(selected+4)<recipe.fractions.clasts)
            return unit(selected+5)<recipe.brokenFraction?Grain.BROKEN_CLAST:Grain.HOST_CLAST;
        double matrixShare=recipe.fractions.matrix/(1-recipe.fractions.clasts);
        return unit(cell(recipe.textureSeed^0x51f15eL,x,y,z))<matrixShare?Grain.MATRIX:Grain.GRAVEL;
    }
    private static long cell(long seed,int x,int y,int z){return mix(seed^mix(x*0x9e3779b97f4a7c15L)^mix(y*0x632be59bd9b4e019L)^mix(z*0x94d049bb133111ebL));}
    private static long textHash(String s){long h=0xcbf29ce484222325L;for(int i=0;i<s.length();i++)h=(h^s.charAt(i))*0x100000001b3L;return h;}
    private static long mix(long h){h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return h^(h>>>31);}
    private static double unit(long h){return(mix(h)>>>11)*0x1.0p-53;}
    private static void ratio(double v){if(!Double.isFinite(v)||v<0||v>1)throw new IllegalArgumentException("Ratio outside [0,1]");}
    private TillFabric() {}
}
