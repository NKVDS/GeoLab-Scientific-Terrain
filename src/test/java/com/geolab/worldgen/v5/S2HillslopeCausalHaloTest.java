package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

/** Exact production/reference parity for shrinking causal support. */
public final class S2HillslopeCausalHaloTest {
    private static int checks;
    private static long deadline;

    public static void main(String[] args) {
        deadline=System.nanoTime()+55_000_000_000L;
        for(long seed:new long[]{73,74}) {
            var field=new S2InheritedRelief(seed);
            compare(field::elevation,-17,9,33,7,4,16,.015,.00005,"refined seed "+seed);
            compare(field::elevation,11,-13,9,17,8,8,.015,.00005,"v4 seed "+seed);
        }
        S2HillslopeHistory.HeightSource cliff=(x,z)->120+(x+0.3*z>7?35:-12)+.07*x-.03*z;
        S2HillslopeHistory.HeightSource curved=(x,z)->180+.001*x*x-.0007*z*z+.0004*x*z+.08*x;
        int[] steps={1,2,3,8,16};
        for(int i=0;i<steps.length;i++) {
            boolean single=i==0||i==4;
            compare(i%2==0?cliff:curved,i%2==0?-9:7,i%2==0?5:-11,
                    single?1:13,single?1:6,4,steps[i],.015,.00005,"analytic steps "+steps[i]);
        }
        compare((x,z)->100,-8,3,5,33,4,16,.015,.00005,"flat");
        compare(cliff,6,-4,11,3,4,3,.015,0,"zero rate");
        compare(curved,-6,-7,3,11,4,8,0,.00005,"zero diffusion");

        int width=7,depth=5,count=3,halo=2*count;
        int initialRows=depth+2*halo,expectedReads=(width+2*halo)*initialRows;
        int[] reads={0},polls={0};
        try {
            S2HillslopeHistory.evolve((x,z)->{reads[0]++;return cliff.elevation(x,z);},
                    -3,4,width,depth,4,count,count*100.0,.015,.00005,
                    ()->{withinDeadline();return ++polls[0]>initialRows+2;});
            throw new AssertionError("evolution cancellation ignored");
        } catch(CancellationException expected) {
            checks++;
        }
        check(reads[0]==expectedReads,"cancellation occurred before full initial sampling");
        check(polls[0]==initialRows+3,"cancellation did not reach an evolution update row");
        compare(cliff,-3,4,width,depth,4,count,.015,.00005,"retry after evolution cancellation");
        System.out.printf("S2_HILLSLOPE_CAUSAL_HALO_OK checks=%d%n",checks);
    }

    private static void compare(S2HillslopeHistory.HeightSource source,int gx,int gz,int width,int depth,
                                int spacing,int steps,double diffusivity,double rate,String label) {
        var productionSource=new Sampling(source,gx,gz,width,depth,spacing,steps);
        var referenceSource=new Sampling(source,gx,gz,width,depth,spacing,steps);
        var production=S2HillslopeHistory.evolve(productionSource::elevation,gx,gz,width,depth,
                spacing,steps,steps*100.0,diffusivity,rate,S2HillslopeCausalHaloTest::notCancelled);
        var reference=S2HillslopeHistory.reference(referenceSource::elevation,gx,gz,width,depth,
                spacing,steps,steps*100.0,diffusivity,rate,S2HillslopeCausalHaloTest::notCancelled);
        check(production.equals(reference),label+": full patch/history mismatch");
        int expected=(width+4*steps)*(depth+4*steps);
        check(productionSource.reads==expected,label+": production source count");
        check(referenceSource.reads==expected,label+": reference source count");
        check(productionSource.ordered,label+": production source sequence");
        check(referenceSource.ordered,label+": reference source sequence");
    }

    private static final class Sampling {
        private final S2HillslopeHistory.HeightSource source;
        private final int gx,gz,spacing,halo,width;
        private int reads;
        private boolean ordered=true;
        Sampling(S2HillslopeHistory.HeightSource source,int gx,int gz,int width,int depth,int spacing,int steps) {
            this.source=source;this.gx=gx;this.gz=gz;this.spacing=spacing;this.halo=2*steps;
            this.width=width+2*halo;
        }
        double elevation(double x,double z) {
            withinDeadline();
            double expectedX=((long)gx+reads%width-halo)*spacing;
            double expectedZ=((long)gz+reads/width-halo)*spacing;
            ordered&=Double.compare(x,expectedX)==0&&Double.compare(z,expectedZ)==0;
            reads++;
            return source.elevation(x,z);
        }
    }
    private static boolean notCancelled(){withinDeadline();return false;}
    private static void withinDeadline(){if(System.nanoTime()-deadline>=0)throw new AssertionError("55 second deadline exceeded");}
    private static void check(boolean ok,String message){withinDeadline();checks++;if(!ok)throw new AssertionError(message);}
}
