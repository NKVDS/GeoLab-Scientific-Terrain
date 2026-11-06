package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class S2SeededTalusTest {
    private static int checks;
    public static void main(String[]args)throws Exception {
        int[][] cases={{0,-64,-16},{73,-32,0},{74,-32,64}};
        var csv=new StringBuilder("x,z,old_rock,old_cover,new_rock,new_cover,old_top,new_top\n");
        for(var witness:cases) {
            int seed=witness[0],gx=witness[1],gz=witness[2];
            var field=new S2InheritedRelief(seed);
            var slab=new S2DrySlabHistory(field,new S2RunoffHistory(new S2RockfallHistory(field)));
            var talus=new S2TalusRedistribution(slab);
            S2TalusRedistribution.Source source=(x,z)->slab.sample(x*4,z*4);
            var patch=S2TalusRedistribution.evolve(source,gx,gz,17,17,()->false);
            var overlap=S2TalusRedistribution.evolve(source,gx+8,gz+8,9,9,()->false);
            for(int z=gz;z<=gz+16;z++)for(int x=gx;x<=gx+16;x++) {
                var n=patch.node(x,z);var column=talus.sample(x*4,z*4);
                check(column.bedrockY()==n.initial().bedrockY(),"bedrock unchanged at process node");
                near(column.coverMetres(),n.coverMetres(),1e-10);
                near(n.initial().coverMetres()*10.4+n.incomingSolidCubicMetres()-n.outgoingSolidCubicMetres(),n.coverMetres()*10.4,1e-10);
                if(x>=gx+8&&z>=gz+8)check(n.equals(overlap.node(x,z)),"same history across independent window");
            }
            int changed=0,spread=0;double maximumLowering=0,maximumRise=0,oldMaximumCover=0,newMaximumCover=0;
            for(int z=gz*4;z<(gz+16)*4;z++)for(int x=gx*4;x<(gx+16)*4;x++) {
                var a=slab.sample(x,z);var b=talus.sample(x,z);
                check(a.bedrockY()==b.bedrockY(),"continuous actual rock surface unchanged");
                check(b.coverMetres()>=0 && b.surfaceTop()<320,"finite native cover");
                if(a.surfaceTop()!=b.surfaceTop())changed++;
                if(a.coverMetres()<.25 && b.coverMetres()>=.5)spread++;
                maximumLowering=Math.max(maximumLowering,a.coverMetres()-b.coverMetres());
                maximumRise=Math.max(maximumRise,b.coverMetres()-a.coverMetres());
                oldMaximumCover=Math.max(oldMaximumCover,a.coverMetres());newMaximumCover=Math.max(newMaximumCover,b.coverMetres());
                if(seed==73&&args.length>0)csv.append(String.format(Locale.ROOT,"%d,%d,%.17g,%.17g,%.17g,%.17g,%d,%d%n",
                        x,z,a.bedrockY(),a.coverMetres(),b.bedrockY(),b.coverMetres(),a.surfaceTop(),b.surfaceTop()));
            }
            check(changed>0 && spread>0,"actual visible redistribution and newly covered surface");
            var snow=new S2AlpineSnowHistory(seed,talus::sampleSupport);
            check(snow.sample(gx*4,gz*4).terrain().equals(talus.sample(gx*4,gz*4)),"v10 snow sits on updated cover");
            var otherField=new S2InheritedRelief(seed);
            var fresh=new S2TalusRedistribution(new S2DrySlabHistory(otherField,new S2RunoffHistory(new S2RockfallHistory(otherField))));
            for(int z=gz*4+64;z>=gz*4;z-=16)for(int x=gx*4+64;x>=gx*4;x-=16)
                check(talus.sample(x,z).equals(fresh.sample(x,z)),"reverse order/fresh cache identity");
            System.out.println("seed="+seed+" grid="+gx+","+gz+" changed_surface_columns="+changed+" newly_covered_columns="+spread
                    +" max_cover_lowering_m="+maximumLowering+" max_cover_rise_m="+maximumRise
                    +" max_cover_before_m="+oldMaximumCover+" max_cover_after_m="+newMaximumCover);
        }
        if(args.length>0)Files.writeString(Path.of(args[0]),csv);
        System.out.println("S2SeededTalusTest checks="+checks);
    }
    private static void near(double a,double b,double t){check(Math.abs(a-b)<=t,a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
