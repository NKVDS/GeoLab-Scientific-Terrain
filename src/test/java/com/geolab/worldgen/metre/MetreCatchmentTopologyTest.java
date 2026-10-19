package com.geolab.worldgen.metre;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.Random;

/** Frozen boxed oracle plus independent minimax relaxation on small beds. */
public final class MetreCatchmentTopologyTest {
    private static final int[][] D4 = {{-1,0},{1,0},{0,-1},{0,1}};
    private static long checks;
    private record Node(int index,double level) {}
    private record Oracle(double[] spill,int[] receivers,Integer[] order,double[] p,double[] q,int[] counts,boolean[] edge) {}
    private static void check(boolean value,String why) { checks++;if(!value)throw new AssertionError(why); }
    private static void bits(double a,double b,String why) {
        check(Double.doubleToRawLongBits(a)==Double.doubleToRawLongBits(b),why+" "+Double.toHexString(a)+" != "+Double.toHexString(b));
    }
    private static long tie(long seed,int x,int z) {
        long h=seed^((long)x*0x9E3779B97F4A7C15L)^((long)z*0xC2B2AE3D27D4EB4FL);
        h^=h>>>33;h*=0xff51afd7ed558ccdL;h^=h>>>33;h*=0xc4ceb9fe1a85ec53L;return h^(h>>>33);
    }
    private static Oracle oracle(StagedMetrePatch.Bounds b,long seed,double[] bed,double[] p0,double[] q0) {
        int n=bed.length;double[] spill=new double[n],p=p0.clone(),q=q0.clone();
        long[] ties=new long[n];int[] receiver=new int[n],count=new int[n];
        boolean[] settled=new boolean[n],edge=new boolean[n];
        Arrays.fill(spill,Double.POSITIVE_INFINITY);Arrays.fill(receiver,-1);Arrays.fill(count,1);
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::level).thenComparingInt(Node::index));
        for(int i=0;i<n;i++) {
            int x=i%b.width(),z=i/b.width();ties[i]=tie(seed,b.minX()+x,b.minZ()+z);
            if(x==0||z==0||x==b.width()-1||z==b.depth()-1){edge[i]=true;spill[i]=bed[i];queue.add(new Node(i,spill[i]));}
        }
        while(!queue.isEmpty()) {
            var next=queue.remove();int i=next.index();
            if(settled[i]||Double.compare(next.level(),spill[i])!=0)continue;
            settled[i]=true;int x=i%b.width(),z=i/b.width();
            for(int[] d:D4) {
                int ax=x+d[0],az=z+d[1];if(ax<0||az<0||ax>=b.width()||az>=b.depth())continue;
                int j=az*b.width()+ax;double value=Math.max(spill[i],bed[j]);
                if(value<spill[j]){spill[j]=value;queue.add(new Node(j,value));}
            }
        }
        Comparator<Integer> ascending=(a,c)-> {
            int h=Double.compare(bed[a],bed[c]);return h!=0?h:Long.compareUnsigned(ties[a],ties[c]);
        };
        for(int i=0;i<n;i++) {
            int x=i%b.width(),z=i/b.width();
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                if(dx==0&&dz==0)continue;
                int ax=x+dx,az=z+dz;if(ax<0||az<0||ax>=b.width()||az>=b.depth())continue;
                int j=az*b.width()+ax;
                if(ascending.compare(j,i)<0&&(receiver[i]<0||ascending.compare(j,receiver[i])<0))receiver[i]=j;
            }
        }
        Integer[] order=new Integer[n];Arrays.setAll(order,i->i);Arrays.sort(order,ascending.reversed());
        for(int i:order)if(receiver[i]>=0) {
            int to=receiver[i];p[to]+=p[i];q[to]+=q[i];count[to]=Math.addExact(count[to],count[i]);edge[to]|=edge[i];
        }
        return new Oracle(spill,receiver,order,p,q,count,edge);
    }
    private static void compare(StagedMetrePatch.Bounds b,long seed,double[] bed,Random random,boolean independent) {
        int n=bed.length;double[] p=new double[n],q=new double[n];
        for(int i=0;i<n;i++){p[i]=Math.scalb(random.nextDouble(),random.nextInt(30)-15);q[i]=p[i]*random.nextDouble();}
        var expected=oracle(b,seed,bed,p,q);
        var topology=MetreCatchmentTopology.survey(b,seed,(x,z)->bed[(z-b.minZ())*b.width()+x-b.minX()],n).compileRoutingOrder();
        var actual=topology.accumulate((x,z)->p[(z-b.minZ())*b.width()+x-b.minX()],(x,z)->q[(z-b.minZ())*b.width()+x-b.minX()]);
        for(int i=0;i<n;i++) {
            bits(bed[i],topology.bed(i),"Final bed must not be filled");
            bits(expected.spill()[i],topology.escape(i),"Exact escape potential");
            check(expected.receivers()[i]==topology.receiver(i),"Exact D8 receiver");
            check(expected.order()[i]==topology.orderedCell(i),"Stable descending/tie order");
            bits(expected.p()[i],actual.precipitation(i),"Raw-bit rainfall accumulation");
            bits(expected.q()[i],actual.runoff(i),"Raw-bit runoff accumulation");
            check(expected.counts()[i]==actual.contributors(i),"No duplicated or missing catchment cell");
            check(expected.edge()[i]==actual.touchesBoundary(i),"No artificial closed boundary");
        }
        check(topology.retainedArrayBytes()==32L*n,"Retained arrays accounted");
        for(boolean closed:new boolean[]{false,true}) {
            var support=topology.forcingSupport(1.5,3,closed);
            int[] reads={0};
            var pruned=topology.accumulate((x,z)->{reads[0]++;return p[(z-b.minZ())*b.width()+x-b.minX()];},
                    (x,z)->q[(z-b.minZ())*b.width()+x-b.minX()],support);
            check(reads[0]==support.requiredCells(),"Only the complete required forcing domain was observed");
            for(int i=0;i<n;i++)if(topology.receiver(i)<0&&topology.escape(i)-topology.bed(i)>=1.5
                    &&expected.counts()[i]>=3&&(!closed||!expected.edge()[i])
                    &&i%b.width()>0&&i%b.width()<b.width()-1&&i/b.width()>0&&i/b.width()<b.depth()-1) {
                bits(expected.p()[i],pruned.precipitation(i),"Pruned forcing preserves all eligible rainfall");
                bits(expected.q()[i],pruned.runoff(i),"Pruned forcing preserves all eligible runoff");
            }
        }
        if(independent) {
            double[] relaxed=new double[n];Arrays.fill(relaxed,Double.POSITIVE_INFINITY);
            for(int i=0;i<n;i++)if(i%b.width()==0||i%b.width()==b.width()-1||i/b.width()==0||i/b.width()==b.depth()-1)relaxed[i]=bed[i];
            for(int iteration=0;iteration<n;iteration++) {
                boolean changed=false;
                for(int i=0;i<n;i++)for(int j:new int[]{i-1,i+1,i-b.width(),i+b.width()}) {
                    if(j<0||j>=n||Math.abs(i%b.width()-j%b.width())+Math.abs(i/b.width()-j/b.width())!=1)continue;
                    double v=Math.max(relaxed[j],bed[i]);if(v<relaxed[i]){relaxed[i]=v;changed=true;}
                }
                if(!changed)break;
            }
            for(int i=0;i<n;i++)check(relaxed[i]==topology.escape(i),"Independent D4 minimax fixed point");
        }
    }
    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("cost")) { costProbe(); return; }
        if (args.length != 0) throw new IllegalArgumentException("Unknown topology test mode");
        var random=new Random(0x43534720261015L);
        for(int mask=0;mask<512;mask++) {
            double[] bed=new double[9];for(int i=0;i<9;i++)bed[i]=(mask&(1<<i))==0?0:2;
            compare(new StagedMetrePatch.Bounds(-2,-1,3,3),mask,bed,random,true);
        }
        for(int run=0;run<256;run++) {
            int w=1+random.nextInt(29),d=1+random.nextInt(31);double[] bed=new double[w*d];
            for(int i=0;i<bed.length;i++)bed[i]=switch(run%6) {
                case 0->random.nextInt(7);case 1->random.nextDouble()*4096-2048;
                case 2->(i&1)==0?-0.0:+0.0;case 3->Math.nextUp(1d+random.nextInt(2));
                case 4->Math.nextDown(1d+random.nextInt(2));default->Math.abs(i%w-w/2)+Math.abs(i/w-d/2);
            };
            compare(new StagedMetrePatch.Bounds(-300+run,700-run,w,d),random.nextLong(),bed,random,run<30);
        }
        try {
            PlanningCancellation.run(()->true,()->MetreCatchmentTopology.survey(new StagedMetrePatch.Bounds(0,0,3,3),1,(x,z)->0,9));
            throw new AssertionError("Cancelled topology was published");
        }catch(PlanningCancellation.Cancelled expected){checks++;}
        try {
            MetreCatchmentTopology.survey(new StagedMetrePatch.Bounds(0,0,3,3),1,(x,z)->Double.NaN,9);
            throw new AssertionError("Nonfinite bed accepted");
        }catch(IllegalArgumentException expected){checks++;}
        try {
            MetreCatchmentTopology.survey(new StagedMetrePatch.Bounds(0,0,3,3),1,(x,z)->0,8);
            throw new AssertionError("Exceeded support budget");
        }catch(IllegalArgumentException expected){checks++;}
        System.out.println("METRE_CATCHMENT_TOPOLOGY_OK checks="+checks+" independent_minimax=true gameplay=false");
    }

    private static volatile long costChecksum;
    private record Cost(double milliseconds, long allocatedBytes, long checksum) { }
    private static void costProbe() {
        var b = new StagedMetrePatch.Bounds(-128, -128, 257, 257);
        int n = b.width() * b.depth();
        double[] bed = new double[n], p = new double[n], q = new double[n];
        var random = new Random(0x5032434f5354L);
        for (int i = 0; i < n; i++) {
            int x = i % b.width() - 128, z = i / b.width() - 128;
            bed[i] = 100 + 20 * Math.sin(x * .07) + 10 * Math.cos(z * .09) + (i % 13) * .01;
            p[i] = random.nextDouble() * .002; q[i] = p[i] * random.nextDouble();
        }
        // Scientific/parity checks are outside the timed region.
        compare(b, 73, bed, new Random(73), false);
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        if (!bean.isThreadAllocatedMemorySupported()) throw new IllegalStateException("Allocation counter unavailable");
        if (!bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
        for (int i = 0; i < 3; i++) for (int mode = 0; mode < 3; mode++) cost(b, bed, p, q, mode, bean);
        var reference = new java.util.ArrayList<Cost>();
        var fresh = new java.util.ArrayList<Cost>(); var shared = new java.util.ArrayList<Cost>();
        for (int i = 0; i < 6; i++) {
            // Rotate all modes to reduce fixed-order JIT/GC bias.
            for (int offset = 0; offset < 3; offset++) {
                int mode = (i + offset) % 3;
                var result = cost(b, bed, p, q, mode, bean);
                (mode == 0 ? reference : mode == 1 ? fresh : shared).add(result);
            }
            check(reference.getLast().checksum() == fresh.getLast().checksum()
                    && fresh.getLast().checksum() == shared.getLast().checksum(), "all timed forcing outputs agree");
        }
        System.out.println("CATCHMENT_SHARED_TOPOLOGY_COST cells=" + n + " forcings=8 boxed_reference=" + reference
                + " compiled_fresh=" + fresh + " compiled_shared=" + shared
                + " checks=" + checks + " checksum=" + costChecksum
                + " same_final_bed=true same_merge_order=true live_world=false full_chunks_per_second=UNMEASURED");
    }

    private static Cost cost(StagedMetrePatch.Bounds b, double[] bed, double[] p, double[] q, int mode,
                             com.sun.management.ThreadMXBean bean) {
        long thread = Thread.currentThread().threadId(), before = bean.getThreadAllocatedBytes(thread);
        long start = System.nanoTime(), checksum = 0;
        var topology = mode == 2 ? MetreCatchmentTopology.survey(b, 73,
                (x,z) -> bed[(z-b.minZ())*b.width()+x-b.minX()], bed.length).compileRoutingOrder() : null;
        for (int budget = 0; budget < 8; budget++) {
            if (mode != 0) {
                if (mode == 1) topology = MetreCatchmentTopology.survey(b, 73,
                        (x,z) -> bed[(z-b.minZ())*b.width()+x-b.minX()], bed.length).compileRoutingOrder();
                var accumulation = topology.accumulate((x,z) -> p[(z-b.minZ())*b.width()+x-b.minX()],
                        (x,z) -> q[(z-b.minZ())*b.width()+x-b.minX()]);
                for (int i = 0; i < bed.length; i++) checksum = 31 * checksum
                        + Double.doubleToRawLongBits(accumulation.runoff(i));
            } else {
                var result = oracle(b, 73, bed, p, q);
                for (double runoff : result.q()) checksum = 31 * checksum + Double.doubleToRawLongBits(runoff);
            }
        }
        double ms = (System.nanoTime() - start) / 1e6;
        long allocated = bean.getThreadAllocatedBytes(thread) - before;
        costChecksum = checksum;
        return new Cost(ms, allocated, checksum);
    }
}
