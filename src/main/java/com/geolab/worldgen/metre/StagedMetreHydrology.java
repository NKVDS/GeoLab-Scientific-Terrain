package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlan;
import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalInt;

/**
 * Local basin compilation AFTER the final dry metre surface is frozen. Never
 * shifts an old water surface, digs a lake to satisfy exhibit demand, or uses
 * a routing potential as terrain. The basin solver's static recharge/leakage
 * model and conservative block quantization remain explicit teaching proxies.
 *
 * The parent must provide the complete basin support, recharge and all lowest
 * boundary escapes. This class verifies that contract against the dry surface;
 * it does not invent catchment recharge or claim a realized downstream stream,
 * fluid-tick stability, final chunks, player access, or regional 3:2 evidence.
 */
public final class StagedMetreHydrology {
    public static final String VERSION = "metre-final-dry-hydrology-v1";

    public record Outlet(String id, int x, int z, double bedY) {
        public Outlet {
            text(id);
            if (!Double.isFinite(bedY)) throw new IllegalArgumentException("Non-finite outlet bed");
        }
    }

    public record Parent(String id, String conditionsFingerprint, String dryFingerprint,
                         int seedX, int seedZ, List<Outlet> outlets,
                         StaticBasinSolver.WaterBudget budget) {
        public Parent {
            text(id); text(conditionsFingerprint); text(dryFingerprint);
            java.util.Objects.requireNonNull(budget);
            outlets = List.copyOf(outlets).stream().sorted(Comparator.comparing(Outlet::id)).toList();
            var ids = new HashSet<String>();
            var positions = new HashSet<StaticBasinSolver.Cell>();
            for (Outlet outlet : outlets) {
                if (!ids.add(outlet.id) || !positions.add(new StaticBasinSolver.Cell(outlet.x, outlet.z)))
                    throw new IllegalArgumentException("Duplicate shared basin outlet");
            }
        }
    }

    public enum Failure { SEARCH_EXHAUSTED_UNKNOWN, INVALID_PARENT, SUBSTRATE_MISMATCH, UNRESOLVED_BOUNDARY }
    public static final class CompilationFailure extends IllegalStateException {
        private final Failure reason;
        private CompilationFailure(Failure reason, String detail) {
            super(reason + ": " + detail); this.reason = reason;
        }
        public Failure reason() { return reason; }
    }

    public record Witness(String fingerprint, String dryFingerprint, String parentId,
                          StaticBasinSolver.State state, int columns, double continuousWaterVolume,
                          double netRecharge, double surfaceOutflow, double groundwaterOutflow,
                          long quantizedWaterBlocks, String scope) {}

    /** Water occupies solidTopY+1 .. firstAirY-1; empty means no standing water. */
    public record Column(int solidTopY, OptionalInt waterFirstAirY, int topWaterLevel) {
        public Column(int solidTopY,OptionalInt waterFirstAirY){this(solidTopY,waterFirstAirY,0);}
        public Column {
            java.util.Objects.requireNonNull(waterFirstAirY);
            if (waterFirstAirY.isPresent() && (long) waterFirstAirY.getAsInt() <= (long) solidTopY + 1)
                throw new IllegalArgumentException("Water must fit above the frozen solid surface");
            if(topWaterLevel<0||topWaterLevel>7||waterFirstAirY.isEmpty()&&topWaterLevel!=0)throw new IllegalArgumentException("Invalid vanilla water level");
        }
    }

    private final StagedMetrePatch dry;
    private final Parent parent;
    private final StaticBasinSolver.Result solution;
    private record Component(Parent parent,StaticBasinSolver.Result solution,StaticBasinSolver.BlockWater blocks) {}
    private final List<Component> components;
    private final SpatialMetreMaterialLedger materials;
    private final int[] waterFirstAir;
    private final Witness witness;
    private final MetreGenerationEvents.Lineage materialTrace;
    private final MetreSurfaceFlowCompiler.Result surfaceFlow;
    private final boolean visibleFlow;

