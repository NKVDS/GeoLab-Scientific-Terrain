package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Finite pre-glacial stream-power incision on an open bedrock headwater network. */
public final class AntecedentValleys {
    private static final int AREA_LINKS = 12, PROFILE_LINKS = 16, FLANK_LINKS = 8;
    // Every profile iteration can read a downstream reach whose open-path test
    // itself follows PROFILE_LINKS + 1 routes. Include the D8 routing stencil.
    public static final int HALO = FLANK_LINKS + PROFILE_LINKS
            + Math.max(AREA_LINKS, PROFILE_LINKS + 1) + 1;
    private static final int[] DX = {-1,0,1,-1,1,-1,0,1}, DZ = {-1,-1,-1,0,0,1,1,1};
    private static final double STEP = CirqueWallHistory.SPACING, AREA = STEP*STEP;
    private static final double YEARS = 500_000, ERODIBILITY = 5e-6;
    // Reference initiation at A=10,000 m2, S=0.1. This scenario value requires regional calibration.
    private static final double INITIATION_AREA_SLOPE_SQUARED = 100;
    public record History(double[] channelCut, double[] flankCut, int[] route,
                          double[] runoffArea, boolean[] openPath, double[] depositedSolid) {}

    public static History evolve(int side, double[] bed, double baseLevel, double[] effectiveRunoff, Runnable check) {
        return evolve(side,bed,baseLevel,effectiveRunoff,check,false);
    }

    /** Slope-area initiation for an exposed-rock headwater scenario, AS^2 >= C. */
    public static History evolveSlopeArea(int side, double[] bed, double baseLevel, double[] effectiveRunoff, Runnable check) {
        return evolve(side,bed,baseLevel,effectiveRunoff,check,true);
    }

    private static History evolve(int side, double[] bed, double baseLevel, double[] effectiveRunoff,
                                  Runnable check, boolean slopeAreaInitiation) {
        int count = Math.multiplyExact(side,side);
        if (side<3 || bed.length!=count || !Double.isFinite(baseLevel)
                || effectiveRunoff.length!=count) throw new IllegalArgumentException("valley support");
        int[] route = new int[count];
        double[] distance = new double[count], area = new double[count], pulse = new double[count], next = new double[count];
        for (int i=0;i<count;i++) {
            if (!Double.isFinite(bed[i]) || !(effectiveRunoff[i]>=0 && effectiveRunoff[i]<=1))
                throw new IllegalArgumentException("invalid valley forcing");
            area[i]=pulse[i]=AREA*effectiveRunoff[i];
            route[i]=i;
        }
        for (int z=1;z<side-1;z++) {
            check.run();
            for(int x=1;x<side-1;x++) {
                int i=z*side+x;
                double best=0;
                for(int d=0;d<8;d++) {
                    double length=STEP*Math.hypot(DX[d],DZ[d]);
                    int j=i+DZ[d]*side+DX[d];
                    double grade=(bed[i]-bed[j])/length;
                    if(grade>best) { best=grade; route[i]=j; distance[i]=length; }
                }
            }
        }
        for(int hop=0;hop<AREA_LINKS;hop++) {
            check.run();
            Arrays.fill(next,0);
            for(int i=0;i<count;i++) if(route[i]!=i) next[route[i]]+=pulse[i];
            for(int i=0;i<count;i++) area[i]+=next[i];
            double[] swap=pulse; pulse=next; next=swap;
        }
        // A continuing downhill reach represents export from the local model.
        // Long paths may still terminate in a basin beyond the lookahead.
        boolean[] open = new boolean[count], farther = new boolean[count];
        for(int i=0;i<count;i++) open[i]=route[i]!=i;
        for(int hop=0;hop<PROFILE_LINKS;hop++) {
            for(int i=0;i<count;i++) farther[i]=route[i]!=i && open[route[i]];
            boolean[] swap=open; open=farther; farther=swap;
        }
        double[] factor = new double[count], current=bed.clone(), updated = bed.clone();
        for(int i=0;i<count;i++) {
            double slope=route[i]==i ? 0 : (bed[i]-bed[route[i]])/distance[i];
            boolean starts=slopeAreaInitiation ? area[i]*slope*slope>=INITIATION_AREA_SLOPE_SQUARED : area[i]>=10_000;
            if(open[i] && starts && bed[i]>baseLevel)
                factor[i]=YEARS*ERODIBILITY*Math.sqrt(area[i])/distance[i];
        }
        for(int iter=0;iter<PROFILE_LINKS;iter++) {
            check.run();
            for(int i=0;i<count;i++) {
                double weight=factor[i]/(1+factor[i]);
                updated[i]=bed[i]-weight*Math.max(0,bed[i]-Math.max(baseLevel,current[route[i]]));
            }
            double[] swap=current; current=updated; updated=swap;
        }
        double[] channelCut=new double[count], flankCut=new double[count];
        for(int i=0;i<count;i++) channelCut[i]=bed[i]-current[i];
        // Propagate channel undercutting uphill along debris delivery paths. A wall
        // can recede only if it leads to a lowered receiver in the draining reach.
        for(int iter=0;iter<FLANK_LINKS;iter++) {
            check.run();
            System.arraycopy(current,0,updated,0,count);
            for(int i=0;i<count;i++) {
                int j=route[i];
                if(!open[i] || current[j]>=bed[j]) continue;
                double limit=current[j]+Math.max(distance[i],bed[i]-bed[j]);
                updated[i]=Math.min(current[i],limit);
            }
            double[] swap=current; current=updated; updated=swap;
        }
        for(int i=0;i<count;i++) flankCut[i]=bed[i]-channelCut[i]-current[i];
        return new History(channelCut,flankCut,route,area,open,new double[count]);
    }
    private AntecedentValleys() {}
}
