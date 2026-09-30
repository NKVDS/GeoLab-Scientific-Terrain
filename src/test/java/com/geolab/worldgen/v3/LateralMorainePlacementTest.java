package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

public final class LateralMorainePlacementTest {
    private static int checks;
    public static void main(String[] args) {
        var route=new Outlet("test:valley",0,0,400,0,130,100,55);
        var request=new Deposit("test:moraine",100,0,0,30,8,5,Cover.TILL,DepositShape.SCREE_APRON);
        var plan=LateralMorainePlacement.plan(19,request,route,route::value);
        check(plan.body().isPresent(),"U-shaped host has a measured side strip: "+plan.causal().events().getFirst().outcome());
        var body=plan.body().orElseThrow();
        var strip=body.geometry(LateralMorainePlacement.Strip.class);
        for(var s:strip.sections()) {
            check(s.suitable(body.width()),"all five measured sections qualify");
            check(Math.abs(route.value(s.x(),s.z())-s.center())<1e-9,"host measurements preserved");
        }
        check(body.id().equals(request.id()),"same consumer identity");
        near(body.thickness(),request.thickness(),"placement does not invent a larger thickness");
        check(Math.abs(body.z())>request.width(),"not placed across channel center");
        check(plan.equals(LateralMorainePlacement.plan(19,request,route,route::value)),"repeatability");
        for(var e:plan.causal().events())if(e.outcome() instanceof CausalGraph.Accepted a)
            check(a.effects().isEmpty(),"observation grants no material or terrain writes");
        check(LateralMorainePlacement.plan(19,request,route,(x,z)->100).body().isEmpty(),"flat plain is not a valley side");
        boolean missingRejected=false;
        try { LateralMorainePlacement.plan(19,request,null,route::value); }
        catch(IllegalArgumentException expected){missingRejected=true;}
        check(missingRejected,"missing parent is an error, not a geological absence");
        check(LateralMorainePlacement.plan(19,request,route,(x,z)->100+4*Math.abs(z)).body().isEmpty(),"cliff slope rejected");
        var shortRoute=new Outlet("test:short",0,0,60,0,130,100,35);
        check(LateralMorainePlacement.plan(19,request,shortRoute,shortRoute::value).body().isEmpty(),"strip cannot overrun short route");
        var unsupported=LateralMorainePlacement.plan(19,request,route,(x,z)->x>110?100:route.value(x,z));
        check(unsupported.body().isEmpty(),"one supported center cannot excuse missing end support");
        // Rotate both terrain and request: no global-X or origin-dependent placement.
        double a=.73,tx=731,tz=-429,co=Math.cos(a),si=Math.sin(a);
        var rotated=new Outlet(route.id(),tx,tz,tx+400*co,tz+400*si,130,100,route.width());
        var rotatedRequest=new Deposit(request.id(),tx+100*co,tz+100*si,a,30,8,5,Cover.TILL,DepositShape.SCREE_APRON);
        var b=LateralMorainePlacement.plan(19,rotatedRequest,rotated,(x,z)->route.value((x-tx)*co+(z-tz)*si,-(x-tx)*si+(z-tz)*co)).body().orElseThrow();
        near(b.x(),tx+body.x()*co-body.z()*si,"rotation X");
        near(b.z(),tz+body.x()*si+body.z()*co,"rotation Z");
        for(int u=-100;u<=100;u++)for(int v=-100;v<=100;v++) {
            double weight=strip.weight(u/100.0,v/100.0);
            check(Double.isFinite(weight)&&weight>=0,"bounded nonnegative geometry");
            if(Math.abs(u)==100||Math.abs(v)==100)check(weight==0,"zero edge");
        }
        System.out.println("LATERAL_MORAINE_PLACEMENT_TEST_OK checks="+checks+" sections="+strip.sections().size());
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<1e-7,message+" "+a+" != "+b);}
}
