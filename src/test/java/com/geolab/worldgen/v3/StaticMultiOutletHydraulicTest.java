package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.util.Collections;
import static com.geolab.worldgen.v3.StaticHydraulicGraph.*;

public final class StaticMultiOutletHydraulicTest {
    private static int checks;
    public static void main(String[] args) {
        // Shared unit-resistance trunk, two receiving branches of resistance 1
        // and 2. Equivalent conductance is 1/(1+2/3)=.6, not 1/2+1/3.
        var edges=List.of(new Edge(0,1,1),new Edge(1,2,1),new Edge(1,3,.5));
        var r=solve(4,edges,0,Set.of(2,3));
        near(r.conductance(),.6,"shared trunk counted once");near(r.head(1),.4,"junction head");
        near(r.boundaryOutflow(2),.4,"first port fraction");near(r.boundaryOutflow(3),.2,"second port fraction");
        near(r.boundaryOutflow(2)+r.boundaryOutflow(3),r.conductance(),"outlets sum to single inlet");
        near(r.head(2),0,"first boundary");near(r.head(3),0,"second boundary");near(r.residual(),0,"internal conservation");
        for(int i:new int[]{0,1})near(r.boundaryOutflow(i),0,"non-outlet does not grant supply");
        var reversed=new ArrayList<>(edges);Collections.reverse(reversed);
        var other=solve(4,reversed,0,Set.of(3,2));
        for(int i=0;i<4;i++){near(other.head(i),r.head(i),"order invariant heads");near(other.boundaryOutflow(i),r.boundaryOutflow(i),"order invariant flow");}
        var old=solve(4,edges,0,2);var singleton=solve(4,edges,0,Set.of(2));
        near(old.conductance(),singleton.conductance(),"singleton compatibility");
        for(int i=0;i<4;i++)near(old.head(i),singleton.head(i),"singleton heads");
        // No unknown nodes also works: neither outlet becomes an extra source.
        var direct=solve(3,List.of(new Edge(0,1,2),new Edge(0,2,3)),0,Set.of(1,2));
        near(direct.conductance(),5,"all boundaries");
        rejects(()->solve(4,edges,0,Set.of()),"empty outlets");rejects(()->solve(4,edges,0,Set.of(0,2)),"inlet also outlet");
        rejects(()->solve(4,edges,0,Set.of(4)),"outside outlet");rejects(()->solve(4,edges,0,Set.of(-1)),"negative outlet");
        System.out.println("STATIC_MULTI_OUTLET_HYDRAULIC_TEST_OK checks="+checks);
    }
    private static void near(double a,double b,String message){checks++;if(Math.abs(a-b)>1e-8)throw new AssertionError(message+": "+a+" / "+b);}
    private static void rejects(Runnable action,String message){try{action.run();}catch(IllegalArgumentException expected){checks++;return;}throw new AssertionError(message);}
}
