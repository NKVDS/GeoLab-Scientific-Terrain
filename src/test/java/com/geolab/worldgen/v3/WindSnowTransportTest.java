package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.v3.WindSnowTransport.*;

public final class WindSnowTransportTest {
    private static int assertions;
    public static void main(String[] args){
        long start=System.nanoTime();
        var settings=Settings.sparseAlpine();
        var forward=new WindSnowTransport(77,k->ridge(k,0,1,false),settings);
        var reverse=new WindSnowTransport(77,k->ridge(k,Math.PI,1,false),settings);
        var lee=new Key(1,0);var windward=new Key(-1,0);
        check(forward.settle(lee).incoming()>0,"lee receives transported snow");
        near(forward.settle(windward).incoming(),0,"windward face is not a snow sink");
        check(reverse.settle(windward).incoming()>0,"wind reversal swaps accumulation side");
        near(reverse.settle(lee).incoming(),0,"old lee becomes windward");
        near(forward.settle(lee).incoming(),reverse.settle(windward).incoming(),"mirrored ridge gives symmetric transport");
        for(int z=-4;z<=4;z++)for(int x=-10;x<=10;x++){
            Key key=new Key(x,z);Transfer t=forward.transfer(key).transfer();
            near(t.precipitation(),t.local()+t.mobile(),"source accounting closes");
            near(t.mobile(),t.received()+t.exported(),"mobile snow has exactly one destination or export");
            check(t.path().size()<=settings.fetchSteps(),"finite fetch");
            for(int i=0;i<t.path().size();i++)check(t.path().get(i).equals(new Key(x+i+1,z)),"path follows downwind lattice including negative coordinates");
            Settlement s=forward.settle(key);double gathered=0;int receipts=0;
            for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++){
                var donor=forward.transfer(new Key(x+dx,z+dz)).transfer();
                if(key.equals(donor.sink())){gathered+=donor.received();receipts++;}
            }
            near(s.incoming(),gathered,"gather matches independently enumerated source destinations");
            check(s.sources().size()==receipts&&s.sources().stream().distinct().count()==receipts,"no duplicate receipt IDs");
            near(s.local()+s.incoming(),s.retained()+s.overflow(),"sink cap accounting closes");
        }
        var none=new WindSnowTransport(77,k->ridge(k,0,0,false),settings);
        near(none.settle(lee).retained(),0,"zero supply cannot create snow");
        var flat=new WindSnowTransport(77,k->node(k,0,0,0,0,1,false),settings);
        near(flat.settle(lee).incoming(),0,"no terrain shelter means no drift sink");
        check(flat.transfer(lee).transfer().exported()>0,"unreceived mobile snow exits local support");
        var wet=new WindSnowTransport(77,k->ridge(k,0,1,k.x()==1),settings);
        near(wet.settle(lee).retained(),0,"lake receives no terrestrial snow");
        near(wet.transfer(lee).transfer().precipitation(),0,"water is not a terrestrial source");
        check(wet.transfer(new Key(0,0)).transfer().sink()==null,"water stops transport instead of jumping the lake");
        near(sinkStrength(node(lee,0,-2,-10,30,1,false)),0,"steep lee is not a stable sink");
        check(forward.transfer(new Key(-6,0)).transfer().sink()==null,"sink beyond fetch cannot collect source");
        check(lee.equals(forward.transfer(new Key(-5,0)).transfer().sink()),"sink at fetch limit is reachable");
        var capped=new WindSnowTransport(77,k->ridge(k,0,1,false),new Settings(1.5,8,1));
        near(capped.settle(lee).retained(),1,"private capacity consumed");
        check(capped.settle(lee).overflow()>0,"excess is recorded, not added over cap");
        var weaker=new WindSnowTransport(77,k->ridge(k,0,1,false),new Settings(.5,6,6));
        near(weaker.settle(lee).incoming(),forward.settle(lee).incoming()*.5,"private supply scales receipts");
        var shorter=new WindSnowTransport(77,k->ridge(k,0,1,false),new Settings(1,2,6));
        check(shorter.settle(lee).incoming()<forward.settle(lee).incoming(),"private fetch limits source area");
        Transfer original=forward.transfer(new Key(-3,0)).transfer();Settlement settled=forward.settle(lee);
        for(int i=0;i<8300;i++)forward.transfer(new Key(i+100,40));
        for(int i=0;i<4100;i++)forward.settle(new Key(i+100,40));
        check(original.equals(forward.transfer(new Key(-3,0)).transfer()),"transfer deterministic after cache eviction");
        check(settled.equals(forward.settle(lee)),"settlement deterministic after cache eviction");
        check(settled.equals(new WindSnowTransport(77,k->ridge(k,0,1,false),settings).settle(lee)),"generation order does not alter snow");
        rejectCorridor();
        rejectBudgets();
        System.out.println("WIND_SNOW_TRANSPORT_TEST_OK assertions="+assertions+" elapsedMs="+(System.nanoTime()-start)/1_000_000);
    }
    private static Node ridge(Key k,double axis,double supply,boolean wet){
        double slope=k.x()<0?.5:k.x()>0?-.5:0;
        double rise=k.x()*Math.cos(axis)>0?24:0;
        return node(k,axis,slope,k.x()==0?12:-8,rise,supply,wet);
    }
    private static Node node(Key k,double axis,double slope,double convex,double rise,double supply,boolean wet){
        return new Node(k,new StaticSnowPlan.Surface(250,slope,0,convex,rise),new StaticSnowPlan.Climate(supply,180,axis),wet);
    }
    private static void rejectCorridor(){
        var key=new Key(0,0);var source=ridge(key,0,1,false);
        var compiler=new CausalGraph(List.of(spec()));
        var sourceRef=new CausalGraph.Ref("geolab:test","source");var corridorRef=new CausalGraph.Ref("geolab:test","corridor");
        var event=new CausalGraph.Event("geolab:test/wind","geolab:wind_snow_transfer","geolab:test",Map.of("source",sourceRef,"corridor",corridorRef),Map.of("supply_scale",1.0,"fetch_steps",2.0),new CausalGraph.Bounds(-24,-64,-24,24,320,24),1);
        for(List<Node> bad:List.of(List.of(ridge(new Key(2,0),0,1,false),ridge(new Key(1,0),0,1,false)),List.of(ridge(new Key(1,0),0,1,false),ridge(new Key(1,0),0,1,false)),List.of(ridge(new Key(1,1),0,1,false),ridge(new Key(2,1),0,1,false)))){
            boolean caught=false;
            try{compiler.evaluate(77,1,List.of(event),Map.of(sourceRef,new CausalGraph.External(SOURCE,source),corridorRef,new CausalGraph.External(CORRIDOR,new Corridor(bad))));}catch(IllegalArgumentException expected){caught=true;}
            check(caught,"reordered, duplicate or off-axis corridor rejected");
        }
    }
    private static void rejectBudgets(){
        var a=new Key(0,0);var b=new Key(1,0);
        invalid(()->new Transfer("geolab:test",a,b,List.of(b),1,.5,1,0));
        invalid(()->new Transfer("geolab:test",a,b,List.of(b),1,.5,.5,.5));
        invalid(()->new Transfer("geolab:test",a,b,List.of(b),Double.NaN,.5,.5,0));
        invalid(()->new Transfer("geolab:test",a,b,List.of(b,b),1,.5,.5,0));
        invalid(()->new Transfer("geolab:test",a,b,List.of(a),1,.5,.5,0));
        invalid(()->new Settlement(a,1,.5,.5,1,1.5,0,List.of()));
        invalid(()->new Settlement(a,1,.5,.5,1,1.5,0,List.of("a","a")));
        invalid(()->new Settlement(a,1,.5,.5,1,2,0,List.of("a")));
        invalid(()->new Settlement(a,1,.5,.5,1,1.5,Double.POSITIVE_INFINITY,List.of("a")));
        invalid(()->new Settlement(a,1,.5,.5,-1,0,0,List.of()));
    }
    private static void invalid(Runnable action){boolean caught=false;try{action.run();}catch(IllegalArgumentException expected){caught=true;}check(caught,"malformed module budget rejected");}
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-8,why);}
    private static void check(boolean result,String why){assertions++;if(!result)throw new AssertionError(why);}
}
