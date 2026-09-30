package com.geolab.worldgen.v3;

/** Immutable shared footprint operator for host-surveyed deposits. A process
 * supplies bounded retention weights; this class owns interpolation and the
 * zero boundary. It does not invent a source, transport route or material. */
public final class SampledDepositGeometry implements DepositGeometry {
    private final ScientificTerrainV3.DepositShape shape;
    private final int nx,nz;
    private final double[] weights;
    public SampledDepositGeometry(ScientificTerrainV3.DepositShape shape,int nx,int nz,double[] weights){
        if(shape==null||nx<3||nz<3||(long)nx*nz>16384||weights==null||weights.length!=(long)nx*nz)
            throw new IllegalArgumentException("Invalid bounded deposit grid");
        for(int z=0;z<nz;z++)for(int x=0;x<nx;x++){
            double w=weights[z*nx+x];
            if(!Double.isFinite(w)||w<0||w>1)throw new IllegalArgumentException("Retention weight outside [0,1]");
            if((x==0||z==0||x==nx-1||z==nz-1)&&w!=0)throw new IllegalArgumentException("Nonzero deposit boundary");
        }
        this.shape=shape;this.nx=nx;this.nz=nz;this.weights=weights.clone();
    }
    public ScientificTerrainV3.DepositShape shape(){return shape;}
    @Override public boolean equals(Object other){return other instanceof SampledDepositGeometry p&&shape==p.shape&&nx==p.nx&&nz==p.nz&&java.util.Arrays.equals(weights,p.weights);}
    @Override public int hashCode(){return 31*java.util.Objects.hash(shape,nx,nz)+java.util.Arrays.hashCode(weights);}
    public double weight(double u,double v){
        if(!Double.isFinite(u)||!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite deposit query");
        if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
        double x=(u+1)*(nx-1)*.5,z=(v+1)*(nz-1)*.5;
        int ix=Math.min(nx-2,(int)Math.floor(x)),iz=Math.min(nz-2,(int)Math.floor(z));
        double tx=x-ix,tz=z-iz;
        double a=weights[iz*nx+ix],b=weights[iz*nx+ix+1],c=weights[(iz+1)*nx+ix],d=weights[(iz+1)*nx+ix+1];
        return ((a+(b-a)*tx)*(1-tz)+(c+(d-c)*tx)*tz)*edge(u)*edge(v);
    }
    private static double edge(double v){double t=Math.clamp((1-Math.abs(v))/.10,0,1);return t*t*(3-2*t);}
}
