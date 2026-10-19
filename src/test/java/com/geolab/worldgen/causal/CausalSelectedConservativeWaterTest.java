package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.*;

/** Selected, budgeted persisted execution, not native water or natural closure. */
public final class CausalSelectedConservativeWaterTest {
    private static long checks;
    private static final long WORK=8_000_000;
    private static final StagedMetrePatch.Bounds SUPPORT=new StagedMetrePatch.Bounds(-48,-48,192,64);
    private static final SparseSedimentStratigraphy.Limits NODAL=new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL=new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK);
    private static final AtomicInteger CALLS=new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB=new CausalWetCompiler.Exterior() {
        public String fingerprint(){return "selected-conservative-water-finite-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){
            CALLS.incrementAndGet(); return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab, not natural closure");
        }
    };
    private static CausalConservativeWaterCompiler.Limits limits() {
        return new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),
                new SparseExactHydraulicTopology.Limits(4000,WORK),
                new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK));
    }
    private static CausalRockManifestArchive.Inputs inputs() {
        return CausalRockManifestArchive.Inputs.primalConservativeWater(
                CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty()),NODAL,SPATIAL,limits());
    }
    private static CausalRockManifestArchive.Inputs selected(CausalRockManifestArchive.Inputs i,CausalConservativeWaterCompiler.Limits limits,long work) {
        return new CausalRockManifestArchive.Inputs(i.geology(),i.epoch(),i.approvalEpoch(),i.minimumSourcedY(),i.forcing(),i.evolution(),i.parentLimits(),
                i.maximumSegments(),i.particleLimits(),i.finalWater(),work,i.stratigraphyLimits(),i.spatialStratigraphyLimits(),i.stockTrace(),i.surfaceRouting(),Optional.of(limits));
    }
    private static CausalRockComponentCompiler.Outcome finish(CausalRockManifestArchive.Inputs i) {
        return CausalRockComponentCompiler.finish(i.prepare(SUPPORT,LAB),List.of());
    }
    public static void main(String[] args) throws Exception {
        if(args.length==2) {
            var file=Path.of(args[1]);var expected=Path.of(args[1]+".expected");var pid=Path.of(args[1]+".pid");
            if(args[0].equals("write")) {
                var i=inputs();Files.createDirectories(file.getParent());Files.write(file,CausalRockManifestArchive.write(i));
                Files.writeString(expected,snapshot(i),StandardCharsets.UTF_8);Files.writeString(pid,Long.toString(ProcessHandle.current().pid()),StandardCharsets.UTF_8);
            } else if(args[0].equals("read")) {
                check(Long.parseLong(Files.readString(pid))!=ProcessHandle.current().pid(),"separate reader JVM");
                int calls=CALLS.get();var i=CausalRockManifestArchive.read(Files.readAllBytes(file));
                check(CALLS.get()==calls,"decode executes no exterior");
                check(Files.readString(expected).equals(snapshot(i)),"separate JVM reconstructs selected actual three-epoch water and source observations");
            } else throw new IllegalArgumentException("Expected write/read");
            System.out.println("SELECTED_CONSERVATIVE_WATER_CROSS_JVM_OK mode="+args[0]+" checks="+checks
                    +" format7=true saved_selection=true actual_pools=2 live_exterior_required=true native=false world_reopen=false publication=false");
            return;
        }
        var i=inputs();int calls=CALLS.get();var encoded=CausalRockManifestArchive.write(i);var restored=CausalRockManifestArchive.read(encoded);
        check(CALLS.get()==calls,"encoding and decoding cannot execute scientific work");
        check(ByteBuffer.wrap(encoded).getInt(4)==7 && restored.conservativeWater().equals(i.conservativeWater()),"format7 persists all selected limits");
        check(Arrays.equals(encoded,CausalRockManifestArchive.write(restored)),"canonical selected archive roundtrip");
        String expected=snapshot(i);check(expected.equals(snapshot(restored)),"persisted selected execution/queries match");
        var dir=Files.createTempDirectory(Path.of("build"),"selected-water-disk-");var file=dir.resolve("manifest.gcrm");Files.write(file,encoded);
        check(expected.equals(snapshot(CausalRockManifestArchive.read(Files.readAllBytes(file)))),"actual disk restoration");
        var prepared=restored.prepare(SUPPORT,LAB);var completed=CausalRockComponentCompiler.finish(prepared,List.of());var p=completed.requireComplete();
        manualReference(prepared,p);
        for(long budget:new long[]{completed.workConsumed(),completed.workConsumed()-1}) {
            var out=finish(selected(i,limits(),budget));
            check(out.complete()==(budget==completed.workConsumed()),"exact/one-short shared allowance, no reset");
            check(out.workConsumed()<=budget,"total charge within declared allowance");
            if(!out.complete())check(out.reason().equals("CONSERVATIVE_WATER_SNAPSHOT_WORK_EXHAUSTED"),"one-short completed ownership refuses without fallback: "+out.reason());
        }
        for(String stage:List.of("SEDIMENT","DOMAIN","TOPOLOGY","STORAGE","ALLOCATION")) {
            var small=stageLimit(limits(),stage);var out=finish(CausalRockManifestArchive.read(CausalRockManifestArchive.write(selected(i,small,i.maximumCombinedWork()))));
            check(!out.complete() && out.reason().equals("CONSERVATIVE_WATER_"+stage+"_WORK_EXHAUSTED"),"selected stage allowance restored and enforced: "+stage+" "+out.reason());
        }
        var unknown=new CausalWetCompiler.Exterior() {
            public String fingerprint(){return "selected-water-unknown-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"unresolved");}
        };
        var open=i.prepare(SUPPORT,unknown);
        check(open.parent().reason()==NaturalSparseParentPlan.UnknownReason.BOUNDARY_UNKNOWN && !CausalRockComponentCompiler.finish(open,List.of()).complete(),"persisted selection does not invent natural exterior");
        var legacy=CausalRockManifestArchive.Inputs.primalSpatialStock(CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty()),NODAL,SPATIAL);
        check(ByteBuffer.wrap(CausalRockManifestArchive.write(legacy)).getInt(4)==6 && finish(legacy).requireComplete().conservativeWater().isEmpty(),"old primal model does not activate new law");
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.Inputs.primalConservativeWater(
                CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.of(new SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800))),
                NODAL,SPATIAL,limits()),"distinct water laws cannot coexist");
        rejects(IllegalArgumentException.class,()->new CausalRockManifestArchive.Inputs(i.geology(),i.epoch(),i.approvalEpoch(),i.minimumSourcedY(),i.forcing(),i.evolution(),i.parentLimits(),
                i.maximumSegments(),i.particleLimits(),Optional.empty(),i.maximumCombinedWork(),i.stratigraphyLimits(),i.spatialStratigraphyLimits(),true,
                CausalRockManifestArchive.SurfaceRouting.LEGACY_DIFFUSION_FACES,Optional.of(limits())),"water cannot bypass selected primal routing");
        rejects(IllegalStateException.class,()->p.sample(-34,-34),"new conservative geometry cannot use old point sampler");
        rejects(IllegalStateException.class,()->p.realize(-2,-2),"legacy chunk sampler cannot silently omit selected water");
        rejects(IllegalStateException.class,p::sedimentQuery,"old sediment point geometry cannot silently replace selected contacts");
        check(p.finalGeometryFingerprint().equals(p.conservativeWater().orElseThrow().domain().geometryFingerprint()),"component geometry identity binds the selected conservative roof");
        malformed(encoded);
        var checkpoints=new AtomicInteger();
        PlanningCancellation.run(()->{checkpoints.incrementAndGet();return false;},()->CausalRockComponentCompiler.finish(prepared,List.of()));
        for(int percent:new int[]{10,40,70,95}) {
            var seen=new AtomicInteger();int stop=checkpoints.get()*percent/100;
            rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>stop,()->CausalRockComponentCompiler.finish(prepared,List.of())),"mid-execution cancellation "+percent);
        }
        check(CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().fingerprint().equals(p.fingerprint()),"retry after cancellation deterministic");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var jobs=new ArrayList<java.util.concurrent.Callable<String>>();
            for(int n=0;n<4;n++)jobs.add(()->CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete().fingerprint());
            for(var result:pool.invokeAll(jobs))check(result.get().equals(p.fingerprint()),"concurrent finish owns independent scratch");
        }
        ownership(p.conservativeWater().orElseThrow(),Collections.newSetFromMap(new IdentityHashMap<>()));
        cost(i);
        System.out.println("SELECTED_CONSERVATIVE_WATER_OK checks="+checks+" format7=true actual_three_epoch_history=true actual_pools=2"
                +" manual_pipeline_parity=true shared_allowance=true legacy_point_fallback_refused=true capacity_scratch_not_retained=true"
                +" native=false natural_closure=false world_reopen=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static String snapshot(CausalRockManifestArchive.Inputs i) {
        var prepared=i.prepare(SUPPORT,LAB);var p=CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();var w=p.conservativeWater().orElseThrow();
        check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.CONSERVATIVE_WATER_MODEL) && p.finalWater().isEmpty(),"selected compiler, not old water route");
        check(prepared.parent().evolution().history().size()==3 && w.allocation().pools().size()==2,"actual multiepoch two-pool history");
        check(w.stageWork().values().stream().mapToLong(Long::longValue).sum()==w.workConsumed(),"every selected stage charged once");
        var text=new StringBuilder("selected-stock-roof-water-results-v1/no-authority\n");
        text.append(p.fingerprint()).append('\n').append(p.recipe().fingerprint()).append('\n').append(p.workConsumed()).append('\n')
                .append(prepared.parent().evolution().nodes()).append('\n').append(w.fingerprint()).append('\n').append(w.source().columns()).append('\n')
                .append(w.domain().fingerprint()).append('\n').append(w.forest().basins()).append('\n').append(w.allocation().pools()).append('\n')
                .append(w.allocation().retainedOwners()).append('\n').append(w.allocation().retainedM3()).append('\n').append(w.stageWork()).append('\n');
        for(int x:new int[]{-34,94}) {
            var footprint=w.source().prepareFootprint(x,-34,x+1,-33,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
            var bound=w.bindFootprint(footprint,new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)).requireComplete();
            var batch=bound.measureSedimentSourcesSharedMoments(List.of(new Slab(1568,1574),new Slab(1574,1584)),2,WORK).requireComplete();
            check(batch.slices().stream().anyMatch(s->s.sedimentSources().orElseThrow().sources().solidM3().upper()>0),"positive partial source observation");
            text.append(batch).append('\n');
        }
        check(!w.publicationAuthorized()&&!w.naturalPhysicalClosureProved()&&!w.allocation().globalStockSpent()&&!p.publicationAuthorized(),"selection grants no physical closure/debit/publication");
        return text.toString();
    }
    private static void manualReference(CausalRockComponentCompiler.Prepared prepared,CausalRockComponentCompiler.Program p) {
        var l=limits();var source=p.conservativeSedimentReconstruction(l.sediment());
        var domain=source.requireComplete().prepareHydraulicDomain(prepared.parent().evolution(),l.domain());
        var forest=domain.requireComplete().prepareTopology(l.topology());
        var storage=SparseExactBasinStorage.compile(domain.requireComplete(),forest.requireComplete(),l.storage());
        var allocation=SparseConservativeBasinWater.solve(storage.requireComplete(),l.allocation());var w=p.conservativeWater().orElseThrow();
        check(w.source().fingerprint().equals(source.requireComplete().fingerprint()) && w.source().columns().equals(source.requireComplete().columns()),"unchanged exact sediment contacts and sources");
        check(w.domain().fingerprint().equals(domain.requireComplete().fingerprint()) && w.domain().nodes().equals(domain.requireComplete().nodes()),"unchanged exact hydraulic input");
        check(w.forest().fingerprint().equals(forest.requireComplete().fingerprint()) && w.forest().basins().equals(forest.requireComplete().basins()),"unchanged exact topology");
        check(w.allocation().fingerprint().equals(allocation.requireComplete().fingerprint()) && w.allocation().observerFingerprint().equals(allocation.requireComplete().observerFingerprint())
                && w.allocation().pools().equals(allocation.requireComplete().pools()) && w.allocation().retainedOwners().equals(allocation.requireComplete().retainedOwners()),"unchanged allocation, head brackets and conditional ownership");
        check(w.workConsumed()==source.workConsumed()+domain.workConsumed()+forest.workConsumed()+storage.workConsumed()+allocation.workConsumed()+6,
                "orchestrator charges the five stages and six completed-owner snapshot units");
    }
    private static CausalConservativeWaterCompiler.Limits stageLimit(CausalConservativeWaterCompiler.Limits l,String stage) {
        var s=l.sediment();var d=l.domain();var t=l.topology();var c=l.storage();var a=l.allocation();
        return new CausalConservativeWaterCompiler.Limits(
                new SparseSedimentStockProjection.Limits(s.maximumTriangles(),s.maximumNodes(),s.maximumLayers(),s.maximumEntries(),s.maximumRationalBits(),stage.equals("SEDIMENT")?1:s.maximumWork()),
                new SparseConservativeHydraulicDomain.Limits(d.maximumNodes(),d.maximumTriangles(),d.maximumRationalBits(),stage.equals("DOMAIN")?1:d.maximumWork()),
                new SparseExactHydraulicTopology.Limits(t.maximumBasins(),stage.equals("TOPOLOGY")?1:t.maximumWork()),
                new SparseExactBasinStorage.Limits(c.maximumBasins(),c.maximumTriangles(),stage.equals("STORAGE")?1:c.maximumWork()),
                new SparseConservativeBasinWater.Limits(a.maximumBasins(),a.maximumPools(),a.maximumRefinements(),stage.equals("ALLOCATION")?1:a.maximumWork()));
    }
    private static void malformed(byte[] encoded) {
        for(int n=0;n<encoded.length;n++) {
            var truncated=Arrays.copyOf(encoded,n);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(truncated),"each truncation refused");
        }
        int end=12;var b=ByteBuffer.wrap(encoded);
        for(int n=0;n<b.getInt(8);n++)end+=4+b.getInt(end);
        for(int n=0;n<end;n++) {
            var changed=encoded.clone();changed[n]^=1;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(changed),"foreign version/header byte refused");
        }
        for(int format:new int[]{2,3,4,5,6,8}) {
            var changed=encoded.clone();ByteBuffer.wrap(changed).putInt(4,format);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(changed),"cannot relabel selected model");
        }
        int offset=encoded.length-96;
        for(int width:new int[]{4,4,4,4,4,8,4,4,4,8,4,8,4,4,8,4,4,4,8}) {
            var changed=encoded.clone();var buffer=ByteBuffer.wrap(changed);
            if(width==4)buffer.putInt(offset,-1);else buffer.putLong(offset,-1);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(changed),"each negative selected limit refuses");offset+=width;
        }
        check(offset==encoded.length,"all nineteen selected limit fields mutated");
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(Arrays.copyOf(encoded,encoded.length+1)),"trailing data refused");
    }
    private static volatile String consumed;
    private static void cost(CausalRockManifestArchive.Inputs i) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        var nanos=new long[8];var bytes=new long[8];
        for(int n=-4;n<8;n++) {
            long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=finish(i).requireComplete();consumed=p.fingerprint();
            long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;
            if(n>=0){nanos[n]=elapsed;bytes[n]=allocated;}
        }
        System.out.println("SELECTED_CONSERVATIVE_WATER_COST ns="+Arrays.toString(nanos)+" thread_bytes="+Arrays.toString(bytes)
                +" warmups=4 samples=8 saved_inputs_predecoded=true geology_compilation=true history_execution=true conservative_water=true completed_snapshots=true"
                +" laboratory_exterior=true native=false client=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void ownership(Object value,Set<Object> seen) throws Exception {
        if(value==null||!seen.add(value))return;
        check(!(value instanceof CausalRockComponentCompiler.Prepared || value instanceof SparseLandscapeEvolution.Result
                || value instanceof SparseLandscapeEvolution.Mesh || value instanceof SparseExactBasinStorage.Program
                || value instanceof CausalWetCompiler.Exterior || value instanceof CausalDryCompiler.Declaration),"completed selected query graph excludes preparation/solver owners");
        if(value instanceof Map<?,?> m){for(var e:m.entrySet()){ownership(e.getKey(),seen);ownership(e.getValue(),seen);}return;}
        if(value instanceof Iterable<?> list){for(var v:list)ownership(v,seen);return;}
        if(value instanceof Optional<?> o){if(o.isPresent())ownership(o.orElseThrow(),seen);return;}
        if(!value.getClass().getName().startsWith("com.geolab."))return;
        for(var f:value.getClass().getDeclaredFields())if(!Modifier.isStatic(f.getModifiers())&&!f.getType().isPrimitive()){f.setAccessible(true);ownership(f.get(value),seen);}
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static void rejects(Class<? extends Throwable> type,Runnable run,String message){
        try{run.run();throw new AssertionError(message);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}
    }
}
