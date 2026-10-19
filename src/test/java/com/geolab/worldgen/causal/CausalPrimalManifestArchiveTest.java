package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Explicit routing selection persistence; no saved exterior or world authority. */
public final class CausalPrimalManifestArchiveTest {
    private static long checks;
    private static final long WORK = 8_000_000;
    private static final SparseSedimentStratigraphy.Limits NODAL = new SparseSedimentStratigraphy.Limits(1000,100000,4000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL = new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,4_000_000);
    private static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(-48,-48,192,64);
    private static final AtomicInteger EXTERIOR_CALLS = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        public String fingerprint() { return "primal-archive-finite-laboratory-v1"; }
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery query) {
            EXTERIOR_CALLS.incrementAndGet();
            return NaturalSparseParentPlan.BoundaryWitness.divide(query,"Finite lab, not natural closure");
        }
    };
    private static final Map<Integer,String> LEGACY_HASHES = Map.of(
            2,"48d0ed7218098597d02352297b4af925099394c7a3833c76bc256a72ff07e5d9",
            3,"ea631cc8d4afe039e6f737c6c27131a48339da52e689cf2c7c26f9617ff59a6b",
            4,"0fa685d99385bc201f3a7039fb5d4d969ab21ba3a7c059726ab6ac88c0e57ebc",
            5,"c5d81d439198ea0ed7490fabaef18b8ae0a92898ce2cd4d7dd4ba891d5a15c7a");

    private static CausalRockManifestArchive.Inputs legacy(int format) {
        var manifest = CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(), Optional.empty());
        return switch (format) {
            case 2 -> CausalRockManifestArchive.Inputs.from(manifest);
            case 3 -> CausalRockManifestArchive.Inputs.surfaceStratified(manifest, NODAL);
            case 4 -> CausalRockManifestArchive.Inputs.spatialStratified(manifest, NODAL, SPATIAL);
            case 5 -> CausalRockManifestArchive.Inputs.spatialStock(manifest, NODAL, SPATIAL);
            default -> throw new IllegalArgumentException("Unknown legacy fixture");
        };
    }

    private static CausalRockManifestArchive.Inputs inputs() {
        return CausalRockManifestArchive.Inputs.primalSpatialStock(
                CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty()),NODAL,SPATIAL);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2) {
            var file = Path.of(args[1]);
            var expected = Path.of(args[1]+".expected");
            var pid = Path.of(args[1]+".pid");
            if (args[0].equals("write")) {
                var input = inputs();
                Files.createDirectories(file.getParent());
                Files.write(file,CausalRockManifestArchive.write(input));
                Files.writeString(expected,snapshot(input),StandardCharsets.UTF_8);
                Files.writeString(pid,Long.toString(ProcessHandle.current().pid()),StandardCharsets.UTF_8);
            } else if (args[0].equals("read")) {
                check(Long.parseLong(Files.readString(pid)) != ProcessHandle.current().pid(),"actual separate reader JVM");
                int calls = EXTERIOR_CALLS.get();
                var decoded = CausalRockManifestArchive.read(Files.readAllBytes(file));
                check(calls == EXTERIOR_CALLS.get(),"reader decode does not execute exterior");
                check(Files.readString(expected,StandardCharsets.UTF_8).equals(snapshot(decoded)),
                        "cross-JVM actual routing/history/stock/terrain/two-pool/partial-source reconstruction");
            } else throw new IllegalArgumentException("Expected write/read");
            System.out.println("PRIMAL_MANIFEST_CROSS_JVM_OK mode="+args[0]+" pid="+ProcessHandle.current().pid()
                    +" checks="+checks+" format6=true actual_history=true actual_pools=2 partial_sources=true live_exterior_required=true"
                    +" conservative_observer_explicit_not_saved=true native=false world_reopen=false publication=false");
            return;
        }
        for (int format = 2; format <= 5; format++) {
            var bytes = CausalRockManifestArchive.write(legacy(format));
            check(ByteBuffer.wrap(bytes).getInt(4) == format && sha(bytes).equals(LEGACY_HASHES.get(format)),"pre-change legacy encoding golden bytes");
            var decoded = CausalRockManifestArchive.read(bytes);
            check(decoded.surfaceRouting() == CausalRockManifestArchive.SurfaceRouting.LEGACY_DIFFUSION_FACES,"legacy inputs retain legacy routing");
            check(Arrays.equals(bytes,CausalRockManifestArchive.write(decoded)),"legacy canonical roundtrip");
            var prepared = decoded.prepare(SUPPORT,LAB);
            check(prepared.parent().mesh().routingOnlyEdges().isEmpty(),"legacy actual mesh has no implicit primal edges");
            check(!prepared.recipe().modules().containsKey("surface-routing"),"legacy recipe cannot acquire primal routing module");
            System.out.println("PRIMAL_ARCHIVE_LEGACY_COMPATIBLE format="+format+" bytes="+bytes.length+" sha256="+sha(bytes));
        }
        var input = inputs();
        int calls = EXTERIOR_CALLS.get();
        var encoded = CausalRockManifestArchive.write(input);
        check(sha(encoded).equals("45ef3661d8ef33ffc5dad090346fe99e2604563d9c35e0c40342337b1c397b31"),"pre-format7 FORMAT6 golden bytes remain unchanged");
        var decoded = CausalRockManifestArchive.read(encoded);
        check(calls == EXTERIOR_CALLS.get(),"write/read alone executes no exterior or history");
        check(ByteBuffer.wrap(encoded).getInt(4) == 6 && decoded.stockTrace()
                && decoded.surfaceRouting() == CausalRockManifestArchive.SurfaceRouting.PRIMAL_TRIANGLE_EDGES,"format selects actual primal stock model");
        check(decoded.stratigraphyLimits().equals(Optional.of(NODAL)) && decoded.spatialStratigraphyLimits().equals(Optional.of(SPATIAL)),"selected prerequisite limits persisted");
        check(Arrays.equals(encoded,CausalRockManifestArchive.write(decoded)),"full canonical primal input roundtrip");
        rejects(IllegalStateException.class,decoded::recompileGeology,"cannot downgrade explicit selected model to legacy manifest");
        var expected = snapshot(input);
        check(expected.equals(snapshot(decoded)),"actual multibasin reconstruction agrees before/after decoding");
        var directory = Files.createTempDirectory(Path.of("build"),"primal-manifest-disk-");
        var file = directory.resolve("manifest.gcrm");
        Files.write(file,encoded);
        check(Arrays.equals(encoded,Files.readAllBytes(file)) && expected.equals(snapshot(CausalRockManifestArchive.read(Files.readAllBytes(file)))),"real disk inputs reconstruct same scientific outputs");
        negativeInputs(decoded);
        malformed(encoded);
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,()->CausalRockManifestArchive.write(input)),"write cancellation");
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,()->CausalRockManifestArchive.read(encoded)),"decode cancellation");
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,()->decoded.prepare(SUPPORT,LAB)),"rebuild cancellation");
        check(Arrays.equals(encoded,CausalRockManifestArchive.write(CausalRockManifestArchive.read(encoded))),"retry intact after refusal/cancellation");
        // Workers only compute fingerprints; checks stay on the calling thread.
        var prepared = decoded.prepare(SUPPORT,LAB);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(
                    ()->CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().fingerprint(),
                    ()->CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().fingerprint());
            var fingerprint = CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().fingerprint();
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(fingerprint),"restored prepared history deterministic under concurrent finish");
        }
        System.out.println("CAUSAL_PRIMAL_MANIFEST_ARCHIVE_OK checks="+checks+" format6=true legacy_formats=2,3,4,5 legacy_golden_bytes=true"
                +" actual_three_epoch_history=true actual_pools=2 actual_partial_sources=true disk_inputs=true live_exterior_required=true"
                +" conservative_observer_explicit_not_saved=true native=false world_reopen=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }

    private static String snapshot(CausalRockManifestArchive.Inputs inputs) {
        var prepared = inputs.prepare(SUPPORT,LAB);
        var p = CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();
        check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.PRIMAL_STOCK_MODEL)
                && p.recipe().modules().get("surface-routing").equals(SparseLandscapeEvolution.PRIMAL_ROUTING),"actual selected recipe and executor restored");
        var execution = prepared.parent().evolution();
        check(execution.history().size() == 3 && !prepared.parent().mesh().routingOnlyEdges().isEmpty(),"actual three-epoch primal history");
        var out = new StringBuilder("qa-primal-archive-results-v1/no-authority\n");
        out.append(p.fingerprint()).append('\n').append(prepared.parent().fingerprint()).append('\n')
                .append(prepared.parent().mesh().routingOnlyEdges()).append('\n').append(execution.nodes()).append('\n')
                .append(execution.transfers()).append('\n').append(execution.history()).append('\n')
                .append(execution.solidBalance()).append('\n').append(execution.waterBalance()).append('\n');
        var stock = p.sedimentStocks().orElseThrow();
        out.append(stock.fingerprint()).append('\n').append(stock.columns()).append('\n').append(stock.ledger()).append('\n');
        for (int z = -48; z < 16; z += 4) for (int x = -48; x < 144; x += 4)
            out.append(p.sample(x+.5,z+.5)).append('\n');
        // These observers are explicitly invoked QA computations, NOT a saved
        // water-model selection, executable exterior or publication certificate.
        var source = p.conservativeSedimentReconstruction(CausalSedimentStockProjectionTest.limits(WORK)).requireComplete();
        var domain = source.prepareHydraulicDomain(execution,new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK)).requireComplete();
        var forest = domain.prepareTopology(new SparseExactHydraulicTopology.Limits(4000,WORK)).requireComplete();
        var storage = SparseExactBasinStorage.compile(domain,forest,new SparseExactBasinStorage.Limits(4000,10000,WORK)).requireComplete();
        var allocation = SparseConservativeBasinWater.solve(storage,new SparseConservativeBasinWater.Limits(4000,4000,16,WORK)).requireComplete();
        check(allocation.pools().size() == 2,"restored actual finite history produces both pools");
        out.append(source.fingerprint()).append('\n').append(allocation.fingerprint()).append('\n')
                .append(allocation.observerFingerprint()).append('\n').append(allocation.pools()).append('\n')
                .append(allocation.retainedOwners()).append('\n').append(allocation.retainedM3()).append('\n');
        var query = new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK);
        int positive = 0;
        for (int x : new int[]{-34,94}) {
            var footprint = source.prepareFootprint(x,-34,x+1,-33,query,CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
            var bound = SparseConservativeBasinPhaseFootprint.bind(domain,forest,allocation,footprint,
                    new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)).requireComplete();
            var batch = bound.measureSedimentSourcesSharedMoments(List.of(new Slab(1568,1574),new Slab(1574,1584)),2,WORK).requireComplete();
            out.append(batch).append('\n');
            if (batch.slices().stream().anyMatch(s->s.sedimentSources().orElseThrow().sources().solidM3().upper()>0)) positive++;
        }
        check(positive == 2,"positive partial source observations from both restored pools");
        check(!p.publicationAuthorized() && !allocation.publicationAuthorized() && !allocation.naturalPhysicalClosureProved(),"archive cannot manufacture closure/publication");
        return out.toString();
    }

    private static CausalRockManifestArchive.Inputs limited(CausalRockManifestArchive.Inputs i,
            Optional<SparseSedimentStratigraphy.Limits> nodal,Optional<SparseSpatialSedimentStratigraphy.Limits> spatial,
            boolean stocks,CausalRockManifestArchive.SurfaceRouting routing,long work) {
        return new CausalRockManifestArchive.Inputs(i.geology(),i.epoch(),i.approvalEpoch(),i.minimumSourcedY(),i.forcing(),i.evolution(),
                i.parentLimits(),i.maximumSegments(),i.particleLimits(),i.finalWater(),work,nodal,spatial,stocks,routing);
    }
    private static void negativeInputs(CausalRockManifestArchive.Inputs i) {
        var primal = CausalRockManifestArchive.SurfaceRouting.PRIMAL_TRIANGLE_EDGES;
        rejects(IllegalArgumentException.class,()->limited(i,i.stratigraphyLimits(),i.spatialStratigraphyLimits(),false,primal,i.maximumCombinedWork()),"routing cannot be selected without its stock law");
        rejects(IllegalArgumentException.class,()->limited(i,i.stratigraphyLimits(),Optional.empty(),true,primal,i.maximumCombinedWork()),"routing cannot skip spatial prerequisites");
        rejects(IllegalArgumentException.class,()->limited(i,Optional.empty(),i.spatialStratigraphyLimits(),true,primal,i.maximumCombinedWork()),"routing cannot skip nodal prerequisites");
        rejects(NullPointerException.class,()->limited(i,i.stratigraphyLimits(),i.spatialStratigraphyLimits(),true,null,i.maximumCombinedWork()),"null is not a routing default");
        var unknown = new CausalWetCompiler.Exterior() {
            public String fingerprint() { return "primal-archive-unknown-exterior"; }
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) { return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"not saved"); }
        };
        var unclosed = i.prepare(SUPPORT,unknown);
        check(unclosed.parent().reason() == NaturalSparseParentPlan.UnknownReason.BOUNDARY_UNKNOWN
                && !CausalRockComponentCompiler.finish(unclosed,List.of()).complete(),"decoded archive does not stand in for live exterior");
        var nodal = limited(i,Optional.of(new SparseSedimentStratigraphy.Limits(1000,100000,4000,1)),i.spatialStratigraphyLimits(),true,primal,i.maximumCombinedWork());
        var spatial = limited(i,i.stratigraphyLimits(),Optional.of(new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,1)),true,primal,i.maximumCombinedWork());
        for (var entry : List.of(Map.entry(nodal,"ROCK_STOCK_TRACE_WORK_EXHAUSTED"),Map.entry(spatial,"SPATIAL_WORK_EXHAUSTED"))) {
            var restored = CausalRockManifestArchive.read(CausalRockManifestArchive.write(entry.getKey()));
            var prepared = restored.prepare(SUPPORT,LAB);
            var outcome = CausalRockComponentCompiler.finish(prepared,List.of());
            check(outcome.program().isEmpty() && outcome.reason().equals(entry.getValue())
                    && prepared.recipe().algorithmVersion().equals(CausalRockComponentCompiler.PRIMAL_STOCK_MODEL),
                    "exhausted selected prerequisite never falls back to old law: expected="+entry.getValue()+" actual="+outcome.reason());
        }
    }
    private static void malformed(byte[] encoded) {
        int end = 12;
        var header = ByteBuffer.wrap(encoded);
        for (int n = 0; n < header.getInt(8); n++) end += 4+header.getInt(end);
        for (int n = 0; n < end; n++) {
            var mutation = encoded.clone(); mutation[n] ^= 1;
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(mutation),"every foreign header/module byte refused");
        }
        for (int n = 0; n < encoded.length; n++) {
            var truncated = Arrays.copyOf(encoded,n);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(truncated),"every truncation refused");
        }
        for (int format : new int[]{-1,0,1,2,3,4,5,7,Integer.MAX_VALUE}) {
            var mutation = encoded.clone(); ByteBuffer.wrap(mutation).putInt(4,format);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(mutation),"primal module table cannot be relabeled or downgraded");
        }
        for (int format = 2; format <= 5; format++) {
            var mutation = CausalRockManifestArchive.write(legacy(format)); ByteBuffer.wrap(mutation).putInt(4,6);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(mutation),"legacy bytes cannot acquire primal activation from format header alone");
        }
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(Arrays.copyOf(encoded,encoded.length+1)),"trailing input refused");
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES+1]),"oversize admission before decoder allocation");
    }
    private static String sha(byte[] bytes) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    private static void check(boolean value,String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type,Runnable action,String message) {
        try { action.run(); throw new AssertionError(message); }
        catch (Throwable failure) { if (!type.isInstance(failure)) throw failure; checks++; }
    }
}
