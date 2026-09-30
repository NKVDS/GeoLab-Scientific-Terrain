package com.geolab.worldgen.v3;

import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import static com.geolab.worldgen.v3.StaticHydraulicGraph.*;

public final class StaticHydraulicGraphTest {
    private static int assertions;
    public static void main(String[] args){
        var line=solve(3,List.of(new Edge(0,1,2),new Edge(1,2,2)),0,2);
        near(line.conductance(),1,"series resistance");near(line.head(1),.5,"middle head");
        var unequal=solve(3,List.of(new Edge(0,1,1),new Edge(1,2,3)),0,2);
        near(unequal.conductance(),.75,"unequal series conductance");near(unequal.head(1),.25,"unequal heads");
        var parallel=solve(4,List.of(new Edge(0,1,1),new Edge(1,3,1),new Edge(0,2,1),new Edge(2,3,1)),0,3);
        near(parallel.conductance(),1,"parallel branches");
        // Common trunk resistance 1, two downstream branches of resistance 2:
        // equivalent = 1/(1+1) = .5, NOT summing two full-path 1/3 values.
        var shared=solve(5,List.of(new Edge(0,1,1),new Edge(1,2,1),new Edge(2,4,1),new Edge(1,3,1),new Edge(3,4,1)),0,4);
        near(shared.conductance(),.5,"shared trunk not counted twice");
        near(shared.head(1),.5,"trunk split head");near(shared.residual(),0,"interior Kirchhoff residual");
        for(int size:new int[]{4,16,80,240}){
            List<Edge> edges=new ArrayList<>();for(int i=0;i<size-1;i++)edges.add(new Edge(i,i+1,1));
            var solved=solve(size,edges,0,size-1);near(solved.conductance(),1.0/(size-1),"long chain conductance");
            for(int i=0;i<size;i++)near(solved.head(i),1-i/(size-1.0),"linear exact chain");
            Collections.reverse(edges);near(solve(size,edges,0,size-1).conductance(),solved.conductance(),"input order tolerance");
        }
        rejects(()->solve(3,List.of(new Edge(0,1,1)),0,1),"unanchored node");
        rejects(()->solve(2,List.of(new Edge(0,1,1),new Edge(1,0,1)),0,1),"duplicate edge");
        rejects(()->new Edge(0,1,Double.NaN),"nan conductance");
        rejects(()->new Edge(0,1,0),"nonpositive conductance");
        System.out.println("STATIC_HYDRAULIC_GRAPH_TEST_OK assertions="+assertions);
    }
    private static void near(double a,double b,String message){assertions++;if(Math.abs(a-b)>1e-7)throw new AssertionError(message+" "+a+" != "+b);}
    private static void rejects(Runnable action,String message){try{action.run();}catch(IllegalArgumentException expected){assertions++;return;}throw new AssertionError(message);}
}
