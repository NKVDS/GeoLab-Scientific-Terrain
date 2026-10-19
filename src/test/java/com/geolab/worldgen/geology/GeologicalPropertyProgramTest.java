package com.geolab.worldgen.geology;

import com.geolab.worldgen.geology.GeologicalHistory.PropertySample;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** Independent full-material oracle; projections carry neither material nor write authority. */
public final class GeologicalPropertyProgramTest {
    private static int checks;
    private static volatile Object sink;

    public static void main(String[] args) throws Exception {
        heightProjection(); histories(); compoundHistory(); extremeFrameFallback(); fields(); concurrentQueries(); cost();
        System.out.println("GEOLOGICAL_PROPERTY_PROGRAM_OK checks="+checks+" raw_bits=true full_material_oracle=true gameplay=false");
    }

    private static void histories() {
        var random=new Random(0x50524f5045525459L);
        for(var mode:GeologicalField.Mode.values())for(long seed:new long[]{73,-74}) {
            var field=new GeologicalField(seed,mode);
            for(int province:new int[]{-1,0,1}) {
                var h=field.history(province*4096+.5,0);
                for(int i=0;i<500;i++)compare(h,province*4096+random.nextDouble()*4096,
                        -17_000+random.nextDouble()*28_000,random.nextDouble()*4096);
                for(var d:h.intrusions()) {
                    var b=d.body();
                    for(double x:edges(b.minX(),b.maxX(),(b.minX()+b.maxX())/2))
                        for(double y:edges(b.minY(),b.maxY(),(b.minY()+b.maxY())/2))
                            compare(h,x,y,(b.minZ()+b.maxZ())/2);
                    double reach=d.contactReach(),cx=(b.minX()+b.maxX())/2;
                    for(double x:edges(b.maxX()+reach,b.minX()-reach,cx))
                        compare(h,x,(b.minY()+b.maxY())/2,(b.minZ()+b.maxZ())/2);
                }
                for(var c:h.frame().changes())if(c instanceof GeologicalFrame.Fault f)
                    for(double x:edges(f.planeX()-f.damageHalfWidthMetres(),f.planeX()+f.damageHalfWidthMetres(),f.planeX()))
                        for(double y:new double[]{-1001,-999,999,1001,1399,1401,3399,3401})compare(h,x,y,100);
                for(double value:new double[]{Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,
                        -Double.MAX_VALUE,Double.MAX_VALUE,-0d,0d}) {
                    compare(h,value,0,0);compare(h,0,value,0);compare(h,0,0,value);
                }
            }
        }
    }

    private static void heightProjection() {
        var random=new Random(0x484549474854L);
        var changes=new java.util.ArrayList<GeologicalFrame.Change>();
        for(int i=0;i<32;i++)changes.add((i&1)==0?
                new GeologicalFrame.Fold("height-fold-"+i,i,random.nextDouble()*100,2048,random.nextDouble()*Math.PI*2):
                new GeologicalFrame.Fault("height-fault-"+i,i,random.nextDouble()*100,random.nextDouble()*200-100,3,.001));
        var frame=new GeologicalFrame(changes);
        for(int i=0;i<10_000;i++) {
            double x=random.nextDouble()*60_000_000-30_000_000,y=random.nextDouble()*10_000-2000,
                    z=random.nextDouble()*60_000_000-30_000_000;
            int order=random.nextInt(36)-2;
            sameOutcome(()->frame.presentY(x,y,z,order),()->frame.projectedPresentY(x,y,z,order));
            double expected=y;
            for(var change:changes)if(change.order()>order) {
                if(change instanceof GeologicalFrame.Fold f)expected=expected+f.amplitudeMetres()*Math.sin(2*Math.PI*
                        (x*Math.cos(f.strikeRadians())+z*Math.sin(f.strikeRadians()))/f.wavelengthMetres());
                else {var f=(GeologicalFrame.Fault)change;expected=expected+(x>=f.planeX()?f.throwMetres():0);}
            }
            check(Double.doubleToRawLongBits(expected)==Double.doubleToRawLongBits(frame.projectedPresentY(x,y,z,order)),
                    "independent pre-projection height algebra/order");
        }
        var empty=GeologicalFrame.unchanged();
        var huge=new GeologicalFrame(List.of(new GeologicalFrame.Fault("huge",1,0,Double.MAX_VALUE,3,.001),
                new GeologicalFrame.Fault("huge2",2,0,Double.MAX_VALUE,3,.001)));
        for(var f:List.of(frame,empty,huge))for(double v:new double[]{Double.NaN,Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,Double.MAX_VALUE,-Double.MAX_VALUE,-0d,0d,Double.MIN_VALUE}) {
            sameOutcome(()->f.presentY(v,0,0,0),()->f.projectedPresentY(v,0,0,0));
            sameOutcome(()->f.presentY(0,v,0,0),()->f.projectedPresentY(0,v,0,0));
            sameOutcome(()->f.presentY(0,0,v,0),()->f.projectedPresentY(0,0,v,0));
        }
    }

