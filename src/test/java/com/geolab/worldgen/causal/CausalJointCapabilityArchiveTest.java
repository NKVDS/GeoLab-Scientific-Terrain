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

/** Saved selection rebuilds real stages; no serialized callbacks or world authority. */
public final class CausalJointCapabilityArchiveTest {
    private static final long WORK=8_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final AtomicInteger CALLS=new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> TILES=List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2));
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "capability-archive-finite-prescribed-laboratory-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            CALLS.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed whole-history lab, not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            CALLS.incrementAndGet();return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed primal lab boundary",true,0,false,false,0,0,0);
        }
    };
    private static CausalRockComponentCompiler.Manifest manifest(long cap) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),
                m.parentLimits(),m.maximumSegments(),m.particleLimits(),m.finalWater(),cap);
    }
    private static CausalJointCapabilityCompiler.Declaration declaration(boolean water) {
        var base=ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE);var states=new EnumMap<>(base.layers());
        if(!water){states.put(PlanningLayer.L2,LayerAvailability.UNAVAILABLE);states.put(PlanningLayer.L3,LayerAvailability.UNKNOWN);}
        return new CausalJointCapabilityCompiler.Declaration(water?CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER:
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,
                ActivationProfile.resolved(base.scope(),"legacy/V4-natural/\u5ca9\u5c42/"+(water?"water":"surface"),states));
    }
    private static CausalJointCapabilityCompiler.Limits limits(long hydraulicWork) {
        return new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,hydraulicWork),new SparseExactHydraulicTopology.Limits(4000,hydraulicWork),
                        new SparseExactBasinStorage.Limits(4000,10000,hydraulicWork),new SparseConservativeBasinWater.Limits(4000,4000,16,hydraulicWork))),
                new PlanningWorkGraph.Limits(20,20));
    }
    private static CausalRockManifestArchive.Inputs inputs(boolean water,long cap,CausalJointCapabilityCompiler.Limits l) {
        return CausalRockManifestArchive.Inputs.jointCapabilities(manifest(cap),declaration(water),l);
    }
    private static CausalRockManifestArchive.Inputs reload(CausalRockManifestArchive.Inputs i) {
        return CausalRockManifestArchive.read(CausalRockManifestArchive.write(i));
    }
    public static void main(String[] args) throws Exception {
        if(args.length==2){crossJvm(args[0],Path.of(args[1]));return;}
        var l=limits(WORK);
        for(boolean water:new boolean[]{false,true}) {
            var i=inputs(water,WORK,l);int calls=CALLS.get();var encoded=CausalRockManifestArchive.write(i);var decoded=CausalRockManifestArchive.read(encoded);
            check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encoded)).equals(water?
                    "aeba2a5d7e8f031e5dcd295d70562f3dc2794e7e08d48a219a93449e8cfcb8d8":
                    "2faea4e635bffb1b077693ae40336ec717e11b3ac1c641c207068c242edc101b"),"pre-FORMAT10 FORMAT9 product bytes remain exact");
            check(CALLS.get()==calls,"encode/decode invokes neither exterior witness nor scientific execution");
            check(ByteBuffer.wrap(encoded).getInt(4)==9&&decoded.capabilitySelection().equals(i.capabilitySelection()),"explicit FORMAT9 product,profile,ternary layers and graph/roof limits survive");
            check(Arrays.equals(encoded,CausalRockManifestArchive.write(decoded)),"canonical FORMAT9 encoding");
            check(decoded.stratigraphyLimits().equals(i.stratigraphyLimits())&&decoded.spatialStratigraphyLimits().equals(i.spatialStratigraphyLimits())
                    &&decoded.jointSupport().equals(i.jointSupport())&&decoded.conservativeWater().equals(i.conservativeWater()),"all actually selected stage limits survive");
            var p=decoded.compileCapabilities(TILES,LAB).requireComplete();var expected=snapshot(p);
            check(expected.equals(snapshot(CausalJointCapabilityCompiler.compile(manifest(WORK),TILES,LAB,declaration(water),l).requireComplete())),
                    "restored dispatch matches direct selected scientific chain including actual partial-source queries");
            check(p.counts().executedNodes()==(water?9:5)&&p.finiteWater().isPresent()==water,"saved product selects actual providers,not latest defaults");
            var split=List.of(new NaturalJointGeologicalSupport.Tile("left",-3,-3,1,2),new NaturalJointGeologicalSupport.Tile("right",-2,-3,1,2));
            var partitioned=decoded.compileCapabilities(split,LAB).requireComplete();
            check(p.fingerprint().equals(partitioned.fingerprint())&&p.surface().columns().equals(partitioned.surface().columns()),"live administrative partition does not replace physical history or identity");
            if(!water) {
                var smaller=decoded.compileCapabilities(List.of(new NaturalJointGeologicalSupport.Tile("small",-3,-3,1,1)),LAB).requireComplete();
                check(smaller.surface().columns().size()<p.surface().columns().size(),"support request remains live,not a persisted observation window or cached program");
            }
            check(decoded.evolution().epochs().size()==3&&decoded.evolution().equals(i.evolution()),"entire three-epoch historical forcing remains selected");
            var dir=Files.createTempDirectory(Path.of("build"),"capability-archive-");var file=dir.resolve("manifest.gcrm");Files.write(file,encoded);
            check(expected.equals(snapshot(CausalRockManifestArchive.read(Files.readAllBytes(file)).compileCapabilities(TILES,LAB).requireComplete())),"actual file rebuild");
            for(long cap:new long[]{p.workConsumed()-1,p.workConsumed()}) {
                var out=reload(inputs(water,cap,l)).compileCapabilities(TILES,LAB);
                check(out.workConsumed()<=cap&&out.program().isPresent()==(cap==p.workConsumed()),"saved exact/one-short total allowance");
            }
            int before=CALLS.get();
            rejects(IllegalStateException.class,()->decoded.compileJoint(TILES,LAB));
            rejects(IllegalStateException.class,()->decoded.prepare(new StagedMetrePatch.Bounds(-48,-48,32,32),LAB));
            rejects(IllegalStateException.class,decoded::recompileGeology);
            check(CALLS.get()==before,"new route cannot downgrade through fixed-joint,rectangular or bare-manifest entry");
            malformed(encoded);
            cancelAndRetry(decoded,p);
        }
        var surface=inputs(false,WORK,l);var wet=inputs(true,WORK,l);
        check(surface.conservativeWater().isEmpty(),"surface archive stores no inactive hydraulic limits");
        check(Arrays.equals(CausalRockManifestArchive.write(surface),CausalRockManifestArchive.write(inputs(false,WORK,limits(1)))),"inactive hydraulic limits do not alter serialized surface bytes");
        check(reload(inputs(true,WORK,limits(1))).compileCapabilities(TILES,LAB).reason().equals("DOMAIN_WORK_EXHAUSTED"),"saved selected hydraulic cap actually executes");
        oldRoutes(l);invalidSelections(surface,wet,l);activation(l);unknownExterior(wet);stageCaps(l);cost();
        System.out.println("CAUSAL_JOINT_CAPABILITY_ARCHIVE_OK checks="+checks+" format9=true surface_and_finite_water=true actual_saved_activation=true actual_three_epoch_history=true"
                +" actual_partial_source_queries=true canonical=true old_routes_independent=true inactive_hydraulics_not_saved=true natural_closure=false native=false world_dispatch=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void crossJvm(String mode,Path path) throws Exception {
        var qa=Path.of(path+".qa.txt");var pid=Path.of(path+".pid");var text=new StringBuilder();
        if(mode.equals("write")){Files.createDirectories(path.getParent());Files.writeString(pid,Long.toString(ProcessHandle.current().pid()),StandardCharsets.UTF_8);}
        else if(mode.equals("read"))check(Long.parseLong(Files.readString(pid))!=ProcessHandle.current().pid(),"separate writer and reader JVMs");
        else throw new IllegalArgumentException("write or read required");
        for(boolean water:new boolean[]{false,true}) {
            var file=Path.of(path+(water?".water":".surface"));
            if(mode.equals("write"))Files.write(file,CausalRockManifestArchive.write(inputs(water,WORK,limits(WORK))));
            int calls=CALLS.get();var restored=CausalRockManifestArchive.read(Files.readAllBytes(file));
            check(CALLS.get()==calls,"cross-JVM decode is inert");
            check(restored.capabilitySelection().orElseThrow().declaration().equals(declaration(water)),"saved nondefault profile and ternary layer states preserved");
            text.append(snapshot(restored.compileCapabilities(TILES,LAB).requireComplete()));
        }
        if(mode.equals("write"))Files.writeString(qa,text,StandardCharsets.UTF_8);
        else check(Files.readString(qa,StandardCharsets.UTF_8).equals(text.toString()),"separate JVM rebuilds all source/phase/pool/graph receipts exactly");
        System.out.println("CAUSAL_JOINT_CAPABILITY_CROSS_JVM_OK mode="+mode+" checks="+checks+" format9=true both_products=true saved_ternary_layers=true actual_partial_sources=true natural_closure=false native=false world_reopen=false publication=false");
    }
    private static String snapshot(CausalJointCapabilityCompiler.Program p) {
        check(p.recipe().algorithmVersion().equals(CausalJointCapabilityCompiler.MODEL)&&!p.publicationAuthorized()&&!p.naturalPhysicalClosureProved(),"new selected identity never grants natural/native publication");
        var text=new StringBuilder("capability-archive-results-v1/no-authority\n");
        text.append(p.fingerprint()).append('\n').append(p.recipe().fingerprint().hex()).append('\n').append(p.historyFingerprint()).append('\n')
                .append(p.reconstructionFingerprint()).append('\n').append(p.stageWork()).append('\n').append(p.counts()).append('\n').append(p.trace()).append('\n')
                .append(p.surface().columns()).append('\n').append(p.surface().solidStockM3()).append('\n').append(p.surface().massStockKg()).append('\n');
        var footprint=p.surface().prepareFootprint(-33,-33,-32,-32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),
                CausalSpatialJointColumnQueryTest.POLICY).requireComplete();
        var slabs=List.of(new Slab(1568,1574),new Slab(1574,1584));var observed=footprint.measureSlabsSharedMoments(slabs,2,WORK).requireComplete();
        check(observed.stream().anyMatch(s->s.sediment().sources().solidM3().upper()>0),"actual positive partial sediment-source observation after restart");
        text.append(observed).append('\n');
        if(p.finiteWater().isPresent()) {
            var w=p.requireWater();text.append(w.fingerprint()).append('\n').append(w.domain().nodes()).append('\n').append(w.forest().basins()).append('\n')
                    .append(w.allocation().pools()).append('\n').append(w.allocation().retainedOwners()).append('\n').append(w.allocation().retainedM3()).append('\n');
            var bound=w.bindFootprint(footprint,new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK)).requireComplete();
            text.append(bound.measureSedimentSourcesSharedMoments(slabs,2,WORK).requireComplete()).append('\n');
        } else rejects(IllegalStateException.class,p::requireWater);
        return text.toString();
    }
    private static void oldRoutes(CausalJointCapabilityCompiler.Limits l) {
        var m=manifest(WORK);var s=l.scientific();var old=List.of(CausalRockManifestArchive.Inputs.from(m),
                CausalRockManifestArchive.Inputs.surfaceStratified(m,s.nodal()),CausalRockManifestArchive.Inputs.spatialStratified(m,s.nodal(),s.spatial()),
                CausalRockManifestArchive.Inputs.spatialStock(m,s.nodal(),s.spatial()),CausalRockManifestArchive.Inputs.primalSpatialStock(m,s.nodal(),s.spatial()),
                CausalRockManifestArchive.Inputs.primalConservativeWater(m,s.nodal(),s.spatial(),s.water()),CausalRockManifestArchive.Inputs.jointGeological(m,s));
        int format=2;
        for(var i:old) {
            var bytes=CausalRockManifestArchive.write(i);var decoded=CausalRockManifestArchive.read(bytes);int calls=CALLS.get();
            check(ByteBuffer.wrap(bytes).getInt(4)==format++&&decoded.capabilitySelection().isEmpty(),"old format never gains new selector");
            rejects(IllegalStateException.class,()->decoded.compileCapabilities(TILES,LAB));
            check(CALLS.get()==calls,"old route cannot silently promote before exterior execution");
            var changed=bytes.clone();ByteBuffer.wrap(changed).putInt(4,9);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(changed));
        }
    }
    private static CausalRockManifestArchive.Inputs copy(CausalRockManifestArchive.Inputs i,Optional<CausalRockManifestArchive.CapabilitySelection> selection,
                                                        Optional<CausalConservativeWaterCompiler.Limits> water,Optional<CausalRockManifestArchive.JointSupport> joint) {
        return new CausalRockManifestArchive.Inputs(i.geology(),i.epoch(),i.approvalEpoch(),i.minimumSourcedY(),i.forcing(),i.evolution(),i.parentLimits(),i.maximumSegments(),
                i.particleLimits(),i.finalWater(),i.maximumCombinedWork(),i.stratigraphyLimits(),i.spatialStratigraphyLimits(),i.stockTrace(),i.surfaceRouting(),water,joint,selection);
    }
    private static void invalidSelections(CausalRockManifestArchive.Inputs surface,CausalRockManifestArchive.Inputs wet,CausalJointCapabilityCompiler.Limits l) {
        rejects(IllegalArgumentException.class,()->copy(surface,surface.capabilitySelection(),wet.conservativeWater(),surface.jointSupport()));
        rejects(IllegalArgumentException.class,()->copy(wet,wet.capabilitySelection(),Optional.empty(),wet.jointSupport()));
        rejects(IllegalArgumentException.class,()->copy(surface,surface.capabilitySelection(),Optional.empty(),Optional.empty()));
        var selected=wet.capabilitySelection().orElseThrow();
        rejects(IllegalArgumentException.class,()->copy(wet,Optional.of(new CausalRockManifestArchive.CapabilitySelection(selected.declaration(),selected.graph(),CausalSedimentStockProjectionTest.limits(1))),wet.conservativeWater(),wet.jointSupport()));
        var m=manifest(WORK);var legacy=new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),Optional.of(new SparseFinalHydrology.Limits(1000,4000,WORK,96,1e-10,1800)),WORK);
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.Inputs.jointCapabilities(legacy,declaration(true),l));
        var noLegacy=CausalRockManifestArchive.Inputs.jointCapabilities(legacy,declaration(false),l);
        check(Arrays.equals(CausalRockManifestArchive.write(noLegacy),CausalRockManifestArchive.write(surface)),"unselected legacy final water is absent,not a hidden model input");
    }
    private static void activation(CausalJointCapabilityCompiler.Limits l) {
        var base=declaration(true);var states=new EnumMap<>(base.activation().layers());states.put(PlanningLayer.L4,LayerAvailability.UNKNOWN);
        var unavailable=new CausalJointCapabilityCompiler.Declaration(base.products(),ActivationProfile.resolved(base.activation().scope(),"unknown-history",states));
        var i=reload(CausalRockManifestArchive.Inputs.jointCapabilities(manifest(WORK),unavailable,l));int calls=CALLS.get();
        var out=i.compileCapabilities(TILES,LAB);check(out.program().isEmpty()&&out.counts().executedNodes()==0&&CALLS.get()==calls,"saved UNKNOWN required history layer cannot use current defaults");
        var small=reload(inputs(true,WORK,new CausalJointCapabilityCompiler.Limits(l.scientific(),new PlanningWorkGraph.Limits(8,8))));
        check(small.compileCapabilities(TILES,LAB).program().isEmpty()&&CALLS.get()==calls,"saved graph budget refuses before exterior");
        var global=new CausalJointCapabilityCompiler.Declaration(base.products(),ActivationProfile.forScope(WorldScope.GLOBAL));
        var full=reload(CausalRockManifestArchive.Inputs.jointCapabilities(manifest(WORK),global,l)).compileCapabilities(TILES,LAB);
        check(full.program().isEmpty()&&full.reason().contains("world-frame")&&full.reason().contains("macro-coordination")&&CALLS.get()==calls,"GLOBAL intent persists but missing L6/L7 never downgrades to regional");
    }
    private static void unknownExterior(CausalRockManifestArchive.Inputs i) {
        var absent=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "capability-archive-no-natural-exterior";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"Not archived");}
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){return new NaturalSparseParentPlan.BoundaryWitness(
                    NaturalSparseParentPlan.BoundaryKind.UNKNOWN,q.fingerprint(),"Not archived",false,0,false,false,0,0,0);}
        };
        var out=reload(i).compileCapabilities(TILES,absent);check(out.program().isEmpty()&&out.reason().equals("SUPPORT_BOUNDARY_UNKNOWN"),"archive cannot manufacture live exterior proof");
    }
    private static void stageCaps(CausalJointCapabilityCompiler.Limits l) {
        var s=l.scientific();var w=s.water();
        var roof=new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(1),w.domain(),w.topology(),w.storage(),w.allocation());
        var capped=new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(s.support(),s.maximumExpansions(),s.nodal(),s.spatial(),roof),l.graph());
        for(boolean water:new boolean[]{false,true}) {
            var out=reload(inputs(water,WORK,capped)).compileCapabilities(TILES,LAB);
            check(out.program().isEmpty()&&out.reason().equals("SEDIMENT_WORK_EXHAUSTED"),"saved active roof cap applies even without hydraulics");
        }
    }
    private static void cancelAndRetry(CausalRockManifestArchive.Inputs i,CausalJointCapabilityCompiler.Program expected) throws Exception {
        var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->i.compileCapabilities(TILES,LAB));
        for(int cutoff:new int[]{1,count.get()/2,count.get()-10}) {
            var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>cutoff,()->i.compileCapabilities(TILES,LAB)));
        }
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,()->CausalRockManifestArchive.read(CausalRockManifestArchive.write(i))));
        check(expected.fingerprint().equals(i.compileCapabilities(TILES,LAB).requireComplete().fingerprint()),"fresh restored retry after cancellation");
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var result:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(()->i.compileCapabilities(TILES,LAB).requireComplete().fingerprint(),
                    ()->i.compileCapabilities(TILES,LAB).requireComplete().fingerprint())))check(expected.fingerprint().equals(result.get()),"concurrent saved dispatch has no shared scratch");
        }
    }
    private static void malformed(byte[] bytes) {
        for(int length=0;length<bytes.length;length++){var truncated=Arrays.copyOf(bytes,length);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(truncated));}
        var b=ByteBuffer.wrap(bytes);int at=8;var fields=new ArrayList<Integer>();
        for(int n=0;n<3+2*PlanningLayer.values().length;n++){fields.add(at);at+=4+b.getInt(at);}
        for(int field:fields) {
            var bad=bytes.clone();ByteBuffer.wrap(bad).putInt(field,-1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));
            var text=bytes.clone();text[field+4]=(byte)0xc0;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(text));
            if(field!=fields.get(2)) {
                var unknown=bytes.clone();unknown[field+4]='?';rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(unknown));
            }
        }
        var alias=bytes.clone();int scope=fields.get(1);
        byte[] uppercase="REGIONAL_ALPINE".getBytes(StandardCharsets.UTF_8);System.arraycopy(uppercase,0,alias,scope+4,uppercase.length);
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(alias));
        int profile=fields.get(2),last=profile+3+b.getInt(profile);var renamed=bytes.clone();renamed[last]^=1;
        check(!CausalRockManifestArchive.read(renamed).capabilitySelection().orElseThrow().declaration().activation().declaredProfile()
                .equals(CausalRockManifestArchive.read(bytes).capabilitySelection().orElseThrow().declaration().activation().declaredProfile()),"valid changed profile is new declared input,not corruption or silently normalized");
        int budgets=at;var activeRoof=bytes.clone();ByteBuffer.wrap(activeRoof).putLong(budgets+32,1);
        if(CausalRockManifestArchive.read(bytes).capabilitySelection().orElseThrow().declaration().requiresWater())
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(activeRoof));
        else check(CausalRockManifestArchive.read(activeRoof).compileCapabilities(TILES,LAB).reason().equals("SEDIMENT_WORK_EXHAUSTED"),"valid changed surface roof budget is enforced,not silently normalized");
        for(int width:new int[]{4,8,4,4,4,4,4,8}) {
            var bad=bytes.clone();if(width==4)ByteBuffer.wrap(bad).putInt(at,-1);else ByteBuffer.wrap(bad).putLong(at,-1);
            rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));at+=width;
        }
        int modules=b.getInt(at);var count=bytes.clone();ByteBuffer.wrap(count).putInt(at,-1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(count));at+=4;
        for(int n=0;n<modules;n++) {
            var bad=bytes.clone();bad[at+4]^=1;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));at+=4+b.getInt(at);
        }
        for(int format:new int[]{-1,0,1,2,3,4,5,6,7,8,10}) {
            var bad=bytes.clone();ByteBuffer.wrap(bad).putInt(4,format);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));
        }
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(Arrays.copyOf(bytes,bytes.length+1)));
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES+1]));
    }
    private static void cost() {
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        for(boolean water:new boolean[]{false,true}) {
            var i=reload(inputs(water,WORK,limits(WORK)));long[] ns=new long[8],bytes=new long[8];
            for(int n=-4;n<8;n++) {
                long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();var p=i.compileCapabilities(TILES,LAB).requireComplete();consumed=p.fingerprint();
                long elapsed=System.nanoTime()-start,allocated=bean.getThreadAllocatedBytes(thread)-before;if(n>=0){ns[n]=elapsed;bytes[n]=allocated;}
            }
            System.out.println("CAPABILITY_ARCHIVE_REBUILD_COST water="+water+" ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                    +" warmups=4 samples=8 small_four_square_lab=true saved_inputs_predecoded=true geology_compile=true footprints_native_client=false retained_heap=UNMEASURED different_products=true speedup=UNMEASURED");
        }
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void rejects(Class<? extends Throwable> type,Runnable action){try{action.run();throw new AssertionError("Expected "+type);}catch(Throwable failure){if(!type.isInstance(failure))throw failure;checks++;}}
}
