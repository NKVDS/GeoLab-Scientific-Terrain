package com.geolab.worldgen.v3;

import java.util.Arrays;
import java.util.PriorityQueue;

/** Immutable spatial accommodation of an erosion proposal on a sampled host.
 * A proposal is an upper budget, not permission to retract dozens of blocks
 * across a sub-block host-height threshold. The maximal bounded-slope minorant
 * withdraws excavation before unsupported columns; it never adds excavation,
 * material, or a retaining sill. This is a terrain regularity proxy, NOT an
 * ice-flow, basal-pressure, or sediment-transport solver.
 */
public final class GlacialAbrasionField {
    @FunctionalInterface public interface Proposal { double at(int x,int z); }
    private record Visit(int index,double value) implements Comparable<Visit> {
        public int compareTo(Visit other){int c=Double.compare(value,other.value);return c!=0?c:Integer.compare(index,other.index);}
    }
    private final int x0,z0,nx,nz;
    private final double[] depths;
    private final double slope;
    private GlacialAbrasionField(int x0,int z0,int nx,int nz,double[] depths,double slope){
        this.x0=x0;this.z0=z0;this.nx=nx;this.nz=nz;this.depths=depths;this.slope=slope;
    }
    public static GlacialAbrasionField compile(int x0,int z0,int nx,int nz,double slope,Proposal proposal){
        if(nx<2||nz<2||(long)nx*nz>70000||!Double.isFinite(slope)||slope<=0||proposal==null)
            throw new IllegalArgumentException("Invalid bounded abrasion grid");
        double[] values=new double[nx*nz];var queue=new PriorityQueue<Visit>();
        for(int z=0;z<nz;z++)for(int x=0;x<nx;x++){
            int i=z*nx+x;double value=proposal.at(x+x0,z+z0);
            if(!Double.isFinite(value)||value<0)throw new IllegalArgumentException("Invalid erosion proposal");
            // Explicit zero guard at the compact-domain edge: interpolation
            // cannot export the process beyond its inherited footprint.
            values[i]=x==0||z==0||x==nx-1||z==nz-1?0:value;
            queue.add(new Visit(i,values[i]));
        }
        while(!queue.isEmpty()){
            var v=queue.remove();if(v.value!=values[v.index])continue;
            int x=v.index%nx,z=v.index/nx;
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0||x+dx<0||x+dx>=nx||z+dz<0||z+dz>=nz)continue;
                int j=(z+dz)*nx+x+dx;double limit=v.value+slope*Math.hypot(dx,dz);
                if(values[j]>limit){values[j]=limit;queue.add(new Visit(j,limit));}
            }
        }
        return new GlacialAbrasionField(x0,z0,nx,nz,values,slope);
    }
    /** Bilinear evaluation is continuous across cells. No new host-dependent
     * height mask is applied after compilation: that would recreate the cliff.
     * nx/nz include the zero guard and coordinates are in world space. */
    public double removal(double x,double z){
        if(!Double.isFinite(x)||!Double.isFinite(z))throw new IllegalArgumentException("Nonfinite field query");
        double px=x-x0,pz=z-z0;if(px<0||pz<0||px>=nx-1||pz>=nz-1)return 0;
        int ix=(int)Math.floor(px),iz=(int)Math.floor(pz),i=iz*nx+ix;double u=px-ix,v=pz-iz;
        return (1-v)*((1-u)*depths[i]+u*depths[i+1])+v*((1-u)*depths[i+nx]+u*depths[i+nx+1]);
    }
    public double maxGridSlope(){return slope;}
    public int columnCount(){return depths.length;}
    public double removedVolume(){double total=0;for(double value:depths)total+=value;return total;}
    @Override public boolean equals(Object obj){return obj instanceof GlacialAbrasionField o&&x0==o.x0&&z0==o.z0&&nx==o.nx&&nz==o.nz&&slope==o.slope&&Arrays.equals(depths,o.depths);}
    @Override public int hashCode(){return 31*Arrays.hashCode(depths)+java.util.Objects.hash(x0,z0,nx,nz,slope);}
}
