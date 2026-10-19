package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/** Bitwise regression against an independently preserved pre-optimization evaluator.
 * Pure Java model checks and optional focused timing; no Minecraft runtime claim. */
public final class NaturalTerrainFieldEquivalenceTest {
    private static int checks;
    private static volatile double timingSink;

    public static void main(String[] args) throws Exception {
        Random random=new Random(0x6544b739c2d09a1fL);
        List<Long> seeds=new ArrayList<>(List.of(0L,1L,-1L,Long.MIN_VALUE,Long.MAX_VALUE,7L,-932_019L,440088799599254137L));
        for(int i=0;i<8;i++)seeds.add(random.nextLong());
        for(long seed:seeds)for(boolean remediation:new boolean[]{false,true}) {
            var original=new OriginalField(seed,true,remediation);
            var optimized=new NaturalTerrainField(seed,true,remediation,true);
            var unpruned=new NaturalTerrainField(seed,true,remediation,false);
            equal(original.fingerprint,optimized.fingerprint(),"field fingerprint");
            List<Point> points=points(original,random);
            for(Point point:points){compare(original,optimized,point);compare(original,unpruned,point);}
            var flatOriginal=new OriginalField(seed,false,remediation);
            var flatOptimized=new NaturalTerrainField(seed,false,remediation,true);
            equal(flatOriginal.fingerprint,flatOptimized.fingerprint(),"flat fingerprint");
            for(int i=0;i<points.size();i+=5)compare(flatOriginal,flatOptimized,points.get(i));
            for(long sx:new long[]{Long.MIN_VALUE,-65,-64,-1,0,1,64,65,Long.MAX_VALUE}) {
                long sz=~sx;
                var expected=original.site(new SiteKey(sx,sz));
                var actual=optimized.site(new NaturalTerrainField.SiteKey(sx,sz));
                bits(expected.x(),actual.x(),"site x");bits(expected.z(),actual.z(),"site z");
                control(expected.control(),actual.control(),"site control");
                equal(expected.fingerprint(),actual.fingerprint(),"site fingerprint");
            }
        }
        cacheEvictionAndOrder();
        concurrentOrder();
        invalidInputs();
        System.out.println("NATURAL_TERRAIN_FIELD_EQUIVALENCE_TEST_OK checks="+checks);
        if(args.length>0&&args[0].equals("--benchmark"))benchmark();
    }

    private record Point(double x,double z) {}

    private static List<Point> points(OriginalField field,Random random) {
        List<Point> result=new ArrayList<>();
        for(double edge:new double[]{-16_384,-8_192,-4_096,-1_024,-512,-256,-1,-0.0,0,1,256,512,1_024,4_096,8_192,16_384}) {
            for(double value:new double[]{Math.nextDown(edge),edge,Math.nextUp(edge)}) {
                result.add(new Point(value,17.25));result.add(new Point(-100.125,value));
            }
        }
        result.add(new Point(-0.0,-0.0));result.add(new Point(0,0));
        result.add(new Point(-1e15,1e15));result.add(new Point(1e15,-1e15));
        for(double spacing:new double[]{field.siteSpacing,256})for(long cell:new long[]{-65,-1,0,1,65}) {
            for(double fraction:new double[]{-.1,.1,.9,1.1}) {
                double edge=spacing*(cell+fraction);
                for(double value:new double[]{Math.nextDown(edge),edge,Math.nextUp(edge)}) {
                    result.add(new Point(value,spacing*(cell+.97)));
                    result.add(new Point(spacing*(cell+.97),value));
                }
            }
        }
        for(double extreme:new double[]{Math.scalb(1.0,53),-Math.scalb(1.0,53),Math.scalb(1.0,63),-Math.scalb(1.0,63)})
            result.add(new Point(extreme,-extreme));
        for(int i=0;i<64;i++)result.add(new Point((random.nextDouble()-.5)*160_000,(random.nextDouble()-.5)*160_000));
        for(SiteKey key:new SiteKey[]{new SiteKey(-3,2),new SiteKey(0,0),new SiteKey(3,-2)}) {
            var site=field.site(key);
            result.add(new Point(site.x(),site.z()));
            for(double offset:new double[]{-2*field.siteSpacing,2*field.siteSpacing}) {
                double x=site.x()+offset,z=site.z()+offset;
                for(double value:new double[]{Math.nextDown(x),x,Math.nextUp(x)})result.add(new Point(value,site.z()));
                for(double value:new double[]{Math.nextDown(z),z,Math.nextUp(z)})result.add(new Point(site.x(),value));
            }
            double rx=256*(key.x()+field.jitter(key.x(),key.z(),101));
            double rz=256*(key.z()+field.jitter(key.x(),key.z(),102));
            result.add(new Point(rx,rz));
            for(double offset:new double[]{-512,512}) {
                for(double x:new double[]{Math.nextDown(rx+offset),rx+offset,Math.nextUp(rx+offset)})result.add(new Point(x,rz));
                for(double z:new double[]{Math.nextDown(rz+offset),rz+offset,Math.nextUp(rz+offset)})result.add(new Point(rx,z));
            }
        }
        return result;
    }

