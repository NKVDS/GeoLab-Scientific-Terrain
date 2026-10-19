package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual selected-history query -> bounded transient admission -> linear
 * ownership. Native/world authority is deliberately not supplied. */
public final class CausalOwnedConservativeWindowTest {
    private static final long WORK=16_000_000;
    private static int checks;
    private static volatile String consumed;
    private static SparseConservativeStockOwnership.Session session(CausalJointCapabilityCompiler.Program p) {
        return p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(10000,64,4096,8192,WORK)).requireComplete();
    }
    private static CausalConservativeJointColumnQuery.Limits limits(long work) {
        return new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,4000,10000,10000,200000,
                CausalSpatialJointColumnQueryTest.POLICY,work),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK));
    }
    private static CausalConservativeColumnPartition.OwnedOutcome claim(CausalJointCapabilityCompiler.Program p,SparseConservativeStockOwnership.Session s,long work) {
        return p.claimConservativeSourceWindow(s,-34,-34,1568,2,limits(work));
    }
    private static SparseConservativeStockOwnership.Window window(int first,int count){return new SparseConservativeStockOwnership.Window(-34,-34,first,count);}
    private static SparseConservativeStockOwnership.Admission reserve(SparseConservativeStockOwnership.Session s,String source,
            SparseConservativeStockOwnership.Window window,long work){return s.reserve(source,s.preparation(window),work);}
    public static void main(String[] args) throws Exception {
        var p=CausalConservativeColumnPartitionTest.program(true);var direct=p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK));
        var sources=direct.requireComplete().sources();check(!sources.sources().isEmpty()&&!sources.parent().geometry().sedimentBulkM3().isZero(),"actual positive multiepoch source integration");
        var s=session(p);var owned=claim(p,s,WORK);var handle=owned.requireComplete();
        check(owned.queryExecuted()&&!owned.idempotent()&&owned.partition().isPresent()&&s.activeReservations()==0,"first actual query commits one claim then releases transient admission");
        same(direct.requireComplete(),owned.partition().orElseThrow());
        check(handle.partitionFingerprint().equals(sources.fingerprint())&&handle.amounts().size()==sources.sources().size(),"exact current source partition consumed,not historical strata or point sample");
        var state=s.snapshot();var retry=claim(p,s,WORK);
        check(retry.requireComplete()==handle&&retry.idempotent()&&!retry.queryExecuted()&&retry.partition().isEmpty()&&s.snapshot()==state,"retry returns existing ownership WITHOUT pretending fresh geometry or executing source query");
        var reference=session(p).claim(sources,WORK);reference.requireComplete();
        check(owned.workConsumed()==direct.workConsumed()+reference.workConsumed()+5,"one allowance covers wrapper,reservation,full query and stock commit");
        check(claim(p,session(p),owned.workConsumed()).claim().isPresent(),"exact combined allowance");
        var shortSession=session(p);var empty=shortSession.snapshot();var shortOut=claim(p,shortSession,owned.workConsumed()-1);
        check(shortOut.claim().isEmpty()&&shortOut.reason().equals("WORK_EXHAUSTED")&&shortOut.queryExecuted()
                &&shortSession.snapshot()==empty&&shortSession.activeReservations()==0,"one-short final claim withholds stock and abandons reservation");
        var early=session(p);check(claim(p,early,1).claim().isEmpty()&&early.snapshot().claims().isEmpty()&&early.activeReservations()==0,"early budget refusal never prepares or reserves");
        check(claim(p,s,retry.workConsumed()).requireComplete()==handle,"exact fast retry allowance");
        check(claim(p,s,retry.workConsumed()-1).claim().isEmpty()&&s.snapshot()==state,"one-short fast retry cannot change state");
        var overlap=p.claimConservativeSourceWindow(s,-34,-34,1569,2,limits(WORK));
        check(overlap.reason().equals("WINDOW_OVERLAP")&&!overlap.queryExecuted()&&s.snapshot()==state,"known overlap rejected BEFORE any expensive source calculation");
        reservations(p,sources);negatives(p);cancellation(p);revocationAndFailure(p);concurrent(p);cost(p);
        check(!s.snapshot().globalStockSpent()&&!s.snapshot().worldRegistryBound()&&!handle.nativeMaterialAllocated()&&!handle.publicationAuthorized(),"no world/native authority from connected local ownership");
        System.out.println("CAUSAL_OWNED_CONSERVATIVE_WINDOW_OK checks="+checks+" actual_selected_history=true source_records_equal=true total_allowance=true"
                +" no_query_on_retry=true no_query_on_conflict=true bounded_nonblocking_reservation=true failed_cancelled_admission_cleaned=true"
                +" precommit_atomic=true postcommit_recoverable=true native=false world_registry=false global_spend=false natural_closure=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void same(CausalConservativeColumnPartition.Partition a,CausalConservativeColumnPartition.Partition b) {
        var x=a.sources();var y=b.sources();
        check(a.fingerprint().equals(b.fingerprint())&&x.fingerprint().equals(y.fingerprint()),"same bound observer identity despite reduced remaining work");
        check(x.observations().equals(y.observations())&&x.sources().equals(y.sources())&&x.layers().equals(y.layers())&&x.pools().equals(y.pools())
                &&x.sedimentSolidM3().equals(y.sedimentSolidM3())&&x.sedimentMassKg().equals(y.sedimentMassKg())&&x.allocatedPhases().equals(y.allocatedPhases()),"all actual phase/source/pool/uncertainty records agree,not just digest");
    }
    private static void reservations(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition partition) {
        var s=session(p);var before=s.snapshot();String source=p.surface().fingerprint();
        var admitted=reserve(s,source,window(1568,2),WORK);var ticket=admitted.reservation().orElseThrow();
        check(s.activeReservations()==1&&s.snapshot()==before,"transient preparation is not material debit or published claim");
        check(reserve(s,source,window(1568,2),WORK).reason().equals("WINDOW_IN_FLIGHT"),"duplicate preparation never blocks or starts second solver");
        check(reserve(s,source,window(1569,2),WORK).reason().equals("WINDOW_IN_FLIGHT"),"overlapping in-flight parcels conflict before query");
        check(s.claim(partition,WORK).reason().equals("WINDOW_IN_FLIGHT")&&s.snapshot()==before,"old direct entry point cannot steal reserved support");
        var during=claim(p,s,WORK);check(during.reason().equals("WINDOW_IN_FLIGHT")&&!during.queryExecuted()&&s.activeReservations()==1,"actual connected query honors existing preparation authority");
        var other=session(p);check(other.claimReserved(partition,ticket,WORK).reason().equals("RESERVATION_STALE_OR_FOREIGN")&&other.activeReservations()==0,"foreign reservation cannot authorize commit");
        check(s.abandon(ticket)&&!s.abandon(ticket)&&s.activeReservations()==0,"cleanup idempotent and frees transient admission only");
        check(s.reserve(source,ticket,WORK).reason().equals("RESERVATION_REUSED"),"a retired ticket cannot be reused and make stale cleanup authoritative again");
        var fresh=reserve(s,source,window(1568,2),WORK).reservation().orElseThrow();
        check(!s.abandon(ticket)&&s.activeReservations()==1&&s.claimReserved(partition,ticket,WORK).reason().equals("RESERVATION_STALE_OR_FOREIGN"),"stale cleanup/commit cannot touch replacement preparation");
        var wrong=reserve(s,source,window(1570,2),WORK).reservation().orElseThrow();
        check(s.claimReserved(partition,wrong,WORK).reason().equals("RESERVATION_WINDOW_MISMATCH")&&s.activeReservations()==2&&s.snapshot()==before,"trusted source receipt must bind exact reserved window");
        s.abandon(wrong);var committed=s.claimReserved(partition,fresh,WORK);committed.requireComplete();
        check(s.activeReservations()==0&&s.snapshot().claims().size()==1,"successful commit removes only its own preparation");
        var capped=p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(10000,1,4096,8192,WORK)).requireComplete();
        var pending=reserve(capped,source,window(1568,2),WORK).reservation().orElseThrow();
        check(reserve(capped,source,window(1570,2),WORK).reason().equals("WINDOW_LIMIT"),"pending windows count toward shared retained window cap");
        var close=capped.close(WORK);check(close.complete()&&capped.activeReservations()==0&&!capped.abandon(pending),"close revokes uncommitted preparation");
        check(capped.claimReserved(partition,pending,WORK).reason().equals("SESSION_CLOSED"),"late solver cannot resurrect closed session");
        var exact=session(p);var measured=reserve(exact,source,window(1568,2),WORK);exact.abandon(measured.reservation().orElseThrow());
        check(reserve(exact,source,window(1568,2),measured.workConsumed()-1).reservation().isEmpty()&&exact.activeReservations()==0,"one-short admission never inserts a pending prefix");
        var token=reserve(exact,source,window(1568,2),measured.workConsumed()).reservation().orElseThrow();exact.abandon(token);
        check(exact.reserve(source,other.preparation(window(1568,2)),WORK).reason().equals("FOREIGN_RESERVATION"),"foreign unregistered ticket cannot reserve local capacity");
        var interrupted=session(p);var sites=new AtomicInteger();var original=interrupted.preparation(window(1568,2));
        PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->interrupted.reserve(source,original,WORK));interrupted.abandon(original);
        var cleanup=interrupted.preparation(window(1568,2));var n=new AtomicInteger();
        try {
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->n.incrementAndGet()>=sites.get(),()->interrupted.reserve(source,cleanup,WORK)));
            check(interrupted.activeReservations()==1,"outer cancellation after raw admission can lose reply but caller ALREADY holds cleanup authority");
        }finally{interrupted.abandon(cleanup);}
        check(interrupted.activeReservations()==0,"post-registration lost reply cannot strand transient capacity");
    }
    private static void negatives(CausalJointCapabilityCompiler.Program p) {
        var s=session(p);var before=s.snapshot();
        var outside=p.claimConservativeSourceWindow(s,5,-34,1568,2,limits(WORK));
        check(outside.claim().isEmpty()&&outside.queryExecuted()&&s.activeReservations()==0&&s.snapshot()==before,"uncovered support refusal cleans actual reserved window");
        for(int count:new int[]{0,-1,65,Integer.MAX_VALUE}) {
            var invalid=p.claimConservativeSourceWindow(s,-34,-34,1568,count,limits(WORK));
            check(invalid.reason().equals("CELL_LIMIT")&&!invalid.queryExecuted()&&s.activeReservations()==0,"invalid cell count refuses before allocation");
        }
        rejects(IllegalArgumentException.class,()->p.claimConservativeSourceWindow(s,30_000_000,-34,1568,2,limits(WORK)));
        rejects(IllegalArgumentException.class,()->p.claimConservativeSourceWindow(s,-34,-34,Integer.MAX_VALUE,2,limits(WORK)));
        var dry=CausalConservativeColumnPartitionTest.program(false);var drySession=session(dry);
        var foreign=claim(p,drySession,WORK);check(foreign.reason().equals("FOREIGN_SOURCE_PROGRAM")&&!foreign.queryExecuted()&&drySession.activeReservations()==0,"foreign selected source refused before any source computation");
        var noWater=claim(dry,drySession,WORK);check(noWater.reason().equals("WATER_CAPABILITY_UNAVAILABLE")&&!noWater.queryExecuted(),"required phase capability not fabricated by ownership cache");
        check(s.close(WORK).complete(),"close negative fixture");
        var closed=claim(p,s,WORK);check(closed.reason().equals("SESSION_CLOSED")&&!closed.queryExecuted()&&s.activeReservations()==0,"closed owner rejected before source work");
    }
    private static void cancellation(CausalJointCapabilityCompiler.Program p) {
        var measured=session(p);var sites=new AtomicInteger();var firstPending=new AtomicInteger();
        PlanningCancellation.run(()->{int n=sites.incrementAndGet();if(measured.activeReservations()>0)firstPending.compareAndSet(0,n);return false;},()->claim(p,measured,WORK));
        check(firstPending.get()>1&&sites.get()>firstPending.get(),"actual reserved calculation checkpoints reached");
        for(int at:new int[]{1,firstPending.get(),sites.get()/2,sites.get()-1}) {
            var live=session(p);var before=live.snapshot();var n=new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->n.incrementAndGet()>=at,()->claim(p,live,WORK)));
            check(live.snapshot()==before&&live.activeReservations()==0,"cancel before commit leaves no stock mutation or leaked reservation at "+at);
            claim(p,live,WORK).requireComplete();check(live.activeReservations()==0,"cancelled actual solver can retry same window");
        }
        var post=session(p);var n=new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->n.incrementAndGet()>=sites.get(),()->claim(p,post,WORK)));
        check(post.snapshot().claims().size()==1&&post.activeReservations()==0,"postcommit lost reply retains stock claim but no pending work");
        var recovered=claim(p,post,WORK);check(recovered.idempotent()&&!recovered.queryExecuted(),"lost reply recovery skips entire source query");
    }
    private static void concurrent(CausalJointCapabilityCompiler.Program p) throws Exception {
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var s=session(p);var jobs=new ArrayList<java.util.concurrent.Callable<CausalConservativeColumnPartition.OwnedOutcome>>();
            for(int i=0;i<8;i++)jobs.add(()->claim(p,s,WORK));int queries=0;SparseConservativeStockOwnership.Claim handle=null;
            for(var future:pool.invokeAll(jobs)) {
                var out=future.get();if(out.queryExecuted())queries++;
                if(out.claim().isPresent()){if(handle==null)handle=out.requireComplete();check(handle==out.requireComplete(),"concurrent successful retries share ONE linear handle");}
                else check(out.reason().equals("WINDOW_IN_FLIGHT"),"contender receives bounded nonblocking refusal,not duplicate integration");
            }
            check(queries==1&&handle!=null&&s.snapshot().claims().size()==1&&s.activeReservations()==0,"concurrent exact-window demand executes ONE source query");
            var race=session(p);int accepted=0,queried=0;
            for(var future:pool.invokeAll(List.<java.util.concurrent.Callable<CausalConservativeColumnPartition.OwnedOutcome>>of(
                    ()->claim(p,race,WORK),()->p.claimConservativeSourceWindow(race,-34,-34,1569,2,limits(WORK))))) {
                var out=future.get();if(out.queryExecuted())queried++;if(out.claim().isPresent())accepted++;
                else check(Set.of("WINDOW_IN_FLIGHT","WINDOW_OVERLAP").contains(out.reason()),"concurrent partial overlap refused without science work");
            }
            check(accepted==1&&queried==1&&race.activeReservations()==0&&race.snapshot().claims().size()==1,"overlap race spends AND integrates once");
        }
    }
    private static void revocationAndFailure(CausalJointCapabilityCompiler.Program p) {
        var revoked=session(p);var once=new java.util.concurrent.atomic.AtomicBoolean();
        var outcome=PlanningCancellation.run(()->{
            if(revoked.activeReservations()>0&&once.compareAndSet(false,true))check(revoked.close(WORK).complete(),"close actual owner during reserved calculation");
            return false;
        },()->claim(p,revoked,WORK));
        check(once.get()&&outcome.reason().equals("SESSION_CLOSED")&&outcome.claim().isEmpty()&&outcome.partition().isEmpty()
                &&revoked.snapshot().closed()&&revoked.snapshot().claims().isEmpty()&&revoked.activeReservations()==0,"solver completing after revocation cannot publish prefix or resurrect stock");
        for(boolean error:new boolean[]{false,true}) {
            var live=session(p);var before=live.snapshot();
            rejects(error?AssertionError.class:IllegalStateException.class,()->PlanningCancellation.run(()->{
                if(live.activeReservations()>0){if(error)throw new AssertionError("Injected source failure");throw new IllegalStateException("Injected source failure");}
                return false;
            },()->claim(p,live,WORK)));
            check(live.activeReservations()==0&&live.snapshot()==before,"exception/error cleanup removes reservation without stock side effects");claim(p,live,WORK).requireComplete();
        }
    }
    private static void cost(CausalJointCapabilityCompiler.Program p) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var ns=new long[3][8];var bytes=new long[3][8];long[] work=new long[3];
        for(int round=-4;round<8;round++) {
            var s=session(p);long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var fresh=claim(p,s,WORK);consumed=fresh.requireComplete().fingerprint();
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;work[0]=fresh.workConsumed();
            if(round>=0){ns[0][round]=elapsed;bytes[0][round]=allocated;}
            for(int order=0;order<2;order++) {
                int mode=1+((round+4+order)&1);before=bean.getThreadAllocatedBytes(thread);start=System.nanoTime();
                if(mode==1) {
                    var partition=p.conservativeSourcePartition(-34,-34,1568,2,limits(WORK));var claimed=s.claim(partition.requireComplete().sources(),WORK);
                    check(claimed.requireComplete()==fresh.requireComplete(),"reference repeated-query retry owns same parcel");work[1]=partition.workConsumed()+claimed.workConsumed();consumed=claimed.requireComplete().fingerprint();
                } else {
                    var retry=claim(p,s,WORK);check(retry.requireComplete()==fresh.requireComplete()&&!retry.queryExecuted(),"candidate retry skips source work but returns same handle");work[2]=retry.workConsumed();consumed=retry.requireComplete().fingerprint();
                }
                elapsed=System.nanoTime()-start;allocated=bean.getThreadAllocatedBytes(thread)-before;
                if(round>=0){ns[mode][round]=elapsed;bytes[mode][round]=allocated;}
            }
        }
        for(int mode=0;mode<3;mode++)System.out.println("OWNED_CONSERVATIVE_WINDOW_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])+" work="+work[mode]
                +" modes=fresh_query_and_claim,requery_then_existing_claim,existing_claim_without_query warmups=4 samples=8 retry_paths_alternating=true history_and_catalog_precompiled=true fresh_query_included=true retained_heap=UNMEASURED native_client=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable t){check(type.isInstance(t),"expected "+type.getSimpleName()+", got "+t);return;}throw new AssertionError("Expected "+type.getSimpleName());}
    private static synchronized void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
