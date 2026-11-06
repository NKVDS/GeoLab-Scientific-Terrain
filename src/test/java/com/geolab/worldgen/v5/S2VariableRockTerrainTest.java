package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class S2VariableRockTerrainTest {
    private static int checks;
    public static void main(String[]args)throws Exception {
        int allChanged=0;
        for(var witness:new int[][]{{0,-64,-16},{73,-32,0},{74,-32,64}}) {
            int seed=witness[0],gx=witness[1],gz=witness[2];
            var csv=new StringBuilder("x,z,old_rock,old_cover,new_rock,new_cover,old_top,new_top\n");
            var field=new S2InheritedRelief(seed);var materials=new S2InheritedRockMass(seed);
            var frozen=new S2RunoffHistory(new S2RockfallHistory(field));
            var old=new S2TalusRedistribution(new S2DrySlabHistory(field,frozen));
            var slab=new S2DrySlabHistory(field,frozen,materials);var surface=new S2TalusRedistribution(slab);
            S2DrySlabHistory.Source source=(x,z)-> {
                var m=materials.sample(x*4.,z*4.);
                return new S2DrySlabHistory.Frozen(frozen.sample(x*4,z*4),field.elevation(x*4.,z*4.)-m.verticalThicknessMetres(),m.cohesionPa());
            };
            var patch=S2DrySlabHistory.evolve(source,gx,gz,17,17,()->false);
            var overlap=S2DrySlabHistory.evolve(source,gx+8,gz+8,9,9,()->false);
            int events=0,changed=0;double minCut=Double.POSITIVE_INFINITY,maxCut=0,minLayer=4,maxLayer=1;
            for(int z=gz;z<=gz+16;z++)for(int x=gx;x<=gx+16;x++) {
                var n=patch.node(x,z);var sampled=slab.sample(x*4,z*4);
                near(n.bedrockY(),sampled.bedrockY(),1e-10);near(n.coverMetres(),sampled.coverMetres(),1e-10);
                check(n.bedrockY()>=Math.min(n.frozen().bedrockY(),n.frozen().rockFloorY())-1e-12,"local inherited finite stock");
                var m=materials.sample(x*4.,z*4.);minLayer=Math.min(minLayer,m.verticalThicknessMetres());maxLayer=Math.max(maxLayer,m.verticalThicknessMetres());
                if(n.outgoing()!=null) {
                    events++;double cut=n.outgoing().releaseDepthMetres();minCut=Math.min(minCut,cut);maxCut=Math.max(maxCut,cut);
                    near(n.outgoing().factorOfSafety(),S2DrySlabHistory.factorOfSafety(Math.tan(n.outgoing().betaRadians()),
                            n.frozen().bedrockY()-n.frozen().rockFloorY(),m.cohesionPa()),1e-12);
                }
                if(x>=gx+8&&z>=gz+8)check(n.equals(overlap.node(x,z)),"variable-material history independent of cache window");
            }
            for(int z=gz*4;z<(gz+16)*4;z++)for(int x=gx*4;x<(gx+16)*4;x++) {
                var a=old.sample(x,z);var b=surface.sample(x,z);
                if(a.surfaceTop()!=b.surfaceTop())changed++;
                check(b.coverMetres()>=0 && b.rockTop()>=-64 && b.surfaceTop()<320,"finite native column");
                check(b.bedrockY()>=field.elevation(x,z)-4-1e-10,"bounded continuous cumulative rock loss");
                if(args.length>0)csv.append(String.format(Locale.ROOT,"%d,%d,%.17g,%.17g,%.17g,%.17g,%d,%d%n",
                        x,z,a.bedrockY(),a.coverMetres(),b.bedrockY(),b.coverMetres(),a.surfaceTop(),b.surfaceTop()));
            }
            allChanged+=changed;
            if(args.length>0)Files.writeString(seed==73?Path.of(args[0]):Path.of(args[0]).resolveSibling("variable-rock-seed-"+seed+".csv"),csv);
            var snow=new S2AlpineSnowHistory(seed,surface::sampleSupport);
            check(snow.sample(gx*4,gz*4).terrain().equals(surface.sample(gx*4,gz*4)),"v11 snow on actual new terrain");
            var freshField=new S2InheritedRelief(seed);
            var fresh=new S2TalusRedistribution(new S2DrySlabHistory(freshField,new S2RunoffHistory(new S2RockfallHistory(freshField)),new S2InheritedRockMass(seed)));
            for(int z=gz*4+64;z>=gz*4;z-=16)for(int x=gx*4+64;x>=gx*4;x-=16)
                check(surface.sample(x,z).equals(fresh.sample(x,z)),"fresh reverse-order identity");
            if(seed==73) {
                var rows=Files.readAllLines(Path.of("docs/v5/evidence/talus-v10-2026-11-06/talus-surface.csv"));
                for(var row:rows.subList(1,rows.size())) {
                    var v=row.split(",");var actual=old.sample(Integer.parseInt(v[0]),Integer.parseInt(v[1]));
                    check(actual.bedrockY()==Double.parseDouble(v[4]) && actual.coverMetres()==Double.parseDouble(v[5]),"archived v10 surface exactly preserved");
                }
            }
            System.out.println("seed="+seed+" grid="+gx+","+gz+" slab_events="+events+" changed_ground_columns="+changed
                    +" layer_range_m="+minLayer+".."+maxLayer+" active_release_range_m="+(events==0?"none":minCut+".."+maxCut));
        }
        check(allChanged>0,"actual terrain changed, not only metadata");
        System.out.println("S2VariableRockTerrainTest checks="+checks);
    }
    private static void near(double a,double b,double t){check(Math.abs(a-b)<=t,a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
