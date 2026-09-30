package com.geolab.worldgen.v3;

/** Guards a concrete playtest regression: till ridges must not end at a cliff
 * where the compact-support query stops. This is not a morphology certification. */
public final class MorainicRidgeBoundaryTest {
    private static int checks;
    public static void main(String[] args) {
        var d=new ScientificTerrainV3.Deposit("test:moraine",0,0,0,40,12,8,
                ScientificTerrainV3.Cover.TILL,ScientificTerrainV3.DepositShape.MORAINIC_RIDGE);
        check(Math.abs(d.addition(0,0)-8)<1e-10,"center amplitude");
        for(int sign:new int[]{-1,1})for(int i=-9;i<=9;i++) {
            double across=i/10.0;
            check(d.addition(sign*40,across*12)==0,"longitudinal boundary is zero");
            check(d.addition(sign*40*(1-1e-6),across*12)<.02,
                    "longitudinal boundary has no support cliff");
            check(d.addition(across*40,sign*12)==0,"transverse boundary is zero");
            check(d.addition(across*40,sign*12*(1-1e-6))<.02,
                    "transverse boundary has no support cliff");
        }
        for(int x=-45;x<=45;x++)for(int z=-15;z<=15;z++) {
            double h=d.addition(x,z);
            check(Double.isFinite(h)&&h>=0,"finite nonnegative deposit");
            if(Math.abs(x)>=40||Math.abs(z)>=12)check(h==0,"bounded support");
        }
        System.out.println("MORAINIC_RIDGE_BOUNDARY_TEST_OK checks="+checks);
    }
    private static void check(boolean ok,String message) {
        checks++;if(!ok)throw new AssertionError(message);
    }
}