    private static void compare(OriginalField expected,NaturalTerrainField actual,Point p) {
        String context="seed="+expected.seed+" regional="+expected.regional+" at="+p;
        bits(expected.macroHeight(p.x(),p.z()),actual.macroHeight(p.x(),p.z()),"macro "+context);
        bits(expected.height(p.x(),p.z()),actual.height(p.x(),p.z()),"height "+context);
        bits(expected.residual(p.x(),p.z()),actual.residual(p.x(),p.z()),"residual "+context);
        Gradient gradient=expected.gradient(p.x(),p.z());
        var actualGradient=actual.gradient(p.x(),p.z());
        bits(gradient.x(),actualGradient.x(),"gradient x "+context);
        bits(gradient.z(),actualGradient.z(),"gradient z "+context);
        control(expected.at(p.x(),p.z()),actual.at(p.x(),p.z()),"controls "+context);
    }

    private static void control(MetreRegionalEnvironment.Control expected,MetreRegionalEnvironment.Control actual,String context) {
        for(int c=0;c<12;c++)bits(OriginalField.component(expected,c),OriginalField.component(actual,c),"component="+c+" "+context);
    }

    private static void cacheEvictionAndOrder() {
        var field=new NaturalTerrainField(7,true,false,true);
        var reference=new OriginalField(7,true);
        List<Point> points=new ArrayList<>();
        for(int i=0;i<24;i++)points.add(new Point((i%4)*64*4_096.0+13.5,(i/4)*64*4_096.0-21.25));
        for(Point p:points)compare(reference,field,p);
        for(int i=points.size()-1;i>=0;i--)compare(reference,field,points.get(i));
        var key=new NaturalTerrainField.SiteKey(0,0);
        var site=field.site(key);
        for(int i=1;i<=32;i++)field.site(new NaturalTerrainField.SiteKey(i*64,-i*64));
        equal(site,field.site(key),"eviction reconstructs the identical complete site");
        // Inspect the implementation cache only for its boundedness contract,
        // independently of the mathematical equivalence checks above.
        try {
            var sites=NaturalTerrainField.class.getDeclaredField("sites");sites.setAccessible(true);
            var cache=(java.util.concurrent.atomic.AtomicReferenceArray<?>)sites.get(field);
            if(cache.length()!=4_096)throw new AssertionError("site cache must remain bounded at 4096 slots");
            checks++;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }

    private static void concurrentOrder() throws Exception {
        var expected=new OriginalField(-9_225_311,true);
        var actual=new NaturalTerrainField(-9_225_311,true,false,true);
        List<Point> points=new ArrayList<>();
        for(int i=0;i<48;i++)points.add(new Point((i%6)*64*4_096.0+37.75,(i/6)*64*4_096.0-19.125));
        List<long[]> witnesses=new ArrayList<>();
        for(Point p:points)witnesses.add(witness(expected,p));
        try(var executor=Executors.newFixedThreadPool(6)) {
            List<java.util.concurrent.Callable<Void>> jobs=new ArrayList<>();
            for(int worker=0;worker<6;worker++) {
                final int offset=worker;
                jobs.add(()->{
                    for(int pass=0;pass<3;pass++)for(int j=0;j<points.size();j++) {
                        int index=(j*13+offset+pass)%points.size();
                        long[] observed=witness(actual,points.get(index)),reference=witnesses.get(index);
                        if(!java.util.Arrays.equals(reference,observed))throw new AssertionError("concurrent/order changed bits at "+points.get(index));
                    }
                    return null;
                });
            }
            for(var result:executor.invokeAll(jobs))result.get();
        }
        checks+=6*3*points.size()*17;
    }

    private static long[] witness(OriginalField field,Point p) {
        Gradient gradient=field.gradient(p.x(),p.z());
        return witness(field.macroHeight(p.x(),p.z()),field.height(p.x(),p.z()),field.residual(p.x(),p.z()),gradient.x(),gradient.z(),field.at(p.x(),p.z()));
    }
    private static long[] witness(NaturalTerrainField field,Point p) {
        var gradient=field.gradient(p.x(),p.z());
        return witness(field.macroHeight(p.x(),p.z()),field.height(p.x(),p.z()),field.residual(p.x(),p.z()),gradient.x(),gradient.z(),field.at(p.x(),p.z()));
    }
    private static long[] witness(double macro,double height,double residual,double gx,double gz,MetreRegionalEnvironment.Control control) {
        long[] result=new long[17];
        result[0]=Double.doubleToRawLongBits(macro);result[1]=Double.doubleToRawLongBits(height);result[2]=Double.doubleToRawLongBits(residual);
        result[3]=Double.doubleToRawLongBits(gx);result[4]=Double.doubleToRawLongBits(gz);
        for(int c=0;c<12;c++)result[c+5]=Double.doubleToRawLongBits(OriginalField.component(control,c));
        return result;
    }

    private static void invalidInputs() {
        for(boolean regional:new boolean[]{false,true})for(double bad:new double[]{Double.NaN,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY,Double.MAX_VALUE,-Double.MAX_VALUE}) {
            var expected=new OriginalField(1,regional);var actual=new NaturalTerrainField(1,regional);
            for(Point p:new Point[]{new Point(bad,0),new Point(0,bad)}) {
                rejection(()->expected.at(p.x(),p.z()),()->actual.at(p.x(),p.z()));
                rejection(()->expected.height(p.x(),p.z()),()->actual.height(p.x(),p.z()));
                rejection(()->expected.macroHeight(p.x(),p.z()),()->actual.macroHeight(p.x(),p.z()));
                rejection(()->expected.residual(p.x(),p.z()),()->actual.residual(p.x(),p.z()));
                rejection(()->expected.gradient(p.x(),p.z()),()->actual.gradient(p.x(),p.z()));
            }
        }
    }
    private static void rejection(Runnable oldAction,Runnable newAction) {
        Throwable expected=failure(oldAction),actual=failure(newAction);
        if(expected==null&&actual==null){checks++;return;}
        if(expected==null||actual==null||expected.getClass()!=actual.getClass()||!expected.getMessage().equals(actual.getMessage()))
            throw new AssertionError("exception behavior differs: original="+expected+" optimized="+actual);
        checks++;
    }
    private static Throwable failure(Runnable action) {try{action.run();return null;}catch(IllegalArgumentException|IllegalStateException failure){return failure;}}
    private static void bits(double expected,double actual,String context) {
        checks++;
        if(Double.doubleToRawLongBits(expected)!=Double.doubleToRawLongBits(actual))
            throw new AssertionError(context+" original="+Double.toHexString(expected)+" optimized="+Double.toHexString(actual));
    }
    private static void equal(Object expected,Object actual,String context) {checks++;if(!expected.equals(actual))throw new AssertionError(context+" original="+expected+" optimized="+actual);}

    /** Optional, alternating-order warmed CPU/allocation measurement, not a latency assertion. */
    private static void benchmark() {
        var original=new OriginalField(440088799599254137L,true);
        var optimized=new NaturalTerrainField(440088799599254137L);
        Point[] points=new Point[1_024];
        for(int i=0;i<points.length;i++)points[i]=new Point(-512+(i%32)*32.25,-256+(i/32)*32.25);
        for(int warm=0;warm<4;warm++){measureAt(original,points,16_384);measureAt(optimized,points,16_384);}
        long[] oldTimes=new long[5],newTimes=new long[5],oldBytes=new long[5],newBytes=new long[5];
        for(int round=0;round<5;round++) {
            if((round&1)==0){measurement(original,points,round,oldTimes,oldBytes);measurement(optimized,points,round,newTimes,newBytes);}
            else{measurement(optimized,points,round,newTimes,newBytes);measurement(original,points,round,oldTimes,oldBytes);}
        }
        java.util.Arrays.sort(oldTimes);java.util.Arrays.sort(newTimes);java.util.Arrays.sort(oldBytes);java.util.Arrays.sort(newBytes);
        System.out.printf(java.util.Locale.ROOT,"FOCUSED_AT_WARM_BENCHMARK samples=65536 rounds=5 median_original_ns_per_call=%.1f median_optimized_ns_per_call=%.1f ratio=%.2f original_bytes_per_call=%.1f optimized_bytes_per_call=%.1f%n",
                oldTimes[2]/65_536.0,newTimes[2]/65_536.0,(double)oldTimes[2]/newTimes[2],oldBytes[2]/65_536.0,newBytes[2]/65_536.0);
        pruningBenchmark(points);
    }
    private static void pruningBenchmark(Point[] points) {
        var off=new NaturalTerrainField(440088799599254137L,true,false,false);
        var on=new NaturalTerrainField(440088799599254137L,true,false,true);
        for(int warm=0;warm<8;warm++){measureAt(off,points,65_536);measureAt(on,points,65_536);}
        long[] offTimes=new long[7],onTimes=new long[7],offBytes=new long[7],onBytes=new long[7];
        for(int round=0;round<7;round++) {
            if((round&1)==0){measurement(off,points,round,offTimes,offBytes);measurement(on,points,round,onTimes,onBytes);}
            else{measurement(on,points,round,onTimes,onBytes);measurement(off,points,round,offTimes,offBytes);}
        }
        java.util.Arrays.sort(offTimes);java.util.Arrays.sort(onTimes);java.util.Arrays.sort(offBytes);java.util.Arrays.sort(onBytes);
        System.out.printf(java.util.Locale.ROOT,"SUPPORT_PRUNING_AT_WARM_BENCHMARK samples=65536 rounds=7 median_off_ns_per_call=%.1f median_on_ns_per_call=%.1f ratio=%.3f off_bytes_per_call=%.1f on_bytes_per_call=%.1f%n",
                offTimes[3]/65_536.0,onTimes[3]/65_536.0,(double)offTimes[3]/onTimes[3],offBytes[3]/65_536.0,onBytes[3]/65_536.0);
    }
    private static void measurement(Object field,Point[] points,int round,long[] times,long[] bytes) {
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        boolean allocation=bean.isThreadAllocatedMemorySupported();
        if(allocation&&!bean.isThreadAllocatedMemoryEnabled())bean.setThreadAllocatedMemoryEnabled(true);
        long thread=Thread.currentThread().threadId(),before=allocation?bean.getThreadAllocatedBytes(thread):0;
        long start=System.nanoTime();measureAt(field,points,65_536);times[round]=System.nanoTime()-start;
        bytes[round]=allocation?bean.getThreadAllocatedBytes(thread)-before:0;
    }
    private static void measureAt(Object field,Point[] points,int count) {
        double sum=0;
        if(field instanceof OriginalField original)for(int i=0;i<count;i++){Point p=points[i&(points.length-1)];var c=original.at(p.x(),p.z());sum+=c.groundAltitudeMetres()+c.windAxis()+c.permeability();}
        else {var optimized=(NaturalTerrainField)field;for(int i=0;i<count;i++){Point p=points[i&(points.length-1)];var c=optimized.at(p.x(),p.z());sum+=c.groundAltitudeMetres()+c.windAxis()+c.permeability();}}
        timingSink=sum;
    }

    private record SiteKey(long x,long z) {}
    private record Site(SiteKey key,double x,double z,MetreRegionalEnvironment.Control control,String fingerprint) {}
    private record Gradient(double x,double z) {}
    private record Scalar(double value,double dx,double dz) {}

    /** Original evaluator frozen before the implementation change. Do not delegate
     * its sampling, site creation, hashing or weight evaluation to the new class. */
    private static final class OriginalField implements MetreRegionalEnvironment.ContinuousFields {
        private static final String VERSION="natural-jittered-sites-c2-host-v2";
        private static final double SITE_SPACING_METRES=4096;
        private static final double SITE_JITTER_FRACTION=.1;
        private static final double MINIMUM_ALTITUDE_METRES=600;
        private static final double MAXIMUM_ALTITUDE_METRES=3500;
        private static final double RESIDUAL_SPACING_METRES=256;
        private final long seed;
        private final boolean regional;
        private final double siteSpacing;
        private final String fingerprint;
        private final ConcurrentHashMap<SiteKey,Site> sites=new ConcurrentHashMap<>();

        OriginalField(long seed,boolean regional) {
            this(seed,regional,false);
        }
        OriginalField(long seed,boolean regional,boolean remediation) {
            this.seed=seed;this.regional=regional;siteSpacing=remediation?1024:SITE_SPACING_METRES;
            String legacy=NaturalDigests.digest("v4-natural-1m-v1",VERSION,Long.toString(seed),
                    Boolean.toString(regional),Double.toHexString(SITE_SPACING_METRES),
                    Double.toHexString(SITE_JITTER_FRACTION),Double.toHexString(MINIMUM_ALTITUDE_METRES),
                    Double.toHexString(MAXIMUM_ALTITUDE_METRES),"Wendland-C2 radius=2*spacing; residual<=1.5m");
            fingerprint=remediation?NaturalDigests.digest(legacy,"inherited-scale-experiment-1024m-v1",Double.toHexString(siteSpacing)):legacy;
        }
        Site site(SiteKey key) {return sites.computeIfAbsent(key,this::createSite);}
        private Site createSite(SiteKey key) {
            double x=siteSpacing*(key.x()+jitter(key.x(),key.z(),1));
            double z=siteSpacing*(key.z()+jitter(key.x(),key.z(),2));
            double altitude=MINIMUM_ALTITUDE_METRES+(MAXIMUM_ALTITUDE_METRES-MINIMUM_ALTITUDE_METRES)*unit(key.x(),key.z(),3);
            var control=new MetreRegionalEnvironment.Control(altitude,.4+.5*unit(key.x(),key.z(),4),
                    .15+.4*unit(key.x(),key.z(),5),2*Math.PI*unit(key.x(),key.z(),6),
                    .08+.22*unit(key.x(),key.z(),7),.24*(unit(key.x(),key.z(),8)-.5),
                    .15+.8*unit(key.x(),key.z(),9),14+8*unit(key.x(),key.z(),10),
                    .005+.002*unit(key.x(),key.z(),11),4e-8+8e-8*unit(key.x(),key.z(),12),
                    .15+.7*unit(key.x(),key.z(),13),2*Math.PI*unit(key.x(),key.z(),14));
            return new Site(key,x,z,control,NaturalDigests.digest(VERSION,Long.toString(seed),key.toString(),
                    Double.toHexString(x),Double.toHexString(z),control.toString()));
        }
        double macroHeight(double x,double z) {finite(x,z);return regional?-1024+sample(x,z,0).value():-324;}
        double height(double x,double z) {finite(x,z);return regional?-1024+(sample(x,z,0).value()+residual(x,z)):-324;}
        double residual(double x,double z) {finite(x,z);return regional?residualField(x,z).value():0;}
        Gradient gradient(double x,double z) {
            finite(x,z);if(!regional)return new Gradient(0,0);
            var macro=sample(x,z,0);var residual=residualField(x,z);
            return new Gradient(macro.dx()+residual.dx(),macro.dz()+residual.dz());
        }
        @Override public MetreRegionalEnvironment.Control at(double x,double z) {
            finite(x,z);
            return new MetreRegionalEnvironment.Control(regional?sample(x,z,0).value()+residual(x,z):700,
                    sample(x,z,1).value(),sample(x,z,2).value(),sample(x,z,3).value(),
                    sample(x,z,4).value(),sample(x,z,5).value(),sample(x,z,6).value(),
                    sample(x,z,7).value(),sample(x,z,8).value(),sample(x,z,9).value(),
                    sample(x,z,10).value(),sample(x,z,11).value());
        }
        private Scalar sample(double x,double z,int component) {
            long ix=index(x,siteSpacing),iz=index(z,siteSpacing);
            double sum=0,weighted=0,wx=0,wz=0,vx=0,vz=0;
            for(long sz=iz-3;sz<=iz+3;sz++)for(long sx=ix-3;sx<=ix+3;sx++) {
                var site=site(new SiteKey(sx,sz));
                double dx=x-site.x(),dz=z-site.z(),distance=Math.hypot(dx,dz),radius=2*siteSpacing;
                double r=distance/radius;if(r>=1)continue;
                double weight=weight(r),derivative=weightDerivative(r)/radius;
                double gx=distance==0?0:derivative*dx/distance,gz=distance==0?0:derivative*dz/distance;
                double value=component(site.control(),component);
                sum+=weight;weighted+=weight*value;wx+=gx;wz+=gz;vx+=gx*value;vz+=gz*value;
            }
            if(!(sum>0))throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: uncovered global host controls");
            double value=weighted/sum;return new Scalar(value,(vx-value*wx)/sum,(vz-value*wz)/sum);
        }
        private Scalar residualField(double x,double z) {
            long ix=index(x,RESIDUAL_SPACING_METRES),iz=index(z,RESIDUAL_SPACING_METRES);
            double sum=0,weighted=0,wx=0,wz=0,vx=0,vz=0,radius=2*RESIDUAL_SPACING_METRES;
            for(long sz=iz-3;sz<=iz+3;sz++)for(long sx=ix-3;sx<=ix+3;sx++) {
                double px=RESIDUAL_SPACING_METRES*(sx+jitter(sx,sz,101));
                double pz=RESIDUAL_SPACING_METRES*(sz+jitter(sx,sz,102));
                double dx=x-px,dz=z-pz,distance=Math.hypot(dx,dz),r=distance/radius;if(r>=1)continue;
                double weight=weight(r),derivative=weightDerivative(r)/radius;
                double gx=distance==0?0:derivative*dx/distance,gz=distance==0?0:derivative*dz/distance;
                double value=3*(unit(sx,sz,103)-.5);
                sum+=weight;weighted+=weight*value;wx+=gx;wz+=gz;vx+=gx*value;vz+=gz*value;
            }
            double value=weighted/sum;return new Scalar(value,(vx-value*wx)/sum,(vz-value*wz)/sum);
        }
        private static double component(MetreRegionalEnvironment.Control c,int component) {
            return switch(component) {
                case 0->c.groundAltitudeMetres();case 1->c.rockResistance();case 2->c.jointDensity();case 3->c.jointStrike();
                case 4->c.permeability();case 5->c.lateralContrast();case 6->c.ancientIce();case 7->c.temperatureAtSeaLevelC();
                case 8->c.lapseCPerMetre();case 9->c.precipitationMetresPerSecond();case 10->c.snowSupply();case 11->c.windAxis();
                default->throw new IllegalArgumentException("Unknown field component");
            };
        }
        private static double weight(double r) {double a=1-r;return a*a*a*a*(4*r+1);}
        private static double weightDerivative(double r) {double a=1-r;return -20*r*a*a*a;}
        private double jitter(long x,long z,long salt) {return SITE_JITTER_FRACTION*(2*unit(x,z,salt)-1);}
        private double unit(long x,long z,long salt) {
            long h=mix(seed^mix(x+0x9E3779B97F4A7C15L)^Long.rotateLeft(mix(z+0xD1B54A32D192ED03L),29)^mix(salt));
            return (h>>>11)*0x1.0p-53;
        }
        private static long mix(long h) {h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;h=(h^(h>>>27))*0x94D049BB133111EBL;return h^(h>>>31);}
        private static long index(double coordinate,double spacing) {
            double value=Math.floor(coordinate/spacing);if(value<Long.MIN_VALUE+4.0||value>Long.MAX_VALUE-4.0)
                throw new IllegalArgumentException("Natural host coordinate outside bounded site addressing");return (long)value;
        }
        private static void finite(double... values) {for(double value:values)if(!Double.isFinite(value))throw new IllegalArgumentException("Nonfinite natural field position");}
    }
}
