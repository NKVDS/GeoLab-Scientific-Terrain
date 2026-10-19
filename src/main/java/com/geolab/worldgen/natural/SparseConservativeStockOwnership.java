package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Linear, bounded ownership of disjoint continuous sediment windows within
 * ONE reconstructed component. Source bounds remain correlated observations;
 * no independent endpoint spends or native block credits are issued.
 * Mutations linearize at state assignment after their final checkpoint. An
 * enclosing cancellation scope can still throw AFTER commit; recover by the
 * authoritative snapshot and idempotent retry, not by assuming rollback. */
public final class SparseConservativeStockOwnership {
    public static final String MODEL="component-stock-disjoint-window-linear-ownership-v1";
    private SparseConservativeStockOwnership() { }
    public record Limits(int maximumSources,int maximumWindows,int maximumAmounts,int maximumRationalBits,long maximumWork) {
        public Limits(int maximumSources,int maximumWindows,int maximumRationalBits,long maximumWork) {
            this(maximumSources,maximumWindows,(int)Math.min(1_000_000L,(long)maximumSources*maximumWindows),maximumRationalBits,maximumWork);
        }
        public Limits {
            if(maximumSources<1||maximumSources>1_000_000||maximumWindows<1||maximumWindows>65536
                    ||maximumAmounts<1||maximumAmounts>1_000_000
                    ||maximumRationalBits<128||maximumRationalBits>16384||maximumWork<1)
                throw new IllegalArgumentException("Bounded component ownership required");
        }
    }
    public record SourceKey(int firstAcceptedTransfer,String id) implements Comparable<SourceKey> {
        public SourceKey {Objects.requireNonNull(id);}
        public int compareTo(SourceKey other){int c=Integer.compare(firstAcceptedTransfer,other.firstAcceptedTransfer);return c==0?id.compareTo(other.id):c;}
    }
    public record Stock(SourceKey key,SparseSpatialSedimentStratigraphy.Event event,GeologicalMaterial rock,
            ExactRational solidM3,ExactRational massKg,ExactRational inputDensityResidualKg) { }
    public record Window(int x,int z,int firstY,int count) implements Comparable<Window> {
        public Window {if(count<1||(long)firstY+count>Integer.MAX_VALUE)throw new IllegalArgumentException("Positive finite ownership window required");}
        public long endY(){return (long)firstY+count;}
        public int compareTo(Window other){int c=Integer.compare(x,other.x);if(c==0)c=Integer.compare(z,other.z);if(c==0)c=Integer.compare(firstY,other.firstY);return c==0?Integer.compare(count,other.count):c;}
    }
    public record Amount(SourceKey key,SparseConservativeSourcePartition.Interval solidM3,SparseConservativeSourcePartition.Interval massKg) { }
    /** Raw sum, intersected with the certified whole-component stock. These
     * are ONE amount and its complement, not independently usable endpoints. */
    public record StockBalance(Stock stock,SparseConservativeSourcePartition.Interval rawAssignedSolidM3,
            SparseConservativeSourcePartition.Interval assignedSolidM3,SparseConservativeSourcePartition.Interval remainingSolidM3,
            SparseConservativeSourcePartition.Interval rawAssignedMassKg,SparseConservativeSourcePartition.Interval assignedMassKg,
            SparseConservativeSourcePartition.Interval remainingMassKg) {
        public boolean endpointsIndependentlySpendable(){return false;}
    }
    public static final class Claim {
        private final Object issuer;
        private final Window window;
        private final String sourceProgram,partition,fingerprint;
        private final List<Amount> amounts;
        private Claim(Object issuer,Window window,String sourceProgram,String partition,List<Amount> amounts) {
            this.issuer=issuer;this.window=window;this.sourceProgram=sourceProgram;this.partition=partition;this.amounts=List.copyOf(amounts);
            fingerprint=NaturalDigests.digest(MODEL,sourceProgram,window.toString(),partition);
        }
        public Window window(){return window;}
        public String sourceProgramFingerprint(){return sourceProgram;}
        public String partitionFingerprint(){return partition;}
        public String fingerprint(){return fingerprint;}
        public List<Amount> amounts(){return amounts;}
        public boolean nativeMaterialAllocated(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Snapshot(String sourceProgramFingerprint,String fingerprint,boolean closed,List<Claim> claims,List<StockBalance> stocks,int retainedAmountEntries) {
        public Snapshot {claims=List.copyOf(claims);stocks=List.copyOf(stocks);}
        public boolean componentSessionOnly(){return true;}
        public boolean worldRegistryBound(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean nativeQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record OpenOutcome(Optional<Session> session,String reason,long workConsumed) {
        public Session requireComplete(){return session.orElseThrow(()->new IllegalStateException("UNKNOWN stock owner: "+reason));}
    }
    public record ClaimOutcome(Optional<Claim> claim,String reason,boolean idempotent,long workConsumed) {
        public Claim requireComplete(){return claim.orElseThrow(()->new IllegalStateException("UNKNOWN stock claim: "+reason));}
    }
    public record MutationOutcome(boolean complete,String reason,long workConsumed) { }
    /** Transient preparation authority, not a material claim. No upstream
     * callback or solver is retained; failed callers must abandon in finally. */
    public static final class Reservation {
        private final Object issuer;
        private final Window window;
        private boolean used;
        private Reservation(Object issuer,Window window){this.issuer=issuer;this.window=window;}
        public Window window(){return window;}
    }
    public record Admission(Optional<Claim> existing,Optional<Reservation> reservation,String reason,long workConsumed) { }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){if(maximum<1)throw new IllegalArgumentException("Positive ownership work required");this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
    }
    private static final class Total {
        final SparseSpatialSedimentStratigraphy.Event event;final GeologicalMaterial rock;
        Q solid=ZERO,mass=ZERO,residual=ZERO;
        Total(SparseSpatialSedimentStratigraphy.Event event,GeologicalMaterial rock){this.event=event;this.rock=rock;}
    }
    private record Assigned(Bound solid,Bound mass) { }
    private record State(NavigableMap<Window,Claim> claims,Snapshot snapshot) { }

    public static OpenOutcome open(SparseConservativeSedimentStratigraphy.Program source,Limits limits) {
        Objects.requireNonNull(source);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        try {
            var a=new Arithmetic(limits.maximumRationalBits(),work::add,true,false,true);var totals=new TreeMap<SourceKey,Total>();
            Q solid=ZERO,mass=ZERO;
            for(var column:source.columns().values())for(var layer:column.layers())for(var entry:layer.sources()) {
                work.add(1);var key=new SourceKey(layer.event().firstAcceptedTransfer(),entry.id());var total=totals.get(key);
                if(total==null) {
                    if(totals.size()==limits.maximumSources())throw new Refusal("SOURCE_COMPONENT_LIMIT");
                    total=new Total(layer.event(),entry.rock());totals.put(key,total);
                }else if(!total.event.equals(layer.event())||!total.rock.equals(entry.rock()))throw new Refusal("SOURCE_IDENTITY_MISMATCH");
                Q s=checked(entry.solidStockM3(),limits,a),m=checked(entry.massStockKg(),limits,a),r=checked(entry.inputDensityResidualKg(),limits,a);
                if(s.signum()<0||m.signum()<0)throw new Refusal("NEGATIVE_SOURCE_STOCK");
                if(!a.sub(m,a.mul(s,a.of(entry.rock().properties().grainDensityKgM3()))).equals(r))throw new Refusal("SOURCE_DENSITY_RESIDUAL_MISMATCH");
                total.solid=a.add(total.solid,s);total.mass=a.add(total.mass,m);total.residual=a.add(total.residual,r);
                solid=a.add(solid,s);mass=a.add(mass,m);
            }
            if(!solid.equals(checked(source.solidStockM3(),limits,a))||!mass.equals(checked(source.massStockKg(),limits,a)))throw new Refusal("WHOLE_COMPONENT_STOCK_MISMATCH");
            work.add(1L+totals.size());var stocks=new TreeMap<SourceKey,Stock>();
            for(var entry:totals.entrySet()){work.add(1);var t=entry.getValue();stocks.put(entry.getKey(),new Stock(entry.getKey(),t.event,t.rock,exact(t.solid),exact(t.mass),exact(t.residual)));}
            var initial=freeze(source.fingerprint(),new TreeMap<>(),stocks,false,limits,work,a);
            work.add(1);var session=new Session(source.fingerprint(),stocks,limits,initial);
            PlanningCancellation.checkpoint();return new OpenOutcome(Optional.of(session),"NONE",work.used);
        }catch(Refusal failure){return new OpenOutcome(Optional.empty(),failure.reason,work.used);}
    }
    public static final class Session {
        private final Object issuer=new Object();
        private final String source;
        private final Map<SourceKey,Stock> stocks;
        private final Limits limits;
        private final NavigableMap<Window,Reservation> preparing=new TreeMap<>();
        private volatile State state;
        private Session(String source,Map<SourceKey,Stock> stocks,Limits limits,State initial) {
            this.source=source;this.stocks=Collections.unmodifiableMap(new TreeMap<>(stocks));this.limits=limits;state=initial;
        }
        public Snapshot snapshot(){return state.snapshot();}
        public synchronized int activeReservations(){return preparing.size();}
        /** Allocate the cleanup handle BEFORE any cancellable registration.
         * Creating it reserves no capacity and grants no stock authority. */
        public Reservation preparation(Window window){return new Reservation(issuer,Objects.requireNonNull(window));}
        /** A bounded nonblocking admission. In-flight work is not a stock
         * debit; another caller retries later instead of waiting under a lock. */
        public synchronized Admission reserve(String sourceProgram,Reservation reservation,long maximumWork) {
            Objects.requireNonNull(sourceProgram);Objects.requireNonNull(reservation);PlanningCancellation.checkpoint();
            var work=new Work(Math.min(maximumWork,limits.maximumWork()));
            try {
                work.add(1);if(state.snapshot().closed())throw new Refusal("SESSION_CLOSED");
                if(!source.equals(sourceProgram))throw new Refusal("FOREIGN_SOURCE_PROGRAM");
                if(reservation.issuer!=issuer)throw new Refusal("FOREIGN_RESERVATION");
                if(reservation.used)throw new Refusal("RESERVATION_REUSED");
                var window=reservation.window;
                var existing=state.claims().get(window);
                if(existing!=null){work.add(1);return new Admission(Optional.of(existing),Optional.empty(),"NONE",work.used);}
                if(intersects(state.claims(),window))throw new Refusal("WINDOW_OVERLAP");
                if(intersects(preparing,window))throw new Refusal("WINDOW_IN_FLIGHT");
                if((long)state.claims().size()+preparing.size()>=limits.maximumWindows())throw new Refusal("WINDOW_LIMIT");
                work.add(2);
                var result=new Admission(Optional.empty(),Optional.of(reservation),"NONE",work.used);
                PlanningCancellation.checkpoint();reservation.used=true;preparing.put(window,reservation);return result;
            }catch(Refusal failure){return new Admission(Optional.empty(),Optional.empty(),failure.reason,work.used);}
        }
        /** Noncancellable cleanup: must run even inside a cancelled scope.
         * Private issuer + identity prevents stale cleanup removing new work. */
        public synchronized boolean abandon(Reservation reservation) {
            Objects.requireNonNull(reservation);
            if(reservation.issuer!=issuer)return false;
            reservation.used=true;return preparing.remove(reservation.window,reservation);
        }
        public synchronized ClaimOutcome claim(SparseConservativeSourcePartition.Partition partition,long maximumWork) {
            return claim(partition,null,maximumWork);
        }
        public synchronized ClaimOutcome claimReserved(SparseConservativeSourcePartition.Partition partition,Reservation reservation,long maximumWork) {
            Objects.requireNonNull(reservation);return claim(partition,reservation,maximumWork);
        }
        private ClaimOutcome claim(SparseConservativeSourcePartition.Partition partition,Reservation reservation,long maximumWork) {
            Objects.requireNonNull(partition);PlanningCancellation.checkpoint();var work=new Work(Math.min(maximumWork,limits.maximumWork()));
            try {
                work.add(1);if(state.snapshot().closed())throw new Refusal("SESSION_CLOSED");
                if(reservation!=null&&(reservation.issuer!=issuer||preparing.get(reservation.window)!=reservation))throw new Refusal("RESERVATION_STALE_OR_FOREIGN");
                var s=partition.parent().sedimentSources().orElseThrow().sources();
                if(!s.programFingerprint().equals(source))throw new Refusal("FOREIGN_SOURCE_PROGRAM");
                if(s.minX()!=Math.rint(s.minX())||s.minZ()!=Math.rint(s.minZ())||s.maxX()!=s.minX()+1||s.maxZ()!=s.minZ()+1
                        ||s.minX()<-30_000_000||s.maxX()>30_000_000||s.minZ()<-30_000_000||s.maxZ()>30_000_000)
                    throw new Refusal("NONCANONICAL_UNIT_FOOTPRINT");
                var key=new Window((int)s.minX(),(int)s.minZ(),partition.firstY(),partition.cells().size());
                if(reservation!=null&&!reservation.window.equals(key))throw new Refusal("RESERVATION_WINDOW_MISMATCH");
                var existing=state.claims().get(key);
                if(existing!=null){work.add(1);return new ClaimOutcome(Optional.of(existing),"NONE",true,work.used);}
                if(intersects(state.claims(),key))throw new Refusal("WINDOW_OVERLAP");
                if(reservation==null&&intersects(preparing,key))throw new Refusal("WINDOW_IN_FLIGHT");
                if(reservation==null&&(long)state.claims().size()+preparing.size()>=limits.maximumWindows())throw new Refusal("WINDOW_LIMIT");
                if(partition.sources().size()>limits.maximumAmounts()-state.snapshot().retainedAmountEntries())throw new Refusal("RETAINED_AMOUNT_LIMIT");
                work.add(1L+partition.sources().size());var amounts=new ArrayList<Amount>(partition.sources().size());
                var a=new Arithmetic(limits.maximumRationalBits(),work::add,true,false,true);
                for(var source:partition.sources()) {
                    work.add(1);var id=new SourceKey(source.event().firstAcceptedTransfer(),source.sourceId());var stock=stocks.get(id);
                    if(stock==null||!stock.event().equals(source.event())||!stock.rock().equals(source.sourceRock()))throw new Refusal("SOURCE_IDENTITY_MISMATCH");
                    var solid=source.solidM3().common();var mass=source.massKg().common();
                    checkInterval(solid,limits,a);checkInterval(mass,limits,a);
                    amounts.add(new Amount(id,solid,mass));
                }
                work.add(1L+state.claims().size());var claims=new TreeMap<>(state.claims());
                var claim=new Claim(issuer,key,this.source,partition.fingerprint(),amounts);claims.put(key,claim);
                var next=freeze(this.source,claims,stocks,false,limits,work,a);
                work.add(1);var result=new ClaimOutcome(Optional.of(claim),"NONE",false,work.used);
                PlanningCancellation.checkpoint();state=next;
                if(reservation!=null)preparing.remove(key);
                return result;
            }catch(Refusal failure){return new ClaimOutcome(Optional.empty(),failure.reason,false,work.used);}
        }
        public synchronized MutationOutcome release(Claim claim,long maximumWork) {
            Objects.requireNonNull(claim);PlanningCancellation.checkpoint();var work=new Work(Math.min(maximumWork,limits.maximumWork()));
            try {
                work.add(1);if(state.snapshot().closed())throw new Refusal("SESSION_CLOSED");
                if(claim.issuer!=issuer)throw new Refusal("FOREIGN_SESSION_CLAIM");
                if(state.claims().get(claim.window())!=claim)throw new Refusal("STALE_CLAIM");
                work.add(1L+state.claims().size());var claims=new TreeMap<>(state.claims());claims.remove(claim.window());
                var a=new Arithmetic(limits.maximumRationalBits(),work::add,true,false,true);
                var next=freeze(source,claims,stocks,false,limits,work,a);work.add(1);
                var result=new MutationOutcome(true,"NONE",work.used);PlanningCancellation.checkpoint();state=next;return result;
            }catch(Refusal failure){return new MutationOutcome(false,failure.reason,work.used);}
        }
        /** Invalidates all uninstalled claims atomically. Native integration
         * must transfer ownership before using this as an unload path. */
        public synchronized MutationOutcome close(long maximumWork) {
            PlanningCancellation.checkpoint();var work=new Work(Math.min(maximumWork,limits.maximumWork()));
            try {
                work.add(1);if(state.snapshot().closed())return new MutationOutcome(true,"NONE",work.used);
                var a=new Arithmetic(limits.maximumRationalBits(),work::add,true,false,true);
                var next=freeze(source,new TreeMap<>(),stocks,true,limits,work,a);work.add(1L+preparing.size());
                var result=new MutationOutcome(true,"NONE",work.used);PlanningCancellation.checkpoint();state=next;preparing.clear();return result;
            }catch(Refusal failure){return new MutationOutcome(false,failure.reason,work.used);}
        }
    }
    private static boolean intersects(NavigableMap<Window,?> windows,Window key) {
        var below=windows.floorEntry(key);var above=windows.ceilingEntry(key);
        return below!=null&&overlap(below.getKey(),key)||above!=null&&overlap(above.getKey(),key);
    }
    private static State freeze(String source,NavigableMap<Window,Claim> claims,Map<SourceKey,Stock> stocks,boolean closed,
            Limits limits,Work work,Arithmetic a) {
        work.add(1L+claims.size());var sums=new TreeMap<SourceKey,Assigned>();int amountEntries=0;
        for(var claim:claims.values())for(var amount:claim.amounts()) {
            if(++amountEntries>limits.maximumAmounts())throw new Refusal("RETAINED_AMOUNT_LIMIT");
            work.add(1);var old=sums.getOrDefault(amount.key(),new Assigned(Bound.zero(),Bound.zero()));
            sums.put(amount.key(),new Assigned(old.solid().plus(bound(amount.solidM3(),limits,a),a),old.mass().plus(bound(amount.massKg(),limits,a),a)));
        }
        var balances=new ArrayList<StockBalance>(stocks.size());
        for(var stock:stocks.values()) {
            work.add(1);var assigned=sums.getOrDefault(stock.key(),new Assigned(Bound.zero(),Bound.zero()));
            var solid=reconcile(assigned.solid(),checked(stock.solidM3(),limits,a),a);
            var mass=reconcile(assigned.mass(),checked(stock.massKg(),limits,a),a);
            balances.add(new StockBalance(stock,interval(assigned.solid()),interval(solid[0]),interval(solid[1]),
                    interval(assigned.mass()),interval(mass[0]),interval(mass[1])));
        }
        work.add(1L+claims.size()+stocks.size());var immutable=Collections.unmodifiableNavigableMap(new TreeMap<>(claims));
        // Physical snapshot identity is independent of session tag and caller
        // order; the linear tag protects release/retry, not scientific identity.
        String fingerprint=NaturalDigests.digest(MODEL,source,Boolean.toString(closed),
                claims.values().stream().map(Claim::fingerprint).toList().toString());
        var snapshot=new Snapshot(source,fingerprint,closed,new ArrayList<>(immutable.values()),balances,amountEntries);
        return new State(immutable,snapshot);
    }
    private static Bound[] reconcile(Bound raw,Q stock,Arithmetic a) {
        if(raw.lower().signum()<0||raw.lower().compareTo(raw.upper())>0||raw.lower().compareTo(stock)>0)throw new Refusal("COMPONENT_STOCK_OVERDRAW");
        // Nonoverlapping subsets of the same certified source support cannot
        // own more than its exact total. This intersection is a conservation
        // constraint, not a decision to spend a chosen interval endpoint.
        var assigned=new Bound(raw.lower(),a.min(raw.upper(),stock));
        return new Bound[]{assigned,new Bound(a.sub(stock,assigned.upper()),a.sub(stock,assigned.lower()))};
    }
    private static boolean overlap(Window a,Window b){return a.x()==b.x()&&a.z()==b.z()&&a.firstY()<b.endY()&&b.firstY()<a.endY();}
    private static void checkInterval(SparseConservativeSourcePartition.Interval v,Limits limits,Arithmetic a) {
        var low=checked(v.lower(),limits,a);var high=checked(v.upper(),limits,a);
        if(low.signum()<0||low.compareTo(high)>0)throw new Refusal("INVALID_SOURCE_INTERVAL");
    }
    private static Bound bound(SparseConservativeSourcePartition.Interval v,Limits limits,Arithmetic a){return new Bound(checked(v.lower(),limits,a),checked(v.upper(),limits,a));}
    private static Q checked(ExactRational value,Limits limits,Arithmetic a) {
        a.charge(1L+(value.numerator().bitLength()+(long)value.denominator().bitLength())/64);
        if(value.numerator().bitLength()>limits.maximumRationalBits()||value.denominator().bitLength()>limits.maximumRationalBits())throw new Refusal("RATIONAL_BITS_EXHAUSTED");
        return new Q(value.numerator(),value.denominator());
    }
    private static ExactRational exact(Q q){return new ExactRational(q.n(),q.d());}
    private static SparseConservativeSourcePartition.Interval interval(Bound b){return new SparseConservativeSourcePartition.Interval(exact(b.lower()),exact(b.upper()));}
}
