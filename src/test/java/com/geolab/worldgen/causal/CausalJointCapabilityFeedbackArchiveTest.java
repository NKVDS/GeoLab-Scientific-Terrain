package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy.Slab;

/** Actual saved hydraulic retries,not saved executable callbacks or world authority. */
public final class CausalJointCapabilityFeedbackArchiveTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final AtomicInteger CALLS=new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> INITIAL=List.of(new NaturalJointGeologicalSupport.Tile("initial",-2,-2,1,1));
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "saved-capability-feedback-prescribed-whole-history-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            CALLS.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed whole-history finite lab,not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            CALLS.incrementAndGet();return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed whole-history primal lab boundary",true,0,false,false,0,0,0);
        }
    };
    private static CausalRockComponentCompiler.Manifest manifest(long work) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),work);
    }
    private static CausalJointCapabilityCompiler.Declaration declaration() {
        var p=ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE);
        return new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER,
                ActivationProfile.resolved(p.scope(),"legacy/V4-natural/\u5ca9\u5c42/saved-hydraulic-feedback",p.layers()));
    }
    private static CausalJointCapabilityExpansion.Limits limits(int retries) {
        return new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),
                new PlanningWorkGraph.Limits(20,20)),retries);
    }
    private static CausalRockManifestArchive.Inputs inputs(long work,int retries) {
        return CausalRockManifestArchive.Inputs.jointCapabilityFeedback(manifest(work),declaration(),limits(retries));
    }
    private static CausalRockManifestArchive.Inputs reload(CausalRockManifestArchive.Inputs i) {
        return CausalRockManifestArchive.read(CausalRockManifestArchive.write(i));
    }
    public static void main(String[] args) throws Exception {
        if(args.length==2){crossJvm(args[0],Path.of(args[1]));return;}
        var i=inputs(WORK,16);int calls=CALLS.get();var bytes=CausalRockManifestArchive.write(i);var decoded=CausalRockManifestArchive.read(bytes);
        var goldens=Map.of(0,"045bba379574982a54b9dab374421310a079ecff417907266388baf12305528c",
                1,"d151cb292f9f3f87ae04a91eb614fdc81269f81e30ae8205e8ec844a8c8cb5e8",
                16,"adc0be54468b27e86e01339af47297d8a10472649160742edb22313b60713be9");
        for(var golden:goldens.entrySet())check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                CausalRockManifestArchive.write(inputs(WORK,golden.getKey())))).equals(golden.getValue()),"pre-FORMAT11 FORMAT10 bytes unchanged");
        check(ByteBuffer.wrap(bytes).getInt(4)==10&&decoded.hydraulicFeedback().equals(i.hydraulicFeedback()),"explicit FORMAT10 and retry policy round-trip");
        check(decoded.capabilitySelection().equals(i.capabilitySelection())&&decoded.jointSupport().equals(i.jointSupport())
                &&decoded.conservativeWater().equals(i.conservativeWater())&&decoded.stratigraphyLimits().equals(i.stratigraphyLimits())
                &&decoded.spatialStratigraphyLimits().equals(i.spatialStratigraphyLimits())&&decoded.evolution().equals(i.evolution()),"entire actual selection,three-epoch history and stage limits survive");
        check(CALLS.get()==calls&&Arrays.equals(bytes,CausalRockManifestArchive.write(decoded)),"canonical inert codec makes no exterior calls");
        var r=decoded.compileCapabilityFeedback(INITIAL,LAB);var p=r.requireComplete();var expected=snapshot(r);
        check(p.attempts().size()==3&&p.supportTiles().size()==4&&p.joint().counts().executedNodes()==9,"saved policy executes actual 1->3->4-square nine-provider retries");
        check(expected.equals(snapshot(CausalJointCapabilityExpansion.compile(manifest(WORK),INITIAL,LAB,declaration(),limits(16)))),"saved dispatch equals direct selected compiler,including partial sources");
        var dir=Files.createTempDirectory(Path.of("build"),"capability-feedback-archive-");var file=dir.resolve("manifest.gcrm");Files.write(file,bytes);
        check(expected.equals(snapshot(CausalRockManifestArchive.read(Files.readAllBytes(file)).compileCapabilityFeedback(INITIAL,LAB))),"actual disk rebuild,not cached program");
        var direct=decoded.compileCapabilityFeedback(p.supportTiles(),LAB).requireComplete();
        check(direct.attempts().size()==1&&direct.fingerprint().equals(p.fingerprint())&&direct.joint().surface().columns().equals(p.joint().surface().columns()),"live support request is not a persisted observation window");
        var reversed=new ArrayList<>(p.supportTiles());Collections.reverse(reversed);
        check(decoded.compileCapabilityFeedback(reversed,LAB).requireComplete().fingerprint().equals(p.fingerprint()),"live tiling order does not replace saved history/physical identity");
        for(int retries:new int[]{0,1}) {
            var out=reload(inputs(WORK,retries)).compileCapabilityFeedback(INITIAL,LAB);
            check(out.program().isEmpty()&&out.reason().equals("HYDRAULIC_EXPANSION_LIMIT")&&out.attempts().size()==retries+1,"saved zero/one retry cap is enforced,not current defaults");
        }
        for(long cap:new long[]{1,2,p.workConsumed()-1,p.workConsumed()}) {
            var out=reload(inputs(cap,16)).compileCapabilityFeedback(INITIAL,LAB);
            check(out.workConsumed()<=cap&&out.program().isPresent()==(cap==p.workConsumed()),"saved exact/one-short entire retry allowance");
        }
        noDowngrade(decoded);oldRoutes();invalidSelection(i);activationAndCaps();unknownExterior(decoded);malformed(bytes);cancellation(decoded,p);
        cost(decoded,p.supportTiles());
        System.out.println("CAUSAL_JOINT_CAPABILITY_FEEDBACK_ARCHIVE_OK checks="+checks+" format10=true saved_retry_selection=true actual_nine_provider_attempts=true"
                +" actual_three_epoch_history=true actual_partial_source_queries=true canonical=true old_routes_independent=true natural_closure=false native=false world_reopen=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void noDowngrade(CausalRockManifestArchive.Inputs i) {
        int calls=CALLS.get();rejects(IllegalStateException.class,()->i.compileCapabilities(INITIAL,LAB));
        rejects(IllegalStateException.class,()->i.compileJoint(INITIAL,LAB));rejects(IllegalStateException.class,i::recompileGeology);
        rejects(IllegalStateException.class,()->i.prepare(new StagedMetrePatch.Bounds(-48,-48,32,32),LAB));
        check(CALLS.get()==calls,"FORMAT10 cannot downgrade through single-shot,fixed-joint,rectangular or bare-geology routes");
    }
    private static void oldRoutes() {
        var m=manifest(WORK);var l=limits(16).perAttempt();var s=l.scientific();
        var surface=new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,declaration().activation());
        var old=List.of(CausalRockManifestArchive.Inputs.from(m),CausalRockManifestArchive.Inputs.surfaceStratified(m,s.nodal()),
                CausalRockManifestArchive.Inputs.spatialStratified(m,s.nodal(),s.spatial()),CausalRockManifestArchive.Inputs.spatialStock(m,s.nodal(),s.spatial()),
                CausalRockManifestArchive.Inputs.primalSpatialStock(m,s.nodal(),s.spatial()),CausalRockManifestArchive.Inputs.primalConservativeWater(m,s.nodal(),s.spatial(),s.water()),
                CausalRockManifestArchive.Inputs.jointGeological(m,s),CausalRockManifestArchive.Inputs.jointCapabilities(m,declaration(),l),
                CausalRockManifestArchive.Inputs.jointCapabilities(m,surface,l));
        int format=2;
        for(var i:old) {
            var bytes=CausalRockManifestArchive.write(i);var decoded=CausalRockManifestArchive.read(bytes);int calls=CALLS.get();
            check(ByteBuffer.wrap(bytes).getInt(4)==Math.min(9,format++)&&decoded.hydraulicFeedback().isEmpty()&&decoded.intactRock().isEmpty(),"FORMAT2-9 never acquires retry or intact-source selection");
            rejects(IllegalStateException.class,()->decoded.compileCapabilityFeedback(INITIAL,LAB));check(CALLS.get()==calls,"old saved executor cannot promote before source work");
        }
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.Inputs.jointCapabilityFeedback(m,surface,limits(16)));
    }
    private static void invalidSelection(CausalRockManifestArchive.Inputs wet) {
        rejects(IllegalArgumentException.class,()->new CausalRockManifestArchive.HydraulicFeedbackSelection(-1));
        var surface=new CausalJointCapabilityCompiler.Declaration(CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,declaration().activation());
        var s=CausalRockManifestArchive.Inputs.jointCapabilities(manifest(WORK),surface,limits(16).perAttempt());
        rejects(IllegalArgumentException.class,()->withFeedback(s,s.capabilitySelection()));
        rejects(IllegalArgumentException.class,()->withFeedback(wet,Optional.empty()));
    }
    private static CausalRockManifestArchive.Inputs withFeedback(CausalRockManifestArchive.Inputs i,Optional<CausalRockManifestArchive.CapabilitySelection> selection) {
        return new CausalRockManifestArchive.Inputs(i.geology(),i.epoch(),i.approvalEpoch(),i.minimumSourcedY(),i.forcing(),i.evolution(),i.parentLimits(),i.maximumSegments(),
                i.particleLimits(),i.finalWater(),i.maximumCombinedWork(),i.stratigraphyLimits(),i.spatialStratigraphyLimits(),i.stockTrace(),i.surfaceRouting(),i.conservativeWater(),
                i.jointSupport(),selection,Optional.of(new CausalRockManifestArchive.HydraulicFeedbackSelection(16)));
    }
    private static void activationAndCaps() {
        var l=limits(16);var a=declaration().activation();var states=new EnumMap<>(a.layers());states.put(PlanningLayer.L4,LayerAvailability.UNKNOWN);
        var d=new CausalJointCapabilityCompiler.Declaration(declaration().products(),ActivationProfile.resolved(a.scope(),"saved-unknown-history",states));
        var i=reload(CausalRockManifestArchive.Inputs.jointCapabilityFeedback(manifest(WORK),d,l));int calls=CALLS.get();
        var out=i.compileCapabilityFeedback(INITIAL,LAB);
        check(out.program().isEmpty()&&out.attempts().size()==1&&out.attempts().getFirst().counts().executedNodes()==0&&CALLS.get()==calls,"saved UNKNOWN required history cannot be filled by current defaults");
        var global=new CausalJointCapabilityCompiler.Declaration(declaration().products(),ActivationProfile.forScope(WorldScope.GLOBAL));
        var full=reload(CausalRockManifestArchive.Inputs.jointCapabilityFeedback(manifest(WORK),global,l)).compileCapabilityFeedback(INITIAL,LAB);
        check(full.program().isEmpty()&&full.reason().contains("world-frame")&&full.reason().contains("macro-coordination")&&CALLS.get()==calls,"saved GLOBAL intent cannot fall back to regional");
        var graph=new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(l.perAttempt().scientific(),new PlanningWorkGraph.Limits(8,8)),16);
        var capped=reload(CausalRockManifestArchive.Inputs.jointCapabilityFeedback(manifest(WORK),declaration(),graph)).compileCapabilityFeedback(INITIAL,LAB);
        check(capped.program().isEmpty()&&capped.attempts().getFirst().counts().executedNodes()==0&&CALLS.get()==calls,"saved graph admission cap applied before source calls");
        var s=l.perAttempt().scientific();var w=s.water();
        var tinyWater=new CausalConservativeWaterCompiler.Limits(w.sediment(),new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,1),w.topology(),w.storage(),w.allocation());
        var narrow=bounded(l,s.support(),tinyWater);
        var failed=reload(CausalRockManifestArchive.Inputs.jointCapabilityFeedback(manifest(WORK),declaration(),narrow)).compileCapabilityFeedback(INITIAL,LAB);
        check(failed.program().isEmpty()&&failed.reason().equals("DOMAIN_WORK_EXHAUSTED")&&failed.attempts().size()==1,"saved stage cap cannot trigger a fresh-budget retry");
        var tiles=bounded(l,new NaturalJointGeologicalSupport.Limits(1,1000,4000,10000,WORK),w);
        var support=reload(CausalRockManifestArchive.Inputs.jointCapabilityFeedback(manifest(WORK),declaration(),tiles)).compileCapabilityFeedback(INITIAL,LAB);
        check(support.program().isEmpty()&&support.reason().equals("TILE_LIMIT")&&support.attempts().size()==1,"saved expansion-support cap is not replaced by defaults");
    }
    private static CausalJointCapabilityExpansion.Limits bounded(CausalJointCapabilityExpansion.Limits l,NaturalJointGeologicalSupport.Limits support,CausalConservativeWaterCompiler.Limits water) {
        var s=l.perAttempt().scientific();
        return new CausalJointCapabilityExpansion.Limits(new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(support,s.maximumExpansions(),
                s.nodal(),s.spatial(),water),l.perAttempt().graph()),l.maximumHydraulicExpansions());
    }
    private static void unknownExterior(CausalRockManifestArchive.Inputs i) {
        var unknown=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "saved-feedback-no-live-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"No saved or live geological exterior proof");}
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                    NaturalSparseParentPlan.BoundaryKind.UNKNOWN,q.fingerprint(),"No primal proof",false,0,false,false,0,0,0);}
        };
        var out=i.compileCapabilityFeedback(INITIAL,unknown);
        check(out.program().isEmpty()&&out.reason().equals("SUPPORT_BOUNDARY_UNKNOWN")&&out.attempts().size()==1,"archive cannot manufacture exterior proof or blind hydraulic expansion");
    }
    private static void malformed(byte[] bytes) {
        for(int n=0;n<bytes.length;n++){var b=Arrays.copyOf(bytes,n);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(b));}
        var b=ByteBuffer.wrap(bytes);int at=8;
        for(int n=0;n<3+2*PlanningLayer.values().length;n++) {
            int field=at;var bad=bytes.clone();ByteBuffer.wrap(bad).putInt(field,-1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));
            var text=bytes.clone();text[field+4]=(byte)0xc0;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(text));
            if(n!=2){var unknown=bytes.clone();unknown[field+4]='?';rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(unknown));}
            at+=4+b.getInt(at);
        }
        for(int width:new int[]{4,8,4,4,4,4,4,8}) {
            var bad=bytes.clone();if(width==4)ByteBuffer.wrap(bad).putInt(at,-1);else ByteBuffer.wrap(bad).putLong(at,-1);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));at+=width;
        }
        int retryAt=at;var negative=bytes.clone();ByteBuffer.wrap(negative).putInt(at,-1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(negative));
        for(int retry:new int[]{0,1}) {
            var changed=bytes.clone();ByteBuffer.wrap(changed).putInt(retryAt,retry);var decoded=CausalRockManifestArchive.read(changed);
            check(decoded.hydraulicFeedback().orElseThrow().maximumExpansions()==retry,"valid changed positive/zero retry cap is retained as declared input");
            var out=decoded.compileCapabilityFeedback(INITIAL,LAB);check(out.program().isEmpty()&&out.attempts().size()==retry+1,"mutated valid cap actually bounds compilation");
        }
        at+=4;int modules=b.getInt(at);var count=bytes.clone();ByteBuffer.wrap(count).putInt(at,-1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(count));at+=4;
        for(int n=0;n<modules;n++){var bad=bytes.clone();bad[at+4]^=1;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));at+=4+b.getInt(at);}
        for(int format:new int[]{-1,0,1,2,3,4,5,6,7,8,9,11}) {
            var bad=bytes.clone();ByteBuffer.wrap(bad).putInt(4,format);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));
        }
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(Arrays.copyOf(bytes,bytes.length+1)));
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES+1]));
    }
    private static void cancellation(CausalRockManifestArchive.Inputs i,CausalJointCapabilityExpansion.Program p) throws Exception {
        var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->i.compileCapabilityFeedback(INITIAL,LAB).requireComplete());
        for(int cutoff:new int[]{1,count.get()/2,count.get()-10}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->i.compileCapabilityFeedback(INITIAL,LAB)));
        }
        check(p.fingerprint().equals(i.compileCapabilityFeedback(INITIAL,LAB).requireComplete().fingerprint()),"restored invocation retries cleanly after cancellation");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(()->i.compileCapabilityFeedback(INITIAL,LAB).requireComplete().fingerprint(),
                    ()->i.compileCapabilityFeedback(INITIAL,LAB).requireComplete().fingerprint())))check(p.fingerprint().equals(f.get()),"concurrent saved invocations share no mutable staging");
        }
    }
    private static String snapshot(CausalJointCapabilityExpansion.Outcome r) {
        var text=new StringBuilder("saved-feedback-results-v1/no-authority\n");text.append(r.reason()).append('\n').append(r.workConsumed()).append('\n').append(r.attempts()).append('\n');
        if(r.program().isEmpty())return text.toString();var p=r.requireComplete();var j=p.joint();var w=j.requireWater();
        check(!p.publicationAuthorized()&&!p.naturalPhysicalClosureProved(),"saved retries confer no native/natural authority");
        text.append(p.fingerprint()).append('\n').append(p.recipe().fingerprint().hex()).append('\n').append(p.supportTiles()).append('\n')
                .append(p.admissionWork()).append('/').append(p.mappingWork()).append('/').append(p.snapshotWork()).append('\n')
                .append(j.historyFingerprint()).append('\n').append(j.reconstructionFingerprint()).append('\n').append(j.stageWork()).append('\n')
                .append(j.surface().columns()).append('\n').append(w.domain().nodes()).append('\n').append(w.forest().basins()).append('\n')
                .append(w.allocation().pools()).append('\n').append(w.allocation().retainedOwners()).append('\n').append(w.allocation().retainedM3()).append('\n');
        var footprint=j.surface().prepareFootprint(-33,-33,-32,-32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),
                CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
        var slabs=List.of(new Slab(1568,1574),new Slab(1574,1584));var observed=footprint.measureSlabsSharedMoments(slabs,2,WORK).requireComplete();
        check(observed.stream().anyMatch(s->s.sediment().sources().solidM3().upper()>0),"actual partially occupied source slabs after restored whole history");
        text.append(observed).append('\n').append(w.bindFootprint(footprint,new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)).requireComplete()
                .measureSedimentSourcesSharedMoments(slabs,2,WORK).requireComplete()).append('\n');
        return text.toString();
    }
    private static void crossJvm(String mode,Path base) throws Exception {
        var pid=Path.of(base+".pid");var qa=Path.of(base+".qa.txt");var text=new StringBuilder();
        if(mode.equals("write")){Files.createDirectories(base.getParent());Files.writeString(pid,Long.toString(ProcessHandle.current().pid()),StandardCharsets.UTF_8);}
        else if(mode.equals("read"))check(Long.parseLong(Files.readString(pid))!=ProcessHandle.current().pid(),"distinct writer/reader JVMs");
        else throw new IllegalArgumentException("write/read required");
        for(int retries:new int[]{0,1,16}) {
            var file=Path.of(base+".retry-"+retries);if(mode.equals("write"))Files.write(file,CausalRockManifestArchive.write(inputs(WORK,retries)));
            int calls=CALLS.get();var decoded=CausalRockManifestArchive.read(Files.readAllBytes(file));
            check(CALLS.get()==calls&&decoded.hydraulicFeedback().orElseThrow().maximumExpansions()==retries,"inert decode restores exact policy");
            check(decoded.capabilitySelection().orElseThrow().declaration().equals(declaration()),"saved nondefault Unicode profile and all layer states survive");
            var out=decoded.compileCapabilityFeedback(INITIAL,LAB);check(out.program().isPresent()==(retries==16)&&out.attempts().size()==Math.min(3,retries+1),"saved cap controls real attempts after process restart");
            text.append(snapshot(out));
        }
        if(mode.equals("write"))Files.writeString(qa,text,StandardCharsets.UTF_8);
        else check(Files.readString(qa,StandardCharsets.UTF_8).equals(text.toString()),"separate JVMs rebuild real attempts,physical programs and partial-source/phase records exactly");
        System.out.println("CAUSAL_JOINT_CAPABILITY_FEEDBACK_CROSS_JVM_OK mode="+mode+" checks="+checks+" format10=true saved_caps=0,1,16 actual_history=true actual_partial_sources=true natural_closure=false native=false world_reopen=false publication=false");
    }
    private static void cost(CausalRockManifestArchive.Inputs i,List<NaturalJointGeologicalSupport.Tile> finalSupport) {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        for(boolean retry:new boolean[]{false,true}) {
            long[] ns=new long[8],bytes=new long[8];
            for(int n=-4;n<8;n++) {
                long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=i.compileCapabilityFeedback(retry?INITIAL:finalSupport,LAB).requireComplete();consumed=p.fingerprint();
                long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;if(n>=0){ns[n]=elapsed;bytes[n]=allocated;}
            }
            System.out.println("CAPABILITY_FEEDBACK_ARCHIVE_REBUILD_COST retry="+retry+" ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                    +" warmups=4 samples=8 small_prescribed_lab=true saved_inputs_predecoded=true geology_compile=true footprints_native_client=false retained_heap=UNMEASURED speedup=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
        }
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();throw new AssertionError("Expected "+type);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}}
}
