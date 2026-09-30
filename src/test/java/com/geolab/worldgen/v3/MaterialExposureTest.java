package com.geolab.worldgen.v3;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

public final class MaterialExposureTest {
    private static int checks;
    private static Sample surface(String id,Cover cover,boolean wet,boolean opening){
        return new Sample(80.5,wet?82:Double.NaN,70,cover,0,false,
                opening?List.of(new StaticFractureNetwork.Span(80,81,StaticFractureNetwork.Fill.AIR)):List.of(),
                List.of(new MaterialLayer(id,78,80,cover)));
    }
    public static void main(String[] args){
        var rock=new SmallRock("geolab:rock",.25,-.25,.6,4,3,5,true);
        var deposit=new Deposit("geolab:debris",.25,-.25,.6,4,3,5,Cover.SCREE);
        for(var body:List.of(MaterialExposure.Body.of(rock),MaterialExposure.Body.of(deposit))){
            var own=surface(body.id(),body.cover(),false,false);
            var visible=MaterialExposure.observe(body,(x,z)->own);
            check(visible.visible()&&visible.samples()==1&&visible.x()==0&&visible.z()==0,"nearest integer exposed witness");
            check(body.addition(visible.x(),visible.z())>0,"witness inside actual footprint");
            var buried=MaterialExposure.observe(body,(x,z)->surface("younger-fill",Cover.SEDIMENT,false,false));
            check(buried.status()==MaterialExposure.Status.NOT_EXPOSED&&buried.samples()>1,"fully buried small body excluded after complete survey");
            var edge=MaterialExposure.observe(body,(x,z)->x>=2?own:surface("fill",Cover.SEDIMENT,false,false));
            check(edge.visible()&&edge.x()>=2&&edge.samples()>1,"buried centre does not erase exposed edge");
            check(edge.equals(MaterialExposure.observe(body,(x,z)->x>=2?own:surface("fill",Cover.SEDIMENT,false,false))),"deterministic partial-burial witness");
            for(var disqualified:List.of(surface(body.id(),body.cover(),true,false),surface(body.id(),body.cover(),false,true),
                    surface(body.id(),Cover.ROCK,false,false),surface("wrong-owner",body.cover(),false,false),
                    new Sample(81.5,Double.NaN,70,body.cover(),0,false,List.of(),own.materials()),
                    new Sample(80.5,Double.NaN,70,Cover.ROCK,0,false,List.of(),List.of())))
                check(!MaterialExposure.observe(body,(x,z)->disqualified).visible(),"water/opening/wrong cover/wrong owner/stale layer/bare host rejected");
            var compiled=MaterialExposure.compile(831L,body,(x,z)->own);
            check(compiled.observation().equals(visible),"atomic operator preserves witness");
            check(compiled.causal().events().stream().allMatch(e->e.outcome() instanceof CausalGraph.Accepted a&&a.effects().isEmpty()),"read-only observation has no material/terrain effects");
            try{MaterialExposure.observe(body,(x,z)->null);throw new AssertionError("null sampler result swallowed");}
            catch(IllegalArgumentException expected){checks++;}
        }
        var calls=new AtomicInteger();
        var large=MaterialExposure.Body.of(new Deposit("large",0,0,0,30,30,5,Cover.SCREE));
        var unknown=MaterialExposure.observe(large,(x,z)->{calls.incrementAndGet();return surface("fill",Cover.SEDIMENT,false,false);});
        check(unknown.status()==MaterialExposure.Status.BUDGET_EXHAUSTED&&calls.get()==MaterialExposure.MAX_SAMPLES,"sample budget is explicit unknown, not absence");
        calls.set(0);
        for(var d:List.of(new Deposit("huge",0,0,0,100,100,5,Cover.SCREE),new Deposit("outside",30_000_000,0,0,4,3,5,Cover.SCREE))){
            var o=MaterialExposure.observe(MaterialExposure.Body.of(d),(x,z)->{calls.incrementAndGet();return surface(d.id(),d.cover(),false,false);});
            check(!o.visible()&&o.samples()==0,"out-of-budget/world rejected before sampling");
        }
        check(calls.get()==0,"no out-of-world callback");
        var below=surface("rock",Cover.ERRATIC,false,false);
        check(MaterialExposure.ownsTop(new Sample(below.surface(),Double.NaN,70,Cover.ERRATIC,0,false,
                List.of(new StaticFractureNetwork.Span(70,75,StaticFractureNetwork.Fill.AIR)),below.materials()),"rock",Cover.ERRATIC),"underground opening does not erase solid top");
        System.out.println("MATERIAL_EXPOSURE_TEST_OK checks="+checks);
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
