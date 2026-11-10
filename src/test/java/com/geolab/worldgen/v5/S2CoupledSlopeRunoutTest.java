package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

/** Same-source counterfactual: additional failure on/off, identical subsequent runout. */
public final class S2CoupledSlopeRunoutTest {
    private static int checks;
    public static void main(String[] args) {
        int allBed=0,allTop=0;
        for(int[] w:new int[][]{{73,-128,256},{73,-128,0},{0,-256,-64}}) {
            var relief=new S2InheritedRelief(w[0]);var materials=new S2InheritedRockMass(w[0]);
            var inherited=new S2TalusRedistribution(new S2DrySlabHistory(relief,
                    new S2RunoffHistory(new S2RockfallHistory(relief)),materials));
            var v15=new S2MaterialAwareRunoffHistory(inherited,relief,materials);
            var v16=new S2PostRunoffSlabHistory(inherited,relief,materials);
            var v18=new S2PostRunoffRunoutHistory(v15::sampleSupport);
            var v19=new S2PostRunoffRunoutHistory(v16::sampleSupport);
            int changedBed=0,changedTop=0,lower=0,higher=0;double maxCut=0;
            long started=System.nanoTime();
            for(int z=w[2];z<w[2]+16;z++)for(int x=w[1];x<w[1]+16;x++) {
                var before=v18.sample(x,z);var after=v19.sample(x,z);var failure=v16.sample(x,z);
                check(Double.doubleToLongBits(after.bedrockY())==Double.doubleToLongBits(failure.bedrockY()),
                        "runout cannot re-erode or raise failure bedrock");
                check(after.bedrockY()<=before.bedrockY()+1e-12,"failure cannot invent bedrock");
                check(after.coverMetres()>=0&&Double.isFinite(after.coverMetres()),"finite nonnegative deposit");
                if(x%4==0&&z%4==0) {
                    double floor=relief.elevation(x,z)-materials.sample(x,z).verticalThicknessMetres();
                    check(after.bedrockY()>=floor-1e-10,"native control node cannot renew weakened rock stock");
                }
                if(after.bedrockY()!=before.bedrockY())changedBed++;
                if(after.surfaceTop()!=before.surfaceTop())changedTop++;
                if(after.surfaceTop()<before.surfaceTop())lower++;
                if(after.surfaceTop()>before.surfaceTop())higher++;
                maxCut=Math.max(maxCut,before.bedrockY()-after.bedrockY());
            }
            var snow=new S2AlpineSnowHistory(w[0],v19::sampleSupport);
            var finalSnow=new S2MetreSnowRedistribution(snow::sample);
            var column=finalSnow.sample(w[1],w[2]);
            check(column.terrain().equals(v19.sample(w[1],w[2])),"snow consumes coupled final ground");
            S2AlpineColumnCheck.check(column,-64,384);
            var repeat=new S2PostRunoffRunoutHistory(v16::sampleSupport);
            var polls=new AtomicInteger();
            try{repeat.sample(w[1],w[2],()->polls.incrementAndGet()>100);throw new AssertionError("cancel ignored");}
            catch(CancellationException expected){checks++;}
            for(int z=12;z>=0;z-=4)for(int x=12;x>=0;x-=4)
                check(repeat.sample(w[1]+x,w[2]+z).equals(v19.sample(w[1]+x,w[2]+z)),"reverse request/cancel retry exact");
            allBed+=changedBed;allTop+=changedTop;
            System.out.println("seed="+w[0]+" origin="+w[1]+","+w[2]+" columns=256 changed_bed="+changedBed
                    +" changed_ground="+changedTop+" lower="+lower+" higher="+higher+" max_additional_cut_m="+maxCut
                    +" paired_models_and_snow_ms="+(System.nanoTime()-started)/1e6);
        }
        check(allBed>0,"natural seed has a real new source scar");
        check(allTop>0,"natural seed has a new integer ground witness");
        System.out.println("S2CoupledSlopeRunoutTest checks="+checks+" changed_bed="+allBed+" changed_ground="+allTop+" minecraft_tested=false");
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