    private static double[] edges(double a,double b,double c) {
        return new double[]{Math.nextDown(a),a,Math.nextUp(a),Math.nextDown(b),b,Math.nextUp(b),c};
    }

    private static void compoundHistory() {
        var original=GeologicalHistory.structured(73,0,0,true);
        var meta=original.metamorphism().getFirst();
        for(boolean effective:new boolean[]{false,true})for(boolean sourcePresent:new boolean[]{false,true}) {
            var one=new RegionalMetamorphism(meta.id()+"/1",14,meta.affected(),effective?480:349,.48,18_000,
                    3.15576e13,.2,meta.foliation(),sourcePresent?meta.sources():
                    java.util.Set.of(original.layers().getLast().material().origin()));
            var two=new RegionalMetamorphism(meta.id()+"/2",18,meta.affected(),480,.48,18_000,
                    3.15576e13,0,meta.foliation(),meta.sources());
            var frame=new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-early",12,120,2048,0),
                    new GeologicalFrame.Fault("fault-before-meta",13,0,32,4,.001),
                    new GeologicalFrame.Fold("fold-between-meta",15,80,1024,.7),
                    new GeologicalFrame.Fault("fault-between-meta",16,0,16,2,.002),
                    new GeologicalFrame.Fault("fault-after-meta",20,1,16,3,.004)));
            var h=new GeologicalHistory(original.parent(),original.layers(),original.intrusions(),original.paleoSurfaceY(),frame,
                    List.of(one,two),original.unconformities());
            for(double x:new double[]{-4.0000001,-4,-3,-2,-1,-0d,0d,1,2,3,4,4.0000001})
                for(double y:new double[]{-10,1000,2000,4000})compare(h,x,y,.5);
            var actual=h.projectedProperties(0,0,.5);
            check(actual.connectedApertureMetres()==.004,"all admitted fault apertures retained across metamorphic chronology");
        }
    }

    private static void fields() {
        String old=System.getProperty("geolab.planningGeologicalPropertyProgram");
        try {
            System.setProperty("geolab.planningGeologicalPropertyProgram","true");
            for(var mode:GeologicalField.Mode.values())for(double temperature:new double[]{-60,-6,0,6,60})
                for(double rain:new double[]{0,8e-8}) {
                    var field=new GeologicalField(73,mode,(x,z)->new GeologicalField.ExposureClimate(2000.75,temperature,rain),"property-program-test");
                    for(double x:new double[]{-4096.5,-.5,0,.5,1536,4096.5})
                        for(double y:new double[]{-1000,1999.999,2000,2000.5,2001,10000,Double.NaN}) {
                            sameOutcome(()->field.sample(x,y,x).properties(),()->field.properties(x,y,x));
                            sameOutcome(()->field.sampleBeforeExposure(x,y,x).properties(),()->field.propertiesBeforeExposure(x,y,x));
                            sameOutcome(()->field.sampleExposed(x,y,x).properties(),()->field.exposedProperties(x,y,x));
                            sameOutcome(()->field.sample(x,y,x).properties().conductivityMPerS(),()->field.conductivityMPerS(x,y,x));
                        }
                }
            GeologicalControlProjectionTest.main(new String[0]);
            RunoffNumericEquivalenceTest.main(new String[0]);
        } finally {if(old==null)System.clearProperty("geolab.planningGeologicalPropertyProgram");else System.setProperty("geolab.planningGeologicalPropertyProgram",old);}
    }

    private static void extremeFrameFallback() {
        var original=GeologicalHistory.crossSection(73,0,0);
        for(var change:List.of(new GeologicalFrame.Fold("extreme-fold",20,1e307,1e308,0),
                new GeologicalFrame.Fault("extreme-fault",20,0,Double.MAX_VALUE,4,.001))) {
            var h=new GeologicalHistory(original.parent(),original.layers(),original.intrusions(),original.paleoSurfaceY(),
                    new GeologicalFrame(List.of(change)),List.of(),List.of());
            for(double x:new double[]{-1,-0d,0d,1})for(double y:new double[]{0,Double.MAX_VALUE})compare(h,x,y,.5);
        }
    }

    private static void concurrentQueries() throws Exception {
        var h=GeologicalHistory.structured(73,0,0,true);
        try(var executor=Executors.newFixedThreadPool(4)) {
            var tasks=new java.util.ArrayList<java.util.concurrent.Callable<Boolean>>();
            for(int worker=0;worker<4;worker++) {
                final int offset=worker;
                tasks.add(()->{
                    for(int i=0;i<1000;i++) {
                        double x=(i*37+offset)%4096+.5,y=-1000+i*3;
                        var rock=h.sample(x,y,.5);var numeric=h.projectedProperties(x,y,.5);
                        if(!rock.properties().equals(numeric.properties())
                                ||Double.doubleToRawLongBits(rock.structure().connectedApertureMetres())
                                !=Double.doubleToRawLongBits(numeric.connectedApertureMetres()))return false;
                    }
                    return true;
                });
            }
            for(var result:executor.invokeAll(tasks))check(result.get(),"immutable query program is concurrent and visitation independent");
        }
    }

    private static void cost() {
        var h=GeologicalHistory.structured(73,0,0,true);
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        if(!bean.isThreadAllocatedMemorySupported())return;
        if(!bean.isThreadAllocatedMemoryEnabled())bean.setThreadAllocatedMemoryEnabled(true);
        for(int round=0;round<3;round++){timed(h,false,2000,bean);timed(h,true,2000,bean);}
        long[] oldNs=new long[3],newNs=new long[3],oldBytes=new long[3],newBytes=new long[3];
        int a=0,b=0;long checksum=0;
        for(boolean projected:new boolean[]{false,true,true,false,false,true}) {
            var result=timed(h,projected,20_000,bean);
            if(a+b==0)checksum=result[2];else check(checksum==result[2],"timed outputs agree");
            if(projected){newNs[b]=result[0];newBytes[b++]=result[1];}
            else {oldNs[a]=result[0];oldBytes[a++]=result[1];}
        }
        Arrays.sort(oldNs);Arrays.sort(newNs);Arrays.sort(oldBytes);Arrays.sort(newBytes);
        System.out.println("GEOLOGICAL_PROPERTY_PROGRAM_COST queries=20000 rounds=6 full_ns="+oldNs[1]
                +" projected_ns="+newNs[1]+" full_allocated_bytes="+oldBytes[1]+" projected_allocated_bytes="+newBytes[1]
                +" checksum="+Long.toHexString(checksum)+" scope=warm_history_projection gameplay=false");
    }

    private static long[] timed(GeologicalHistory h,boolean projected,int count,com.sun.management.ThreadMXBean bean) {
        long id=Thread.currentThread().threadId(),before=bean.getThreadAllocatedBytes(id),started=System.nanoTime(),checksum=0;
        for(int i=0;i<count;i++) {
            double x=(i*37)%4096+.5,y=-1000+i%4000;
            var sample=projected?h.projectedProperties(x,y,.5):full(h,x,y,.5);
            sink=sample;
            checksum=31*checksum+Double.doubleToRawLongBits(sample.properties().conductivityMPerS());
            checksum=31*checksum+Double.doubleToRawLongBits(sample.properties().resistance());
            checksum=31*checksum+Double.doubleToRawLongBits(sample.connectedApertureMetres());
        }
        return new long[]{System.nanoTime()-started,bean.getThreadAllocatedBytes(id)-before,checksum};
    }

    private static PropertySample full(GeologicalHistory h,double x,double y,double z) {
        var material=h.sample(x,y,z);
        return new PropertySample(material.properties(),material.structure().connectedApertureMetres());
    }
    private static void compare(GeologicalHistory h,double x,double y,double z) {
        sameOutcome(()->full(h,x,y,z),()->h.projectedProperties(x,y,z));
    }
    private static void sameOutcome(Supplier<?> old,Supplier<?> projected) {
        Object expected;
        try {expected=old.get();}
        catch(RuntimeException failure) {
            try {projected.get();throw new AssertionError("Lost rejection: "+failure);}
            catch(RuntimeException actual) {check(failure.getClass()==actual.getClass()
                    &&java.util.Objects.equals(failure.getMessage(),actual.getMessage()),"same failure type/message");}
            return;
        }
        Object actual=projected.get();
        check(expected.equals(actual),"projection differs: "+expected+" / "+actual);
        if(expected instanceof Double a&&actual instanceof Double b)
            check(Double.doubleToRawLongBits(a)==Double.doubleToRawLongBits(b),"scalar raw bits");
        if(expected instanceof PropertySample a&&actual instanceof PropertySample b) {
            var p=a.properties();var q=b.properties();
            double[] av={p.grainDensityKgM3(),p.porosity(),p.conductivityMPerS(),p.resistance(),p.jointDensity(),a.connectedApertureMetres()};
            double[] bv={q.grainDensityKgM3(),q.porosity(),q.conductivityMPerS(),q.resistance(),q.jointDensity(),b.connectedApertureMetres()};
            for(int i=0;i<av.length;i++)check(Double.doubleToRawLongBits(av[i])==Double.doubleToRawLongBits(bv[i]),"raw bits");
        }
    }
    private static void check(boolean condition,String detail) {checks++;if(!condition)throw new AssertionError(detail);}
}
