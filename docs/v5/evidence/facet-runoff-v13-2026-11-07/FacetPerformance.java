package com.geolab.worldgen.v5;
/** Fresh surface samplers, including seasonal snow; no Minecraft and no concurrent tests. */
public class FacetPerformance {
    static void run(boolean newer) {
        var field=new S2InheritedRelief(73);var material=new S2InheritedRockMass(73);
        var talus=new S2TalusRedistribution(new S2DrySlabHistory(field,
                new S2RunoffHistory(new S2RockfallHistory(field)),material));
        var incision=new S2BedrockRunoffHistory(talus,field,material,newer);
        var snow=new S2AlpineSnowHistory(73,incision::sampleSupport);
        long start=System.nanoTime(),sum=0;
        for(int cz=0;cz<3;cz++)for(int cx=0;cx<3;cx++)for(int z=0;z<16;z++)for(int x=0;x<16;x++)
            sum+=snow.sample(-128+cx*16+x,cz*16+z).topY();
        System.out.println("model="+(newer?"v13":"v12")+" cold_9_chunks_surface_ms="+(System.nanoTime()-start)/1e6+" checksum="+sum);
    }
    static void worldEdges() {
        var field=new S2InheritedRelief(73);var material=new S2InheritedRockMass(73);
        var talus=new S2TalusRedistribution(new S2DrySlabHistory(field,
                new S2RunoffHistory(new S2RockfallHistory(field)),material));
        var incision=new S2BedrockRunoffHistory(talus,field,material,true);
        var snow=new S2AlpineSnowHistory(73,incision::sampleSupport);
        for(int z:new int[]{-30_000_000,30_000_000})for(int x:new int[]{-30_000_000,30_000_000}) {
            var c=snow.sample(x,z);
            if(c.terrain().rockTop() < -64 || c.topY() >= 320 || c.terrain().coverMetres()<0)
                throw new AssertionError("invalid world edge column");
            System.out.println("world_edge="+x+","+z+" top="+c.topY()+" passed");
        }
    }
    public static void main(String[]args) {
        worldEdges();
        System.out.println("warmup, excluded:");run(false);run(true);
        System.out.println("measured, fresh samplers; no Minecraft:");run(true);run(false);run(false);run(true);
    }
}
