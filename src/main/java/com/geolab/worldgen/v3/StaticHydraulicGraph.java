package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finite saturated conductance network with one inlet and equal-head outlets. A static
 * generation-time proxy, not a continuous aquifer or Minecraft fluid simulator.
 * Shared edges are solved once, so overlapping branches do not double-count
 * supply. Unanchored components and nonconvergence are rejected explicitly.
 */
public final class StaticHydraulicGraph {
    public static final int MAX_NODES=4096, MAX_EDGES=12288, MAX_ITERATIONS=2048;
    public record Edge(int a,int b,double conductance){
        public Edge{
            if(a<0||b<0||a==b||!Double.isFinite(conductance)||conductance<=0)
                throw new IllegalArgumentException("Invalid hydraulic edge");
        }
    }
    public static final class Result {
        private final double[] head;
        private final double conductance,residual;
        private final double[] boundaryOutflows;
        private final int iterations;
        private Result(double[] head,double conductance,double residual,int iterations,double[] boundaryOutflows){this.head=head.clone();this.conductance=conductance;this.residual=residual;this.iterations=iterations;this.boundaryOutflows=boundaryOutflows.clone();}
        public double head(int node){return head[node];}
        public double conductance(){return conductance;}
        public double residual(){return residual;}
        public int iterations(){return iterations;}
        public double boundaryOutflow(int node){return boundaryOutflows[node];}
    }
    private StaticHydraulicGraph(){}

    /** Unit inlet head, zero outlet head. The result scales linearly to actual heads. */
    public static Result solve(int nodes,List<Edge> edges,int inlet,int outlet){
        return solve(nodes,edges,inlet,Set.of(outlet));
    }

    /** Outlets must represent the same actual receiving elevation/head. This
     * overload is NOT a solver for arbitrary, differently elevated springs. */
    public static Result solve(int nodes,List<Edge> edges,int inlet,Set<Integer> outlets){
        if(outlets==null||outlets.isEmpty())throw new IllegalArgumentException("Missing receiving boundary");
        outlets=Set.copyOf(outlets);
        if(nodes<2||nodes>MAX_NODES||edges.size()>MAX_EDGES||inlet<0||inlet>=nodes||outlets.contains(inlet)
                ||outlets.stream().anyMatch(o->o<0||o>=nodes))
            throw new IllegalArgumentException("Invalid hydraulic graph dimensions/ports");
        List<List<Integer>> adjacency=new ArrayList<>(nodes);
        for(int i=0;i<nodes;i++)adjacency.add(new ArrayList<>());
        Set<Long> seen=new HashSet<>();
        for(Edge edge:edges){
            if(edge.a>=nodes||edge.b>=nodes)throw new IllegalArgumentException("Edge outside graph");
            long key=((long)Math.min(edge.a,edge.b)<<32)|Math.max(edge.a,edge.b);
            if(!seen.add(key))throw new IllegalArgumentException("Duplicate hydraulic edge");
            adjacency.get(edge.a).add(edge.b);adjacency.get(edge.b).add(edge.a);
        }
        boolean[] reached=new boolean[nodes];int[] queue=new int[nodes];int size=1;queue[0]=inlet;reached[inlet]=true;
        for(int i=0;i<size;i++)for(int next:adjacency.get(queue[i]))if(!reached[next]){reached[next]=true;queue[size++]=next;}
        if(size!=nodes)throw new IllegalArgumentException("Unanchored/disconnected hydraulic component");
        int[] unknown=new int[nodes];Arrays.fill(unknown,-1);int n=0;
        for(int i=0;i<nodes;i++)if(i!=inlet&&!outlets.contains(i))unknown[i]=n++;
        double[] diagonal=new double[n],rhs=new double[n];
        for(Edge e:edges){
            if(unknown[e.a]>=0){diagonal[unknown[e.a]]+=e.conductance;if(e.b==inlet)rhs[unknown[e.a]]+=e.conductance;}
            if(unknown[e.b]>=0){diagonal[unknown[e.b]]+=e.conductance;if(e.a==inlet)rhs[unknown[e.b]]+=e.conductance;}
        }
        double[] x=new double[n],r=rhs.clone(),z=new double[n],p=new double[n];
        for(int i=0;i<n;i++){z[i]=r[i]/diagonal[i];p[i]=z[i];}
        double rz=dot(r,z),norm=Math.sqrt(dot(rhs,rhs));int iterations=0;
        double tolerance=1e-10*Math.max(norm,1e-12);
        while(Math.sqrt(dot(r,r))>tolerance){
            if(++iterations>MAX_ITERATIONS)throw new IllegalStateException("Hydraulic solve did not converge within budget");
            double[] ap=multiply(p,diagonal,unknown,edges);
            double denominator=dot(p,ap);
            if(!(denominator>0)||!Double.isFinite(denominator))throw new IllegalStateException("Hydraulic matrix lost positive definiteness");
            double alpha=rz/denominator;
            for(int i=0;i<n;i++){x[i]+=alpha*p[i];r[i]-=alpha*ap[i];z[i]=r[i]/diagonal[i];}
            double next=dot(r,z),beta=rz==0?0:next/rz;
            for(int i=0;i<n;i++)p[i]=z[i]+beta*p[i];
            rz=next;
        }
        double[] heads=new double[nodes];heads[inlet]=1;
        for(int i=0;i<nodes;i++)if(unknown[i]>=0){
            double value=x[unknown[i]];
            if(!Double.isFinite(value)||value< -1e-7||value>1+1e-7)throw new IllegalStateException("Hydraulic head outside fixed boundaries");
            heads[i]=Math.max(0,Math.min(1,value));
        }
        double inflow=0,outflow=0;double[] residuals=new double[nodes];
        for(Edge e:edges){double flux=e.conductance*(heads[e.a]-heads[e.b]);residuals[e.a]+=flux;residuals[e.b]-=flux;}
        inflow=residuals[inlet];double maxResidual=0;double[] boundaryOutflows=new double[nodes];
        for(int i=0;i<nodes;i++) {
            if(outlets.contains(i)){boundaryOutflows[i]=-residuals[i];outflow+=boundaryOutflows[i];}
            else if(i!=inlet)maxResidual=Math.max(maxResidual,Math.abs(residuals[i]));
        }
        if(!(inflow>0)||!Double.isFinite(inflow)||Math.abs(inflow-outflow)>1e-7*Math.max(1,inflow))
            throw new IllegalStateException("Hydraulic network does not conserve flux");
        return new Result(heads,(inflow+outflow)*.5,maxResidual,iterations,boundaryOutflows);
    }
    private static double[] multiply(double[] x,double[] diagonal,int[] unknown,List<Edge> edges){
        double[] result=new double[x.length];for(int i=0;i<x.length;i++)result[i]=diagonal[i]*x[i];
        for(Edge e:edges){int a=unknown[e.a],b=unknown[e.b];if(a>=0&&b>=0){result[a]-=e.conductance*x[b];result[b]-=e.conductance*x[a];}}
        return result;
    }
    private static double dot(double[] a,double[] b){double result=0;for(int i=0;i<a.length;i++)result+=a[i]*b[i];return result;}
}
