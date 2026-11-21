package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Arrays;

/** Fixed contiguous survey; report negative and positive outcomes with the same criteria. */
public final class CirqueCrownSurvey {
    public static void main(String[] args) {
        for (long seed : new long[]{73,74}) {
            var after=S2MacroPatchEngine.createDefault(seed);
            String model=S2MacroPatchEngine.RETREAT_VERSION;
            var before=new S2MacroPatchEngine(seed,S2WorldNbt.prepare(seed,model,S2WorldNbt.generationIdentity(model)));
            var op=after.solver().operators().stream().filter(CirquePatchOperator.class::isInstance)
                    .map(CirquePatchOperator.class::cast).findFirst().orElseThrow();
            int candidates=0, measured=0, accepted=0;
            for(int z=-2;z<2;z++) for(int x=-2;x<2;x++) {
                for(var c:op.candidatesAt(x*1152,z*1152,()->{})) {
                    candidates++;
                    var result=CirqueCrownProfile.measure(c,(u,v)->before.projectColumn(u,v).bedrockTop(),
                            (u,v)->after.projectColumn(u,v).bedrockTop(),()->{});
                    if(result.isEmpty()) continue;
                    var p=result.get(); measured++;
                    if(p.asymmetricHorn()) accepted++;
                    System.out.printf("CROWN seed=%d at=%d,%d accepted=%b old=%s new=%s%n",seed,p.summitX(),p.summitZ(),
                            p.asymmetricHorn(),Arrays.toString(p.sides().stream().mapToInt(CirqueCrownProfile.Side::oldRadius).toArray()),
                            Arrays.toString(p.sides().stream().mapToInt(CirqueCrownProfile.Side::radius).toArray()));
                }
            }
            System.out.printf("CROWN_TOTAL seed=%d candidates=%d measured=%d accepted=%d%n",seed,candidates,measured,accepted);
        }
    }
}
