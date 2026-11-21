package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.*;

public final class RetreatGroundTest {
    private static S2MacroPatchEngine engine(long seed, String model) {
        return new S2MacroPatchEngine(seed,S2WorldNbt.prepare(seed,model,S2WorldNbt.generationIdentity(model)));
    }
    public static void main(String[] args) {
        var id=engine(73,S2MacroPatchEngine.RETREAT_VERSION).worldIdentity();
        for (double cover : new double[]{0,.001,.3,1,5,300}) for (double rate : new double[]{.000005,.000095}) {
            double expected=com.geolab.worldgen.natural.CoverLimitedWeathering.bedrockLoss(rate,.5,cover,.35,62.5);
            double actual=HillslopeWeatheringCreepOperator.boundedLoss(rate*62.5/.325,cover);
            if (Math.abs(actual-expected)>4e-15) throw new AssertionError("Bounded weathering integration error");
        }
        if (!(RetreatGroundOperator.deglaciationYears(20,-4)>RetreatGroundOperator.deglaciationYears(20,4)))
            throw new AssertionError("Warm dry interval must deglaciate faster");
        if(RetreatGroundOperator.accumulatedIce(35,2,1)!=0 || RetreatGroundOperator.accumulatedIce(-10,5,0)!=0)
            throw new AssertionError("Warm and dry controls cannot feed ice");
        for(boolean source:new boolean[]{true,false}) {
            var w=new GeoStateWindow(0,0,8);
            for(int z=0;z<w.side();z++) for(int x=0;x<w.side();x++) {
                int i=w.index(x,z);
                double bed=2950-x*.6;
                w.channel(FieldKey.Z_BEDROCK)[i]=bed;
                w.channel(FieldKey.Z_ROCK_FLOOR)[i]=bed-((source && x==24 && z==24)?1:0);
                w.channel(FieldKey.ERODIBILITY)[i]=1;
            }
            new RetreatGroundOperator().apply(w,new GeoOperator.Context(73,id,()->false));
            double cut=0,deposited=0,received=0;
            for(int z=8;z<w.side()-8;z++) for(int x=8;x<w.side()-8;x++) {
                int i=w.index(x,z);
                cut+=w.channel(FieldKey.CUT_GLACIAL)[i];
                double solid=w.channel(FieldKey.H_GLACIAL_TILL)[i]*GeoStateWindow.DEPOSIT_SOLID_FRACTION;
                deposited+=solid;
                if(x>24) received+=solid;
            }
            if(Math.abs(cut-deposited)>1e-10 || (source ? !(received>0 && cut>0) : deposited!=0))
                throw new AssertionError("Rock/ice-borne debris balance: "+cut+" / "+deposited+" / "+received);
        }
        for(long seed:new long[]{73,17}) {
            var v18=engine(seed,S2MacroPatchEngine.RETREAT_VERSION);
            var p=v18.macroPatch(-1,-1);
            var q=v18.macroPatch(0,-1);
            for(int z=-32;z<=0;z++) {
                int a=p.nodeIndex(0,z), b=q.nodeIndex(0,z);
                if(p.cutGlacial(a)!=q.cutGlacial(b) || p.hGlacialTill(a)!=q.hGlacialTill(b)
                        || p.zBedrock(a)!=q.zBedrock(b))
                    throw new AssertionError("Shared boundary differs at "+z);
            }
            if(seed==73) {
                    int bare=0,till=0,contact=0;
                    for(var c:v18.projectChunkColumns(49,-42)) {
                        if(c.top()==c.bedrockTop()) bare++;
                        if(c.top()==c.tillTop() && c.tillTop()>c.talusTop()) {
                            till++;
                            if(c.regolithTop()>c.bedrockTop() && c.talusTop()==c.regolithTop()) contact++;
                        }
                    }
                    if(bare!=63 || till!=58 || contact!=1) throw new AssertionError("Natural transect changed");
            }
        }
        var old=engine(73,S2MacroPatchEngine.RIDGE_VERSION);
        for(var c:old.projectChunkColumns(-7,-7)) if(c.tillTop()!=c.talusTop()) throw new AssertionError("v17 changed");
        for(int repetition=0;repetition<4;repetition++) {
            for(var model:repetition%2==0 ? new String[]{S2MacroPatchEngine.RETREAT_VERSION,S2MacroPatchEngine.RIDGE_VERSION}
                    : new String[]{S2MacroPatchEngine.RIDGE_VERSION,S2MacroPatchEngine.RETREAT_VERSION}) {
                var e=engine(73,model);
                long start=System.nanoTime();
                for(int cz=-2;cz<2;cz++) for(int cx=-2;cx<2;cx++) e.projectChunkColumns(cx,cz);
                System.out.printf("timing model=%s round=%d chunks=16 patches=4 ms=%.1f%n",
                        model,repetition,(System.nanoTime()-start)/1e6);
            }
        }
        System.out.println("RETREAT_GROUND_OK");
    }
}
