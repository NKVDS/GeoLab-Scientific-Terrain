package com.geolab.worldgen.natural;

import com.geolab.worldgen.causal.CausalMultiBasinHistoryTest;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Invocation-local identity reuse, not a changed source or reduced audit. */
public final class SparseRockIdentityReuseTest {
    private static long checks;
    private static volatile String consumed;

    public static void main(String[] args) throws Exception {
        var prepared=CausalMultiBasinHistoryTest.identityReuseFixture();
        var parent=prepared.parent();
        var mesh=parent.mesh();var plan=parent.plan();
        var rock=parent.evolution().geologicalRockModel().orElseThrow();
        var reference=SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,false);
        var reused=SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,true);
        same(reference,reused);
        check(reference.fingerprint().equals(parent.evolution().fingerprint()),"default component uses the same accepted execution");
        check(reference.acceptedSteps()>plan.epochs().size() && reference.geologicalWithdrawals().size()>1,"actual adaptive multi-epoch incision, not single-step control");
        long repeated=reference.geologicalWithdrawals().stream().mapToLong(w->w.particles().size()).sum();
        var rocks=Collections.newSetFromMap(new IdentityHashMap<GeologicalMaterial,Boolean>());
        reference.geologicalWithdrawals().forEach(w->w.particles().forEach(p->rocks.add(p.rock())));
        check(repeated>rocks.size(),"executed history actually repeats source-identity construction");
        direct(rock,mesh);
        for(long budget:new long[]{reference.workConsumed(),reference.workConsumed()-1}) {
            var l=plan.limits();
            var bounded=new SparseLandscapeEvolution.Plan(plan.epochs(),new SparseLandscapeEvolution.Limits(l.maximumNodes(),l.maximumEdges(),l.maximumSteps(),budget,
                    l.maximumStepYears(),l.minimumStepYears(),l.cflFraction(),l.relativeBalanceTolerance()));
            var a=SparseLandscapeEvolution.evolveGeological(mesh,bounded,rock,false);
            var b=SparseLandscapeEvolution.evolveGeological(mesh,bounded,rock,true);
            same(a,b);
            check(a.status()==(budget==reference.workConsumed()?SparseLandscapeEvolution.Status.COMPLETE:SparseLandscapeEvolution.Status.UNKNOWN),"same exact/one-short execution admission");
            if(a.status()!=SparseLandscapeEvolution.Status.COMPLETE)check(a.unknownReason()==SparseLandscapeEvolution.UnknownReason.WORK_EXHAUSTED,"one-short budget not silently expanded");
        }
        rejects(IllegalArgumentException.class,()->new SparseLandscapeEvolution.Epoch("empty",1,0,Set.of()),"empty process declaration still refuses");
        var inactive=new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("no-incision",1,0,Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),plan.limits());
        same(SparseLandscapeEvolution.evolveGeological(mesh,inactive,rock,false),SparseLandscapeEvolution.evolveGeological(mesh,inactive,rock,true));
        var checkpoints=new AtomicInteger();
        PlanningCancellation.run(()->{checkpoints.incrementAndGet();return false;},()->SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,false));
        int midpoint=Math.max(1,checkpoints.get()/2);
        for(boolean reuse:new boolean[]{false,true}) {
            var seen=new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>midpoint,
                    ()->SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,reuse)),"mid-execution cancellation remains effective");
        }
        same(reference,SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,true));
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseLandscapeEvolution.Result>>();
            for(int i=0;i<6;i++)jobs.add(()->SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,true));
            for(var future:executor.invokeAll(jobs))same(reference,future.get());
        }
        owner(reused,Collections.newSetFromMap(new IdentityHashMap<>()));
        cost("actual_adaptive_history",()->SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,false),()->SparseLandscapeEvolution.evolveGeological(mesh,plan,rock,true));
        cost("diffusion_only_no_incision",()->SparseLandscapeEvolution.evolveGeological(mesh,inactive,rock,false),()->SparseLandscapeEvolution.evolveGeological(mesh,inactive,rock,true));
        System.out.println("SPARSE_ROCK_IDENTITY_REUSE_OK checks="+checks+" actual_nodes="+mesh.nodes().size()+" accepted_steps="+reference.acceptedSteps()
                +" original_identity_hashes="+repeated+" touched_rock_objects="+rocks.size()+" all_state_transfer_withdrawal_bits=true same_work=true same_fingerprints=true"
                +" default_enabled=false invocation_local=true demand_populated=true no_retained_memo=true native=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }

    private static void direct(SparseRockModel rock,SparseLandscapeEvolution.Mesh mesh) throws Exception {
        var session=new SparseRockModel.IdentitySession(rock);
        var profile=rock.profiles().values().stream().filter(p->p.segments().size()>1).findFirst().orElseThrow();
        var top=profile.segments().getLast();var bottom=profile.segments().getFirst();
        var oldCount=new AtomicInteger();var newCount=new AtomicInteger();
        var empty=rock.withdraw("identity",0,profile.nodeId(),top.highY(),top.highY(),newCount::incrementAndGet,session);
        check(empty.particles().isEmpty()&&session.size()==0,"zero withdrawal does not eagerly hash unused sources");
        var field=session.getClass().getDeclaredField("components");field.setAccessible(true);
        check(field.get(session)==null,"inactive identity map not even allocated");
        newCount.set(0);
        var expected=rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),oldCount::incrementAndGet);
        var actual=rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),newCount::incrementAndGet,session);
        check(expected.equals(actual)&&oldCount.get()==newCount.get(),"cross-layer withdrawals preserve all records and structural charges");
        var touched=Collections.newSetFromMap(new IdentityHashMap<GeologicalMaterial,Boolean>());
        profile.segments().forEach(s->touched.add(s.rock()));
        check(session.size()==touched.size(),"memo has exactly admitted touched rock-object cardinality");
        int size=session.size();
        for(int i=0;i<20;i++)check(expected.equals(rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),()->{},session)),"repeated query keeps exact independent uncached identity");
        check(session.size()==size,"repeated queries cannot grow the memo");
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,
                ()->rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),()->{},session)),"direct memo path cancellation");
        var stopped=new AtomicInteger();
        rejects(VisitStopped.class,()->rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),()->{if(stopped.incrementAndGet()==2)throw new VisitStopped();},session),"caller structural allowance is not bypassed on cache hits");
        check(expected.equals(rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),()->{},session)),"retry after mid-query refusal deterministic");
        for(boolean reuse:new boolean[]{false,true})rejects(IllegalArgumentException.class,
                ()->rock.withdraw("identity",1,profile.nodeId(),top.highY(),Math.nextDown(bottom.lowY()),()->{},reuse?session:null),"out-of-source cut refuses in both paths");
        int segments=rock.profiles().values().stream().mapToInt(p->p.segments().size()).sum();
        var other=new SparseRockModel(mesh,"different-geology-history",new ArrayList<>(rock.profiles().values()),segments);
        var foreign=new SparseRockModel.IdentitySession(other);
        rejects(IllegalArgumentException.class,()->rock.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),()->{},foreign),"foreign identity owner refused");
        var foreignCut=other.withdraw("identity",1,profile.nodeId(),top.highY(),bottom.lowY(),()->{},foreign);
        check(!foreignCut.particles().getFirst().componentId().equals(expected.particles().getFirst().componentId()),"same rock under different geological history keeps separate source identity");
        for(var p:expected.particles())check(p.componentId().equals(NaturalDigests.digest(SparseRockModel.VERSION,rock.geologyFingerprint(),p.rock().toString())),"original digest encoding independently matches");
    }
    private static final class VisitStopped extends RuntimeException { }
    private static void same(SparseLandscapeEvolution.Result a,SparseLandscapeEvolution.Result b) {
        check(a.fingerprint().equals(b.fingerprint()),"complete/partial execution digest unchanged");
        check(a.status()==b.status()&&a.unknownReason()==b.unknownReason()&&a.detail().equals(b.detail()),"same admission/refusal detail");
        check(a.nodes().equals(b.nodes())&&a.initialNodes().equals(b.initialNodes())&&a.transfers().equals(b.transfers())
                &&a.history().equals(b.history())&&a.geologicalWithdrawals().equals(b.geologicalWithdrawals()),"every nodal/transfer/epoch/withdrawal record unchanged");
        check(a.solidBalance().equals(b.solidBalance())&&a.waterBalance().equals(b.waterBalance())
                &&a.waterTransfers().equals(b.waterTransfers())&&a.continuationWaterBalance().equals(b.continuationWaterBalance()),"solid/water ledgers unchanged");
        check(a.workConsumed()==b.workConsumed()&&a.acceptedSteps()==b.acceptedSteps(),"same logical work/steps");
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof SparseRockModel.IdentitySession),"completed result graph cannot retain invocation scratch");
        if(value instanceof Map<?,?> map){for(var e:map.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> values){for(var item:values)owner(item,seen);return;}
        if(value instanceof Optional<?> optional){if(optional.isPresent())owner(optional.orElseThrow(),seen);return;}
        if(value.getClass().isEnum()||!value.getClass().getName().startsWith("com.geolab."))return;
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&!f.getType().isPrimitive()) {
            f.setAccessible(true);owner(f.get(value),seen);
        }
    }
    private record Cost(long nanos,long bytes) { }
    private static void cost(String scope,Supplier<SparseLandscapeEvolution.Result> old,Supplier<SparseLandscapeEvolution.Result> candidate) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();
        long thread=Thread.currentThread().threadId();
        var reference=new Cost[8];var reused=new Cost[8];
        for(int round=-4;round<8;round++) {
            Cost a,b;
            if((round&1)==0){a=measure(old,bean,thread);b=measure(candidate,bean,thread);}
            else {b=measure(candidate,bean,thread);a=measure(old,bean,thread);}
            if(round>=0){reference[round]=a;reused[round]=b;}
        }
        System.out.println("ROCK_IDENTITY_REUSE_PAIRED_COST scope="+scope+" reference="+Arrays.toString(reference)+" reused="+Arrays.toString(reused)
                +" warmup_pairs=4 measured_pairs=8 alternating=true same_jvm=true mesh_plan_rock_precompiled=true execution_and_result_fingerprints_included=true"
                +" upstream_profile_reconstruction_stratigraphy_source_water_solve_native_client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static Cost measure(Supplier<SparseLandscapeEvolution.Result> run,com.sun.management.ThreadMXBean bean,long thread) {
        long bytes=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        var result=run.get();consumed=result.fingerprint();
        return new Cost(System.nanoTime()-start,bean.getThreadAllocatedBytes(thread)-bytes);
    }
    private static void check(boolean value,String message) {checks++;if(!value)throw new AssertionError(message);}
    private static void rejects(Class<? extends Throwable> type,Runnable run,String message) {
        try{run.run();throw new AssertionError(message);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}
    }
}
