package com.geolab.worldgen.v5;
public class TalusPerformance {
 static double run(boolean newer) {
  var field=new S2InheritedRelief(73);var runoff=new S2RunoffHistory(new S2RockfallHistory(field));
  var slab=new S2DrySlabHistory(field,runoff);
  var talus=new S2TalusRedistribution(slab);
  var snow=newer?new S2AlpineSnowHistory(73,talus::sampleSupport):new S2AlpineSnowHistory(73,slab::sampleSupport);
  long start=System.nanoTime();long sum=0;
  for(int cz=0;cz<3;cz++)for(int cx=0;cx<3;cx++)for(int z=0;z<16;z++)for(int x=0;x<16;x++)sum+=snow.sample(-128+cx*16+x,cz*16+z).topY();
  double elapsed=(System.nanoTime()-start)/1e6;
  System.out.println("model="+(newer?"v10":"v9")+" cold_9_chunks_surface_ms="+elapsed+" checksum="+sum);
  return elapsed;
 }
 public static void main(String[]args){System.out.println("warmup, excluded:");run(false);run(true);System.out.println("measured, fresh samplers; no Minecraft:");run(true);run(false);run(false);run(true);}
}
