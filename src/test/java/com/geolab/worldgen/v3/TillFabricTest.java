package com.geolab.worldgen.v3;

import java.util.HashSet;
import static com.geolab.worldgen.v3.TillFabric.*;

public final class TillFabricTest {
    private static int checks;
    public static void main(String[] args) {
        var weak=fractions(.1,.8,.9);var resistant=fractions(.9,.2,.3);
        check(weak.matrix()>resistant.matrix(),"comminuted weak source has more matrix");
        check(resistant.clasts()>weak.clasts(),"resistant source retains more clasts");
        var mix=new SourceMix();mix.add(10,.1,.8,.9);mix.add(30,.9,.2,.3);
        var recipe=mix.finish(29,"test:source");
        near(mix.solid(),40,"actual solid sum");
        near(recipe.fractions().matrix(),(10*weak.matrix()+30*resistant.matrix())/40,"volume-weighted matrix");
        near(recipe.fractions().clasts(),(10*weak.clasts()+30*resistant.clasts())/40,"volume-weighted clasts");
        var reversed=new SourceMix();reversed.add(30,.9,.2,.3);reversed.add(10,.1,.8,.9);
        near(reversed.finish(29,"test:source").fractions().matrix(),recipe.fractions().matrix(),"sample order does not choose palette");
        check(new SourceMix().finish(29,"test:empty")==null,"no source means no recipe");
        boolean rejected=false;try{mix.add(-1,.5,.5,.5);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"negative sources rejected");
        var unique=new HashSet<Fractions>();
        for(int r=0;r<=4;r++)for(int j=0;j<=4;j++)for(int i=0;i<=4;i++)unique.add(fractions(r/4.0,j/4.0,i/4.0));
        check(unique.size()>50,"source conditions meaningfully vary recipes");
        for(var f:new Fractions[]{weak,resistant,recipe.fractions()}) {
            var sample=new Recipe("test:source",f,.6,recipe.textureSeed());
            int[] count=new int[4];int adjacentCoarse=0,coarse=0,differentSeed=0,total=0;
            var other=new Recipe(sample.sourceId(),f,.6,sample.textureSeed()+1);
            for(int x=-24;x<24;x++)for(int y=-24;y<24;y++)for(int z=-24;z<24;z++) {
                var g=grain(sample,x,y,z);count[g.ordinal()]++;total++;
                check(g==grain(sample,x,y,z),"repeat coordinate query");
                if(g==Grain.HOST_CLAST||g==Grain.BROKEN_CLAST){
                    coarse++;var next=grain(sample,x+1,y,z);
                    if(next==Grain.HOST_CLAST||next==Grain.BROKEN_CLAST)adjacentCoarse++;
                }
                if(g!=grain(other,x,y,z))differentSeed++;
            }
            check(Math.abs((double)count[0]/total-f.matrix())<.035,"matrix appearance frequency follows source");
            check(Math.abs((double)count[1]/total-f.gravel())<.035,"gravel appearance frequency follows source");
            check(Math.abs((double)coarse/total-f.clasts())<.035,"clast appearance frequency follows source");
            check((double)adjacentCoarse/coarse>f.clasts()+.15,"coarse fragments cluster, not independent speckles");
            check(differentSeed>total/10,"texture is seeded without changing recipe proportions");
            System.out.printf("TILL_FABRIC_SAMPLE matrix=%.3f gravel=%.3f clasts=%.3f adjacency=%.3f%n",(double)count[0]/total,(double)count[1]/total,(double)coarse/total,(double)adjacentCoarse/coarse);
        }
        System.out.println("TILL_FABRIC_TEST_OK checks="+checks+" distinct_recipes="+unique.size());
    }
    private static void check(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    private static void near(double a,double b,String msg){check(Math.abs(a-b)<1e-10,msg);}
}
