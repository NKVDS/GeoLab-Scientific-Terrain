package com.geolab.worldgen.natural;

import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Independent exact per-origin ledgers, including actual imports. Geometry
 * and transport are independently covered by the primal dense-oracle suite. */
public final class GlobalPrimalSourceTraceTest {
    private static int checks;
    private static final int SPACING = 8;
    private static final GlobalPrimalNaturalHistory.Limits LIMITS = new GlobalPrimalNaturalHistory.Limits(
            30000, 800000, 180000, 100_000_000, 30000, 120000);
    private static final GlobalPrimalSourceTrace.Limits TRACE = new GlobalPrimalSourceTrace.Limits(1_000_000, 8192);
    private static NodeKey corner(long x, long z) { return new NodeKey(x, z, NodeKind.CORNER); }
    static GlobalPrimalNaturalHistory.Source source(boolean known, boolean missing) {
        return new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint() { return "two-known-density-natural-primal-transport/" + known + "/" + missing; }
            public String hostFingerprint() { return "complete-bowl-with-contemporary-upstreams"; }
            public String rockConstitutiveIdentity() { return "two-source-porous-rock-input-v1"; }
            public NaturalSparseParentPlan.NodeData node(NodeKey n) {
                double x = n.x() + (n.kind() == NodeKind.CENTRE ? .5 : 0);
                double z = n.z() + (n.kind() == NodeKind.CENTRE ? .5 : 0), r = x*x + z*z;
                return new NaturalSparseParentPlan.NodeData(100 + Math.min(25, r) + (r < 25 ? .013*x + .007*z : 0),
                        r <= 4 ? .15 : 0, .2, r < 16 ? 1 : 0, .5,
                        new SparseLandscapeEvolution.Parameters(.02, .08, .003, 0));
            }
            List<GlobalPrimalNaturalHistory.SourcePacket> packets(String prefix, double bulk, double solid) {
                double a = solid*.25, b = solid - a;
                return List.of(new GlobalPrimalNaturalHistory.SourcePacket(prefix + "/a", "density-2048", bulk*.25, a,
                                known ? OptionalDouble.of(a*2048) : OptionalDouble.empty()),
                        new GlobalPrimalNaturalHistory.SourcePacket(prefix + "/b", "density-4096", bulk*.75, b,
                                known ? OptionalDouble.of(b*4096) : OptionalDouble.empty()));
            }
            public List<GlobalPrimalNaturalHistory.SourcePacket> initialSedimentSources(NodeKey n, double solid, java.util.function.LongConsumer work) {
                work.accept(2);
                if (missing) throw new IllegalArgumentException("Initial source provenance missing");
                return packets("initial/" + n.id(), solid/.8, solid);
            }
            public GlobalPrimalNaturalHistory.RockWithdrawal rockWithdrawal(NodeKey n, double oldBed, double newBed,
                    double area, java.util.function.LongConsumer work) {
                work.accept(2); double bulk = (oldBed - newBed)*area;
                return new GlobalPrimalNaturalHistory.RockWithdrawal(packets("rock/" + n.id(), bulk, bulk*.5));
            }
        };
    }
    static GlobalPrimalNaturalHistory engine(GlobalPrimalNaturalHistory.Source source) {
        var recipe = new GlobalPrimalNaturalHistory.Recipe("source-trace-natural-test", SPACING,
                List.of(new GlobalPrimalNaturalHistory.Epoch("coupled-transport", .5, 1, true, true)),
                .25, .02, .08, .2, .2, 100, .2, 1e-9);
        return new GlobalPrimalNaturalHistory(new NaturalSparseParentPlan.Identity(7, "explicit-trace-test", "frozen-inputs",
                source.hostFingerprint(), 1), source, recipe);
    }
    public static void main(String[] args) throws Exception {
        for (String reason : List.of("SOURCE_ENTRY_LIMIT", "RATIONAL_BITS_EXHAUSTED"))
            check(GlobalPrimalNaturalHistory.sourceTraceFailureReason(reason) == GlobalPrimalNaturalHistory.UnknownReason.WORK_EXHAUSTED,
                    "Resource refusal lost its budget classification");
        for (String reason : List.of("NEGATIVE_SOURCE_STOCK", "UNSOURCED_TRANSPORT_SUBTRACTION", "SOURCE_MASS_STOCK_MISMATCH",
                "INVALID_EXECUTED_TRANSPORT_FRACTION", "NUMERICAL_UNRESOLVED"))
            check(GlobalPrimalNaturalHistory.sourceTraceFailureReason(reason) == GlobalPrimalNaturalHistory.UnknownReason.NONFINITE_OR_UNBALANCED,
                    "Scientific failure was disguised as a retryable budget limit");
        var model = engine(source(true, false));
        var account = List.of(corner(0,0), new NodeKey(0,0,NodeKind.CENTRE));
        var plain = model.evaluate(account, LIMITS); complete(plain);
        var result = model.evaluateWithSources(account, LIMITS, TRACE); complete(result);
        check(plain.finalNodes().equals(result.finalNodes()) && plain.history().equals(result.history())
                && plain.transfers().equals(result.transfers()), "Source observer changed physical evolution");
        var trace = result.sourceTrace().orElseThrow();
        check(!plain.sourceTrace().isPresent() && !trace.publicationAuthorized(), "Source tracing cannot grant world approval");
        check(result.executedRockWithdrawals().stream().anyMatch(w->w.geometricBulkCubicMetres()>0)
                        && result.solidBalance().depositedCubicMetres()>0,
                "Positive actual incision and deposition required");
        validate(result); ledger(result);
        check(trace.finalStocks().values().stream().flatMap(s->s.shares().stream()).anyMatch(s->!account.contains(s.origin().node())),
                "No real external source ancestry reached final stock");
        var reversed = new ArrayList<>(account); Collections.reverse(reversed);
        check(model.evaluateWithSources(reversed, LIMITS, TRACE).fingerprint().equals(result.fingerprint()), "Trace depends on account visitation order");
        var part = model.evaluateWithSources(List.of(account.getLast()), LIMITS, TRACE); complete(part);
        check(part.sourceTrace().orElseThrow().finalStocks().get(account.getLast()).shares()
                .equals(trace.finalStocks().get(account.getLast()).shares()), "Changing account ownership changes actual source composition");
        long work = result.work().logicalWork();
        var exact = new GlobalPrimalNaturalHistory.Limits(30000,800000,180000,work,30000,120000);
        check(model.evaluateWithSources(account, exact, TRACE).fingerprint().equals(result.fingerprint()), "Exact shared work does not reconstruct");
        refused(model.evaluateWithSources(account, new GlobalPrimalNaturalHistory.Limits(30000,800000,180000,work-1,30000,120000), TRACE));
        refused(model.evaluateWithSources(account, LIMITS, new GlobalPrimalSourceTrace.Limits(1,8192)));
        refused(engine(source(true,true)).evaluateWithSources(account,LIMITS,TRACE));
        var unknown = engine(source(false,false)).evaluateWithSources(account,LIMITS,TRACE); complete(unknown);
        check(unknown.sourceTrace().orElseThrow().finalStocks().values().stream().filter(s->!s.shares().isEmpty())
                .allMatch(s->s.massKg().isEmpty()), "Unknown source mass was replaced by zero");
        var count = new AtomicInteger(); boolean cancelled = false;
        try { PlanningCancellation.run(()->count.incrementAndGet()>300, ()->model.evaluateWithSources(account,LIMITS,TRACE)); }
        catch(PlanningCancellation.Cancelled expected) { cancelled = true; }
        check(cancelled, "Source execution swallowed cancellation");
        check(model.evaluateWithSources(account,LIMITS,TRACE).fingerprint().equals(result.fingerprint()), "Cancellation changed retry");
        System.out.println("GLOBAL_PRIMAL_SOURCE_TRACE_OK checks="+checks+" exact_per_origin_ledger=true outside_sources=true known_and_unknown_mass=true"
                +" work="+work+" native=false publication=false");
    }
    private static void validate(GlobalPrimalNaturalHistory.Result result) {
        var trace = result.sourceTrace().orElseThrow();
        var ids = new HashSet<String>(); for (var transfer:result.transfers()) ids.add(transfer.id());
        for (var transfer:trace.transfers()) { check(ids.contains(transfer.physicalReceiptId()),"Source flux lost physical receipt"); stock(transfer.stock()); }
        for (var entry:trace.finalStocks().entrySet()) {
            stock(entry.getValue());
            Q residual = of(result.finalNodes().get(entry.getKey()).sedimentSolidCubicMetres()).sub(q(entry.getValue().solidM3()));
            check(residual.equals(q(entry.getValue().scalarResidualM3())) && !entry.getValue().residualSpendable(), "Scalar roundoff became source credit");
        }
        for(var event:trace.deposition())stock(event.stock());
    }
    private static void stock(GlobalPrimalSourceTrace.Stock stock) {
        Q solid=ZERO,mass=ZERO;
        for(var share:stock.shares()) {
            solid=solid.add(q(share.solidM3()));mass=mass.add(q(share.massKg().orElseThrow()));
            long density=share.origin().materialIdentity().equals("density-2048")?2048:4096;
            check(q(share.massKg().orElseThrow()).equals(q(share.solidM3()).mul(new Q(BigInteger.valueOf(density),BigInteger.ONE))),
                    "Transport changed a material's independently known density");
        }
        check(solid.equals(q(stock.solidM3()))&&mass.equals(q(stock.massKg().orElseThrow())),"Exact source endpoint totals differ");
    }
    private static void ledger(GlobalPrimalNaturalHistory.Result result) {
        var solid=new TreeMap<GlobalPrimalSourceTrace.Origin,Q>(); var mass=new TreeMap<GlobalPrimalSourceTrace.Origin,Q>();
        var trace=result.sourceTrace().orElseThrow();
        for(var stock:trace.initialStocks().values())for(var share:stock.shares())add(solid,mass,share,1);
        for(var event:result.rockWithdrawals())for(var packet:event.sources()) {
            var key=new GlobalPrimalSourceTrace.Origin(event.node(),event.step().index(),packet.sourceId(),packet.materialIdentity());
            solid.merge(key,of(packet.solidCubicMetres()),Q::add);mass.merge(key,of(packet.massKg().orElseThrow()),Q::add);
        }
        var physical=new HashMap<String,GlobalPrimalNaturalHistory.FaceTransfer>();for(var t:result.transfers())physical.put(t.id(),t);
        for(var transfer:trace.transfers()) {
            var actual=physical.get(transfer.physicalReceiptId());
            int sign=result.accountDomain().contains(actual.from())?-1:1;
            if(result.accountDomain().contains(actual.from())&&result.accountDomain().contains(actual.to()))continue;
            for(var share:transfer.shares())add(solid,mass,share,sign);
        }
        for(var stock:trace.finalStocks().values())for(var share:stock.shares())add(solid,mass,share,-1);
        for(var value:solid.values())check(value.equals(ZERO),"Exact per-source solid ledger does not close");
        for(var value:mass.values())check(value.equals(ZERO),"Exact per-source mass ledger does not close");
    }
    private static void add(Map<GlobalPrimalSourceTrace.Origin,Q> solid,Map<GlobalPrimalSourceTrace.Origin,Q> mass,
            GlobalPrimalSourceTrace.Share share,int sign) {
        Q s=q(share.solidM3()),m=q(share.massKg().orElseThrow());
        solid.merge(share.origin(),sign>0?s:ZERO.sub(s),Q::add);mass.merge(share.origin(),sign>0?m:ZERO.sub(m),Q::add);
    }
    private record Q(BigInteger n,BigInteger d) {
        Q {BigInteger gcd=n.gcd(d);n=n.divide(gcd);d=d.divide(gcd);if(d.signum()<0){n=n.negate();d=d.negate();}}
        Q add(Q b){return new Q(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        Q sub(Q b){return new Q(n.multiply(b.d).subtract(b.n.multiply(d)),d.multiply(b.d));}
        Q mul(Q b){return new Q(n.multiply(b.n),d.multiply(b.d));}
    }
    private static final Q ZERO=new Q(BigInteger.ZERO,BigInteger.ONE);
    private static Q q(ExactRational x){return new Q(x.numerator(),x.denominator());}
    private static Q of(double x){var b=new BigDecimal(x);return b.scale()>=0?new Q(b.unscaledValue(),BigInteger.TEN.pow(b.scale())):
            new Q(b.unscaledValue().multiply(BigInteger.TEN.pow(-b.scale())),BigInteger.ONE);}
    private static void complete(GlobalPrimalNaturalHistory.Result r){check(r.status()==GlobalPrimalNaturalHistory.Status.COMPLETE,"Execution refused: "+r.reason()+" "+r.detail());}
    private static void refused(GlobalPrimalNaturalHistory.Result r){check(r.status()==GlobalPrimalNaturalHistory.Status.UNKNOWN&&r.sourceTrace().isEmpty()&&r.finalNodes().isEmpty(),"Incomplete source execution leaked prefix");}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);checks++;}
}
