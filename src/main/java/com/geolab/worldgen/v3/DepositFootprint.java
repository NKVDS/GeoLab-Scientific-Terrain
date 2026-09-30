package com.geolab.worldgen.v3;

/** Shared exact block-column reservation for already resolved deposit geometry.
 * This is not an analytic solid intersection: the material ledger and block
 * compiler use these same integer columns. Unknown intents must stay broad. */
public final class DepositFootprint {
    private DepositFootprint(){}
    public static boolean intersects(ScientificTerrainV3.Deposit a,ScientificTerrainV3.Deposit b){
        if(a.morphology() instanceof MoraineHistory.SideRequest||b.morphology() instanceof MoraineHistory.SideRequest)
            throw new IllegalArgumentException("Unresolved intent has no exact footprint");
        double ea=Math.hypot(a.length(),a.width()),eb=Math.hypot(b.length(),b.width());
        int x0=(int)Math.ceil(Math.max(a.x()-ea,b.x()-eb)),x1=(int)Math.floor(Math.min(a.x()+ea,b.x()+eb));
        int z0=(int)Math.ceil(Math.max(a.z()-ea,b.z()-eb)),z1=(int)Math.floor(Math.min(a.z()+ea,b.z()+eb));
        if(x1<x0||z1<z0)return false;
        if((long)(x1-x0+1)*(z1-z0+1)>65536)throw new IllegalArgumentException("Footprint survey exceeds local budget");
        for(int z=z0;z<=z1;z++)for(int x=x0;x<=x1;x++)if(a.addition(x,z)>0&&b.addition(x,z)>0)return true;
        return false;
    }
}
