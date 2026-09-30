package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.v3.StaticSnowPlan.*;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class StaticSnowPlanTest {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        Climate c=new Climate(.8,180,0);
        Surface shelf=new Surface(230,0,0,-12,30);
        double sheltered=retention(shelf,c,1,6);
        check(sheltered>.8&&sheltered<=1,"sheltered shelf preserves most of its allocated budget");
        near(retention(shelf,new Climate(0,180,0),1,6),sheltered,"preservation is separate from the source budget");
        near(retention(shelf,c,0,6),0,"private retention parameter consumed");
        check(retention(shelf,c,.5,6)<sheltered,"retention intensity consumed");
        near(retention(shelf,c,1,3),sheltered,"layer capacity is applied to depth, not preservation fraction");
        near(retention(shelf,new Climate(.4,180,0),1,6),sheltered,"supply is consumed by the transport module only");
        check(retention(shelf,new Climate(.8,260,0),1,6)<sheltered,"reference elevation consumed");
        check(retention(new Surface(130,0,0,-12,30),c,1,6)<sheltered,"altitude response not a uniform cutoff");
        near(retention(new Surface(230,2,0,-12,30),c,1,6),0,"steep face sheds snapshot snow");
        check(retention(new Surface(230,0,0,20,0),c,1,6)<.3,"exposed convex ridge can stay bare at same height");
        check(retention(new Surface(230,0,0,-12,0),c,1,6)<sheltered,"upwind shelter consumed");
        check(retention(new Surface(230,0,.4,-20,30),c,1,6)>retention(new Surface(230,0,-.4,-20,30),c,1,6),"fixed solar aspect consumed");
        Surface windward=new Surface(230,.4,0,0,10);
        check(retention(windward,new Climate(.8,180,Math.PI),1,6)>retention(windward,c,1,6),"wind direction consumed independently of joints");
        expectInvalid(()->new Climate(Double.NaN,180,0));
        expectInvalid(()->new Surface(230,Double.POSITIVE_INFINITY,0,0,0));
        expectInvalid(()->retention(shelf,c,1,9));
        var absent=new StaticSnowPlan(77,(x,z)->230,(x,z)->new Climate(0,180,0));
        near(absent.layers(0,0,230,false),0,"zero-snow patch is legal and deterministic");
        var plan=new StaticSnowPlan(77,StaticSnowPlanTest::terrain,(x,z)->c);
        for(int z=-16;z<=16;z++)for(int x=-16;x<=16;x++){
            int layers=plan.layers(x,z,terrain(x,z),false);
            check(layers>=0&&layers<=6,"native snow layer range");
            near(plan.layers(x,z,terrain(x,z),true),0,"water mask excludes terrestrial snow");
            near(plan.layers(x,z,terrain(x,z)+10,false),0,"unresolved protrusion excludes snow");
        }
        for(int boundary:new int[]{-16,-8,0,8,16})for(double z=-7;z<=7;z+=.5){
            var left=plan.compile(boundary-1,(int)Math.floor(z)).patch();
            var right=plan.compile(boundary,(int)Math.floor(z)).patch();
            near(left.potential(boundary,z),right.potential(boundary,z),"shared patch edge has identical depth potential");
        }
        var original=plan.compile(-5,-5);
        int layers=plan.layers(-5,-5,terrain(-5,-5),false);
        for(int i=0;i<2200;i++)plan.compile(64+i*8,40);
        check(original.equals(plan.compile(-5,-5)),"cache eviction does not alter event or patch");
        near(layers,plan.layers(-5,-5,terrain(-5,-5),false),"cache eviction preserves realized intent");
        check(original.causal().events().getFirst().event().specId().equals("geolab:retained_snow"),"module executes registered typed event");
        check(original.causal().events().getFirst().outcome() instanceof CausalGraph.Accepted,"real output accepted");
        var action=(CausalGraph.Accepted)original.causal().events().getFirst().outcome();
        check(action.effects().stream().allMatch(e->e.channel()==CausalGraph.Channel.MATERIAL),"snow cannot change bedrock or hydrology");
        testSchema(shelf,c);
        ridgeIntegration();
        integration();
        System.out.println("STATIC_SNOW_PLAN_TEST_OK assertions="+assertions);
    }
    private static void ridgeIntegration(){
        var east=new StaticSnowPlan(77,StaticSnowPlanTest::ridge,(x,z)->new Climate(1,180,0));
        var west=new StaticSnowPlan(77,StaticSnowPlanTest::ridge,(x,z)->new Climate(1,180,Math.PI));
        int eastLee=0,eastWindward=0,westLee=0,westWindward=0,max=0,adjacent=0;
        for(int z=-24;z<=24;z++)for(int x=-64;x<=64;x++){
            int a=east.layers(x,z,ridge(x,z),false),b=west.layers(x,z,ridge(x,z),false);
            max=Math.max(max,a);
            if(x>0){eastLee+=a;westWindward+=b;}else if(x<0){eastWindward+=a;westLee+=b;}
            if(a>0&&east.layers(x+1,z,ridge(x+1,z),false)>0)adjacent++;
        }
        System.out.println("STATIC_SNOW_RIDGE eastLee="+eastLee+" eastWindward="+eastWindward+" westLee="+westLee+" westWindward="+westWindward+" maxLayers="+max+" adjacent="+adjacent);
        check(eastLee>0&&westLee>0,"both wind scenarios produce visible lee snow");
        check(eastLee>5*eastWindward&&westLee>5*westWindward,"realized layers reverse with the wind, not the texture");
        check(max>=2&&adjacent>100,"drifts are connected patches with thin and thicker portions");
        var flat=new StaticSnowPlan(77,(x,z)->260,(x,z)->new Climate(1,180,0));
        for(int x=-16;x<=16;x++)near(flat.layers(x,0,260,false),0,"default supply does not blanket an unsheltered flat");
    }
    private static double ridge(double x,double z){return 230+24*Math.exp(-x*x/(18*18));}
    private static void integration() throws Exception {
        var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        var model=new ScientificTerrainV3(19870423,"typical_landscape",atlas);
        int[] histogram=new int[7];List<int[]> snowPoints=new ArrayList<>();
        double maxIncoming=0,maxPotential=0,maxRetained=0;int sinks=0;String best="";
        for(int rz=-1;rz<=0;rz++)for(int rx=-1;rx<=0;rx++){
            var site=model.site(rx,rz);
            for(int dz=-96;dz<=96;dz+=8)for(int dx=-96;dx<=96;dx+=8){
                int x=(int)site.x()+dx,z=(int)site.z()+dz;
                double bed=model.dryHeight(x,z);int count=model.snow().layers(x,z,bed,false);
                histogram[count]++;
                var budget=model.snow().transport().settle(new WindSnowTransport.Key(Math.floorDiv(x,8),Math.floorDiv(z,8)));
                maxIncoming=Math.max(maxIncoming,budget.incoming());maxRetained=Math.max(maxRetained,budget.retained());if(budget.incoming()>0)sinks++;
                double potential=model.snow().compile(x,z).patch().potential(x,z);
                if(potential>maxPotential){maxPotential=potential;best=x+","+z+" height="+bed+" supply="+atlas.conditions(x,z).modernSnow()+" budget="+budget;}
                if(count>0&&snowPoints.size()<24)snowPoints.add(new int[]{x,z});
            }
        }
        System.out.println("STATIC_SNOW_TERRAIN_HISTOGRAM "+java.util.Arrays.toString(histogram));
        System.out.println("STATIC_SNOW_DIAGNOSTIC sinks="+sinks+" maxIncoming="+maxIncoming+" maxRetained="+maxRetained+" maxPotential="+maxPotential+" best="+best);
        int total=java.util.Arrays.stream(histogram).sum();
        check(histogram[0]>.8*total&&histogram[1]>0,"sampled alpine terrain remains mostly bare with nonzero snow");
        int realized=0;
        for(var p:snowPoints){
            var sample=model.sample(p[0],p[1]);
            near(sample.surface(),model.dryHeight(p[0],p[1]),"snow does not raise host or a lake dam");
            near(sample.snowLayers(),model.snow().layers(p[0],p[1],sample.surface(),sample.wet()),"accepted snow consumed by production sample");
            if(sample.snowLayers()>0)realized++;
        }
        check(realized>0,"snow survives actual wet mask");
        // The terrain owner and snow cache share a monitor: callbacks may ask
        // for materials while targets hold the terrain lock. Verify both paths.
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var tasks=List.<java.util.concurrent.Callable<Boolean>>of(()->{model.targets(0,0);return true;},()->{for(var p:snowPoints)model.snow().compile(p[0]+32,p[1]+32);return true;});
            for(var f:pool.invokeAll(tasks,90,java.util.concurrent.TimeUnit.SECONDS))check(!f.isCancelled()&&f.get(),"concurrent plan/target callbacks complete without lock inversion");
        } finally { pool.shutdownNow(); }
    }
    private static void testSchema(Surface surface,Climate climate){
        var terrain=new SurfacePatch(java.util.Collections.nCopies(4,surface));
        var climates=new ClimatePatch(java.util.Collections.nCopies(4,climate));
        var corners=new ArrayList<WindSnowTransport.Settlement>();
        for(int i=0;i<4;i++)corners.add(new WindSnowTransport.Settlement(new WindSnowTransport.Key(i%2,i/2),.5,.2,.3,5.8,6,0,List.of("geolab:test/donor/"+i)));
        var budget=new BudgetPatch(corners);
        var inputs=Map.of("surface",new CausalGraph.Ref("geolab:test","surface"),"climate",new CausalGraph.Ref("geolab:test","climate"),"budget",new CausalGraph.Ref("geolab:test","budget"));
        var facts=Map.of(new CausalGraph.Ref("geolab:test","surface"),new CausalGraph.External(SURFACE,terrain),new CausalGraph.Ref("geolab:test","climate"),new CausalGraph.External(CLIMATE,climates),new CausalGraph.Ref("geolab:test","budget"),new CausalGraph.External(BUDGET,budget));
        var compiler=new CausalGraph(List.of(spec()));
        var bounds=new CausalGraph.Bounds(0,-64,0,8,320,8);
        var events=new ArrayList<CausalGraph.Event>();
        for(double scale:new double[]{.5,1})events.add(new CausalGraph.Event("geolab:test/"+events.size(),"geolab:retained_snow","geolab:test",inputs,Map.of("retention_scale",scale,"max_layers",6.0),bounds,1));
        var outcomes=compiler.evaluate(77,1,events,facts).events();
        var a=(Patch)((CausalGraph.Accepted)outcomes.get(0).outcome()).facts().get("patch");
        var b=(Patch)((CausalGraph.Accepted)outcomes.get(1).outcome()).facts().get("patch");
        check(a.potential(4,4)<b.potential(4,4),"declared event parameter changes actual patch");
        var capped=new CausalGraph.Event("geolab:test/cap","geolab:retained_snow","geolab:test",inputs,Map.of("retention_scale",1.0,"max_layers",2.0),bounds,1);
        var cap=(Patch)((CausalGraph.Accepted)compiler.evaluate(77,1,List.of(capped),facts).events().getFirst().outcome()).facts().get("patch");
        near(cap.potential(4,4),2,"private layer cap changes accepted depth");
        var bad=new CausalGraph.Event("geolab:test/bad","geolab:retained_snow","geolab:test",inputs,Map.of("retention_scale",1.0,"max_layers",2.5),bounds,1);
        expectInvalid(()->compiler.evaluate(77,1,List.of(bad),facts));
        var shuffled=new ArrayList<>(corners);java.util.Collections.swap(shuffled,0,1);
        var wrongFacts=new java.util.HashMap<>(facts);
        wrongFacts.put(new CausalGraph.Ref("geolab:test","budget"),new CausalGraph.External(BUDGET,new BudgetPatch(shuffled)));
        expectInvalid(()->compiler.evaluate(77,1,List.of(capped),wrongFacts));
        expectInvalid(()->new Patch("geolab:bad",0,0,terrain,List.of(1.0,-1.0,1.0,1.0),6));
        expectInvalid(()->new Patch("geolab:bad",0,0,terrain,List.of(1.0,Double.NaN,1.0,1.0),6));
        expectInvalid(()->new Patch("geolab:bad",0,0,terrain,List.of(1.0,7.0,1.0,1.0),6));
        expectInvalid(()->new Patch("geolab:bad",1,0,terrain,List.of(1.0,1.0,1.0,1.0),6));
    }
    private static double terrain(double x,double z){return 230+.008*x*x+.002*z*z;}
    private static void expectInvalid(Runnable r){boolean caught=false;try{r.run();}catch(IllegalArgumentException expected){caught=true;}check(caught,"invalid input rejected");}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<1e-8,message);}
    private static void check(boolean v,String message){assertions++;if(!v)throw new AssertionError(message);}
}
