package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class S2SeededDistributedRunoffTest {
    private static int checks;
    public static void main(String[]args)throws Exception {
        int allCuts=0,allChanged=0;
        for(var witness:new int[][]{{0,-64,-16},{73,-32,0},{74,-32,64},{73,96,96}}) {
            int seed=witness[0],gx=witness[1],gz=witness[2];
            var field=new S2InheritedRelief(seed);var material=new S2InheritedRockMass(seed);
            var frozen=new S2TalusRedistribution(new S2DrySlabHistory(field,
                    new S2RunoffHistory(new S2RockfallHistory(field)),material));
            var old=new S2BedrockRunoffHistory(frozen,field,material);
            var current=new S2BedrockRunoffHistory(frozen,field,material,true);
            S2BedrockRunoffHistory.Source source=(x,z)->new S2BedrockRunoffHistory.Frozen(frozen.sample(x*4,z*4),
                    field.elevation(x*4.,z*4.)-material.sample(x*4.,z*4.).verticalThicknessMetres());
            var p=S2DistributedRunoff.evolve(source,gx,gz,17,17,()->false);
            var overlap=S2DistributedRunoff.evolve(source,gx+8,gz+8,9,9,()->false);
            int cuts=0,changed=0;double maximum=0,detached=0;
            for(int z=gz;z<=gz+16;z++)for(int x=gx;x<=gx+16;x++) {
                var n=p.node(x,z);var b=current.sample(x*4,z*4);
                near(n.bedrockY(),b.bedrockY(),1e-12,"runtime bed matches event ledger");
                near(n.finalCoverMetres(),b.coverMetres(),1e-12,"runtime cover matches event ledger");
                double floor=source.sample(x,z).rockFloorY();
                check(b.bedrockY()>=Math.min(n.frozen().bedrockY(),floor)-1e-12,"remaining shared floor");
                near((b.bedrockY()-n.frozen().bedrockY())*16+(b.coverMetres()-n.frozen().coverMetres())*10.4,
                        n.incomingSolid()-n.outgoingSolid(),1e-10,"solid balance");
                if(n.cutMetres()>0){cuts++;detached+=n.cutMetres()*16;}
                if(x>=gx+8&&z>=gz+8)check(n.equals(overlap.node(x,z)),"overlap identity");
            }
            var csv=new StringBuilder("x,z,old_rock,old_cover,new_rock,new_cover,old_top,new_top\n");
            for(int z=gz*4;z<(gz+16)*4;z++)for(int x=gx*4;x<(gx+16)*4;x++) {
                var a=old.sample(x,z);var b=current.sample(x,z);
                check(b.coverMetres()>=0 && b.bedrockY()<=frozen.sample(x,z).bedrockY()+1e-12,"finite erosion/cover");
                check(b.bedrockY()>=field.elevation(x,z)-4-1e-10,"continuous cumulative 4m stock limit");
                check(b.rockTop()>=-64&&b.surfaceTop()<320,"native vertical bounds");
                if(a.surfaceTop()!=b.surfaceTop())changed++;
                maximum=Math.max(maximum,frozen.sample(x,z).bedrockY()-b.bedrockY());
                if(args.length>0)csv.append(String.format(Locale.ROOT,"%d,%d,%.17g,%.17g,%.17g,%.17g,%d,%d%n",x,z,
                        a.bedrockY(),a.coverMetres(),b.bedrockY(),b.coverMetres(),a.surfaceTop(),b.surfaceTop()));
            }
            if(args.length>0)Files.writeString(Path.of(args[0]).resolveSibling("distributed-"+seed+"-"+gx+"-"+gz+".csv"),csv);
            var rows=Files.readAllLines(Path.of("docs/v5/evidence/bedrock-runoff-v12-2026-11-07/incision-"+seed+"-"+gx+"-"+gz+".csv"));
            for(var row:rows.subList(1,rows.size())) {
                var v=row.split(",");var c=old.sample(Integer.parseInt(v[0]),Integer.parseInt(v[1]));
                check(c.bedrockY()==Double.parseDouble(v[4]) && c.coverMetres()==Double.parseDouble(v[5]),"archived v12 exactly preserved");
            }
            var f=new S2InheritedRelief(seed);var m=new S2InheritedRockMass(seed);
            var fresh=new S2BedrockRunoffHistory(new S2TalusRedistribution(new S2DrySlabHistory(f,
                    new S2RunoffHistory(new S2RockfallHistory(f)),m)),f,m,true);
            for(int z=gz*4+64;z>=gz*4;z-=16)for(int x=gx*4+64;x>=gx*4;x-=16)
                check(current.sample(x,z).equals(fresh.sample(x,z)),"fresh reverse order and cache boundaries");
            var snow=new S2AlpineSnowHistory(seed,current::sampleSupport);
            check(snow.sample(gx*4,gz*4).terrain().equals(current.sample(gx*4,gz*4)),"snow reads new terrain");
            allCuts+=cuts;allChanged+=changed;
            System.out.println("seed="+seed+" grid="+gx+","+gz+" incised_nodes="+cuts+" detached_m3="+detached
                    +" max_cut_m="+maximum+" changed_ground_columns="+changed);
        }
        check(allCuts>0&&allChanged>0,"real seed witnesses need actual generated changes");
        System.out.println("S2SeededDistributedRunoffTest checks="+checks);
    }
    private static void near(double a,double b,double t,String why){check(Math.abs(a-b)<=t,why);}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
