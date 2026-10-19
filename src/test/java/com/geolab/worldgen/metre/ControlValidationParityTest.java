package com.geolab.worldgen.metre;

import java.util.Random;

/** Old validation oracle, including rejection precedence; does not relax scientific inputs. */
public final class ControlValidationParityTest {
    private static int checks;
    private static volatile MetreRegionalEnvironment.Control sink;
    private static String oldValidation(double[] v) {
        for(double x:v)if(!Double.isFinite(x))return "Nonfinite regional field";
        for(int i:new int[]{1,2,4,6,10})if(v[i]<0||v[i]>1)return "Common field ratio outside [0,1]";
        if(Math.abs(v[5])>.4||v[8]<0||v[9]<0)return "Invalid common material/climate proxy";
        return null;
    }
    private static MetreRegionalEnvironment.Control create(double[] v) {
        return new MetreRegionalEnvironment.Control(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10],v[11]);
    }
    private static double[] valid() { return new double[]{2200,.7,.3,1,.2,.1,.4,18,.006,1e-7,.5,2}; }
    private static void compare(double[] values) {
        String old=oldValidation(values), actual=null;
        MetreRegionalEnvironment.Control control=null;
        try {control=create(values);}catch(IllegalArgumentException failure){actual=failure.getMessage();}
        check(java.util.Objects.equals(old,actual),"rejection type/message/precedence");
        if(old==null) {
            double[] read={control.groundAltitudeMetres(),control.rockResistance(),control.jointDensity(),control.jointStrike(),
                    control.permeability(),control.lateralContrast(),control.ancientIce(),control.temperatureAtSeaLevelC(),
                    control.lapseCPerMetre(),control.precipitationMetresPerSecond(),control.snowSupply(),control.windAxis()};
            for(int i=0;i<12;i++)check(Double.doubleToRawLongBits(read[i])==Double.doubleToRawLongBits(values[i]),"all fields retain raw bits");
            check(control.equals(create(values))&&control.hashCode()==create(values).hashCode(),"record value identity unchanged");
        }
    }
    public static void main(String[] args) {
        compare(valid());
        for(int field=0;field<12;field++)for(double value:new double[]{Double.NaN,Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,-0.0,+0.0,Double.MIN_VALUE,Double.MAX_VALUE,-Double.MAX_VALUE,
                Math.nextDown(0d),Math.nextUp(0d),Math.nextDown(.4),.4,Math.nextUp(.4),
                Math.nextDown(1d),1,Math.nextUp(1d)}) {
            double[] v=valid();v[field]=value;compare(v);
        }
        var random=new Random(0x434f4e54524f4cL);
        for(int run=0;run<20_000;run++) {
            double[] v=valid();
            if((run&1)==0)for(int i=0;i<12;i++)v[i]=Double.longBitsToDouble(random.nextLong());
            else {
                v[0]=random.nextDouble()*5000;v[1]=random.nextDouble();v[2]=random.nextDouble();v[3]=random.nextDouble()*Math.PI*2;
                v[4]=random.nextDouble();v[5]=(random.nextDouble()-.5)*.8;v[6]=random.nextDouble();v[7]=random.nextDouble()*40;
                v[8]=random.nextDouble()*.01;v[9]=random.nextDouble()*1e-6;v[10]=random.nextDouble();v[11]=random.nextDouble()*Math.PI*2;
            }
            compare(v);
        }
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        if(bean.isThreadAllocatedMemorySupported()) {
            if(!bean.isThreadAllocatedMemoryEnabled())bean.setThreadAllocatedMemoryEnabled(true);
            double[] v=valid();
            for(int i=0;i<50_000;i++)sink=create(v);
            long thread=Thread.currentThread().threadId(),before=bean.getThreadAllocatedBytes(thread);
            for(int i=0;i<100_000;i++)sink=create(v);
            long bytes=bean.getThreadAllocatedBytes(thread)-before;
            System.out.println("CONTROL_VALIDATION_ALLOCATION observations=100000 allocated_bytes="+bytes
                    +" scope=escaped_whole_constructor_after_jit gameplay=false");
        }
        System.out.println("CONTROL_VALIDATION_PARITY_OK checks="+checks+" raw_bits=true rejection_precedence=true gameplay=false");
    }
    private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
}
