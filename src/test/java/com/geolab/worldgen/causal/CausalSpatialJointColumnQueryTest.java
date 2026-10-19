package com.geolab.worldgen.causal;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual selected history -> joint four-phase cells and per-cell sources.
 * Finite prescribed exterior, not natural formation/native/world acceptance. */
public final class CausalSpatialJointColumnQueryTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits NODAL = new SparseSedimentStratigraphy.Limits(1000,100000,4000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL = new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY = new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,4_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000,4000,4_000_000,96,1e-10,1800);
    static final SparseSpatialSedimentStratigraphy.IntegrationPolicy POLICY = new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
    static final CausalSpatialJointColumnQuery.Limits LIMITS = new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,4_000_000);
    private static final AtomicInteger WITNESSES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "spatial-joint-finite-prescribed-history-wall-v1"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            WITNESSES.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite lab; not natural closure");
        }
    };
    static CausalRockComponentCompiler.Program fixture(boolean water,boolean spatial) {
        var d=CausalSpatialStratigraphyTest.fixture();
        var changed=new CausalRockEvolutionCompiler.Declaration(d.geology(),d.epoch(),d.approvalEpoch(),d.output(),d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(.25,d.forcing().runoffFraction(),d.forcing().sedimentPorosity(),d.forcing().parameters()),
                d.evolution(),d.parentLimits(),d.maximumSegments(),d.particleLimits(),d.maximumCombinedWork());
        var manifest=CausalRockComponentCompiler.Manifest.from(changed,water?Optional.of(WATER):Optional.empty());
        var prepared=spatial?CausalRockComponentCompiler.prepareSpatialStratified(manifest,d.output(),LAB,NODAL,SPATIAL)
                :CausalRockComponentCompiler.prepareSurfaceStratified(manifest,d.output(),LAB,NODAL);
        return CausalRockComponentCompiler.finish(prepared,List.of()).requireComplete();
    }
    public static void main(String[] args) throws Exception {
        var program=fixture(true,true);var spatial=program.spatialSedimentStratigraphy().orElseThrow();
        int witnesses=WITNESSES.get(),positive=0,refused=0;
        CausalSpatialJointColumnQuery.Batch baseline=null;List<Integer> request=null;int selectedX=0,selectedZ=0;
        outer:for(int z=-48;z<16;z+=2)for(int x=-48;x<16;x+=2) {
            var inventory=spatial.inventory(x,z,x+1,z+1,QUERY).requireComplete();
            if(inventory.solidM3()<=0)continue;
            var point=spatial.column(x+.5,z+.5,QUERY).requireComplete();int y=(int)Math.floor(point.bedrockY());
            var heights=List.of(y,y+1,y,y-1,2000,1000);
            var outcome=program.spatialJointCells(x,z,heights,LIMITS);
            if(outcome.batch().isEmpty()) {
                check(outcome.reason().equals("CELL_NEGATIVE_RAW_PHASE"),"raw negative phase is not silently repaired: "+outcome.reason());
                refused++;continue;
            }
            var batch=outcome.requireComplete();validate(program,x,z,heights,batch);
            if(batch.cells().stream().noneMatch(c->c.sediment().solidM3().upper()>0))continue;
            positive++;
            if(baseline==null){baseline=batch;request=heights;selectedX=x;selectedZ=z;}
            if(positive==4)break outer;
        }
        check(positive>0,"actual-history positive partial sediment joins exist");
        var expected=Objects.requireNonNull(baseline);var heights=Objects.requireNonNull(request);int x=selectedX,z=selectedZ;
        var observed=program.spatialJointCells(x,z,heights,LIMITS);
        check(snapshot(observed.requireComplete()).equals(snapshot(expected)),"retry returns identical actual cell/source records");
        var exact=withWork(observed.workConsumed());
        check(snapshot(program.spatialJointCells(x,z,heights,exact).requireComplete()).equals(snapshot(expected)),"exact aggregate allowance covers all stage work");
        var shortResult=program.spatialJointCells(x,z,heights,withWork(observed.workConsumed()-1));
        check(shortResult.batch().isEmpty()&&shortResult.reason().equals("WORK_EXHAUSTED"),"late one-short total allowance withholds whole batch");
        var one=program.spatialJointCells(x,z,heights.subList(0,1),LIMITS);
        check(one.batch().isPresent()&&one.workConsumed()<observed.workConsumed(),"first actual cell fits a strictly smaller total allowance");
        check(program.spatialJointCells(x,z,heights,withWork(one.workConsumed())).batch().isEmpty(),"later cells do not reset aggregate allowance");
        var mutable=new ArrayList<>(heights);var immutable=program.spatialJointCells(x,z,mutable,LIMITS).requireComplete();mutable.clear();
        check(snapshot(immutable).equals(snapshot(expected)),"caller height mutation cannot alter retained output");
        rejects(UnsupportedOperationException.class,()->immutable.cells().clear(),"immutable ordered cells");
        rejects(UnsupportedOperationException.class,()->immutable.cells().getFirst().unresolvedObligations().clear(),"immutable scientific obligations");
        var reversed=new ArrayList<>(heights);Collections.reverse(reversed);var reverse=program.spatialJointCells(x,z,reversed,LIMITS).requireComplete();
        check(!reverse.observerFingerprint().equals(expected.observerFingerprint()),"ordered observer identity binds height requests");
        for(int i=0;i<heights.size();i++)check(cellSnapshot(reverse.cells().get(i)).equals(cellSnapshot(expected.cells().get(heights.size()-1-i))),"height reversal cannot alter per-cell science");
        int[] reads={0};var huge=new AbstractList<Integer>() {
            @Override public int size(){return Integer.MAX_VALUE;}
            @Override public Integer get(int i){reads[0]++;throw new AssertionError("unbounded list accessed");}
        };
        var capped=program.spatialJointCells(x,z,huge,LIMITS);
        check(capped.batch().isEmpty()&&capped.reason().equals("CELL_LIMIT")&&capped.workConsumed()==0&&reads[0]==0,"cell cap before copy, query or source work");
        check(program.spatialJointCells(x,z,List.of(),LIMITS).reason().equals("CELL_LIMIT"),"empty input is not partial success");
        rejects(IllegalArgumentException.class,()->program.spatialJointCells(x,z,List.of(TallWorldSpec.MIN_Y-1),LIMITS),"native lower bound preflight");
        rejects(IllegalArgumentException.class,()->program.spatialJointCells(x,z,List.of(TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT),LIMITS),"native upper bound preflight");
        var structural=new CausalSpatialJointColumnQuery.Limits(32,4000,200000,1,200000,POLICY,4_000_000);
        var structuralResult=program.spatialJointCells(x,z,heights,structural);
        check(structuralResult.batch().isEmpty()&&structuralResult.reason().equals("SPATIAL_STRUCTURE_LIMIT"),"selected event cap is not bypassed by earlier successful phase work");
        var sourceCap=program.spatialJointCells(x,z,heights,new CausalSpatialJointColumnQuery.Limits(32,4000,1,10000,200000,POLICY,4_000_000));
        check(sourceCap.batch().isEmpty()&&sourceCap.reason().equals("SOURCE_COMPONENT_LIMIT"),"omitting aggregate constraints still enforces actual per-cell source retention cap");
        var bitPolicy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,128);
        var bits=program.spatialJointCells(x,z,heights,new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,bitPolicy,4_000_000));
        check(bits.batch().isEmpty()&&bits.reason().equals("SPATIAL_RATIONAL_BITS_EXHAUSTED"),"source precision refusal cannot fall back to old Frechet constraints");
        cancellation(()->program.spatialJointCells(x,z,heights,LIMITS));
        check(snapshot(program.spatialJointCells(x,z,heights,LIMITS).requireComplete()).equals(snapshot(expected)),"cancelled joins leave all completed inputs reusable");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var jobs=List.<java.util.concurrent.Callable<String>>of(()->snapshot(program.spatialJointCells(x,z,heights,LIMITS).requireComplete()),
                    ()->snapshot(program.spatialJointCells(x,z,heights,LIMITS).requireComplete()));
            for(var value:pool.invokeAll(jobs))check(value.get().equals(snapshot(expected)),"concurrent joins have independent scratch and identical source stock");
        }
        ownership(expected,Collections.newSetFromMap(new IdentityHashMap<>()));
        check(program.spatialJointCells(-65,z,heights,LIMITS).batch().isEmpty(),"missing joint support cannot be replaced by another source footprint");
        boolean negativeRefusal=false;
        outer:for(int nz=-48;nz<16;nz++)for(int nx=-48;nx<16;nx++) {
            var legacy=program.jointColumn(nx,nz,new CausalJointColumnQuery.Limits(4000,200000,4_000_000)).requireComplete();
            int surface=(int)Math.floor(program.sample(nx+.5,nz+.5).terrain().bedrockYMetres());
            for(int y=surface-1;y<=surface+2;y++) {
                var reference=legacy.cell(y,100000);
                if(!reference.reason().equals("NEGATIVE_RAW_PHASE"))continue;
                var candidate=program.spatialJointCells(nx,nz,List.of(2000,y),LIMITS);
                check(candidate.batch().isEmpty()&&candidate.reason().equals("CELL_NEGATIVE_RAW_PHASE"),"later negative raw phase withholds prior air cell, not clamped by certified sediment");
                var exactPhase=com.geolab.worldgen.natural.SparseCertifiedPhaseColumnPlan.compile(program.finalWater().orElseThrow(),nx,nz,
                        new com.geolab.worldgen.natural.SparseCertifiedPhaseColumnPlan.Limits(4000,8192,4_000_000)).requireComplete();
                var exactCells=exactPhase.measureCubes(List.of(2000,y),2,4_000_000).requireComplete();
                var phase=exactCells.getLast();
                check(phase.airM3().exact().numerator().signum()>=0&&phase.rockBulkM3().exact().numerator().signum()>=0
                        &&phase.sedimentBulkM3().exact().numerator().signum()>=0,"same actual legacy-negative case has nonnegative exact original-PL phases");
                check(!exactPhase.sourceStockAlignmentProved()&&!phase.publicationAuthorized(),"exact phase positivity is not source allocation/native authority");
                System.out.println("ACTUAL_NEGATIVE_PHASE_EXACT_OBSERVER_OK x="+nx+" y="+y+" z="+nz+" air="+phase.airM3()
                        +" contact_projection_residual="+exactPhase.contactProjectionResidualM3()+" absolute_projection_bound="+exactPhase.nodalAbsoluteProjectionBoundM3()
                        +" legacy_refusal_preserved=true native=false");
                negativeRefusal=true;break outer;
            }
        }
        check(negativeRefusal,"actual selected-history negative phase counterexample retained");
        cost(program,x,z,heights,expected);
        check(WITNESSES.get()==witnesses,"joint observations never rerun exterior/history preparation");
        check(fixture(false,true).spatialJointCells(x,z,heights,LIMITS).reason().equals("WATER_CAPABILITY_UNAVAILABLE"),"inactive water stage is not fabricated");
        check(fixture(true,false).spatialJointCells(x,z,heights,LIMITS).reason().equals("SPATIAL_STRATA_CAPABILITY_UNAVAILABLE"),"unselected spatial model is not substituted on demand");
        mixedDensity();
        System.out.println("CAUSAL_SPATIAL_JOINT_COLUMN_OK checks="+checks+" positive_footprints="+positive+" raw_negative_refusals="+refused
                +" actual_accepted_history=true partial_height_sources=true phase_residuals_explicit=true late_negative_refusal=true atomic_total_budget=true grains=false native_allocation=false natural_closure=false publication=false complete_visible_chunks_per_second=UNMEASURED");
    }
    private static void mixedDensity() {
        var d=CausalSpatialStratigraphyTest.fixture();var declaration=d.geology().declaration();var h=declaration.history();var old=h.intrusions().getFirst();
        var r=old.rock();var properties=r.properties();
        var rock=new GeologicalMaterial(r.unitId(),r.lithology(),r.origin(),new GeologicalMaterial.Properties(2700,properties.porosity(),
                properties.conductivityMPerS(),properties.resistance(),properties.jointDensity(),properties.calibration()),r.structure(),r.alteration());
        var intrusion=new GeologicalHistory.Intrusion(old.id(),old.body(),old.supply(),old.accommodation(),old.cooling(),old.emplacementOrder(),old.coolingOrder(),rock);
        var history=new GeologicalHistory(h.parent(),h.layers(),List.of(intrusion),h.paleoSurfaceY(),h.frame(),List.of(),List.of());
        var s=declaration.stripping();var geology=CausalDryCompiler.compile(new CausalDryCompiler.Declaration(declaration.seed(),declaration.epoch(),history,
                declaration.historicalSupport(),declaration.outputDomain(),new CausalDryCompiler.Stripping(s.id(),s.order(),.099875,s.years(),s.receiverId(),s.receiverCapacityKg()),declaration.requiredCapabilities()));
        var changed=new CausalRockEvolutionCompiler.Declaration(geology,d.epoch(),d.approvalEpoch(),d.output(),d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(.25,.8,.35,new SparseLandscapeEvolution.Parameters(0,1000,.1,0)),
                d.evolution(),d.parentLimits(),d.maximumSegments(),d.particleLimits(),d.maximumCombinedWork());
        var prepared=CausalRockComponentCompiler.prepareSpatialStratified(CausalRockComponentCompiler.Manifest.from(changed,Optional.of(WATER)),d.output(),LAB,NODAL,SPATIAL);
        var thin=CausalRockComponentCompiler.finish(prepared,List.of());
        check(thin.program().isEmpty()&&thin.reason().equals("ROCK_STRATIGRAPHY_HEIGHT_UNRESOLVED"),"three-epoch positive sub-ULP layer is refused upstream, not dropped or widened by this bridge");
        var diagnostic=java.util.regex.Pattern.compile("solid_m3=(\\S+) thickness_m=(\\S+) low_y=(\\S+) ulp_y=(\\S+)").matcher(thin.detail());
        check(diagnostic.find(),"unresolved layer diagnostic captures exact numeric inputs");
        double solid=Double.valueOf(diagnostic.group(1)),thickness=Double.valueOf(diagnostic.group(2)),low=Double.valueOf(diagnostic.group(3)),ulp=Double.valueOf(diagnostic.group(4));
        check(solid>0&&thickness>0&&Double.isFinite(low)&&low+thickness==low&&thickness<ulp,"observed rejection is actual positive sub-ULP stock, not zero stock or overflow");
        System.out.println("SPATIAL_JOINT_THIN_LAYER_BLOCKER reason="+thin.reason()+" detail="+thin.detail()+" epochs=3 positive_stock_absolute_height_unrepresentable=true tiny_layers_discarded=false migration_complete=false");
        var finite=new CausalRockEvolutionCompiler.Declaration(geology,d.epoch(),d.approvalEpoch(),d.output(),d.minimumSourcedY(),changed.forcing(),
                new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("mixed-density-finite-rain",1,1,
                        Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),d.evolution().limits()),
                d.parentLimits(),d.maximumSegments(),d.particleLimits(),d.maximumCombinedWork());
        var finitePrepared=CausalRockComponentCompiler.prepareSpatialStratified(CausalRockComponentCompiler.Manifest.from(finite,Optional.of(WATER)),d.output(),LAB,NODAL,SPATIAL);
        var p=CausalRockComponentCompiler.finish(finitePrepared,List.of()).requireComplete();var spatial=p.spatialSedimentStratigraphy().orElseThrow();
        int found=0,attempted=0;var refusals=new TreeMap<String,Integer>();
        outer:for(int z=-48;z<16;z++)for(int x=-48;x<16;x++) {
            var inventory=spatial.inventory(x,z,x+1,z+1,QUERY).requireComplete();
            if(inventory.layers().stream().flatMap(l->l.sources().stream()).map(source->source.sourceRock().properties().grainDensityKgM3()).distinct().count()<2)continue;
            if(++attempted>64)break;
            int surface=(int)Math.floor(spatial.column(x+.5,z+.5,QUERY).requireComplete().bedrockY());
            for(int y=surface-1;y<=surface+2;y++) {
                var result=p.spatialJointCells(x,z,List.of(y),LIMITS);
                if(result.batch().isEmpty()) {
                    check(Set.of("CELL_NEGATIVE_RAW_PHASE","SPATIAL_RATIONAL_BITS_EXHAUSTED","SPATIAL_WORK_EXHAUSTED",
                            "SPATIAL_INTEGRATION_DEPTH_EXHAUSTED","SPATIAL_OUTPUT_PRECISION_UNRESOLVED").contains(result.reason()),
                            "mixed-density unknown must retain the exact finite-policy refusal: "+result.reason());
                    refusals.merge(result.reason(),1,Integer::sum);continue;
                }
                var cell=result.requireComplete().cells().getFirst();var source=cell.sediment();
                if(source.layers().stream().flatMap(l->l.sources().stream()).filter(stock->stock.solidM3().upper()>0)
                        .map(stock->stock.sourceRock().properties().grainDensityKgM3()).distinct().count()<2)continue;
                validate(p,x,z,List.of(y),result.requireComplete());
                double minimum=Double.POSITIVE_INFINITY,maximum=0;
                for(var layer:source.layers())for(var stock:layer.sources())if(stock.solidM3().upper()>0) {
                    double density=stock.sourceRock().properties().grainDensityKgM3();minimum=Math.min(minimum,density);maximum=Math.max(maximum,density);
                }
                double broadLower=source.solidM3().lower()*minimum,broadUpper=source.solidM3().upper()*maximum;
                check(broadUpper>broadLower,"different densities genuinely permit different mass per total solid");
                check(source.massKg().lower()<=broadUpper&&source.massKg().upper()>=broadLower,"independent source mass is consistent with density extrema");
                check(source.massKg().upper()-source.massKg().lower()<=POLICY.maximumMassWidthKg(),"mixed-source mass has declared enclosure width, not a nominal single density");
                found++;if(found==4)break outer;
            }
        }
        check(found>0,"actual selected-history mixed-density per-cell sources admitted; refusals="+refusals);
        System.out.println("SPATIAL_JOINT_MIXED_DENSITY_OK cells="+found+" attempted_footprints="+attempted+" bounded_policy_refusals="+refusals
                +" epochs=1 independently_declared_fixture=true source_mass_independently_integrated=true whole_column_density_substitution=false grains=false native=false natural_closure=false");
    }
    private static void validate(CausalRockComponentCompiler.Program p,int x,int z,List<Integer> heights,CausalSpatialJointColumnQuery.Batch batch) {
        var plan=p.jointColumn(x,z,new CausalJointColumnQuery.Limits(4000,200000,4_000_000)).requireComplete();
        var deferred=p.spatialJointPhaseColumn(x,z,new CausalJointColumnQuery.Limits(4000,200000,4_000_000)).requireComplete();
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();
        check(batch.programFingerprint().equals(p.fingerprint())&&batch.jointPlanFingerprint().equals(deferred.fingerprint())&&batch.policy().equals(POLICY),"joined identity binds completed program/phase plan/observer policy");
        check(!deferred.aggregateSourceInventoryPrepared()&&deferred.wholeColumnSedimentInventory().isEmpty()
                &&plan.aggregateSourceInventoryPrepared()&&!deferred.fingerprint().equals(plan.fingerprint()),"selected spatial route omits discarded aggregate stock/constraints and binds its distinct execution");
        check(!batch.publicationAuthorized()&&!batch.nativeBlockQuantizationPerformed()&&!batch.nativeSourceAllocationsKnown(),"continuous intervals are not native stock or publication authority");
        check(batch.cells().size()==heights.size(),"all requested cells in original order");
        for(int i=0;i<heights.size();i++) {
            var cell=batch.cells().get(i);int y=heights.get(i);var old=plan.cell(y,100000).requireComplete();
            var deferredCell=deferred.cell(y,100000).requireComplete();
            check(deferredCell.phases().equals(old.phases())&&deferredCell.sediment().isEmpty(),"deferred geometry stage has original phase facts but no manufactured source inventory");
            if(old.phases().sedimentBulkCubicMetres()>0)check(deferredCell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_VERTICAL_SOURCES)
                    &&deferredCell.materialResolution()==CausalJointColumnQuery.MaterialResolution.UNRESOLVED,"deferred stage alone cannot resolve sediment or select a block");
            check(cell.phases().equals(old.phases())&&rockSnapshot(cell.intactRock()).equals(rockSnapshot(old.intactRock()))
                    &&cell.materialResolution()==old.materialResolution(),"original phase/rock facts and material authority stay unchanged");
            var single=spatial.certifiedFootprintSlice(x,z,x+1,z+1,y,y+1,QUERY,POLICY).requireComplete();
            check(cell.sediment().equals(single),"per-cell source stocks exactly equal explicit independent observer invocation");
            check(cell.continuousSedimentSourcesEnclosed()&&!cell.nativeSourceAllocationsKnown()&&!cell.intactSourceFabricInheritedBySediment()
                    &&!cell.nativeBlockQuantizationPerformed()&&!cell.publicationAuthorized(),"source history is neither sediment fabric nor quantized native mass");
            check(!cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_VERTICAL_SOURCES)
                    &&!cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_PACKING_UNRESOLVED),"actual local integrals replace whole-column vertical/packing uncertainty");
            for(var obligation:old.unresolvedObligations())if(obligation!=CausalJointColumnQuery.Obligation.SEDIMENT_VERTICAL_SOURCES
                    &&obligation!=CausalJointColumnQuery.Obligation.SEDIMENT_PACKING_UNRESOLVED)
                check(cell.unresolvedObligations().contains(obligation),"unrelated unresolved native/rock/grain obligation survives");
            if(single.bulkM3().upper()>0)check(cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS)
                    &&cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_NATIVE_SOURCE_ALLOCATION),"positive continuous sediment retains grain and integer-source allocation obligations");
            var residual=cell.geometryResidual();var raw=new BigDecimal(cell.phases().sedimentBulkCubicMetres());
            check(new BigDecimal(residual.lowerM3()).compareTo(raw.subtract(new BigDecimal(single.bulkM3().upper())))<=0
                    &&new BigDecimal(residual.upperM3()).compareTo(raw.subtract(new BigDecimal(single.bulkM3().lower())))>=0,"signed geometry residual encloses exact binary endpoint differences");
            check(!residual.formalPhaseIntegrationErrorBound(),"legacy FP tolerance is not promoted to a formal integrator proof");
            check(residual.exactlyZero()||cell.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_PHASE_GEOMETRY_ALIGNMENT),"nonzero geometry discrepancy remains an explicit native-adoption obligation");
        }
    }
    static String snapshot(CausalSpatialJointColumnQuery.Batch batch) {
        return batch.programFingerprint()+"/"+batch.jointPlanFingerprint()+"/"+batch.observerFingerprint()+"/"+batch.policy()+"/"+batch.cells().stream().map(CausalSpatialJointColumnQueryTest::cellSnapshot).toList();
    }
    private static String cellSnapshot(CausalSpatialJointColumnQuery.Cell c) {
        return c.phases()+"/"+rockSnapshot(c.intactRock())+"/"+c.materialResolution()+"/"+c.sediment()+"/"+c.geometryResidual()+"/"+c.unresolvedObligations();
    }
    private static String rockSnapshot(Optional<CausalRockEvolutionCompiler.RockCube> value) {
        return value.map(r->{var p=r.properties();return r.finalGeometryFingerprint()+"/"+r.queryFingerprint()+"/"+p.programFingerprint()
                +"/"+p.historyFingerprint()+"/"+p.x()+"/"+p.y()+"/"+p.z()+"/"+p.referenceMaterial()+"/"+p.normalEnvelope()
                +"/"+Double.toHexString(r.solidCubicMetres())+"/"+Double.toHexString(r.massKg());}).orElse("NO_INTACT_ROCK");
    }
    private static CausalSpatialJointColumnQuery.Limits withWork(long work) {
        return new CausalSpatialJointColumnQuery.Limits(32,4000,200000,10000,200000,POLICY,work);
    }
    private static void cost(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> heights,CausalSpatialJointColumnQuery.Batch expected) {
        for(int i=0;i<4;i++) {
            program.spatialJointCells(x,z,heights,LIMITS).requireComplete();
            CausalSpatialJointColumnQuery.queryAggregateReference(program,x,z,heights,LIMITS).requireComplete();
        }
        var bean=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();long thread=Thread.currentThread().threadId();
        long[] ns=new long[8],bytes=new long[8],referenceNs=new long[8],referenceBytes=new long[8];long work=0,referenceWork=0;
        for(int i=0;i<8;i++) {
            Cost candidate,reference;
            if(i%2==0){reference=costSample(program,x,z,heights,true,bean,thread);candidate=costSample(program,x,z,heights,false,bean,thread);}
            else{candidate=costSample(program,x,z,heights,false,bean,thread);reference=costSample(program,x,z,heights,true,bean,thread);}
            ns[i]=candidate.ns;bytes[i]=candidate.bytes;work=candidate.work;
            referenceNs[i]=reference.ns;referenceBytes[i]=reference.bytes;referenceWork=reference.work;
            check(snapshot(candidate.value).equals(snapshot(expected)),"measured joined observations return identical scientific results");
            check(candidate.value.cells().stream().map(CausalSpatialJointColumnQueryTest::cellSnapshot).toList().equals(
                    reference.value.cells().stream().map(CausalSpatialJointColumnQueryTest::cellSnapshot).toList()),"omitted aggregate calculations preserve all actual phase/rock/source/residual/obligation records");
        }
        check(work<referenceWork,"required-only source route executes strictly less logical work on this positive column");
        System.out.println("SPATIAL_JOINT_CELL_PAIRED_COST reference_ns="+Arrays.toString(referenceNs)+" candidate_ns="+Arrays.toString(ns)
                +" reference_thread_bytes="+Arrays.toString(referenceBytes)+" candidate_thread_bytes="+Arrays.toString(bytes)+" reference_work="+referenceWork+" candidate_work="+work
                +" requested_cells="+heights.size()+" warmup_pairs=4 measured_pairs=8 alternating=true same_cell_facts=true execution_identity_distinct=true includes_phase_source_plan_and_cells_and_spatial_integrals=true upstream_history_compile=false native=false full=false client=false retained_heap=UNMEASURED complete_visible_chunks_per_second=UNMEASURED");
    }
    private record Cost(long ns,long bytes,long work,CausalSpatialJointColumnQuery.Batch value) { }
    private static Cost costSample(CausalRockComponentCompiler.Program program,int x,int z,List<Integer> heights,boolean reference,
                                   com.sun.management.ThreadMXBean bean,long thread) {
        long before=bean.getThreadAllocatedBytes(thread),start=System.nanoTime();
        var result=reference?CausalSpatialJointColumnQuery.queryAggregateReference(program,x,z,heights,LIMITS):program.spatialJointCells(x,z,heights,LIMITS);
        long ns=System.nanoTime()-start,bytes=bean.getThreadAllocatedBytes(thread)-before;
        return new Cost(ns,bytes,result.workConsumed(),result.requireComplete());
    }
    private static void cancellation(java.util.function.Supplier<?> action) {
        var total=new AtomicInteger();PlanningCancellation.run(()->{total.incrementAndGet();return false;},action);
        for(int site:new int[]{1,Math.max(1,total.get()/2),total.get()-1}) {
            var count=new AtomicInteger();rejects(PlanningCancellation.Cancelled.class,
                    ()->PlanningCancellation.run(()->count.incrementAndGet()>=site,action),"early/mid/late joint cancellation propagates");
        }
    }
    private static void ownership(Object object,Set<Object> seen) throws Exception {
        if(object==null||!seen.add(object))return;
        if(object instanceof Optional<?> o){if(o.isPresent())ownership(o.orElseThrow(),seen);return;}
        if(object instanceof Collection<?> c){for(var v:c)ownership(v,seen);return;}
        if(object instanceof Map<?,?> m){for(var e:m.entrySet()){ownership(e.getKey(),seen);ownership(e.getValue(),seen);}return;}
        Class<?> type=object.getClass();if(!type.getName().startsWith("com.geolab."))return;
        check(!(object instanceof CausalRockComponentCompiler.Program)&&!(object instanceof NaturalSparseParentPlan.Result)
                &&!type.getSimpleName().equals("Prepared")&&!type.getSimpleName().equals("FrozenField"),"batch retains no completed program, solver/history/field owner");
        for(var field:type.getDeclaredFields())if(!Modifier.isStatic(field.getModifiers())) {
            check(Modifier.isFinal(field.getModifiers()),"query results retain immutable fields only");field.setAccessible(true);ownership(field.get(object),seen);
        }
    }
    private static void check(boolean value,String reason){checks++;if(!value)throw new AssertionError(reason);}
    private static void rejects(Class<? extends Throwable> type,Runnable action,String reason) {
        try{action.run();}catch(Throwable e){check(type.isInstance(e),reason+": "+e);return;}throw new AssertionError(reason);
    }
}
