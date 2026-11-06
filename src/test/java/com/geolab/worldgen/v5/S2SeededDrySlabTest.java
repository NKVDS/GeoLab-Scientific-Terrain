package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Fixed natural witnesses selected by a bounded inherited-slope survey, not spawn/world templates. */
public final class S2SeededDrySlabTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        int[][] cases={{0,-64,-16},{73,-32,0},{74,-32,64}};
        var csv=new StringBuilder("x,z,old_rock,old_cover,new_rock,new_cover,old_top,new_top\n");
        for(var witness:cases) {
            int seed=witness[0],gx=witness[1],gz=witness[2];
            var inherited=new S2InheritedRelief(seed);
            var before=new S2RunoffHistory(new S2RockfallHistory(inherited));
            var after=new S2DrySlabHistory(inherited,before);
            S2DrySlabHistory.Source source=(x,z)->new S2DrySlabHistory.Frozen(before.sample(x*4,z*4),inherited.elevation(x*4.,z*4.)-2);
            var p=S2DrySlabHistory.evolve(source,gx,gz,17,17,()->false);
            var overlap=S2DrySlabHistory.evolve(source,gx+8,gz+8,9,9,()->false);
            int events=0,changed=0; double maxCut=0,maxRise=0;
            for(int z=gz;z<=gz+16;z++)for(int x=gx;x<=gx+16;x++) {
                var n=p.node(x,z); if(n.outgoing()!=null)events++;
                maxCut=Math.max(maxCut,n.frozen().bedrockY()-n.bedrockY());
                maxRise=Math.max(maxRise,n.bedrockY()+n.coverMetres()-n.frozen().bedrockY()-n.frozen().coverMetres());
                var actual=after.sample(x*4,z*4);
                near(actual.bedrockY(),n.bedrockY()); near(actual.coverMetres(),n.coverMetres());
                if(x>=gx+8 && z>=gz+8)check(n.equals(overlap.node(x,z)),"actual seeded window overlap identical");
                if(n.outgoing()!=null) {
                    check(n.outgoing().factorOfSafety()<1,"actual unstable source");
                    check(n.bedrockY()>=n.frozen().rockFloorY(),"no second spending below inherited rock floor");
                }
            }
            for(int z=gz*4;z<(gz+16)*4;z++)for(int x=gx*4;x<(gx+16)*4;x++) {
                var a=before.sample(x,z);var b=after.sample(x,z);
                if(a.surfaceTop()!=b.surfaceTop())changed++;
                check(b.rockTop()>=-64 && b.surfaceTop()<320,"native height range");
                check(b.coverMetres()>=0,"nonnegative material");
                check(b.bedrockY()>=inherited.elevation(x,z)-2-1e-12,"interpolated surface also respects finite layer");
                if(seed==73 && args.length>0)csv.append(String.format(Locale.ROOT,"%d,%d,%.17g,%.17g,%.17g,%.17g,%d,%d%n",
                        x,z,a.bedrockY(),a.coverMetres(),b.bedrockY(),b.coverMetres(),a.surfaceTop(),b.surfaceTop()));
            }
            check(events>0 && changed>0 && maxCut>1 && maxRise>1,"actual metre-scale terrain modification");
            // Same runtime composition used by v9: snow is recomputed on the changed terrain.
            var snow=new S2AlpineSnowHistory(seed,after::sampleSupport);
            var snowColumn=snow.sample(gx*4,gz*4);
            check(snowColumn.terrain().equals(after.sample(gx*4,gz*4)),"snow uses new terrain");
            check(snowColumn.topY()<320,"snow projection height range");
            var freshField=new S2InheritedRelief(seed);
            var fresh=new S2DrySlabHistory(freshField,new S2RunoffHistory(new S2RockfallHistory(freshField)));
            for(int z=gz*4+64;z>=gz*4;z-=8)for(int x=gx*4+64;x>=gx*4;x-=8)
                check(after.sample(x,z).equals(fresh.sample(x,z)),"request order/cache independence");
            System.out.println("seed="+seed+" grid="+gx+","+gz+" area_m=64x64 events="+events
                    +" changed_surface_columns="+changed+" maximum_rock_cut_m="+maxCut+" maximum_surface_rise_m="+maxRise);
        }
        if(args.length>0)Files.writeString(Path.of(args[0]),csv);
        System.out.println("S2SeededDrySlabTest checks="+checks);
    }
    private static void near(double a,double b){check(Math.abs(a-b)<1e-10,a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
