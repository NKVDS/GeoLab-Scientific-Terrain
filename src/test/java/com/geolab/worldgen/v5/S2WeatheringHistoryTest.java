package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.CoverLimitedWeathering;
import java.util.concurrent.CancellationException;

public final class S2WeatheringHistoryTest {
    private static int checks;
    public static void main(String[] args) {
        var relief=new S2InheritedRelief(73); int changed=0;
        for(int z=-512;z<512;z+=8)for(int x=-512;x<512;x+=8) {
            double initial=relief.elevation(x,z);
            var c=S2WeatheringHistory.sample(relief,x,z);
            var control=S2WeatheringHistory.evolve(initial,0,1000,4,()->false);
            near(control.bedrockY(),initial,0,"zero rate rock");near(control.coverMetres(),0,0,"zero rate cover");
            double released=0,last=0;
            for(var e:c.history()) {
                check(e.endYear()>last,"chronology"); last=e.endYear();released+=e.removedRockMetres();
                near(initial-e.bedrockY(),e.retainedSolidMetres(),1e-10,"rock/solid balance");
                near(e.coverMetres()*(1-S2WeatheringHistory.POROSITY),e.retainedSolidMetres(),1e-12,"bulk/solid");
            }
            near(released,c.coverMetres()*.65,1e-12,"ledger total");
            var one=S2WeatheringHistory.evolve(initial,S2WeatheringHistory.RATE,1000,1,()->false);
            near(one.bedrockY(),c.bedrockY(),1e-10,"time partition rock");
            near(one.coverMetres(),c.coverMetres(),1e-12,"time partition cover");
            // Compare the same round projection as v2; do not count a projection change as weathering.
            if(c.rockTop()!=(int)Math.round(initial)||c.surfaceTop()!=(int)Math.round(initial))changed++;
        }
        check(changed>0,"no projected difference");
        double exact=.65*.5*Math.log1p(.00005*1000/(.65*.5));
        near(CoverLimitedWeathering.bedrockLoss(.00005,.5,0,.35,1000),exact,1e-15,"independent closed form");
        check(CoverLimitedWeathering.bedrockLoss(.00005,.5,1,.35,1000)<exact,"cover suppression");
        try {S2WeatheringHistory.evolve(100,.00005,1000,4,()->true);throw new AssertionError("cancel");}
        catch(CancellationException expected) {checks++;}
        var retry=S2WeatheringHistory.evolve(100,.00005,1000,4,()->false);
        check(retry.history().size()==4,"retry");
        try {retry.history().clear();throw new AssertionError("mutable");}catch(UnsupportedOperationException expected){checks++;}
        System.out.println("S2_WEATHERING_OK checks="+checks+" projected_changes="+changed+"/16384 loss_m="+exact);
    }
    private static void near(double a,double b,double eps,String m){check(Math.abs(a-b)<=eps,m);}
    private static void check(boolean ok,String m){checks++;if(!ok)throw new AssertionError(m);}
}
