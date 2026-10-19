package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Saved actual source selection survives process restart,not a saved solver. */
public final class CausalJointIntactRockArchiveTest {
    private static final long WORK=16_000_000;
    private static long checks;
    private static volatile String consumed;
    private static final AtomicInteger CALLS=new AtomicInteger();
    private static final List<NaturalJointGeologicalSupport.Tile> FULL=List.of(new NaturalJointGeologicalSupport.Tile("whole",-3,-3,2,2));
    private static final List<NaturalJointGeologicalSupport.Tile> INITIAL=List.of(new NaturalJointGeologicalSupport.Tile("initial",-2,-2,1,1));
    private static final CausalJointCapabilityCompiler.IntactRockLimits ROCK=new CausalJointCapabilityCompiler.IntactRockLimits(11001,12003);
    private static final CausalJointGeologicalCompiler.Exterior LAB=new CausalJointGeologicalCompiler.Exterior() {
        public String fingerprint(){return "saved-joint-intact-rock-prescribed-whole-history-lab-v1";}
        public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            CALLS.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Prescribed finite lab,not natural closure");
        }
        public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
            CALLS.incrementAndGet();return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.CERTIFIED_DIVIDE,
                    q.fingerprint(),"Prescribed whole-history primal lab",true,0,false,false,0,0,0);
        }
    };
    private static CausalRockComponentCompiler.Manifest manifest(long work) {
        var m=CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(),Optional.empty());
        return new CausalRockComponentCompiler.Manifest(m.geology(),m.epoch(),m.approvalEpoch(),m.minimumSourcedY(),m.forcing(),m.evolution(),m.parentLimits(),
                m.maximumSegments(),m.particleLimits(),m.finalWater(),work);
    }
    private static CausalJointCapabilityCompiler.Declaration declaration(boolean water) {
        var p=ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE);var states=new EnumMap<>(p.layers());
        if(!water){states.put(PlanningLayer.L2,LayerAvailability.UNKNOWN);states.put(PlanningLayer.L3,LayerAvailability.UNAVAILABLE);}
        return new CausalJointCapabilityCompiler.Declaration(water?CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER:
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE,ActivationProfile.resolved(p.scope(),"legacy/V4-natural/\u5ca9\u4f53/saved-source",states));
    }
    private static CausalJointCapabilityCompiler.Limits limits() {
        return new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100,1000,4000,10000,WORK),2,
                new SparseSedimentStratigraphy.Limits(1000,100000,4000,WORK),new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,WORK),
                new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                        new SparseConservativeHydraulicDomain.Limits(4000,10000,8192,WORK),new SparseExactHydraulicTopology.Limits(4000,WORK),
                        new SparseExactBasinStorage.Limits(4000,10000,WORK),new SparseConservativeBasinWater.Limits(4000,4000,16,WORK))),
                new PlanningWorkGraph.Limits(20,20));
    }
    private static CausalRockManifestArchive.Inputs inputs(boolean water,boolean feedback,long cap,int retries,CausalJointCapabilityCompiler.IntactRockLimits rock) {
        return feedback?CausalRockManifestArchive.Inputs.jointCapabilityFeedbackWithIntactRock(manifest(cap),declaration(water),new CausalJointCapabilityExpansion.Limits(limits(),retries),rock)
                :CausalRockManifestArchive.Inputs.jointCapabilitiesWithIntactRock(manifest(cap),declaration(water),limits(),rock);
    }
    private static CausalRockManifestArchive.Inputs reload(CausalRockManifestArchive.Inputs i){return CausalRockManifestArchive.read(CausalRockManifestArchive.write(i));}
    private static CausalJointCapabilityCompiler.Program compile(CausalRockManifestArchive.Inputs i) {
        return i.hydraulicFeedback().isPresent()?i.compileCapabilityFeedback(INITIAL,LAB).requireComplete().joint():i.compileCapabilities(FULL,LAB).requireComplete();
    }
    public static void main(String[] args) throws Exception {
        if(args.length==2){crossJvm(args[0],Path.of(args[1]));return;}
        for(int variant=0;variant<3;variant++) {
            boolean water=variant!=0,feedback=variant==2;var i=inputs(water,feedback,WORK,16,ROCK);int calls=CALLS.get();
            byte[] bytes=CausalRockManifestArchive.write(i);var saved=CausalRockManifestArchive.read(bytes);
            check(ByteBuffer.wrap(bytes).getInt(4)==11&&saved.intactRock().orElseThrow().equals(ROCK)
                    &&saved.capabilitySelection().equals(i.capabilitySelection())&&saved.hydraulicFeedback().equals(i.hydraulicFeedback())
                    &&saved.forcing().equals(i.forcing())&&saved.evolution().equals(i.evolution())&&saved.jointSupport().equals(i.jointSupport())
                    &&saved.geology().history().fingerprint().equals(i.geology().history().fingerprint()),"explicit FORMAT11 saves actual source caps,activation,history and optional retry selection");
            check(CALLS.get()==calls&&Arrays.equals(bytes,CausalRockManifestArchive.write(saved)),"canonical decoder is inert,not a compiled-program cache");
            var p=compile(saved);check(p.counts().executedNodes()==(water?11:7),"rebuild executes actual source providers");
            var direct=feedback?CausalJointCapabilityExpansion.compileWithIntactRock(manifest(WORK),INITIAL,LAB,declaration(true),new CausalJointCapabilityExpansion.Limits(limits(),16),ROCK).requireComplete().joint()
                    :CausalJointCapabilityCompiler.compileWithIntactRock(manifest(WORK),FULL,LAB,declaration(water),limits(),ROCK).requireComplete();
            check(p.fingerprint().equals(direct.fingerprint())&&p.surface().columns().equals(direct.surface().columns())
                    &&p.requireIntactRock().finalGeometryFingerprint().equals(direct.requireIntactRock().finalGeometryFingerprint()),"restored physical owner agrees before choosing observation window");
            System.out.println("INTACT_ARCHIVE_VARIANT variant="+variant+" restored_original_contacts_equal=true");
            check(snapshot(p).equals(snapshot(direct)),"restored source,cube,material orientation and partial-source/phase records equal direct execution");
            var file=Files.createTempFile(Path.of("build"),"intact-rock-archive-",".gcrm");Files.write(file,bytes);
            check(snapshot(p).equals(snapshot(compile(CausalRockManifestArchive.read(Files.readAllBytes(file))))),"actual disk read rebuilds equivalent physical program");
            noDowngrade(saved);unknownExterior(saved);malformed(bytes);budgets(water,feedback);
            if(feedback) {
                var expanded=saved.compileCapabilityFeedback(INITIAL,LAB).requireComplete();
                check(expanded.attempts().size()==3&&expanded.supportTiles().size()==4,"saved full-history hydraulic retry selection actually expands support");
                for(var attempt:expanded.attempts().subList(0,2))check(attempt.counts().executedNodes()==9&&attempt.trace().stream().noneMatch(t->t.id().equals(CausalJointCapabilityCompiler.MATERIAL)),"restored retries do not prepare source before water completes");
                check(saved.compileCapabilityFeedback(expanded.supportTiles(),LAB).requireComplete().fingerprint().equals(expanded.fingerprint()),"requested support is live,not a persisted viewport");
            }
        }
        oldRoutes();invalid();cancellation();cost();
        System.out.println("CAUSAL_JOINT_INTACT_ROCK_ARCHIVE_OK checks="+checks+" format11=true surface_and_water_and_retry=true actual_source_providers=true"
                +" partial_source_phase_records=true old_format10_goldens_separate=true natural_closure=false native=false world_reopen=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void budgets(boolean water,boolean feedback) {
        var saved=reload(inputs(water,feedback,WORK,16,ROCK));long used=feedback?saved.compileCapabilityFeedback(INITIAL,LAB).requireComplete().workConsumed():saved.compileCapabilities(FULL,LAB).workConsumed();
        for(long cap:new long[]{1,2,used-1,used}) {
            var i=reload(inputs(water,feedback,cap,16,ROCK));
            if(feedback){var out=i.compileCapabilityFeedback(INITIAL,LAB);check(out.workConsumed()<=cap&&out.program().isPresent()==(cap==used),"saved cumulative exact/one-short retry+source work");}
            else {var out=i.compileCapabilities(FULL,LAB);check(out.workConsumed()<=cap&&out.program().isPresent()==(cap==used),"saved single-shot exact/one-short source work");}
        }
        for(var r:List.of(new CausalJointCapabilityCompiler.IntactRockLimits(1,12003),new CausalJointCapabilityCompiler.IntactRockLimits(11001,1))) {
            var i=reload(inputs(water,feedback,WORK,16,r));String reason;
            if(feedback){var out=i.compileCapabilityFeedback(INITIAL,LAB);check(out.program().isEmpty(),"failed source cannot return a water-only downgrade");reason=out.reason();}
            else {var out=i.compileCapabilities(FULL,LAB);check(out.program().isEmpty(),"failed source withholds whole selected product");reason=out.reason();}
            check(reason.equals(r.maximumMaterialWork()==1?"MATERIAL_WORK_EXHAUSTED":"ROCK_WORK_EXHAUSTED"),"saved independent material/cube caps are enforced");
        }
        if(feedback)for(int retry:new int[]{0,1}) {
            var out=reload(inputs(true,true,WORK,retry,ROCK)).compileCapabilityFeedback(INITIAL,LAB);
            check(out.program().isEmpty()&&out.reason().equals("HYDRAULIC_EXPANSION_LIMIT")&&out.attempts().size()==retry+1,"FORMAT11 keeps exact saved retry cap");
        }
    }
    private static void noDowngrade(CausalRockManifestArchive.Inputs i) {
        int calls=CALLS.get();rejects(IllegalStateException.class,i::recompileGeology);
        rejects(IllegalStateException.class,()->i.prepare(new StagedMetrePatch.Bounds(-48,-48,32,32),LAB));
        rejects(IllegalStateException.class,()->i.compileJoint(FULL,LAB));
        if(i.hydraulicFeedback().isPresent())rejects(IllegalStateException.class,()->i.compileCapabilities(FULL,LAB));
        else rejects(IllegalStateException.class,()->i.compileCapabilityFeedback(INITIAL,LAB));
        check(CALLS.get()==calls,"wrong saved executor rejected before boundary calls");
    }
    private static void unknownExterior(CausalRockManifestArchive.Inputs i) {
        var unknown=new CausalJointGeologicalCompiler.Exterior() {
            public String fingerprint(){return "saved-intact-source-no-live-exterior-proof";}
            public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"Archive has no saved exterior authority");
            }
            public NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery q) {
                return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.UNKNOWN,q.fingerprint(),"No primal proof",false,0,false,false,0,0,0);
            }
        };
        if(i.hydraulicFeedback().isPresent()) {
            var out=i.compileCapabilityFeedback(INITIAL,unknown);check(out.program().isEmpty()&&out.reason().equals("SUPPORT_BOUNDARY_UNKNOWN")&&out.attempts().size()==1,"restored retry policy cannot invent exterior proof");
        }else {
            var out=i.compileCapabilities(FULL,unknown);check(out.program().isEmpty()&&out.reason().equals("SUPPORT_BOUNDARY_UNKNOWN"),"restored source cannot invent exterior proof");
        }
    }
    private static void oldRoutes() {
        var m=manifest(WORK);var l=limits();var s=l.scientific();
        var old=List.of(CausalRockManifestArchive.Inputs.from(m),CausalRockManifestArchive.Inputs.surfaceStratified(m,s.nodal()),
                CausalRockManifestArchive.Inputs.spatialStratified(m,s.nodal(),s.spatial()),CausalRockManifestArchive.Inputs.spatialStock(m,s.nodal(),s.spatial()),
                CausalRockManifestArchive.Inputs.primalSpatialStock(m,s.nodal(),s.spatial()),CausalRockManifestArchive.Inputs.primalConservativeWater(m,s.nodal(),s.spatial(),s.water()),
                CausalRockManifestArchive.Inputs.jointGeological(m,s),CausalRockManifestArchive.Inputs.jointCapabilities(m,declaration(false),l),
                CausalRockManifestArchive.Inputs.jointCapabilities(m,declaration(true),l),
                CausalRockManifestArchive.Inputs.jointCapabilityFeedback(m,declaration(true),new CausalJointCapabilityExpansion.Limits(l,16)));
        for(var i:old)check(reload(i).intactRock().isEmpty()&&ByteBuffer.wrap(CausalRockManifestArchive.write(i)).getInt(4)<=10,"FORMAT2-10 never promote source selection");
        var legacy=reload(old.get(8));check(legacy.compileCapabilities(FULL,LAB).requireComplete().intactRock().isEmpty(),"old saved graph executes no new source providers");
    }
    private static CausalRockManifestArchive.Inputs changed(CausalRockManifestArchive.Inputs i,Optional<CausalRockManifestArchive.CapabilitySelection> selected) {
        return new CausalRockManifestArchive.Inputs(i.geology(),i.epoch(),i.approvalEpoch(),i.minimumSourcedY(),i.forcing(),i.evolution(),i.parentLimits(),i.maximumSegments(),
                i.particleLimits(),i.finalWater(),i.maximumCombinedWork(),i.stratigraphyLimits(),i.spatialStratigraphyLimits(),i.stockTrace(),i.surfaceRouting(),i.conservativeWater(),
                i.jointSupport(),selected,i.hydraulicFeedback(),i.intactRock());
    }
    private static void invalid() {
        var i=inputs(true,false,WORK,16,ROCK);rejects(IllegalArgumentException.class,()->changed(i,Optional.empty()));
        rejects(IllegalArgumentException.class,()->inputs(false,true,WORK,16,ROCK));
        var a=declaration(true).activation();var states=new EnumMap<>(a.layers());states.put(PlanningLayer.L1,LayerAvailability.UNKNOWN);
        var selection=i.capabilitySelection().orElseThrow();var d=new CausalJointCapabilityCompiler.Declaration(declaration(true).products(),ActivationProfile.resolved(a.scope(),"saved-unknown-source",states));
        var unknown=reload(changed(i,Optional.of(new CausalRockManifestArchive.CapabilitySelection(d,selection.graph(),selection.roof()))));int calls=CALLS.get();
        var out=unknown.compileCapabilities(FULL,LAB);check(out.program().isEmpty()&&out.counts().executedNodes()==0&&CALLS.get()==calls,"saved unknown required source is not supplied by defaults");
        var capped=reload(changed(i,Optional.of(new CausalRockManifestArchive.CapabilitySelection(selection.declaration(),new PlanningWorkGraph.Limits(10,10),selection.roof()))));
        var refused=capped.compileCapabilities(FULL,LAB);check(refused.program().isEmpty()&&refused.counts().executedNodes()==0&&CALLS.get()==calls,"saved eleven-node admission applied before history");
        var globalDeclaration=new CausalJointCapabilityCompiler.Declaration(declaration(true).products(),ActivationProfile.forScope(WorldScope.GLOBAL));
        var global=reload(changed(i,Optional.of(new CausalRockManifestArchive.CapabilitySelection(globalDeclaration,selection.graph(),selection.roof())))).compileCapabilities(FULL,LAB);
        check(global.program().isEmpty()&&global.reason().contains("world-frame")&&global.reason().contains("macro-coordination")&&CALLS.get()==calls,"saved full-world intent cannot silently acquire a regional source-only approval");
    }
    private static void malformed(byte[] original) throws Exception {
        int calls=CALLS.get();for(int n=0;n<original.length;n++){var bytes=Arrays.copyOf(original,n);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bytes));}
        var trailing=Arrays.copyOf(original,original.length+1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(trailing));
        rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(new byte[CausalRockManifestArchive.MAX_BYTES+1]));
        var in=new DataInputStream(new ByteArrayInputStream(original));in.readLong();
        for(int i=0;i<3+2*PlanningLayer.values().length;i++){int n=in.readInt();in.readNBytes(n);}
        in.readInt();in.readLong();for(int i=0;i<5;i++)in.readInt();in.readLong();int flag=original.length-in.available();
        var bad=original.clone();bad[flag]=2;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bad));
        int source=flag+1+(original[flag]==1?4:0);
        for(int offset:new int[]{source,source+8})for(long cap:new long[]{0,-1}) {
            var bytes=original.clone();ByteBuffer.wrap(bytes).putLong(offset,cap);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bytes));
        }
        for(int format:new int[]{9,10,12}) {var bytes=original.clone();ByteBuffer.wrap(bytes).putInt(4,format);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bytes));}
        in=new DataInputStream(new ByteArrayInputStream(original));in.skipNBytes(source+16);int versions=in.readInt();boolean changed=false;
        for(int n=0;n<versions;n++) {
            int length=in.readInt(),offset=original.length-in.available();String version=new String(in.readNBytes(length),StandardCharsets.UTF_8);
            if(version.equals(CausalJointCapabilityCompiler.ROCK_EXECUTOR)) {
                var bytes=original.clone();bytes[offset]^=1;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(bytes));changed=true;
            }
        }
        check(changed,"new source executor module actually present in inert archive");
        check(CALLS.get()==calls,"all malformed selection rejects are inert");
    }
    private static String snapshot(CausalJointCapabilityCompiler.Program p) {
        var text=new StringBuilder();var rock=p.requireIntactRock();
        text.append(p.fingerprint()).append('\n').append(p.recipe().fingerprint()).append('\n').append(p.historyFingerprint()).append('\n')
                .append(p.reconstructionFingerprint()).append('\n').append(p.surface().columns()).append('\n').append(p.stageWork()).append('\n')
                .append(rock.fingerprint()).append('\n').append(rock.sourceHistoryFingerprint()).append('\n').append(rock.finalGeometryFingerprint()).append('\n');
        var cube=rock.cube(-34,1100,-34,new CausalRockEvolutionCompiler.CubeLimits(4000,WORK)).requireComplete();
        text.append(cube.properties().referenceMaterial()).append('\n').append(cube.properties().normalEnvelope()).append('\n').append(cube.massKg()).append('\n');
        var ownership=p.createSedimentOwnershipSession(new SparseConservativeStockOwnership.Limits(10000,64,4096,8192,WORK)).requireComplete();
        check(ownership.snapshot().claims().isEmpty()&&!ownership.snapshot().stocks().isEmpty(),"FORMAT11 rebuild derives fresh complete catalog,not persisted linear claims");
        text.append("stock-catalog:").append(ownership.snapshot().sourceProgramFingerprint()).append(':').append(ownership.snapshot().stocks()).append('\n');
        if(p.finiteWater().isPresent()) {
            var limits=new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(64,4000,10000,10000,200000,
                    CausalSpatialJointColumnQueryTest.POLICY,WORK),new SparseConservativeBasinPhaseFootprint.Limits(4000,10000,4000,WORK));
            var ys=new ArrayList<Integer>();ys.add(1100);for(int y=1568;y<1585;y++)ys.add(y);ys.add(1700);
            var b=p.conservativeJointCells(-34,-34,ys,limits).requireComplete();
            check(b.cells().stream().anyMatch(c->!c.phaseAndSources().geometry().sedimentBulkM3().isZero()),"restored program has positive partial-height source geometry");
            text.append(b.fingerprint()).append('\n').append(b.phases()).append('\n');
            for(var c:b.cells())text.append(c.y()).append(':').append(c.completePhase()).append(':').append(c.materialResolution()).append(':').append(c.unresolvedObligations()).append('\n');
            var cut=p.conservativeJointCellsWithIntactPortions(-34,-34,ys,limits).requireComplete();
            check(cut.cells().stream().anyMatch(c->c.completePhase().isEmpty()&&c.intactPortion().isPresent()),"FORMAT11 rebuild executes positive mixed intact source,not only whole rock");
            text.append(CausalConservativeJointColumnTest.portionSnapshot(cut)).append('\n');
            var partition=p.conservativeSourcePartition(-34,-34,1568,2,limits).requireComplete();var sources=partition.sources();
            check(!sources.parent().geometry().sedimentBulkM3().isZero()&&sources.disjointWindowSourcePartitionProved(),"FORMAT11 rebuild executes current positive disjoint source partition");
            text.append(partition.fingerprint()).append('\n').append(sources.observations()).append('\n').append(sources.sources()).append('\n')
                    .append(sources.layers()).append('\n').append(sources.pools()).append('\n').append(sources.sedimentSolidM3()).append('\n')
                    .append(sources.sedimentMassKg()).append('\n').append(sources.allocatedPhases()).append('\n');
            var connected=p.claimConservativeSourceWindow(ownership,-34,-34,1568,2,limits);var owned=connected.requireComplete();var ownershipSnapshot=ownership.snapshot();
            var rebuiltPartition=connected.partition().orElseThrow();
            check(connected.queryExecuted()&&!connected.idempotent()&&rebuiltPartition.fingerprint().equals(partition.fingerprint())
                    &&rebuiltPartition.sources().observations().equals(sources.observations())&&rebuiltPartition.sources().sources().equals(sources.sources()),"FORMAT11 actual query/admission/commit matches independent direct phase/source records");
            var retry=p.claimConservativeSourceWindow(ownership,-34,-34,1568,2,limits);
            check(retry.requireComplete()==owned&&retry.idempotent()&&!retry.queryExecuted()&&retry.partition().isEmpty()
                    &&ownership.activeReservations()==0&&!ownershipSnapshot.globalStockSpent()&&!owned.nativeMaterialAllocated(),"rebuilt connected retry skips integration,not durable or native authority");
            text.append("owned-window:").append(owned.fingerprint()).append(':').append(owned.window()).append(':').append(owned.amounts()).append('\n')
                    .append(ownershipSnapshot.fingerprint()).append(':').append(ownershipSnapshot.stocks()).append(':').append(ownershipSnapshot.retainedAmountEntries()).append('\n');
            check(ownership.release(owned,WORK).complete()&&ownership.snapshot().claims().isEmpty(),"rebuilt transient claim released without persisting spend authority");
        }
        check(!p.publicationAuthorized()&&!p.naturalPhysicalClosureProved()&&!p.wholeHistoryRockMassClosureProved(),"restored source is not world/mass closure authority");
        return text.toString();
    }
    private static void cancellation() throws Exception {
        var i=reload(inputs(true,true,WORK,16,ROCK));var count=new AtomicInteger();PlanningCancellation.run(()->{count.incrementAndGet();return false;},()->compile(i));
        for(int stop:new int[]{1,count.get()/2,count.get()-5}) {var seen=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->seen.incrementAndGet()>stop,()->compile(i)));}
        var expected=snapshot(compile(i));try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            for(var f:pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(()->snapshot(compile(i)),()->snapshot(compile(i)))))check(f.get().equals(expected),"concurrent restored executions have independent scratch");
        }
    }
    private static void crossJvm(String mode,Path base) throws Exception {
        var text=new StringBuilder();var pid=Path.of(base+".pid");var qa=Path.of(base+".qa.txt");
        if(mode.equals("write")){Files.createDirectories(base.getParent());Files.writeString(pid,Long.toString(ProcessHandle.current().pid()));}
        else if(mode.equals("read"))check(Long.parseLong(Files.readString(pid))!=ProcessHandle.current().pid(),"distinct writer/reader JVMs");else throw new IllegalArgumentException("write/read required");
        for(int variant=0;variant<5;variant++) {
            boolean water=variant!=0,feedback=variant>=2;int retries=variant==2?0:variant==3?1:16;var file=Path.of(base+"."+variant);
            if(mode.equals("write"))Files.write(file,CausalRockManifestArchive.write(inputs(water,feedback,WORK,retries,ROCK)));
            int calls=CALLS.get();var i=CausalRockManifestArchive.read(Files.readAllBytes(file));
            check(CALLS.get()==calls&&i.intactRock().orElseThrow().equals(ROCK)&&i.capabilitySelection().orElseThrow().declaration().equals(declaration(water)),"inert restart restores nondefault caps,profile and ternary layers");
            if(feedback) {
                var out=i.compileCapabilityFeedback(INITIAL,LAB);check(out.program().isPresent()==(retries==16),"saved retry cap governs restart");
                text.append(out.reason()).append(':').append(out.workConsumed()).append(':').append(out.attempts()).append('\n');
                if(out.program().isPresent())text.append(snapshot(out.requireComplete().joint()));
            }else text.append(snapshot(compile(i)));
        }
        if(mode.equals("write"))Files.writeString(qa,text,StandardCharsets.UTF_8);else check(Files.readString(qa,StandardCharsets.UTF_8).equals(text.toString()),"separate JVMs rebuild actual source+phase records,not just archive hashes");
        System.out.println("CAUSAL_JOINT_INTACT_ROCK_ARCHIVE_CROSS_JVM_OK mode="+mode+" checks="+checks+" format11=true variants=5 actual_partial_sources=true natural_closure=false native=false world_reopen=false");
    }
    private static void cost() {
        var i=reload(inputs(true,true,WORK,16,ROCK));var support=i.compileCapabilityFeedback(INITIAL,LAB).requireComplete().supportTiles();
        var bean=(com.sun.management.ThreadMXBean)ManagementFactory.getThreadMXBean();long id=Thread.currentThread().threadId();
        for(boolean retry:new boolean[]{false,true}) {long[] ns=new long[8],bytes=new long[8];for(int n=-4;n<8;n++) {
            long b=bean.getThreadAllocatedBytes(id),t=System.nanoTime();consumed=i.compileCapabilityFeedback(retry?INITIAL:support,LAB).requireComplete().fingerprint();
            long elapsed=System.nanoTime()-t,allocated=bean.getThreadAllocatedBytes(id)-b;if(n>=0){ns[n]=elapsed;bytes[n]=allocated;}
        }
            System.out.println("INTACT_ROCK_ARCHIVE_REBUILD_COST retry="+retry+" ns="+Arrays.toString(ns)+" thread_bytes="+Arrays.toString(bytes)
                    +" warmups=4 samples=8 saved_inputs_predecoded=true geology_compile=true actual_source_preparation=true query_native_client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
        }
    }
    private static synchronized void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    private static void rejects(Class<? extends Throwable> type,Runnable action) {
        checks++;try{action.run();}catch(Throwable t){if(type.isInstance(t))return;throw t;}throw new AssertionError("Expected "+type.getName());
    }
}
