package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual stock-roof sources, linear session ownership and independent exact
 * conservation oracle. No native or world-registry authority. */
public final class CausalConservativeStockOwnershipTest {
    private static final long WORK=16_000_000;
    private static int checks;
    private static volatile String consumed;
    private static SparseConservativeStockOwnership.Limits limits(long work){return new SparseConservativeStockOwnership.Limits(10000,64,8192,work);}
    private static CausalConservativeJointColumnQuery.Limits queries() {
        return queries(CausalSpatialJointColumnQueryTest.POLICY);
    }
    private static CausalConservativeJointColumnQuery.Limits queries(SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        return new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,4000,10000,10000,200000,
                policy,WORK),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK));
    }
    private static SparseConservativeSourcePartition.Partition window(CausalJointCapabilityCompiler.Program p,int x,int first,int count) {
        return p.conservativeSourcePartition(x,-34,first,count,queries()).requireComplete().sources();
    }
    public static void main(String[] args) throws Exception {
        var p=CausalConservativeColumnPartitionTest.program(true);
        var a=window(p,-34,1568,2);var b=window(p,-34,1570,2);
        var c=p.conservativeSourcePartition(-46,-48,1570,10,queries()).requireComplete().sources();var overlap=window(p,-34,1569,2);
        var opened=p.createSedimentOwnershipSession(limits(WORK));var session=opened.requireComplete();var initial=session.snapshot();
        catalog(p,initial);verify(initial);
        var ar=session.claim(a,WORK);var ac=ar.requireComplete();check(!ar.idempotent()&&session.snapshot().claims().size()==1,"first ownership committed once");
        var afterA=session.snapshot();verify(afterA);check(!afterA.fingerprint().equals(initial.fingerprint()),"accepted ownership changes authoritative state");
        var again=session.claim(a,WORK);check(again.idempotent()&&again.requireComplete()==ac&&session.snapshot()==afterA,"exact retry returns SAME claim without additional debit or snapshot");
        var absent=session.claim(overlap,WORK);check(absent.claim().isEmpty()&&absent.reason().equals("WINDOW_OVERLAP")&&session.snapshot()==afterA,"overlap atomic,not separate spendable parcel");
        var bc=session.claim(b,WORK).requireComplete();session.claim(c,WORK).requireComplete();var assigned=session.snapshot();verify(assigned);
        check(assigned.claims().size()==3,"adjacent and different-column windows both legal");
        var reverse=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();reverse.claim(c,WORK).requireComplete();reverse.claim(b,WORK).requireComplete();reverse.claim(a,WORK).requireComplete();
        check(assigned.fingerprint().equals(reverse.snapshot().fingerprint())&&assigned.stocks().equals(reverse.snapshot().stocks()),"physical ownership identity and balances independent of arrival order");
        check(session.release(ac,WORK).complete()&&session.snapshot().claims().size()==2,"release uninstalled window");verify(session.snapshot());
        var stale=session.release(ac,WORK);check(!stale.complete()&&stale.reason().equals("STALE_CLAIM"),"repeat release does not restore stock twice");
        var reclaimed=session.claim(a,WORK).requireComplete();check(reclaimed!=ac&&reclaimed.fingerprint().equals(ac.fingerprint()),"same physical parcel,new linear lifecycle claim");
        var beforeStale=session.snapshot();check(session.release(ac,WORK).reason().equals("STALE_CLAIM")&&session.snapshot()==beforeStale,"stale handle cannot release newer claim at same position");
        var foreign=reverse.snapshot().claims().stream().filter(k->k.window().equals(bc.window())).findFirst().orElseThrow();
        check(session.release(foreign,WORK).reason().equals("FOREIGN_SESSION_CLAIM")&&session.snapshot()==beforeStale,"another session cannot release local claim even when physical fingerprint agrees");
        verify(initial);verify(afterA);check(initial.claims().isEmpty()&&afterA.claims().size()==1,"read snapshots immutable across later mutations");
        owner(assigned,Collections.newSetFromMap(new IdentityHashMap<>()));
        limits(p,a,b,c,opened.workConsumed());accuracyRetry(p,a);cancellation(p,a);concurrent(p,a,overlap);negative(p,a);cost(p,a);
        check(session.close(WORK).complete()&&session.snapshot().closed()&&session.snapshot().claims().isEmpty(),"component unload invalidates uninstalled claims");verify(session.snapshot());
        check(session.claim(a,WORK).reason().equals("SESSION_CLOSED")&&session.release(reclaimed,WORK).reason().equals("SESSION_CLOSED"),"closed session cannot mint or release ownership");
        check(session.close(WORK).complete(),"close idempotent");
        check(p.createSedimentOwnershipSession(limits(WORK)).requireComplete().claim(a,WORK).claim().isPresent(),"separate explicit sessions are NOT a world single-owner registry");
        check(!assigned.worldRegistryBound()&&!assigned.globalStockSpent(),"no cross-component or durable/native spend claim");
        System.out.println("CAUSAL_CONSERVATIVE_STOCK_OWNERSHIP_OK checks="+checks+" sources="+initial.stocks().size()+" exact_source_catalog=true"
                +" disjoint_component_session=true retry_idempotent=true stale_release_refused=true atomic_work_cancel=true concurrent_linear=true"
                +" source_intervals_correlated=true native=false world_registry=false global_spend=false natural_closure=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void catalog(CausalJointCapabilityCompiler.Program p,SparseConservativeStockOwnership.Snapshot snapshot) {
        var expected=new TreeMap<SparseConservativeStockOwnership.SourceKey,F[]>();F allSolid=F.of(0),allMass=F.of(0);
        for(var column:p.surface().columns().values())for(var layer:column.layers())for(var source:layer.sources()) {
            var key=new SparseConservativeStockOwnership.SourceKey(layer.event().firstAcceptedTransfer(),source.id());var totals=expected.computeIfAbsent(key,ignored->new F[]{F.of(0),F.of(0),F.of(0)});
            totals[0]=totals[0].add(F.of(source.solidStockM3()));totals[1]=totals[1].add(F.of(source.massStockKg()));totals[2]=totals[2].add(F.of(source.inputDensityResidualKg()));
            allSolid=allSolid.add(F.of(source.solidStockM3()));allMass=allMass.add(F.of(source.massStockKg()));
        }
        check(snapshot.sourceProgramFingerprint().equals(p.surface().fingerprint())&&expected.size()==snapshot.stocks().size(),"catalog binds entire private source program,not requested windows");
        for(var balance:snapshot.stocks()) {
            var source=balance.stock();var totals=expected.get(source.key());
            check(totals!=null&&totals[0].equals(F.of(source.solidM3()))&&totals[1].equals(F.of(source.massKg()))&&totals[2].equals(F.of(source.inputDensityResidualKg())),"independent exact per-source whole-component stock and inherited density residual");
        }
        check(allSolid.equals(F.of(p.surface().solidStockM3()))&&allMass.equals(F.of(p.surface().massStockKg())),"all nodal inventories included exactly");
    }
    private static void verify(SparseConservativeStockOwnership.Snapshot snapshot) {
        var sums=new TreeMap<SparseConservativeStockOwnership.SourceKey,F[]>();var claims=snapshot.claims();int entries=0;
        for(int i=0;i<claims.size();i++) {
            var claim=claims.get(i);check(!claim.nativeMaterialAllocated()&&!claim.publicationAuthorized(),"continuous parcel ownership not native material");
            for(int j=0;j<i;j++){var a=claim.window();var b=claims.get(j).window();check(a.x()!=b.x()||a.z()!=b.z()||a.firstY()>=b.endY()||b.firstY()>=a.endY(),"independent all-pairs disjointness oracle");}
            for(var amount:claim.amounts()) {
                entries++;
                var sum=sums.computeIfAbsent(amount.key(),ignored->new F[]{F.of(0),F.of(0),F.of(0),F.of(0)});
                sum[0]=sum[0].add(F.of(amount.solidM3().lower()));sum[1]=sum[1].add(F.of(amount.solidM3().upper()));
                sum[2]=sum[2].add(F.of(amount.massKg().lower()));sum[3]=sum[3].add(F.of(amount.massKg().upper()));
            }
        }
        check(entries==snapshot.retainedAmountEntries(),"retained source amount count independently derived from committed claims");
        for(var s:snapshot.stocks()) {
            var sum=sums.getOrDefault(s.stock().key(),new F[]{F.of(0),F.of(0),F.of(0),F.of(0)});
            check(F.of(s.rawAssignedSolidM3().lower()).equals(sum[0])&&F.of(s.rawAssignedSolidM3().upper()).equals(sum[1])
                    &&F.of(s.rawAssignedMassKg().lower()).equals(sum[2])&&F.of(s.rawAssignedMassKg().upper()).equals(sum[3]),"independent claim endpoint sums,not recomputed producer labels");
            balance(s.stock().solidM3(),s.rawAssignedSolidM3(),s.assignedSolidM3(),s.remainingSolidM3());
            balance(s.stock().massKg(),s.rawAssignedMassKg(),s.assignedMassKg(),s.remainingMassKg());
            check(!s.endpointsIndependentlySpendable(),"solid/mass endpoint allocations not independently spendable");
        }
        check(snapshot.componentSessionOnly()&&!snapshot.worldRegistryBound()&&!snapshot.globalStockSpent()&&!snapshot.naturalPhysicalClosureProved()
                &&!snapshot.nativeQuantizationPerformed()&&!snapshot.publicationAuthorized(),"only local session ownership granted");
    }
    private static void balance(ExactRational total,SparseConservativeSourcePartition.Interval raw,SparseConservativeSourcePartition.Interval assigned,SparseConservativeSourcePartition.Interval remaining) {
        F stock=F.of(total),lo=F.of(raw.lower()),hi=F.of(raw.upper());
        check(lo.signum()>=0&&lo.compareTo(hi)<=0&&lo.compareTo(stock)<=0,"nonnegative disjoint subset cannot exceed exact stock");
        F upper=hi.compareTo(stock)>0?stock:hi;
        check(F.of(assigned.lower()).equals(lo)&&F.of(assigned.upper()).equals(upper),"only conservation-based intersection,raw uncertainty retained separately");
        check(F.of(remaining.lower()).equals(stock.sub(upper))&&F.of(remaining.upper()).equals(stock.sub(lo)),"remaining and assigned amounts anticorrelated to ORIGINAL stock");
    }
    private static void limits(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition a,SparseConservativeSourcePartition.Partition b,
            SparseConservativeSourcePartition.Partition c,long openWork) {
        check(p.createSedimentOwnershipSession(limits(openWork)).session().isPresent(),"exact factory allowance");
        check(p.createSedimentOwnershipSession(limits(openWork-1)).session().isEmpty(),"factory one-short withholds entire mutable session");
        var measured=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var claim=measured.claim(a,WORK);claim.requireComplete();
        var exact=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();check(exact.claim(a,claim.workConsumed()).claim().isPresent(),"exact claim allowance includes full snapshot and commit");
        var shortSession=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var before=shortSession.snapshot();
        var shortClaim=shortSession.claim(a,claim.workConsumed()-1);check(shortClaim.claim().isEmpty()&&shortClaim.reason().equals("WORK_EXHAUSTED")&&shortSession.snapshot()==before,"one-short claim never mutates source account");
        var release=measured.release(claim.requireComplete(),WORK);check(release.complete(),"release measured");
        var live=exact.snapshot().claims().getFirst();var beforeRelease=exact.snapshot();
        check(!exact.release(live,release.workConsumed()-1).complete()&&exact.snapshot()==beforeRelease,"one-short release cannot manufacture free stock");
        check(exact.release(live,release.workConsumed()).complete(),"exact release allowance");
        var limited=p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(10000,2,8192,WORK)).requireComplete();limited.claim(a,WORK).requireComplete();limited.claim(b,WORK).requireComplete();
        var beforeLimit=limited.snapshot();check(limited.claim(c,WORK).reason().equals("WINDOW_LIMIT")&&limited.snapshot()==beforeLimit,"bounded retained window admission before copying");
        int count=beforeLimit.stocks().size();check(count>1,"multiple actual catalog sources");
        check(p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(count-1,64,8192,WORK)).reason().equals("SOURCE_COMPONENT_LIMIT"),"catalog source cap before insertion");
        check(p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(count,64,8192,WORK)).session().isPresent(),"exact catalog source cap");
        var one=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();check(one.claim(a,1).claim().isEmpty()&&one.snapshot().claims().isEmpty(),"early work refusal does not publish claim prefix");
        int amounts=a.sources().size();check(amounts>0,"retained amount cap tests actual positive sourced window");
        var exactAmounts=p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(10000,64,amounts,8192,WORK)).requireComplete();
        var first=exactAmounts.claim(a,WORK).requireComplete();var capState=exactAmounts.snapshot();
        check(capState.retainedAmountEntries()==amounts&&exactAmounts.claim(a,WORK).idempotent(),"exact source amount cap still admits idempotent retry");
        check(!c.sources().isEmpty(),"second disjoint amount-cap fixture has actual source entries,not empty air");
        check(exactAmounts.claim(c,WORK).reason().equals("RETAINED_AMOUNT_LIMIT")&&exactAmounts.snapshot()==capState,"aggregate retained amount admission before allocation,not just per-window cap");
        check(exactAmounts.release(first,WORK).complete()&&exactAmounts.snapshot().retainedAmountEntries()==0,"release restores source-entry admission capacity");
        exactAmounts.claim(a,WORK).requireComplete();
        var shortAmounts=p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(10000,64,amounts-1,8192,WORK)).requireComplete();
        var empty=shortAmounts.snapshot();check(shortAmounts.claim(a,WORK).reason().equals("RETAINED_AMOUNT_LIMIT")&&shortAmounts.snapshot()==empty,"one-short amount admission withholds entire claim");
        var closing=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();closing.claim(a,WORK).requireComplete();var closeState=closing.snapshot();
        var close=measured.close(WORK);check(close.complete(),"close measured");
        check(!closing.close(close.workConsumed()-1).complete()&&closing.snapshot()==closeState,"one-short close cannot invalidate claims");
        check(closing.close(close.workConsumed()).complete(),"exact close allowance");
    }
    private static void accuracyRetry(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition a) {
        var policy=CausalSpatialJointColumnQueryTest.POLICY;
        var tighter=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(policy.maximumSolidWidthM3()/2,policy.maximumMassWidthKg()/2,
                policy.maximumDepth(),policy.maximumTerms(),policy.maximumRationalBits());
        var refined=p.conservativeSourcePartition(-34,-34,1568,2,queries(tighter)).requireComplete().sources();
        check(!refined.fingerprint().equals(a.fingerprint()),"different actual observer accuracy,not same object retry");
        var session=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var claim=session.claim(a,WORK).requireComplete();var state=session.snapshot();
        var retry=session.claim(refined,WORK);
        check(retry.idempotent()&&retry.requireComplete()==claim&&session.snapshot()==state&&claim.partitionFingerprint().equals(a.fingerprint()),"same spatial parcel retry retains original evidence;does not silently refine or mint a second claim");
        check(session.release(claim,WORK).complete(),"explicitly release before replacing observer evidence");
        var replacement=session.claim(refined,WORK).requireComplete();
        check(replacement!=claim&&replacement.partitionFingerprint().equals(refined.fingerprint()),"new lifecycle explicitly binds refined source proof");verify(session.snapshot());
    }
    private static void cancellation(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition a) {
        var openSites=new AtomicInteger();PlanningCancellation.run(()->{openSites.incrementAndGet();return false;},()->p.createSedimentOwnershipSession(limits(WORK)));
        for(int at:new int[]{1,openSites.get()/2,openSites.get()-1}) {
            var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,()->p.createSedimentOwnershipSession(limits(WORK))));
        }
        var sites=new AtomicInteger();var measured=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();
        PlanningCancellation.run(()->{sites.incrementAndGet();return false;},()->measured.claim(a,WORK));
        // run() adds a post-return checkpoint AFTER the mutation linearizes.
        // Its penultimate checkpoint is the operation's last precommit site.
        for(int at:new int[]{1,sites.get()/2,sites.get()-1}) {
            var session=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var before=session.snapshot();var count=new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=at,()->session.claim(a,WORK)));
            check(session.snapshot()==before,"cancellation at start/middle/final commit leaves authoritative state untouched");session.claim(a,WORK).requireComplete();
        }
        for(boolean close:new boolean[]{false,true}) {
            var session=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var claim=session.claim(a,WORK).requireComplete();var countSites=new AtomicInteger();
            PlanningCancellation.run(()->{countSites.incrementAndGet();return false;},()->close?session.close(WORK):session.release(claim,WORK));
            var live=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var liveClaim=live.claim(a,WORK).requireComplete();var before=live.snapshot();var count=new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=countSites.get()-1,()->close?live.close(WORK):live.release(liveClaim,WORK)));
            check(live.snapshot()==before,"cancelled release/close cannot restore or invalidate ownership");
        }
        var afterCommit=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var checkpoints=new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->checkpoints.incrementAndGet()>=sites.get(),()->afterCommit.claim(a,WORK)));
        check(afterCommit.snapshot().claims().size()==1,"outer cancellation after commit does not falsely roll back authoritative ownership");
        var recovered=afterCommit.claim(a,WORK);check(recovered.idempotent()&&recovered.requireComplete()==afterCommit.snapshot().claims().getFirst(),"lost postcommit reply recovered without double debit");verify(afterCommit.snapshot());
        for(boolean close:new boolean[]{false,true}) {
            var baseline=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var baselineClaim=baseline.claim(a,WORK).requireComplete();var n=new AtomicInteger();
            PlanningCancellation.run(()->{n.incrementAndGet();return false;},()->close?baseline.close(WORK):baseline.release(baselineClaim,WORK));
            var live=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();var claim=live.claim(a,WORK).requireComplete();var count=new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->count.incrementAndGet()>=n.get(),()->close?live.close(WORK):live.release(claim,WORK)));
            check(live.snapshot().claims().isEmpty()&&live.snapshot().closed()==close,"postcommit release/close visible even when outer reply cancelled");verify(live.snapshot());
            check(close?live.close(WORK).complete():live.release(claim,WORK).reason().equals("STALE_CLAIM"),"postcommit retry cannot restore stock twice");
        }
    }
    private static void concurrent(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition a,SparseConservativeSourcePartition.Partition overlap) throws Exception {
        var session=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<SparseConservativeStockOwnership.ClaimOutcome>>();for(int i=0;i<8;i++)jobs.add(()->session.claim(a,WORK));
            int first=0;SparseConservativeStockOwnership.Claim owner=null;
            for(var f:executor.invokeAll(jobs)){var out=f.get();if(!out.idempotent())first++;if(owner==null)owner=out.requireComplete();check(owner==out.requireComplete(),"concurrent retries return SAME linear claim");}
            check(first==1&&session.snapshot().claims().size()==1,"concurrent duplicate claims spend once");verify(session.snapshot());
            var race=p.createSedimentOwnershipSession(limits(WORK)).requireComplete();int accepted=0,refused=0;
            for(var f:executor.invokeAll(List.<java.util.concurrent.Callable<SparseConservativeStockOwnership.ClaimOutcome>>of(()->race.claim(a,WORK),()->race.claim(overlap,WORK)))) {
                var out=f.get();if(out.claim().isPresent())accepted++;else if(out.reason().equals("WINDOW_OVERLAP"))refused++;
            }
            check(accepted==1&&refused==1&&race.snapshot().claims().size()==1,"concurrent conflicting windows cannot both own source");verify(race.snapshot());
        }
    }
    private static void negative(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition a) {
        var dry=CausalConservativeColumnPartitionTest.program(false);check(dry.createSedimentOwnershipSession(limits(WORK)).session().isPresent(),"catalog does not activate water as an unnecessary dependency");
        var session=dry.createSedimentOwnershipSession(limits(WORK)).requireComplete();var before=session.snapshot();
        check(p.surface().columns().equals(dry.surface().columns())&&!p.surface().fingerprint().equals(dry.surface().fingerprint()),"same physical source records retain distinct selected-recipe-bound identities");
        check(session.claim(a,WORK).reason().equals("FOREIGN_SOURCE_PROGRAM")&&session.snapshot()==before,"equal physical stock does not authorize crossing selected recipe identities");
        var rebuilt=CausalConservativeColumnPartitionTest.program(true);
        check(p.surface().fingerprint().equals(rebuilt.surface().fingerprint())&&rebuilt.createSedimentOwnershipSession(limits(WORK)).requireComplete().claim(a,WORK).claim().isPresent(),"same selected program rebuilt independently accepts bound partition without object identity authority");
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());var f=m.forcing();
        var changed=new CausalRockEvolutionCompiler.Forcing(f.rainfallMetresPerYear()*2,f.runoffFraction(),f.sedimentPorosity(),f.parameters());
        var manifest=new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),changed,m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),WORK);
        var foreign=CausalConservativeColumnPartitionTest.program(false,manifest);
        check(!p.surface().fingerprint().equals(foreign.surface().fingerprint())&&!p.surface().columns().equals(foreign.surface().columns()),"foreign fixture changes actual executed physical source stock,not just labels");
        var other=foreign.createSedimentOwnershipSession(limits(WORK)).requireComplete();var otherBefore=other.snapshot();
        check(other.claim(a,WORK).reason().equals("FOREIGN_SOURCE_PROGRAM")&&other.snapshot()==otherBefore,"foreign actual source program refused without rebinding by labels");
        rejects(IllegalArgumentException.class,()->p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(1,1,127,WORK)));
        rejects(IllegalArgumentException.class,()->p.createSedimentOwnershipSession(limits(WORK)).requireComplete().claim(a,0));
        rejects(UnsupportedOperationException.class,()->before.stocks().clear());
        for(var constructor:SparseConservativeStockOwnership.Claim.class.getDeclaredConstructors())check(Modifier.isPrivate(constructor.getModifiers()),"caller numbers cannot forge a spend/release handle");
    }
    private static void cost(CausalJointCapabilityCompiler.Program p,SparseConservativeSourcePartition.Partition a) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();var ns=new long[2][8];var bytes=new long[2][8];long[] work=new long[2];
        for(int round=-4;round<8;round++) {
            long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var opened=p.createSedimentOwnershipSession(limits(WORK));var session=opened.requireComplete();
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;work[0]=opened.workConsumed();if(round>=0){ns[0][round]=elapsed;bytes[0][round]=allocated;}
            before=bean.getThreadAllocatedBytes(thread);start=System.nanoTime();var claimed=session.claim(a,WORK);consumed=claimed.requireComplete().fingerprint();
            elapsed=System.nanoTime()-start;allocated=bean.getThreadAllocatedBytes(thread)-before;work[1]=claimed.workConsumed();if(round>=0){ns[1][round]=elapsed;bytes[1][round]=allocated;}
        }
        for(int mode=0;mode<2;mode++)System.out.println("CONSERVATIVE_STOCK_OWNERSHIP_COST mode="+mode+" ns="+Arrays.toString(ns[mode])+" thread_bytes="+Arrays.toString(bytes[mode])+" work="+work[mode]
                +" mode0=whole_component_catalog mode1=first_two_cell_claim warmups=4 samples=8 source_program_and_partition_precompiled=true native_client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private record F(BigInteger n,BigInteger d) implements Comparable<F> {
        F {var g=n.gcd(d);n=n.divide(g);d=d.divide(g);}
        static F of(long value){return new F(BigInteger.valueOf(value),BigInteger.ONE);}
        static F of(ExactRational value){return new F(value.numerator(),value.denominator());}
        F add(F other){return new F(n.multiply(other.d).add(other.n.multiply(d)),d.multiply(other.d));}
        F sub(F other){return new F(n.multiply(other.d).subtract(other.n.multiply(d)),d.multiply(other.d));}
        int signum(){return n.signum();}public int compareTo(F other){return n.multiply(other.d).compareTo(other.n.multiply(d));}
    }
    private static void owner(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;if(value instanceof Optional<?> o){owner(o.orElse(null),seen);return;}if(value instanceof Collection<?> c){for(var v:c)owner(v,seen);return;}
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){owner(e.getKey(),seen);owner(e.getValue(),seen);}return;}if(!value.getClass().getName().startsWith("com.geolab."))return;
        check(!Set.of("Session","Program","Domain","Forest","Allocation","Footprint","Bound","Work","Total","Arithmetic","State").contains(value.getClass().getSimpleName()),"detached snapshot/claim retains no mutable owner or upstream solver");
        for(var field:value.getClass().getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())){check(Modifier.isFinal(field.getModifiers()),"completed snapshot and claim immutable");field.setAccessible(true);owner(field.get(value),seen);}
    }
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();}catch(Throwable e){check(type.isInstance(e),"expected "+type.getSimpleName()+",got "+e);return;}throw new AssertionError("Expected "+type.getSimpleName());}
    private static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
}
