package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;

/** Same small cold surface workload as prior v11 evidence; not Minecraft timing. */
public class IncisionPerformance {
    static S2TalusRedistribution old(S2InheritedRelief field,S2InheritedRockMass material) {
        return new S2TalusRedistribution(new S2DrySlabHistory(field,
                new S2RunoffHistory(new S2RockfallHistory(field)),material));
    }
    static void legacy() throws Exception {
        int checked=0;
        for(int seed:new int[]{0,73,74}) {
            var field=new S2InheritedRelief(seed);var old=old(field,new S2InheritedRockMass(seed));
            String name=seed==73?"variable-rock-surface.csv":"variable-rock-seed-"+seed+".csv";
            var rows=Files.readAllLines(Path.of("docs/v5/evidence/variable-rock-v11-2026-11-07",name));
            for(String row:rows.subList(1,rows.size())) {
                var v=row.split(",");var c=old.sample(Integer.parseInt(v[0]),Integer.parseInt(v[1]));
                if(c.bedrockY()!=Double.parseDouble(v[4])||c.coverMetres()!=Double.parseDouble(v[5]))
                    throw new AssertionError("legacy v11 changed: "+seed+" "+v[0]+","+v[1]);
                checked++;
            }
        }
        System.out.println("archived_v11_exact_columns="+checked);
    }
    static void run(boolean newer) {
        var field=new S2InheritedRelief(73);var material=new S2InheritedRockMass(73);
        var old=old(field,material);
        var incision=new S2BedrockRunoffHistory(old,field,material);
        var snow=newer?new S2AlpineSnowHistory(73,incision::sampleSupport):new S2AlpineSnowHistory(73,old::sampleSupport);
        long start=System.nanoTime(),sum=0;
        for(int cz=0;cz<3;cz++)for(int cx=0;cx<3;cx++)for(int z=0;z<16;z++)for(int x=0;x<16;x++)
            sum+=snow.sample(-128+cx*16+x,cz*16+z).topY();
        System.out.println("model="+(newer?"v12":"v11")+" cold_9_chunks_surface_ms="+(System.nanoTime()-start)/1e6+" checksum="+sum);
    }
    public static void main(String[]args)throws Exception {
        legacy();System.out.println("warmup, excluded:");run(false);run(true);
        System.out.println("measured, fresh samplers; no Minecraft:");run(true);run(false);run(false);run(true);
    }
}
