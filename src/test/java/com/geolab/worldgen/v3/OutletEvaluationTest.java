package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import static com.geolab.worldgen.v3.ScientificTerrainV3.Outlet;
import static com.geolab.worldgen.v3.ValleyLongProfile.*;

/** Frozen pre-optimization formula as a numerical compatibility oracle.
 * Timing is diagnostic only: correctness never depends on a speed threshold. */
public final class OutletEvaluationTest {
    private static int checks;
    private static volatile double sink;
    private record Probe(Outlet outlet,double x,double z) {}
    public static void main(String[] args){
        Grade steps=new Grade("geolab:steps",Kind.ROCK_BAR_STEPS,List.of(new Knot(0,0),new Knot(.18,.05),
                new Knot(.29,.39),new Knot(.58,.44),new Knot(.69,.87),new Knot(1,1)));
        Grade hanging=new Grade("geolab:hanging",Kind.HANGING_TRIBUTARY,List.of(new Knot(0,0),new Knot(.56,.11),new Knot(.72,.87),new Knot(1,1)));
        var probes=new ArrayList<Probe>();var random=new Random(831L);int index=0;
        for(double span:new double[]{0,.711295306974,Math.nextDown(1.0),1,Math.nextUp(1.0),2,120,500})
            for(Grade grade:new Grade[]{null,steps,hanging})for(double angle:new double[]{0,.731,Math.PI/2})
                for(double origin:new double[]{0,-768,29_999_000}){
                    var outlet=new Outlet("geolab:route/"+index++,origin,-origin,origin+Math.cos(angle)*span,-origin+Math.sin(angle)*span,230,90,12,grade);
                    for(int i=0;i<129;i++){
                        double x=origin+(random.nextDouble()-.5)*(span+200),z=-origin+(random.nextDouble()-.5)*(span+200);
                        probes.add(new Probe(outlet,x,z));
                    }
                    // Endpoints, sampled vertices and half-stations cover local
                    // equal-distance/tie behaviour, not just random off-axis points.
                    for(int i=0;i<=48;i++){var p=outlet.point(i/48.0);probes.add(new Probe(outlet,p[0],p[1]));}
                }
        for(var p:probes){
            double expected=legacy(p.outlet(),p.x(),p.z()),actual=p.outlet().value(p.x(),p.z());
            check(Double.doubleToLongBits(actual)==Double.doubleToLongBits(expected),"outlet result changed: "+p);
        }
        System.out.printf("OUTLET_EVALUATION_TEST_OK checks=%d routes=%d probes=%d%n",checks,index,probes.size());
        if(args.length>0&&args[0].equals("--benchmark")){
            var shaped=probes.stream().filter(p->p.outlet().grade()!=null&&Math.hypot(p.outlet().x1()-p.outlet().x0(),p.outlet().z1()-p.outlet().z0())>=1).toList();
            for(int i=0;i<4;i++){measure(shaped,true);measure(shaped,false);}
            long[] oldTimes=new long[7],newTimes=new long[7];
            for(int i=0;i<7;i++)if(i%2==0){oldTimes[i]=measure(shaped,true);newTimes[i]=measure(shaped,false);}
                else{newTimes[i]=measure(shaped,false);oldTimes[i]=measure(shaped,true);}
            Arrays.sort(oldTimes);Arrays.sort(newTimes);
            System.out.printf("OUTLET_EVALUATION_MICROBENCH probes=%d legacy_median_ms=%.3f optimized_median_ms=%.3f ratio=%.3f checksum=%s NOT_WORLDGEN_SPEEDUP%n",
                    shaped.size(),oldTimes[3]/1e6,newTimes[3]/1e6,(double)oldTimes[3]/newTimes[3],Double.toHexString(sink));
        }
    }
    private static long measure(List<Probe> probes,boolean old){
        long start=System.nanoTime();double sum=0;
        for(int repeat=0;repeat<4;repeat++)for(var p:probes)sum+=old?legacy(p.outlet(),p.x(),p.z()):p.outlet().value(p.x(),p.z());
        sink=sum;return System.nanoTime()-start;
    }
    private static double legacy(Outlet r,double x,double z){
        double dx=r.x1()-r.x0(),dz=r.z1()-r.z0(),length=Math.hypot(dx,dz);
        if(length<1)return r.h0()+100*Math.hypot(x-r.x0(),z-r.z0())/r.width();
        double bend=((r.id().hashCode()&255)/255.0-.5)*length*.35;
        double cx=(r.x0()+r.x1())*.5-dz/length*bend,cz=(r.z0()+r.z1())*.5+dx/length*bend;
        double previousX=r.x0(),previousZ=r.z0(),best=Double.POSITIVE_INFINITY,nearest=Double.POSITIVE_INFINITY;
        int samples=r.grade()==null?8:24;
        for(int i=1;i<=samples;i++){
            double t=(double)i/samples,u=1-t,qx=u*u*r.x0()+2*u*t*cx+t*t*r.x1(),qz=u*u*r.z0()+2*u*t*cz+t*t*r.z1();
            double sx=qx-previousX,sz=qz-previousZ,denom=sx*sx+sz*sz;
            double f=denom<1e-10?0:Math.max(0,Math.min(1,((x-previousX)*sx+(z-previousZ)*sz)/denom));
            double along=(i-1+f)/samples,distance=Math.hypot(x-previousX-f*sx,z-previousZ-f*sz);
            double d=distance/(r.width()*(.8+.4*along));
            double value=r.longitudinalHeight(along)+90*(Math.sqrt(1+d*d)-1);
            if(r.grade()==null)best=Math.min(best,value);
            else if(distance<nearest){nearest=distance;best=value;}
            previousX=qx;previousZ=qz;
        }
        return best;
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