    private StagedMetreHydrology(StagedMetrePatch dry,List<Component> components,SpatialMetreMaterialLedger materials,
                                 int[] waterFirstAir,Witness witness) {
        this(dry,components,materials,waterFirstAir,witness,null);
    }
    private StagedMetreHydrology(StagedMetrePatch dry,List<Component> components,SpatialMetreMaterialLedger materials,
                                 int[] waterFirstAir,Witness witness,MetreGenerationEvents.Lineage materialTrace) {
        this(dry,components,materials,waterFirstAir,witness,materialTrace,null);
    }
    private StagedMetreHydrology(StagedMetrePatch dry,List<Component> components,SpatialMetreMaterialLedger materials,
            int[] waterFirstAir,Witness witness,MetreGenerationEvents.Lineage materialTrace,MetreSurfaceFlowCompiler.Result surfaceFlow) {
        this(dry,components,materials,waterFirstAir,witness,materialTrace,surfaceFlow,false);
    }
    private StagedMetreHydrology(StagedMetrePatch dry,List<Component> components,SpatialMetreMaterialLedger materials,
            int[] waterFirstAir,Witness witness,MetreGenerationEvents.Lineage materialTrace,MetreSurfaceFlowCompiler.Result surfaceFlow,boolean visibleFlow) {
        this.visibleFlow=visibleFlow;
        this.surfaceFlow=surfaceFlow;
        this.dry=dry;this.components=List.copyOf(components);this.materials=materials;
        this.parent=components.isEmpty()?null:components.get(0).parent();this.solution=components.isEmpty()?null:components.get(0).solution();
        this.waterFirstAir=waterFirstAir.clone();this.witness=witness;
        this.materialTrace=materialTrace;
    }
    public static StagedMetreHydrology compile(StagedMetrePatch dry,Parent parent,int maximumColumns) {
        return compileBasins(dry,null,List.of(parent),maximumColumns,1,maximumColumns);
    }
    /** Solve on the deposited final bed without relabelling bedrock as deposits. */
    public static StagedMetreHydrology compile(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,Parent parent,int maximumColumns) {
        return compileBasins(dry,materials,List.of(parent),maximumColumns,1,maximumColumns);
    }

    /** Candidate-private, single-threaded reuse of an exact final bed during budget closure. */
    public static final class BudgetSeries {
        private final StagedMetrePatch dry;
        private final SpatialMetreMaterialLedger materials;
        private final int maximumColumns;
        private StaticBasinSolver.Grid grid;
        private StaticBasinSolver.PreparedGeometry geometry;
        private int seed = -1;
        private int geometryPreparations;

        private BudgetSeries(StagedMetrePatch dry, SpatialMetreMaterialLedger materials, int maximumColumns) {
            this.dry = java.util.Objects.requireNonNull(dry);
            this.materials = materials;
            this.maximumColumns = maximumColumns;
        }

        public synchronized StagedMetreHydrology compile(Parent parent) {
            com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            var result = compileBasins(dry, materials, List.of(parent), maximumColumns, 1, maximumColumns, this);
            com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            return result;
        }

        public int geometryPreparations() { return geometryPreparations; }
        public long retainedArrayBytes() { return grid == null ? 0 : (long) grid.size() * Double.BYTES
                + (geometry == null ? 0 : geometry.retainedArrayBytes()); }

        private StaticBasinSolver.Result solve(int nextSeed, BitSet approved, StaticBasinSolver.WaterBudget budget) {
            if (geometry == null) {
                var prepared = StaticBasinSolver.prepareGeometry(grid, nextSeed);
                seed = nextSeed;
                geometry = prepared;
                geometryPreparations++;
            } else if (seed != nextSeed) {
                throw fail(Failure.INVALID_PARENT, "Budget series seed changed; prepare a new exact geometry");
            }
            return geometry.solve(approved, budget);
        }
    }

