package com.geolab.worldgen.natural;

import java.util.List;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Independent closed-form rational/logarithmic examples of the numerical
 * kernel. These do not construct or approve natural geological history. */
public final class SparseSedimentSlabIntegratorTest {
    private static int checks;
    private static long work;
    private static Arithmetic arithmetic() {
        return new Arithmetic(8192,n -> {work+=n;if(work>100_000_000)throw new AssertionError("Kernel work runaway");});
    }
    private static Vertex vertex(Arithmetic a,double x,double z,double low,double h,double s,double m) {
        return new Vertex(a.of(x),a.of(z),a.of(low),a.of(h),a.of(s),a.of(m));
    }
    private static Window window(Arithmetic a,double x0,double z0,double x1,double z1,double y0,double y1) {
        return new Window(a.of(x0),a.of(z0),a.of(x1),a.of(z1),a.of(y0),a.of(y1));
    }
    private static void check(boolean value,String reason) {checks++;if(!value)throw new AssertionError(reason);}
    private static void exact(Bound bound,Q expected,Q error,Arithmetic a,String reason) {
        check(bound.lower().compareTo(expected)<=0&&bound.upper().compareTo(expected)>=0,reason+" enclosed");
        check(a.sub(bound.upper(),bound.lower()).compareTo(error)<=0,reason+" certified width");
    }
    public static void main(String[] args) {
        long started=System.nanoTime();
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long allocated=bean.isThreadAllocatedMemorySupported()?bean.getThreadAllocatedBytes(Thread.currentThread().threadId()):-1;
        var a=arithmetic();var error=a.of(1e-7);
        // H=x+z, lower=-x, C=z. In t=x+z,u=x/t, dx dz=t dt du:
        // integral S*C/H = 1/3 * integral_0^1 (.125+.125u)*(1-u) du = 1/36.
        var pinch=List.of(vertex(a,0,0,0,0,0,0),vertex(a,1,0,-1,1,.25,.5),vertex(a,0,1,0,1,.125,.75));
        var value=integrate(pinch,window(a,0,0,1,1,0,1),error,error,12,8,a);
        check(value.bulk().equals(a.div(ONE,a.of(6))),"exact pinch clipped bulk");
        exact(value.solid(),a.div(ONE,a.of(36)),error,a,"nonconstant concentration at zero-height pinch");
        exact(value.mass(),a.div(ONE,a.of(9)),error,a,"independently varying mass concentration");
        // Square, H=1+x, S=.25+.125x, M=3+2x and C=.25.
        var p=vertex(a,0,0,0,1,.25,3);var q=vertex(a,1,0,0,2,.375,5);
        var r=vertex(a,1,1,0,2,.375,5);var s=vertex(a,0,1,0,1,.25,3);
        var w=window(a,0,0,1,1,0,.25);
        var whole=integrate(List.of(p,q,r),w,error,error,8,12,a).plus(integrate(List.of(p,r,s),w,error,error,8,12,a),a);
        check(whole.bulk().equals(a.of(.25)),"exact variable thickness clipped bulk");
        double solid=(1+StrictMath.log(2))/32,mass=.5+StrictMath.log(2)/4;
        check(a.rounded(whole.solid().lower(),false)<=solid+1e-15&&a.rounded(whole.solid().upper(),true)>=solid-1e-15,"independent logarithmic solid oracle");
        check(a.rounded(whole.mass().lower(),false)<=mass+1e-15&&a.rounded(whole.mass().upper(),true)>=mass-1e-15,"independent logarithmic mass oracle");
        var empty=integrate(List.of(p,q,r),window(a,2,2,3,3,0,.25),error,error,8,12,a);
        check(empty.equals(Result.zero()),"nonoverlap contributes no inventory");
        var all=integrate(List.of(p,q,r),window(a,0,0,1,1,-10,10),error,error,0,1,a);
        exact(all.solid(),a.div(a.of(1),a.of(6)),ZERO,a,"full layer affine source stock");
        // Coincident clip planes cannot create multiple copies of a polygon.
        var flat=List.of(vertex(a,0,0,0,1,.5,1000),vertex(a,1,0,0,1,.5,1000),vertex(a,0,1,0,1,.5,1000));
        var coincident=integrate(flat,window(a,0,0,1,1,0,1),error,error,0,1,a);
        check(coincident.bulk().equals(a.of(.5)),"coincident upper and lower planes counted once");
        exact(coincident.solid(),a.of(.25),ZERO,a,"constant density exact path");
        // A subnormal slab is not silently replaced by a flat/empty query.
        var tiny=integrate(flat,window(a,0,0,1,1,0,Double.MIN_VALUE),error,error,0,1,a);
        check(tiny.bulk().signum()>0,"exact binary subnormal retained");
        check(a.rounded(tiny.bulk(),false)==0&&a.rounded(tiny.bulk(),true)==Double.MIN_VALUE,"subnormal outward conversion");
        boolean refused=false;
        try {integrate(pinch,window(a,0,0,1,1,0,1),a.of(1e-30),a.of(1e-30),0,1,a);}
        catch(Refusal e) {refused=e.reason.equals("INTEGRATION_DEPTH_EXHAUSTED");}
        check(refused,"unmet accuracy never returns a successful point estimate");
        refused=false;
        try {new Arithmetic(128,n -> {}).of(Double.MIN_VALUE);}
        catch(Refusal e) {refused=e.reason.equals("RATIONAL_BITS_EXHAUSTED");}
        check(refused,"exact rational arithmetic respects bit ceiling");
        System.out.println("SEDIMENT_SLAB_INTEGRAL_OK checks="+checks+" work="+work
                +" exact_binary_clip=true certified_positive_tail=true varying_source_ratio=true pinch_out=true synthetic_kernel=true accepted_history=false native=false");
        long bytes=allocated<0?-1:bean.getThreadAllocatedBytes(Thread.currentThread().threadId())-allocated;
        System.out.println("SEDIMENT_SLAB_KERNEL_SINGLE_COLD_COST elapsed_ns="+(System.nanoTime()-started)+" current_thread_bytes="+bytes
                +" scope=initial_18_kernel_checks warmups=0 samples=1 retained_heap=UNMEASURED production=false native=false full=false client=false speedup=UNMEASURED");
        mixedPinchOracles();
        arithmeticParity();
        dyadicEnclosureOracles();
        preparedRejection();
        horizontalFootprintOracles();
        momentGroupOracles();
        System.out.println("SEDIMENT_SLAB_EXTENDED_ORACLES_OK checks="+checks+" exact_rational_oracles=true translated_geometry=true synthetic_kernel=true accepted_history=false native=false");
    }
    private static void momentGroupOracles() {
        var a=arithmetic();var error=a.of(1e-6);var sources=new java.util.ArrayList<List<Vertex>>();
        var expected=new java.util.ArrayList<Q[]>();
        for(int i=0;i<8;i++) {
            Q s0=a.of((i+1)/16d),s1=a.of((9-i)/16d),m0=a.of((i+3)/8d),m1=a.of((13-i)/8d);
            sources.add(List.of(vertex(a,0,0,0,0,0,0),new Vertex(ONE,ZERO,a.of(-.75),ONE,s0,m0),new Vertex(ZERO,ONE,ZERO,ONE,s1,m1)));
            // H=x+z,C=.25*x+z. Dirichlet integral from independent t,u substitution.
            Q c0=a.of(.25),c1=ONE;
            expected.add(new Q[]{a.div(a.add(a.mul(a.of(2),a.add(a.mul(s0,c0),a.mul(s1,c1))),a.add(a.mul(s0,c1),a.mul(s1,c0))),a.of(18)),
                    a.div(a.add(a.mul(a.of(2),a.add(a.mul(m0,c0),a.mul(m1,c1))),a.add(a.mul(m0,c1),a.mul(m1,c0))),a.of(18))});
        }
        var w=window(a,0,0,1,1,0,1);var prepared=prepare(sources.getFirst(),w,a);
        var group=integratePreparedGroup(prepared,sources,error,error,12,8,a);
        check(group.size()==sources.size(),"one bounded moment group preserves source order and cardinality");
        for(int i=0;i<group.size();i++) {
            var value=group.get(i);exact(value.solid(),expected.get(i)[0],error,a,"moment-basis independent angular source oracle");
            exact(value.mass(),expected.get(i)[1],error,a,"moment-basis independently varying mass oracle");
            var old=integratePrepared(prepared,sources.get(i),error,error,12,8,a);
            check(value.bulk().equals(old.bulk()),"same exact clipped volume under different moment executor");
            check(value.solid().lower().compareTo(old.solid().upper())<=0&&old.solid().lower().compareTo(value.solid().upper())<=0,"old/new solid enclosures overlap");
            check(value.mass().lower().compareTo(old.mass().upper())<=0&&old.mass().lower().compareTo(value.mass().upper())<=0,"old/new independent mass enclosures overlap");
        }
        var full=prepare(sources.getFirst(),window(a,0,0,1,1,-10,10),a);
        var all=integratePreparedGroup(full,sources,error,error,0,1,a);
        for(int i=0;i<all.size();i++)check(all.get(i).equals(integratePrepared(full,sources.get(i),error,error,0,1,a)),"full source stock moment identity exact, no approximation");
        var foreign=new java.util.ArrayList<>(sources);var bad=new java.util.ArrayList<>(sources.getLast());var v=bad.getFirst();
        bad.set(0,new Vertex(a.of(.1),v.z(),v.low(),v.height(),v.solid(),v.mass()));foreign.add(bad);
        boolean refused=false;try{integratePreparedGroup(prepared,foreign,error,error,12,8,a);}catch(Refusal e){refused=e.reason.equals("FOREIGN_SLAB_GEOMETRY");}
        check(refused,"late foreign group source exposes no prefix or borrowed geometry");
        System.out.println("SEDIMENT_MOMENT_GROUP_ORACLES_OK sources="+sources.size()+" exact_angular_integrals=true pinch_out=true independent_mass=true full_layer_exact=true synthetic_kernel=true accepted_history=false publication=false");
    }
    private static void mixedPinchOracles() {
        var a=arithmetic();Q error=a.of(1e-6);
        for(int i=0;i<6;i++) {
            double s0=(i+1)/16d,s1=(8-i)/16d,c0=(i%3)/4d,c1=(4-i%2)/4d;
            Q aa=a.of(s0),bb=a.of(s1),cc=a.of(c0),dd=a.of(c1);
            // H=x+z and C=c0*x+c1*z. Dirichlet moments in t=x+z,u=x/t.
            Q oracle=a.div(a.add(a.mul(a.of(2),a.add(a.mul(aa,cc),a.mul(bb,dd))),a.add(a.mul(aa,dd),a.mul(bb,cc))),a.of(18));
            for(double offset:new double[]{0,30_000_000}) {
                var vertices=List.of(vertex(a,offset,offset,0,0,0,0),vertex(a,offset+1,offset,c0-1,1,s0,s0*2000),
                        vertex(a,offset,offset+1,c1-1,1,s1,s1*2000));
                var result=integrate(vertices,window(a,offset,offset,offset+1,offset+1,0,1),error,a.mul(error,a.of(2000)),12,8,a);
                var prepared=prepare(vertices,window(a,offset,offset,offset+1,offset+1,0,1),a);
                check(integratePrepared(prepared,vertices,error,a.mul(error,a.of(2000)),12,8,a).equals(result),"prepared barycentric source matches independent clip route");
                var alternate=vertices.stream().map(v -> new Vertex(v.x(),v.z(),v.low(),v.height(),a.mul(v.solid(),a.of(3)),a.mul(v.mass(),a.of(2)))).toList();
                check(integratePrepared(prepared,alternate,error,a.mul(error,a.of(2000)),12,8,a).equals(
                        integrate(alternate,window(a,offset,offset,offset+1,offset+1,0,1),error,a.mul(error,a.of(2000)),12,8,a)),"same clip geometry handles different source stocks independently");
                exact(result.solid(),oracle,error,a,"mixed angular source/slab exact oracle i="+i+" offset="+offset);
                exact(result.mass(),a.mul(oracle,a.of(2000)),a.mul(error,a.of(2000)),a,"mixed source density oracle");
                check(footprintArea(vertices,window(a,offset,offset,offset+1,offset+1,0,1),a).equals(a.of(.5)),"translated original triangle exact area");
            }
        }
    }
    private static void arithmeticParity() {
        var compact=new Arithmetic(8192,n -> {});var reference=new Arithmetic(8192,n -> {},false);
        var random=new java.util.Random(0x179103L);
        double[] extremes={0,-0d,Double.MIN_VALUE,-Double.MIN_VALUE,Double.MIN_NORMAL,Double.MAX_VALUE,-Double.MAX_VALUE,1,-1};
        for(int i=0;i<400;i++) {
            double x=i<extremes.length?extremes[i]:Math.scalb(random.nextDouble()-.5,random.nextInt(2000)-1000);
            double y=i<extremes.length?extremes[extremes.length-1-i]:Math.scalb(random.nextDouble()+.01,random.nextInt(2000)-1000);
            Q a=compact.of(x),b=compact.of(y),ra=reference.of(x),rb=reference.of(y);
            check(a.equals(ra)&&b.equals(rb),"canonical exact binary operands");
            check(compact.add(a,b).equals(reference.add(ra,rb)),"pre-reduced denominator exact addition");
            check(compact.sub(a,b).equals(reference.sub(ra,rb)),"pre-reduced denominator exact subtraction");
            check(compact.mul(a,b).equals(reference.mul(ra,rb)),"cross-cancelled exact multiplication");
            if(b.signum()!=0)check(compact.div(a,b).equals(reference.div(ra,rb)),"cross-cancelled exact division");
        }
        for(int i=0;i<1200;i++) {
            var n=new java.math.BigInteger(1+random.nextInt(800),random).add(java.math.BigInteger.ONE);
            var d=new java.math.BigInteger(n.bitLength(),random).setBit(n.bitLength()-1);
            int exponent=random.nextInt(2100)-1150;
            if(exponent>=0)n=n.shiftLeft(exponent);else d=d.shiftLeft(-exponent);
            if((i&1)!=0)n=n.negate();
            var gcd=n.gcd(d);Q q=new Q(n.divide(gcd),d.divide(gcd));
            directedRounding(q,compact,reference);
        }
        for(double v:extremes) {
            Q q=compact.of(v);directedRounding(q,compact,reference);
            if(v!=0&&Double.isFinite(Math.nextUp(v))) {
                Q midpoint=compact.div(compact.add(q,compact.of(Math.nextUp(v))),compact.of(2));
                directedRounding(midpoint,compact,reference);
                Q epsilon=compact.div(compact.sub(compact.of(Math.nextUp(v)),q),compact.of(1024));
                directedRounding(compact.add(midpoint,epsilon),compact,reference);
                directedRounding(compact.sub(midpoint,epsilon),compact,reference);
            }
        }
        var huge=compact.mul(compact.of(Double.MAX_VALUE),compact.of(2));boolean overflow=false;
        try {compact.rounded(huge,true);}catch(Refusal e){overflow=e.reason.equals("NUMERICAL_UNRESOLVED");}
        check(overflow,"directed binary overflow is refused, never clamped into finite enclosure");
    }
    private static void directedRounding(Q q,Arithmetic candidate,Arithmetic reference) {
        for(boolean upper:new boolean[]{false,true}) {
            double value=candidate.rounded(q,upper),old=reference.rounded(q,upper);
            check(Double.doubleToRawLongBits(value)==Double.doubleToRawLongBits(old),"integer-ULP directed endpoint equals decimal-reference endpoint");
            int order=candidate.of(value).compareTo(q);
            check(upper?order>=0:order<=0,"directed endpoint encloses exact rational");
            double neighbor=upper?Math.nextDown(value):Math.nextUp(value);
            if(Double.isFinite(neighbor)) {
                int adjacent=candidate.of(neighbor).compareTo(q);
                check(upper?adjacent<0:adjacent>0,"adjacent representable endpoint cannot also enclose exact rational");
            }
        }
    }
    private static void dyadicEnclosureOracles() {
        var a=arithmetic();var random=new java.util.Random(0x81792L);
        for(int i=0;i<320;i++) {
            int scale=random.nextInt(1600)-800;
            Q magnitude=a.of(Math.scalb(1+random.nextDouble(),scale));
            Q lower=a.div(magnitude,a.of(3+2L*i));if((i&1)!=0)lower=a.sub(ZERO,lower);
            Q width=a.div(magnitude,a.of(17+2L*i)),upper=a.add(lower,width);
            Q allowance=a.div(magnitude,a.of(31+2L*i));var input=new Bound(lower,upper);
            var value=a.dyadicEnclosure(input,allowance);
            check(value.lower().compareTo(lower)<=0&&value.upper().compareTo(upper)>=0,"dyadic interval encloses both exact rational endpoints, including signed cases");
            check(a.sub(a.sub(value.upper(),value.lower()),width).compareTo(allowance)<=0,"dyadic widening is within its separate exact allowance");
            check(value.lower().d().bitCount()==1&&value.upper().d().bitCount()==1,"bounded sums use power-of-two denominators");
            check(a.dyadicEnclosure(value,allowance).equals(value),"same-grid projection is idempotent");
            var point=a.dyadicEnclosure(new Bound(lower,lower),allowance);
            exact(point,lower,allowance,a,"exact non-dyadic point outward enclosure");
        }
        // Individually valid coprime denominators can exhaust a naive sum;
        // enclose each contribution BEFORE addition, under the same bit cap.
        var bounded=new Arithmetic(256,n -> {});var first=new Q(java.math.BigInteger.ONE,java.math.BigInteger.ONE.shiftLeft(190).subtract(java.math.BigInteger.ONE));
        var second=new Q(java.math.BigInteger.ONE,java.math.BigInteger.ONE.shiftLeft(191).subtract(java.math.BigInteger.ONE));
        boolean refused=false;try{bounded.add(first,second);}catch(Refusal e){refused=e.reason.equals("RATIONAL_BITS_EXHAUSTED");}
        check(refused,"control rational sum exceeds unchanged 256-bit policy");
        Q error=bounded.of(Math.scalb(1d,-180));
        var sum=bounded.dyadicEnclosure(new Bound(first,first),error).plus(bounded.dyadicEnclosure(new Bound(second,second),error),bounded);
        Q oracle=a.add(first,second);exact(sum,oracle,a.mul(error,a.of(2)),a,"bounded dyadic sum vs independent high-budget exact oracle");
        refused=false;try{bounded.dyadicEnclosure(new Bound(first,first),ZERO);}catch(Refusal e){refused=e.reason.equals("OUTPUT_PRECISION_UNRESOLVED");}
        check(refused,"zero rounding allowance is not silently enlarged");
        refused=false;try{bounded.dyadicEnclosure(new Bound(first,first),bounded.of(Math.scalb(1d,-255)));}catch(Refusal e){refused=e.reason.equals("RATIONAL_BITS_EXHAUSTED");}
        check(refused,"unrepresentable dyadic grid respects unchanged bit policy");
        System.out.println("SEDIMENT_DYADIC_ENCLOSURE_ORACLES_OK signed_intervals=true exact_widening_allowance=true coprime_denominator_control=true unchanged_bit_cap=true synthetic_kernel=true publication=false");
    }
    private static void preparedRejection() {
        var a=arithmetic();var vertices=List.of(vertex(a,0,0,0,1,.5,1000),vertex(a,1,0,0,1,.5,1000),vertex(a,0,1,0,1,.5,1000));
        var p=prepare(vertices,window(a,0,0,1,1,0,1),a);boolean refused=false;
        var foreign=List.of(vertex(a,0,0,0,2,.5,1000),vertices.get(1),vertices.get(2));
        try {integratePrepared(p,foreign,a.of(1e-7),a.of(1e-3),12,8,a);}
        catch(Refusal e) {refused=e.reason.equals("FOREIGN_SLAB_GEOMETRY");}
        check(refused,"source cannot borrow prepared geometry from another layer");
        check(integratePrepared(p,vertices,a.of(1e-7),a.of(1e-3),12,8,a).equals(integrate(vertices,window(a,0,0,1,1,0,1),a.of(1e-7),a.of(1e-3),12,8,a)),"foreign geometry failure leaves prepared facts intact");
    }
    private static void horizontalFootprintOracles() {
        var a=arithmetic();Q error=a.of(1e-6);int observations=0;
        for(double offset:new double[]{0,30_000_000}) {
            var original=List.of(vertex(a,offset,offset,-.75,0,0,0),vertex(a,offset+3,offset,-1.5,2,.5,5),
                    vertex(a,offset,offset+3,.25,1,.125,7));
            var window=window(a,offset+.25,offset+.5,offset+2.5,offset+2.25,-10,10);
            var horizontal=prepareHorizontal(original,window,a);
            for(int layer=0;layer<6;layer++) {
                double shift=layer/8d;
                var vertices=original.stream().map(v->new Vertex(v.x(),v.z(),a.add(v.low(),a.of(shift)),
                        v.height(),v.solid(),v.mass())).toList();
                for(double y:new double[]{-10,-1,-.25,0,.5,1,1.5,3,10}) {
                    var slab=new Window(window.minX(),window.minZ(),window.maxX(),window.maxZ(),a.of(y),a.of(y+.75));
                    samePrepared(prepare(vertices,slab,a),prepareOnFootprint(horizontal,vertices,slab,a));observations++;
                }
            }
            boolean refused=false;
            var foreign=new Window(a.add(window.minX(),ONE),window.minZ(),window.maxX(),window.maxZ(),window.minY(),window.maxY());
            try{prepareOnFootprint(horizontal,original,foreign,a);}catch(Refusal e){refused=e.reason.equals("FOREIGN_HORIZONTAL_FOOTPRINT");}
            check(refused,"prepared basis cannot be borrowed by another footprint");
            var changed=new java.util.ArrayList<>(original);var first=changed.getFirst();
            changed.set(0,new Vertex(a.add(first.x(),ONE),first.z(),first.low(),first.height(),first.solid(),first.mass()));refused=false;
            try{prepareOnFootprint(horizontal,changed,window,a);}catch(Refusal e){refused=e.reason.equals("FOREIGN_HORIZONTAL_FOOTPRINT");}
            check(refused,"prepared basis cannot be borrowed by another original triangle");
            var before=integratePrepared(prepareOnFootprint(horizontal,original,window,a),original,error,error,12,8,a);
            check(before.equals(integratePrepared(prepare(original,window,a),original,error,error,12,8,a)),"foreign rejection leaves original immutable horizontal basis reusable");
            validateSourceGroup(List.of(original),a);
            var invalid=new java.util.ArrayList<>(original);var zeroHeight=invalid.getFirst();
            invalid.set(0,new Vertex(zeroHeight.x(),zeroHeight.z(),zeroHeight.low(),zeroHeight.height(),ONE,ZERO));refused=false;
            try{validateSourceGroup(List.of(original,invalid),a);}catch(Refusal e){refused=e.reason.equals("SOURCE_MISMATCH");}
            check(refused,"one-time source validation rejects late positive inventory at zero height even before empty-slab shortcut");
            refused=false;try{validateSourceGroup(List.of(original,changed),a);}catch(Refusal e){refused=e.reason.equals("FOREIGN_SLAB_GEOMETRY");}
            check(refused,"one-time validation cannot borrow original source geometry across a later group entry");
        }
        System.out.println("SEDIMENT_HORIZONTAL_BASIS_ORACLES_OK observations="+observations+" independent_prepare_reference=true complete_exact_geometry_records=true changed_vertical_layers=true translated_original_triangles=true foreign_refused=true synthetic_kernel=true publication=false");
    }
    private static void samePrepared(Prepared reference,Prepared candidate) {
        for(String name:new String[]{"nodes","fans","bulk"})try {
            var field=Prepared.class.getDeclaredField(name);field.setAccessible(true);
            check(field.get(reference).equals(field.get(candidate)),"complete exact prepared "+name+" matches independent horizontal clipping across every layer/slab/translation");
        }catch(ReflectiveOperationException e){throw new AssertionError("Prepared geometry oracle failed",e);}
    }
}