    public static BudgetSeries budgetSeries(StagedMetrePatch dry, SpatialMetreMaterialLedger materials, int maximumColumns) {
        return new BudgetSeries(dry, materials, maximumColumns);
    }
    /** Independently supplied heads/budgets for disjoint standing-water components.
     * Connected wet support must be supplied once with a shared head/budget;
     * overlapping continuous components are rejected, never counted twice.
     * Internal lobes connected above a saddle are discovered by one solve(). */
    public static StagedMetreHydrology compileBasins(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,
                List<Parent> input,int maximumColumns,int maximumBasins,long maximumCellVisits) {
        return compileBasins(dry,materials,input,maximumColumns,maximumBasins,maximumCellVisits,null);
    }
    private static StagedMetreHydrology compileBasins(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,
                List<Parent> input,int maximumColumns,int maximumBasins,long maximumCellVisits,BudgetSeries series) {
        java.util.Objects.requireNonNull(dry);input=List.copyOf(input);
        if(materials!=null&&!materials.binds(dry))throw fail(Failure.SUBSTRATE_MISMATCH,"Final bed materials belong to another dry surface");
        var bounds=dry.bounds();long count=(long)bounds.width()*bounds.depth();
        if(maximumColumns<1||count>maximumColumns||count>StaticBasinSolver.MAX_NATIVE_CELLS
                ||maximumBasins<1||input.isEmpty()||input.size()>maximumBasins||maximumBasins>64
                ||maximumCellVisits<1||count>maximumCellVisits/input.size())
            throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN,"Complete final-bed basin solve exceeds fixed metre/component budget");
        if(bounds.width()<3||bounds.depth()<3)throw fail(Failure.INVALID_PARENT,"Complete basin support needs an interior and boundary");
        StaticBasinSolver.Grid grid = series == null ? null : series.grid;
        if (grid == null) {
            double[] bed=new double[(int)count];
            for(int z=0;z<bounds.depth();z++)for(int x=0;x<bounds.width();x++){
                int ax=bounds.minX()+x,az=bounds.minZ()+z;
                bed[z*bounds.width()+x]=materials==null?dry.stagedHeight(ax,az):materials.finalSurfaceY(dry,ax,az);
                if(dry.lineage().isPresent())dry.lineage().orElseThrow().environment().requireNatural(bed[z*bounds.width()+x]);
            }
            grid=new StaticBasinSolver.Grid(bounds.width(),bounds.depth(),bounds.minX(),bounds.minZ(),1,bed,Math.min(maximumColumns,StaticBasinSolver.MAX_NATIVE_CELLS));
            if (series != null) series.grid = grid;
        }
        var ids=new HashSet<String>();var seeds=new HashSet<Integer>();var wet=new BitSet((int)count);
        var components=new java.util.ArrayList<Component>();int[] firstAir=new int[(int)count];java.util.Arrays.fill(firstAir,Integer.MIN_VALUE);
        double volume=0,recharge=0,surface=0,groundwater=0;long blocks=0;
        for(var p:input.stream().sorted(Comparator.comparing(Parent::id)).toList()){
            if(!p.dryFingerprint().equals(dry.witness().patchFingerprint()))throw fail(Failure.SUBSTRATE_MISMATCH,"Dry geometry changed; re-plan water");
            if(dry.lineage().isPresent()&&!p.conditionsFingerprint().equals(dry.lineage().orElseThrow().environment().fingerprint()))
                throw fail(Failure.INVALID_PARENT,"Water budget belongs to another shared environment");
            int seed=index(bounds,p.seedX(),p.seedZ());
            if(!ids.add(p.id())||!seeds.add(seed)||grid.boundary(seed))throw fail(Failure.INVALID_PARENT,"Duplicate basin or non-interior seed");
            var approved=new BitSet((int)count);
            for(var outlet:p.outlets()){
                int i=index(bounds,outlet.x(),outlet.z());
                if(!grid.boundary(i))throw fail(Failure.INVALID_PARENT,"Outlet is not an actual boundary cell");
                if(Double.compare(grid.bed(i),outlet.bedY())!=0)throw fail(Failure.SUBSTRATE_MISMATCH,"Outlet differs from final deposited bed");
                approved.set(i);
            }
            var solved=series==null?StaticBasinSolver.solve(grid,seed,approved,p.budget()):series.solve(seed,approved,p.budget());
            if(solved.state()==StaticBasinSolver.State.UNRESOLVED_BOUNDARY)throw fail(Failure.UNRESOLVED_BOUNDARY,"Lowest escape missing or standing water reaches unsampled support");
            if(wet.intersects(solved.waterCells()))throw fail(Failure.INVALID_PARENT,"Connected lake supplied twice; use one head and one independently accounted budget");
            wet.or(solved.waterCells());var quantized=StaticBasinSolver.realizeBlocks(grid,solved);
            if(dry.lineage().isPresent()&&quantized.hasWater())dry.lineage().orElseThrow().environment().requireNatural(quantized.firstAirY()-1);
            var occupied=quantized.columns();for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1))firstAir[i]=quantized.firstAirY();
            components.add(new Component(p,solved,quantized));volume+=solved.volume();recharge+=p.budget().netRecharge();
            surface+=solved.surfaceOutflow();groundwater+=solved.groundwaterOutflow();blocks=Math.addExact(blocks,quantized.waterBlocks());
        }
        if(!Double.isFinite(volume+recharge+surface+groundwater))throw fail(Failure.INVALID_PARENT,"Aggregate water budget overflow");
        String identity=components.size()==1?fingerprint(components.get(0).parent()):MetreGenerationEvents.digest("native-multiple-basins-v1",components.stream().map(c->fingerprint(c.parent())).toList().toString());
        if(materials!=null)identity=MetreGenerationEvents.digest(identity,materials.fingerprint());
        var state=components.size()==1?components.get(0).solution().state():StaticBasinSolver.State.COMPOSITE;
        var witness=new Witness(identity,dry.witness().patchFingerprint(),components.stream().map(c->c.parent().id()).collect(java.util.stream.Collectors.joining("+")),state,(int)count,volume,recharge,surface,groundwater,blocks,
                "final_bed_one_metre_basin_not_world_blocks_or_fluid_ticks;materials="+(materials==null?"bare":materials.fingerprint())+";components="+components.stream().map(c->c.solution().state()).toList());
        return new StagedMetreHydrology(dry,components,materials,firstAir,witness);
    }
    public void requireMaterials(SpatialMetreMaterialLedger ledger) {
        if(ledger!=null&&!ledger.binds(dry)||materials!=null&&(ledger==null||!materials.fingerprint().equals(ledger.fingerprint()))
                ||materials==null&&ledger!=null&&!ledger.deposits().isEmpty())
            throw new IllegalArgumentException("SUBSTRATE_MISMATCH: Water must be recomputed on this exact final material bed");
    }
    public java.util.Optional<SpatialMetreMaterialLedger> finalBedMaterials(){return java.util.Optional.ofNullable(materials);}
    /** Retain executed sediment/source dependencies in the final water DAG. */
    public StagedMetreHydrology withMaterialTrace(MetreGenerationEvents.Lineage trace) {
        if(surfaceFlow!=null)throw new IllegalArgumentException("Materials must be frozen before surface flow");
        var p=dry.lineage().orElseThrow();
        if(materials==null||trace==null||trace.current().stage()!=MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT
                ||!trace.current().artifactFingerprint().equals(materials.fingerprint())
                ||!trace.environment().fingerprint().equals(p.environment().fingerprint())
                ||trace.nodes().stream().noneMatch(n->n.id().equals(p.focus())))
            throw new IllegalArgumentException("Water material trace must describe this final dry bed and ledger");
        return new StagedMetreHydrology(dry,components,materials,waterFirstAir,witness,trace);
    }
    /** Adds stream occupancy without crediting the lake discharge a second time. */
    public StagedMetreHydrology withSurfaceFlow(MetreSurfaceFlowCompiler.Result flow) {
        if(surfaceFlow!=null||!flow.dry().witness().patchFingerprint().equals(dry.witness().patchFingerprint())
                ||flow.standing().isEmpty()||!flow.standing().orElseThrow().witness().fingerprint().equals(witness.fingerprint()))
            throw new IllegalArgumentException("Stale or repeated surface flow");
        requireMaterials(flow.materials());var b=dry.bounds();int[] tops=waterFirstAir.clone();long blocks=0;
        for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
            int i=index(b,x,z);tops[i]=Math.max(tops[i],flow.firstAir(x,z));
            double bed=materials==null?dry.stagedHeight(x,z):materials.finalSurfaceY(dry,x,z);
            if(tops[i]!=Integer.MIN_VALUE)blocks+=(long)tops[i]-(long)Math.floor(bed)-1;
        }
        var w=new Witness(MetreGenerationEvents.digest(witness.fingerprint(),flow.fingerprint()),witness.dryFingerprint(),witness.parentId(),witness.state(),witness.columns(),witness.continuousWaterVolume(),witness.netRecharge(),witness.surfaceOutflow(),witness.groundwaterOutflow(),blocks,witness.scope()+";surface_flow_voxels_not_lake_storage_or_fluid_ticks");
        return new StagedMetreHydrology(dry,components,materials,tops,w,materialTrace,flow);
    }
    public java.util.Optional<MetreSurfaceFlowCompiler.Result> surfaceFlow(){return java.util.Optional.ofNullable(surfaceFlow);}
    /** V3 disjoint parent streams beside a locally owned off-channel lake.
     * Lake rates remain lake rates; stream throughput has its own receipts. */
    public StagedMetreHydrology withParentFlow(MetreSurfaceFlowCompiler.Result flow) {
        if(surfaceFlow!=null||flow.standing().isPresent()||!flow.dry().witness().patchFingerprint().equals(dry.witness().patchFingerprint())
                ||flow.reaches().stream().anyMatch(r->r.supply().origin()!=MetreSurfaceFlowCompiler.Origin.PARENT_RUNOFF))
            throw new IllegalArgumentException("Disjoint exact parent flow required");
        requireMaterials(flow.materials());var b=dry.bounds();int[] tops=waterFirstAir.clone();long blocks=0;
        for(int z=b.minZ();z<(long)b.minZ()+b.depth();z++)for(int x=b.minX();x<(long)b.minX()+b.width();x++) {
            int i=index(b,x,z);var column=flow.visibleColumn(x,z);
            if(column.isPresent()) {
                if(tops[i]!=Integer.MIN_VALUE)throw new IllegalArgumentException("Parent stream intersects locally owned lake");
                tops[i]=column.orElseThrow().firstAirY();
            }
            if(tops[i]!=Integer.MIN_VALUE)blocks+=tops[i]-(long)Math.floor(materials.finalSurfaceY(dry,x,z))-1;
        }
        var w=new Witness(MetreGenerationEvents.digest("disjoint-parent-lake-v1",witness.fingerprint(),flow.fingerprint()),witness.dryFingerprint(),witness.parentId(),witness.state(),witness.columns(),witness.continuousWaterVolume(),witness.netRecharge(),witness.surfaceOutflow(),witness.groundwaterOutflow(),blocks,witness.scope()+";disjoint_parent_streams_separate_throughput");
        return new StagedMetreHydrology(dry,components,materials,tops,w,materialTrace,flow,true);
    }
    /** No dummy lake, invented basin head or lake-storage credit. This route
     * carries audited parent runoff as surface throughput only. */
    public static StagedMetreHydrology flowOnly(MetreSurfaceFlowCompiler.Result flow,boolean visible) {
        if(flow.standing().isPresent())throw new IllegalArgumentException("Use withSurfaceFlow for lake overflow");
        var dry=flow.dry();var b=dry.bounds();int n=Math.multiplyExact(b.width(),b.depth());int[] tops=new int[n];
        long blocks=0;double supplied=0,lost=0,delivered=0;
        for(var r:flow.reaches()){supplied+=r.input();lost+=r.lost();delivered+=r.delivered();}
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
            int ax=b.minX()+x,az=b.minZ()+z,i=z*b.width()+x;
            tops[i]=visible?flow.visibleColumn(ax,az).map(VanillaWaterColumn::firstAirY).orElse(Integer.MIN_VALUE):flow.firstAir(ax,az);
            if(tops[i]!=Integer.MIN_VALUE)blocks+=tops[i]-(long)Math.floor(flow.materials().finalSurfaceY(dry,ax,az))-1;
        }
        var witness=new Witness(MetreGenerationEvents.digest("flow-only-v1",flow.fingerprint(),visible?VanillaWaterColumn.VERSION:"legacy-full-cells"),dry.witness().patchFingerprint(),"parent-surface-runoff",StaticBasinSolver.State.COMPOSITE,n,0,supplied,delivered,lost,blocks,
                "surface_throughput_only_no_lake_storage;voxel_approximation="+visible+";fluid_ticks_not_certified");
        return new StagedMetreHydrology(dry,List.of(),flow.materials(),tops,witness,null,flow,visible);
    }
    public java.util.Optional<MetreGenerationEvents.Lineage> lineage() {
        return dry.lineage().map(p->{var base=materials==null?MetreGenerationEvents.append(p,MetreGenerationEvents.Stage.WATER,witness.fingerprint())
                :MetreGenerationEvents.append(p,MetreGenerationEvents.Stage.WATER,witness.fingerprint(),materialTrace==null?MetreGenerationEvents.append(p,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,materials.fingerprint()):materialTrace);
            return surfaceFlow==null?base:MetreGenerationEvents.append(base,MetreGenerationEvents.Stage.WATER,witness.fingerprint(),surfaceFlow.lineage());});
    }
    public StagedMetrePatch dry(){return dry;}
    public Parent parent(){if(components.size()!=1)throw new IllegalStateException("Use parents() for multi-basin hydrology");return parent;}
    public List<Parent> parents(){return components.stream().map(Component::parent).toList();}
    public Witness witness(){return witness;}
    public StaticBasinSolver.Result solution(){if(components.size()!=1)throw new IllegalStateException("Use solutions() for multi-basin hydrology");return solution;}
    public List<StaticBasinSolver.Result> solutions(){return components.stream().map(Component::solution).toList();}
    public String geometryRelation(){return "geolab:staged-metre-hydrology/"+witness.fingerprint();}
    /** Geometry is always relative to the final solid bed; deposited solids are retained separately. */
    public Column stagedColumn(int x,int z) {
        int i=index(dry.bounds(),x,z);double surface=materials==null?dry.stagedHeight(x,z):materials.finalSurfaceY(dry,x,z);
        int level=visibleFlow?surfaceFlow.visibleColumn(x,z).map(VanillaWaterColumn::topLevel).orElse(0):0;
        return new Column(Math.toIntExact((long)Math.floor(surface)),waterFirstAir[i]==Integer.MIN_VALUE?OptionalInt.empty():OptionalInt.of(waterFirstAir[i]),level);
    }

    /** Both dry and water fingerprints AND the combined witness must be approved. */
    public Reader approvedReader(WorldRecipe world, ExhibitSelection.Contract contract,
                                 ApprovedPlanProvider provider, String planId) {
        if (world == null || contract == null || provider == null || planId == null || planId.isBlank())
            throw new IllegalArgumentException("Missing water planning context");
        var recipe = world.selectionRecipe();
        if (recipe.modelMetresPerBlock() != 1 || dry.witness().minSurface() < recipe.minY()
                || dry.witness().maxSurface() >= recipe.maxYExclusive())
            throw new IllegalArgumentException("Final dry/water support does not fit the metre recipe envelope");
        return provider.withApprovalRead(() -> {
            ApprovedPlan plan = approved(world, contract, provider);
            var candidate = plan.candidateFor(planId);
            if (!candidate.outcome().relations().contains(dry.geometryRelation())
                    || !candidate.outcome().relations().contains(geometryRelation()))
                throw new IllegalStateException("Approved candidate has another dry/water geometry");
            var record = plan.witnessRecords().get(planId);
            if (record == null || !record.summary().equals(witness.toString()))
                throw new IllegalStateException("Approved witness does not describe this final dry/water pair");
            return new Reader(world, contract, provider, planId, plan.approvalFingerprint());
        });
    }

    public final class Reader {
        private final WorldRecipe world;
        private final ExhibitSelection.Contract contract;
        private final ApprovedPlanProvider provider;
        private final String planId, approvalFingerprint;
        private Reader(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
                       String planId, String approvalFingerprint) {
            this.world = world; this.contract = contract; this.provider = provider;
            this.planId = planId; this.approvalFingerprint = approvalFingerprint;
        }
        public String planId() { return planId; }
        public String approvalFingerprint() { return approvalFingerprint; }
        public Column column(int x, int z) {
            return provider.withApprovalRead(() -> {
                var plan = approved(world, contract, provider);
                if (!approvalFingerprint.equals(plan.approvalFingerprint()))
                    throw new IllegalStateException("Approval changed after final dry/water binding");
                return stagedColumn(x, z);
            });
        }
    }

    private static ApprovedPlan approved(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider) {
        var read = provider.consume(world, contract);
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
            throw new IllegalStateException("Metre hydrology blocked: " + read.status() + " " + read.detail());
        return read.plan().orElseThrow();
    }

    private static int index(StagedMetrePatch.Bounds b, int x, int z) {
        long dx = (long) x - b.minX(), dz = (long) z - b.minZ();
        if (dx < 0 || dz < 0 || dx >= b.width() || dz >= b.depth())
            throw fail(Failure.INVALID_PARENT, "Outside final dry support; no extrapolation");
        return (int) (dz * b.width() + dx);
    }
    private static String fingerprint(Parent p) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(VERSION, p.id, p.conditionsFingerprint, p.dryFingerprint,
                    Integer.toString(p.seedX), Integer.toString(p.seedZ),
                    Double.toHexString(p.budget.netRecharge()), Double.toHexString(p.budget.leakConductance()),
                    Double.toHexString(p.budget.receivingHead()), Integer.toString(p.outlets.size()))) add(digest, value);
            for (Outlet outlet : p.outlets) {
                add(digest, outlet.id); add(digest, Integer.toString(outlet.x));
                add(digest, Integer.toString(outlet.z)); add(digest, Double.toHexString(outlet.bedY));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void add(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing parent identity");
    }
    private static CompilationFailure fail(Failure reason, String detail) { return new CompilationFailure(reason, detail); }
}
