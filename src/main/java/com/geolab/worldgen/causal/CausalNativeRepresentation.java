package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit game representation of the CURRENT conservative source owner.
 * Physical parcels and game cubes are separate quantities. Signed display
 * residuals never issue stock credits, grains, water forcing or world authority.
 * Whole batches preflight before any result escapes; no mutable native storage
 * or upstream compiler/solver is retained. Existing pure executors are unchanged.
 */
public final class CausalNativeRepresentation {
    public static final String VERSION = "integral-solid-water-air-majority-source-mixture-v1";
    public static final String EXECUTOR = "selected-source-accounted-game-cell-plan-v1";
    private static final int MAGIC = 0x474E5250, FORMAT = 1, MAX_TEXT = 512;
    private static final ExactRational ZERO = rational(0), ONE = rational(1);
    private CausalNativeRepresentation() { }

    public enum SedimentMode { ABSENT, UNSORTED_SOURCE_MIXTURE_PROXY }
    /** A block ID is an EXPLICIT visual choice, never a derived grain class.
     * The native mapper must additionally prove a registered solid, nonfluid,
     * nonfalling, nonticking state. No clay/mineral/organic claim is inferred. */
    public record SedimentDeclaration(SedimentMode mode, String declarationId, String blockId) {
        public SedimentDeclaration {
            Objects.requireNonNull(mode); Objects.requireNonNull(declarationId); Objects.requireNonNull(blockId);
            if (mode == SedimentMode.ABSENT) {
                if (!declarationId.isEmpty() || !blockId.isEmpty()) throw new IllegalArgumentException("Absent sediment has no appearance declaration");
            } else {
                textId(declarationId);
                if (blockId.length() > MAX_TEXT || !blockId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                        || Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:water", "minecraft:lava").contains(blockId))
                    throw new IllegalArgumentException("Explicit solid sediment proxy ID required");
            }
        }
        public static SedimentDeclaration absent() { return new SedimentDeclaration(SedimentMode.ABSENT, "", ""); }
        public static SedimentDeclaration unsortedProxy(String declarationId, String blockId) {
            return new SedimentDeclaration(SedimentMode.UNSORTED_SOURCE_MIXTURE_PROXY, declarationId, blockId);
        }
        public boolean grainSortingResolved() { return false; }
    }
    public record Declaration(String policyVersion, SedimentDeclaration sediment) {
        public Declaration {
            if (!VERSION.equals(policyVersion)) throw new IllegalArgumentException("Unsupported native representation policy");
            Objects.requireNonNull(sediment);
        }
        public String fingerprint() { return GeologicalHistory.digest(EXECUTOR, policyVersion, sediment.mode().name(), sediment.declarationId(), sediment.blockId()); }
    }
    public record Limits(CausalConservativeJointColumnQuery.Limits query,
                         CausalConservativeJointColumnQuery.SourceRefinement rockRefinement,
                         int maximumCells, int maximumSourceEntries, int maximumRationalBits, long maximumWork) {
        public Limits {
            Objects.requireNonNull(query); Objects.requireNonNull(rockRefinement);
            if (maximumCells < 1 || maximumCells > 256 * TallWorldSpec.HEIGHT
                    || maximumSourceEntries < 1 || maximumSourceEntries > 16_777_216
                    || maximumRationalBits < 128 || maximumRationalBits > 16384 || maximumWork < 1)
                throw new IllegalArgumentException("Bounded native representation required");
        }
    }
    /** Exact rational endpoints, including the exact binary values of source
     * integration bounds. A nonzero width remains uncertainty, not exact mass. */
    public record Interval(ExactRational lower, ExactRational upper) {
        public Interval { Objects.requireNonNull(lower); Objects.requireNonNull(upper); if (compareUnchecked(lower, upper) > 0) throw new IllegalArgumentException("Reversed representation interval"); }
        public boolean exact() { return lower.equals(upper); }
        public boolean independentlySpendableEndpoints() { return false; }
    }
    public enum Material { ROCK, SEDIMENT_PROXY, WATER, AIR }
    public record Visual(Material material, Optional<GeologicalMaterial> rock, String sedimentBlockId) {
        public Visual {
            Objects.requireNonNull(material); Objects.requireNonNull(rock); Objects.requireNonNull(sedimentBlockId);
            if ((material == Material.ROCK) != rock.isPresent() || (material == Material.SEDIMENT_PROXY) != !sedimentBlockId.isEmpty())
                throw new IllegalArgumentException("Visual representation contradicts its declared material");
        }
    }
    public record PhaseAmounts(ExactRational substrateM3, ExactRational sedimentM3, ExactRational openM3,
                              Interval waterM3, Interval airM3, ExactRational totalM3) { }
    /** One source material may occur in several proved source boxes. Grouping
     * uses the complete material identity; provenance is never inferred from color. */
    public record RockSource(String id, GeologicalMaterial material, ExactRational bulkM3,
                             ExactRational solidM3, ExactRational poreM3, ExactRational massKg,
                             ExactRational representedSolidM3, ExactRational representedMassKg,
                             ExactRational solidResidualM3, ExactRational massResidualKg) { }
    public record SedimentSource(SparseSpatialSedimentStratigraphy.Event event, String id,
                                 GeologicalMaterial sourceRock, Interval solidM3, Interval massKg,
                                 Interval representedSolidM3, Interval representedMassKg,
                                 Interval solidResidualM3, Interval massResidualKg) { }
    /** Signed native bulk minus continuous bulk, preserving water/air head
     * anticorrelation through the raw receipt and shared head-vector identity. */
    public record Residuals(ExactRational substrateM3, ExactRational sedimentM3,
                            Interval waterM3, Interval airM3) {
        public boolean stockCredit() { return false; }
    }
    public static final class Cell {
        private final int x, y, z;
        private final Visual visual;
        private final PhaseAmounts phases;
        private final List<RockSource> rocks;
        private final List<SedimentSource> sediment;
        private final Residuals residuals;
        private final CausalConservativeJointColumnQuery.Cell receipt;
        private Cell(int x, int z, Visual visual, PhaseAmounts phases, List<RockSource> rocks,
                     List<SedimentSource> sediment, Residuals residuals, CausalConservativeJointColumnQuery.Cell receipt) {
            this.x=x; this.y=receipt.y(); this.z=z; this.visual=visual; this.phases=phases;
            this.rocks=List.copyOf(rocks); this.sediment=List.copyOf(sediment); this.residuals=residuals; this.receipt=receipt;
        }
        public int x() { return x; } public int y() { return y; } public int z() { return z; }
        public Visual visual() { return visual; } public PhaseAmounts phases() { return phases; }
        public List<RockSource> rockSources() { return rocks; } public List<SedimentSource> sedimentSources() { return sediment; }
        public List<SparseSpatialSedimentStratigraphy.ExactLayerGeometry> sedimentLayers() { return receipt.phaseAndSources().sedimentSources().orElseThrow().layers(); }
        public Map<String,SparseConservativeBasinPhaseFootprint.PoolWater> waterByPool() { return receipt.phaseAndSources().waterByPool(); }
        public Residuals residuals() { return residuals; }
        /** Original immutable integration/source certificates, including zero
         * occupied unknown boxes. No source interval endpoints are spent. */
        public CausalConservativeJointColumnQuery.Cell sourceReceipt() { return receipt; }
        public boolean sourceAccountedRepresentationResolved() { return true; }
        public boolean nativeStockTransferred() { return false; }
        public boolean grainSortingResolved() { return false; }
        public boolean globalStockSpent() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public static final class Plan {
        private final String program, surface, water, fingerprint, correlation;
        private final int x,z,firstY;
        private final Declaration declaration;
        private final List<Cell> cells;
        private final Map<String,SparseConservativeBasinPhaseFootprint.PoolObservation> pools;
        private final long bytes;
        private Plan(CausalJointCapabilityCompiler.Program source, int x, int z, int firstY, Declaration declaration,
                     List<Cell> cells, Map<String,SparseConservativeBasinPhaseFootprint.PoolObservation> pools,
                     String correlation, List<String> receipts, long bytes) {
            program=source.fingerprint(); surface=source.surface().fingerprint(); water=source.requireWater().fingerprint();
            this.x=x; this.z=z; this.firstY=firstY; this.declaration=declaration; this.cells=List.copyOf(cells);
            this.pools=Collections.unmodifiableMap(new TreeMap<>(pools)); this.correlation=correlation; this.bytes=bytes;
            fingerprint=GeologicalHistory.digest(EXECUTOR,program,surface,water,declaration.fingerprint(),
                    Integer.toString(x),Integer.toString(z),Integer.toString(firstY),Integer.toString(cells.size()),correlation,receipts.toString());
        }
        public String programFingerprint() { return program; } public String surfaceFingerprint() { return surface; }
        public String waterFingerprint() { return water; } public String fingerprint() { return fingerprint; }
        public String headVectorCorrelationFingerprint() { return correlation; }
        public int x() { return x; } public int z() { return z; } public int firstY() { return firstY; }
        public Declaration declaration() { return declaration; } public List<Cell> cells() { return cells; }
        public Map<String,SparseConservativeBasinPhaseFootprint.PoolObservation> observedPools() { return pools; }
        /** Conservative owned-graph reservation, not a heap measurement. */
        public long retainedBytesEstimate() { return bytes; }
        public boolean residualsSpendable() { return false; } public boolean globalStockSpent() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public static final class BatchPlan {
        private final int x,z;
        private final List<Integer> sections;
        private final List<Plan> windows;
        private final Declaration declaration;
        private final String program,surface,water,fingerprint;
        private final long bytes;
        private BatchPlan(CausalJointCapabilityCompiler.Program source,int x,int z,List<Integer> sections,List<Plan> windows,Declaration declaration,long bytes) {
            this.x=x;this.z=z;this.sections=List.copyOf(sections);this.windows=List.copyOf(windows);this.declaration=declaration;this.bytes=bytes;
            program=source.fingerprint();surface=source.surface().fingerprint();water=source.requireWater().fingerprint();
            fingerprint=GeologicalHistory.digest(EXECUTOR,"complete-chunk-section-batch",program,declaration.fingerprint(),Integer.toString(x),Integer.toString(z),
                    sections.toString(),windows.stream().map(Plan::fingerprint).toList().toString());
        }
        public int chunkX(){return x;} public int chunkZ(){return z;} public List<Integer> sectionYs(){return sections;}
        public List<Plan> windows(){return windows;} public Declaration declaration(){return declaration;}
        public String programFingerprint(){return program;} public String surfaceFingerprint(){return surface;}
        public String waterFingerprint(){return water;} public String fingerprint(){return fingerprint;}
        public long retainedBytesEstimate(){return bytes;} public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Plan> plan,String reason,long workConsumed) {
        public Plan requireComplete(){return plan.orElseThrow(()->new IllegalStateException("UNKNOWN native representation: "+reason));}
    }
    public record BatchOutcome(Optional<BatchPlan> plan,String reason,long workConsumed) {
        public BatchPlan requireComplete(){return plan.orElseThrow(()->new IllegalStateException("UNKNOWN native representation batch: "+reason));}
    }

    /** Integral majority among solid, water, air. A winner must dominate all
     * rivals for EVERY value of their certified bounds. Exact ties use solid,
     * then water, then air. Solid appearance uses its larger substrate/deposit
     * volume; rock appearance uses the largest proved occupied material volume.
     * These are explicitly lossy game choices, never whole-cell physical facts. */
    public static Outcome compileWindow(CausalJointCapabilityCompiler.Program source,int x,int z,int firstY,int count,
                                        Declaration declaration,Limits limits) {
        Objects.requireNonNull(source);Objects.requireNonNull(declaration);Objects.requireNonNull(limits);
        var work=new Work(limits);try {
            validateWindow(x,z,firstY,count);
            if(count>limits.maximumCells()||count>limits.query().cells().maximumCells())throw new Halt("CELL_LIMIT");
            var plan=window(source,x,z,firstY,count,declaration,limits,work);
            work.add(1);PlanningCancellation.checkpoint();return new Outcome(Optional.of(plan),"NONE",work.used);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.getMessage(),work.used);}
    }
    /** Canonical Y order, then Z/X columns. Adjacent requested sections share
     * query windows up to the selected query cap. All 256 columns preflight;
     * failure/cancellation exposes no prefix, no stock or mutable native owner. */
    public static BatchOutcome compileChunkSections(CausalJointCapabilityCompiler.Program source,int chunkX,int[] sectionYs,int chunkZ,
                                                   Declaration declaration,Limits limits) {
        Objects.requireNonNull(source);Objects.requireNonNull(sectionYs);Objects.requireNonNull(declaration);Objects.requireNonNull(limits);
        var work=new Work(limits);try {
            if(sectionYs.length<1||sectionYs.length>TallWorldSpec.HEIGHT/16)throw new IllegalArgumentException("One to 512 sections required");
            if(4096L*sectionYs.length>limits.maximumCells())throw new Halt("CELL_LIMIT");
            int minX=Math.multiplyExact(chunkX,16),minZ=Math.multiplyExact(chunkZ,16);
            work.add(1L+sectionYs.length);int[] requested=sectionYs.clone();Arrays.sort(requested);
            var sections=new ArrayList<Integer>(requested.length);
            for(int i=0;i<requested.length;i++) {
                validateWindow(minX,minZ,Math.multiplyExact(requested[i],16),16);
                validateWindow(Math.addExact(minX,15),Math.addExact(minZ,15),Math.multiplyExact(requested[i],16),16);
                if(i>0&&requested[i]==requested[i-1])throw new IllegalArgumentException("Duplicate native section");
                sections.add(requested[i]);
            }
            var windows=new ArrayList<Plan>();long bytes=256L+4L*sections.size();
            for(int column=0;column<256;column++)for(int index=0;index<requested.length;) {
                int low=requested[index]*16,high=low+16;index++;
                while(index<requested.length&&requested[index]*16==high&&high-low+16<=limits.query().cells().maximumCells()) {
                    high+=16;index++;
                }
                for(int first=low;first<high;) {
                    int count=Math.min(high-first,limits.query().cells().maximumCells());
                    var plan=window(source,minX+column%16,minZ+column/16,first,count,declaration,limits,work);
                    work.add(1);windows.add(plan);bytes=Math.addExact(bytes,plan.retainedBytesEstimate()+8L);first+=count;
                }
            }
            work.add(1L+windows.size());var result=new BatchPlan(source,chunkX,chunkZ,sections,windows,declaration,bytes);
            PlanningCancellation.checkpoint();return new BatchOutcome(Optional.of(result),"NONE",work.used);
        }catch(Halt failure){return new BatchOutcome(Optional.empty(),failure.getMessage(),work.used);}
    }

    private static Plan window(CausalJointCapabilityCompiler.Program source,int x,int z,int firstY,int count,Declaration declaration,Limits limits,Work work) {
        work.add(1L+count);if(source.finiteWater().isEmpty())throw new Halt("WATER_CAPABILITY_UNAVAILABLE");
        if(source.intactRock().isEmpty())throw new Halt("INTACT_ROCK_CAPABILITY_UNAVAILABLE");
        if(source.requireWater().source()!=source.surface())throw new Halt("SOURCE_MISMATCH");
        var heights=new ArrayList<Integer>(count);for(int i=0;i<count;i++){work.add(1);heights.add(firstY+i);}
        var queried=source.conservativeJointCellsWithIntactPortions(x,z,heights,bounded(limits,work));work.add(queried.workConsumed());
        if(queried.batch().isEmpty())throw new Halt("CELLS_"+queried.reason());var batch=queried.requireComplete();
        var fallbackHeights=new ArrayList<Integer>();
        for(var cell:batch.cells()) {
            work.add(1);if(!cell.phaseAndSources().geometry().substrateBulkM3().isZero()&&cell.intactPortion().isEmpty())fallbackHeights.add(cell.y());
        }
        Map<Integer,CausalConservativeJointColumnQuery.Cell> partitioned=Map.of();
        var pools=new TreeMap<>(batch.phases().observedPools());var receipts=new ArrayList<String>();receipts.add(batch.fingerprint());
        if(!fallbackHeights.isEmpty()) {
            var split=source.conservativeJointCellsWithPartitionedRock(x,z,fallbackHeights,bounded(limits,work),limits.rockRefinement());work.add(split.workConsumed());
            if(split.batch().isEmpty())throw new Halt("PARTITION_"+split.reason());var value=split.requireComplete();
            if(!batch.phases().headVectorCorrelationFingerprint().equals(value.phases().headVectorCorrelationFingerprint()))throw new Halt("HEAD_CORRELATION_MISMATCH");
            var values=new HashMap<Integer,CausalConservativeJointColumnQuery.Cell>();
            for(var cell:value.cells()){work.add(1);values.put(cell.y(),cell);}partitioned=values;receipts.add(value.fingerprint());
            for(var entry:value.phases().observedPools().entrySet()) {
                work.add(1);var previous=pools.putIfAbsent(entry.getKey(),entry.getValue());
                if(previous!=null&&!previous.equals(entry.getValue()))throw new Halt("POOL_IDENTITY_MISMATCH");
            }
        }
        var cells=new ArrayList<Cell>(count);long bytes=1024;
        for(int i=0;i<batch.cells().size();i++) {
            work.add(1);var original=batch.cells().get(i);var receipt=partitioned.getOrDefault(original.y(),original);
            if(receipt.y()!=firstY+i)throw new Halt("CELL_ADDRESS_MISMATCH");
            var cell=cell(source,x,z,receipt,declaration,work);
            cells.add(cell);bytes=Math.addExact(bytes,estimate(cell,limits.maximumRationalBits()));
        }
        if(cells.size()!=count)throw new Halt("CELL_COUNT_MISMATCH");
        work.add(1L+pools.size());bytes=Math.addExact(bytes,1024L*pools.size());
        return new Plan(source,x,z,firstY,declaration,cells,pools,batch.phases().headVectorCorrelationFingerprint(),receipts,bytes);
    }
    private static CausalConservativeJointColumnQuery.Limits bounded(Limits limits,Work work) {
        var q=limits.query().cells();var w=limits.query().water();long remaining=work.remaining();
        return new CausalConservativeJointColumnQuery.Limits(new CausalSpatialJointColumnQuery.Limits(q.maximumCells(),q.maximumCandidatesPerStage(),q.maximumComponents(),
                q.maximumLayers(),q.maximumEntries(),q.policy(),Math.min(q.maximumWork(),remaining)),new SparseConservativeBasinPhaseFootprint.Limits(
                w.maximumBasins(),w.maximumFaces(),w.maximumPools(),Math.min(w.maximumWork(),remaining)));
    }
    private static final class RockAmount {
        final String id;final GeologicalMaterial material;ExactRational bulk=ZERO,solid=ZERO,pore=ZERO,mass=ZERO;
        RockAmount(String id,GeologicalMaterial material){this.id=id;this.material=material;}
        void add(SparseHomogeneousRockMeasure.Measure m,Work a){bulk=a.plus(bulk,m.bulkM3());solid=a.plus(solid,m.solidM3());pore=a.plus(pore,m.poreM3());mass=a.plus(mass,m.massKg());}
    }
    private static Cell cell(CausalJointCapabilityCompiler.Program source,int x,int z,CausalConservativeJointColumnQuery.Cell receipt,Declaration declaration,Work a) {
        var raw=receipt.phaseAndSources();var g=raw.geometry();var o=raw.open();
        for(var value:List.of(g.substrateBulkM3(),g.sedimentBulkM3(),g.unclassifiedOpenM3(),g.totalM3(),o.lowerWaterM3(),o.upperWaterM3(),o.lowerAirM3(),o.upperAirM3())) {
            a.check(value);if(value.numerator().signum()<0)throw new Halt("NEGATIVE_PHYSICAL_PHASE");
        }
        if(!g.totalM3().equals(ONE)||!a.plus(a.plus(g.substrateBulkM3(),g.sedimentBulkM3()),g.unclassifiedOpenM3()).equals(ONE)
                ||!a.plus(o.lowerWaterM3(),o.upperAirM3()).equals(g.unclassifiedOpenM3())
                ||!a.plus(o.upperWaterM3(),o.lowerAirM3()).equals(g.unclassifiedOpenM3()))throw new Halt("PHASE_BALANCE_MISMATCH");
        var water=new Interval(o.lowerWaterM3(),o.upperWaterM3());var air=new Interval(o.lowerAirM3(),o.upperAirM3());
        var phases=new PhaseAmounts(g.substrateBulkM3(),g.sedimentBulkM3(),g.unclassifiedOpenM3(),water,air,g.totalM3());
        var amounts=new TreeMap<String,RockAmount>();
        if(!g.substrateBulkM3().isZero()) {
            if(receipt.intactPortion().isPresent()) {
                var p=receipt.intactPortion().orElseThrow();
                if(!p.programFingerprint().equals(source.fingerprint())||!p.footprintFingerprint().equals(g.footprintFingerprint()))throw new Halt("ROCK_OWNER_MISMATCH");
                rock(amounts,p.sourceProperties().referenceMaterial(),p.measure(),source,a);
            }else {
                var p=receipt.partitionedIntact().orElseThrow(()->new Halt("OCCUPIED_ROCK_SOURCE_UNRESOLVED"));
                if(!p.programFingerprint().equals(source.fingerprint())||!p.measure().footprintFingerprint().equals(g.footprintFingerprint())
                        ||!p.measure().allOccupiedSourcesResolved())throw new Halt("OCCUPIED_ROCK_SOURCE_UNRESOLVED");
                for(var part:p.measure().portions())if(!part.measure().bulkM3().isZero())rock(amounts,part.source().properties().referenceMaterial(),part.measure(),source,a);
            }
        }
        ExactRational rockBulk=ZERO;RockAmount selected=null;
        for(var v:amounts.values()){a.add(1);rockBulk=a.plus(rockBulk,v.bulk);if(selected==null||a.compare(v.bulk,selected.bulk)>0)selected=v;}
        if(!rockBulk.equals(g.substrateBulkM3()))throw new Halt("ROCK_SOURCE_GEOMETRY_MISMATCH");
        var sediment=raw.sedimentSources().orElseThrow(()->new Halt("SEDIMENT_RECEIPT_UNAVAILABLE"));
        if(!sediment.bulkM3().equals(g.sedimentBulkM3()))throw new Halt("SEDIMENT_SOURCE_GEOMETRY_MISMATCH");
        if(!g.sedimentBulkM3().isZero()&&declaration.sediment().mode()==SedimentMode.ABSENT)throw new Halt("SEDIMENT_REPRESENTATION_UNDECLARED");
        ExactRational solid=a.plus(g.substrateBulkM3(),g.sedimentBulkM3());
        int winner=winner(List.of(exact(solid),water,air),a);Material material;
        if(winner==0)material=a.compare(g.substrateBulkM3(),g.sedimentBulkM3())>=0?Material.ROCK:Material.SEDIMENT_PROXY;
        else material=winner==1?Material.WATER:Material.AIR;
        if(material==Material.ROCK&&selected==null)throw new Halt("OCCUPIED_ROCK_SOURCE_UNRESOLVED");
        var visual=new Visual(material,material==Material.ROCK?Optional.of(selected.material):Optional.empty(),
                material==Material.SEDIMENT_PROXY?declaration.sediment().blockId():"");
        var rocks=new ArrayList<RockSource>();
        for(var v:amounts.values()) {
            a.add(1);boolean represented=material==Material.ROCK&&v==selected;
            ExactRational rs=represented?a.minus(ONE,a.binary(v.material.properties().porosity())):ZERO;
            ExactRational rm=represented?a.times(rs,a.binary(v.material.properties().grainDensityKgM3())):ZERO;
            rocks.add(new RockSource(v.id,v.material,v.bulk,v.solid,v.pore,v.mass,rs,rm,a.minus(rs,v.solid),a.minus(rm,v.mass)));
        }
        var sources=new ArrayList<SedimentSource>();ExactRational lowerSolid=ZERO,upperSolid=ZERO,lowerMass=ZERO,upperMass=ZERO;
        var seen=new HashSet<String>();
        for(var layer:sediment.sources().layers())for(var s:layer.sources()) {
            a.entry();if(s.id()==null||s.id().isBlank()||s.sourceRock()==null||layer.event()==null)throw new Halt("SEDIMENT_SOURCE_IDENTITY_UNRESOLVED");
            String identity=layer.event().toString()+"/"+s.id();if(!seen.add(identity))throw new Halt("DUPLICATE_SEDIMENT_SOURCE");
            var ss=a.enclosure(s.solidM3());var sm=a.enclosure(s.massKg());
            if(ss.upper().isZero()&&!sm.upper().isZero()||sm.upper().isZero()&&!ss.upper().isZero())throw new Halt("SEDIMENT_MASS_SOLID_UNRESOLVED");
            lowerSolid=a.plus(lowerSolid,ss.lower());upperSolid=a.plus(upperSolid,ss.upper());lowerMass=a.plus(lowerMass,sm.lower());upperMass=a.plus(upperMass,sm.upper());
            ExactRational factor=material==Material.SEDIMENT_PROXY?a.divide(ONE,g.sedimentBulkM3()):ZERO;
            var rs=a.scale(ss,factor);var rm=a.scale(sm,factor);
            // SAME unknown amount scaled by (factor-1), not subtraction of
            // independently spendable interval endpoints.
            var residualFactor=a.minus(factor,ONE);
            sources.add(new SedimentSource(layer.event(),s.id(),s.sourceRock(),ss,sm,rs,rm,a.scale(ss,residualFactor),a.scale(sm,residualFactor)));
        }
        if(!g.sedimentBulkM3().isZero()&&(sources.isEmpty()||upperSolid.isZero()||upperMass.isZero()))throw new Halt("SEDIMENT_SOURCE_UNRESOLVED");
        var totalSolid=a.enclosure(sediment.sources().solidM3());var totalMass=a.enclosure(sediment.sources().massKg());
        if(a.compare(lowerSolid,totalSolid.upper())>0||a.compare(upperSolid,totalSolid.lower())<0
                ||a.compare(lowerMass,totalMass.upper())>0||a.compare(upperMass,totalMass.lower())<0)throw new Halt("SEDIMENT_SOURCE_TOTAL_MISMATCH");
        var residuals=new Residuals(a.minus(material==Material.ROCK?ONE:ZERO,g.substrateBulkM3()),
                a.minus(material==Material.SEDIMENT_PROXY?ONE:ZERO,g.sedimentBulkM3()),
                a.minus(material==Material.WATER?ONE:ZERO,water),a.minus(material==Material.AIR?ONE:ZERO,air));
        a.add(1L+rocks.size()+sources.size());return new Cell(x,z,visual,phases,rocks,sources,residuals,receipt);
    }
    private static void rock(Map<String,RockAmount> amounts,GeologicalMaterial material,SparseHomogeneousRockMeasure.Measure measure,
                             CausalJointCapabilityCompiler.Program source,Work a) {
        a.entry();if(material==null||measure.bulkM3().numerator().signum()<0||measure.solidM3().numerator().signum()<0
                ||measure.massKg().numerator().signum()<0||!a.plus(measure.solidM3(),measure.poreM3()).equals(measure.bulkM3()))throw new Halt("ROCK_SOURCE_MEASURE_UNRESOLVED");
        String id=GeologicalHistory.digest(source.requireIntactRock().sourceHistoryFingerprint(),material.toString());
        amounts.computeIfAbsent(id,k->new RockAmount(k,material)).add(measure,a);
    }
    private static int winner(List<Interval> candidates,Work a) {
        for(int i=0;i<candidates.size();i++) {
            boolean proved=true;
            for(int j=0;j<candidates.size();j++)if(i!=j) {
                int c=a.compare(candidates.get(i).lower(),candidates.get(j).upper());
                if(c<0||c==0&&j<i){proved=false;break;}
            }
            if(proved)return i;
        }
        throw new Halt("PHASE_COMPARISON_UNRESOLVED");
    }
    private static long estimate(Cell cell,int bits) {
        // Reserve actual admitted integer size (not every scalar at its hard
        // arithmetic ceiling). Shared raw proofs/materials are overcounted.
        int width=256;
        for(var q:List.of(cell.phases().substrateM3(),cell.phases().sedimentM3(),cell.phases().openM3(),
                cell.phases().waterM3().lower(),cell.phases().waterM3().upper(),cell.phases().airM3().lower(),cell.phases().airM3().upper()))width=Math.max(width,integerBits(q));
        long text=0;
        for(var s:cell.rockSources()) {
            for(var q:List.of(s.bulkM3(),s.solidM3(),s.poreM3(),s.massKg(),s.representedSolidM3(),s.representedMassKg(),s.solidResidualM3(),s.massResidualKg()))width=Math.max(width,integerBits(q));
            text=Math.addExact(text,4L*s.material().toString().length()+256);
        }
        for(var s:cell.sedimentSources()) {
            for(var v:List.of(s.solidM3(),s.massKg(),s.representedSolidM3(),s.representedMassKg(),s.solidResidualM3(),s.massResidualKg()))width=Math.max(width,Math.max(integerBits(v.lower()),integerBits(v.upper())));
            text=Math.addExact(text,4L*(s.id().length()+s.event().toString().length()+s.sourceRock().toString().length())+256);
        }
        var partition=cell.sourceReceipt().partitionedIntact();
        long boxes=partition.map(v->(long)v.measure().portions().size()+v.measure().unresolved().size()).orElse(1L);
        if(partition.isPresent())for(var part:partition.orElseThrow().measure().portions())for(var q:List.of(part.measure().bulkM3(),part.measure().solidM3(),part.measure().poreM3(),part.measure().massKg()))width=Math.max(width,integerBits(q));
        long rational=128L+(Math.min(bits,width)+7L)/8*2;
        long layers=cell.sedimentLayers().size()+cell.sourceReceipt().phaseAndSources().sedimentSources().orElseThrow().sources().layers().size();
        return Math.addExact(text,Math.addExact(4096L+64L*rational+1024L*(layers+cell.waterByPool().size()),
                Math.addExact((cell.rockSources().size()+cell.sedimentSources().size())*(4096L+16L*rational),boxes*(4096L+12L*rational))));
    }
    private static int integerBits(ExactRational value){return Math.max(value.numerator().bitLength(),value.denominator().bitLength());}
    private static void validateWindow(int x,int z,int firstY,int count) {
        if(x<-30_000_000||(long)x+1>30_000_000||z<-30_000_000||(long)z+1>30_000_000||count<1
                ||firstY<TallWorldSpec.MIN_Y||(long)firstY+count>TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Native representation exceeds finite source/storage coordinates");
    }
    private static Interval exact(ExactRational value){return new Interval(value,value);}
    private static ExactRational rational(long value){return new ExactRational(BigInteger.valueOf(value),BigInteger.ONE);}
    private static int compareUnchecked(ExactRational left,ExactRational right){return left.numerator().multiply(right.denominator()).compareTo(right.numerator().multiply(left.denominator()));}
    private static final class Halt extends RuntimeException {Halt(String reason){super(reason);}}
    /** Products are admitted before BigInteger operations, and every operation
     * is charged. This bounds arithmetic/scratch, not elapsed-time deadlines. */
    private static final class Work {
        final Limits limits;long used;int entries;
        Work(Limits limits){this.limits=limits;PlanningCancellation.checkpoint();}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>limits.maximumWork()-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=limits.maximumWork())throw new Halt("WORK_EXHAUSTED");return limits.maximumWork()-used;}
        void entry(){add(1);if(entries==limits.maximumSourceEntries())throw new Halt("SOURCE_ENTRY_LIMIT");entries++;}
        ExactRational check(ExactRational v){add(1);if(v.numerator().bitLength()>limits.maximumRationalBits()||v.denominator().bitLength()>limits.maximumRationalBits())throw new Halt("RATIONAL_BITS_EXHAUSTED");return v;}
        void product(BigInteger a,BigInteger b){add(1L+(a.bitLength()+(long)b.bitLength())/64);if((long)a.bitLength()+b.bitLength()>2L*limits.maximumRationalBits())throw new Halt("RATIONAL_BITS_EXHAUSTED");}
        ExactRational reduce(BigInteger n,BigInteger d){add(1L+(n.bitLength()+(long)d.bitLength())/64);if(d.signum()==0)throw new Halt("ARITHMETIC_UNRESOLVED");if(d.signum()<0){n=n.negate();d=d.negate();}var gcd=n.gcd(d);return check(new ExactRational(n.divide(gcd),d.divide(gcd)));}
        ExactRational plus(ExactRational a,ExactRational b){check(a);check(b);product(a.numerator(),b.denominator());product(b.numerator(),a.denominator());product(a.denominator(),b.denominator());return reduce(a.numerator().multiply(b.denominator()).add(b.numerator().multiply(a.denominator())),a.denominator().multiply(b.denominator()));}
        ExactRational minus(ExactRational a,ExactRational b){return plus(a,new ExactRational(b.numerator().negate(),b.denominator()));}
        ExactRational times(ExactRational a,ExactRational b){check(a);check(b);product(a.numerator(),b.numerator());product(a.denominator(),b.denominator());return reduce(a.numerator().multiply(b.numerator()),a.denominator().multiply(b.denominator()));}
        ExactRational divide(ExactRational a,ExactRational b){check(a);check(b);product(a.numerator(),b.denominator());product(a.denominator(),b.numerator());return reduce(a.numerator().multiply(b.denominator()),a.denominator().multiply(b.numerator()));}
        int compare(ExactRational a,ExactRational b){check(a);check(b);product(a.numerator(),b.denominator());product(b.numerator(),a.denominator());return compareUnchecked(a,b);}
        ExactRational binary(double value){
            add(1);if(!Double.isFinite(value))throw new Halt("NONFINITE_SOURCE_AMOUNT");long raw=Double.doubleToRawLongBits(value);int exponent=(int)((raw>>>52)&2047);long significand=raw&0x000fffffffffffffL;
            if(exponent==0)exponent=-1074;else{significand|=1L<<52;exponent-=1075;}var n=BigInteger.valueOf(significand);if(raw<0)n=n.negate();
            return exponent>=0?reduce(n.shiftLeft(exponent),BigInteger.ONE):reduce(n,BigInteger.ONE.shiftLeft(-exponent));
        }
        Interval enclosure(SparseSpatialSedimentStratigraphy.Enclosure v){return new Interval(binary(v.lower()),binary(v.upper()));}
        Interval minus(ExactRational nativeAmount,Interval physical){return new Interval(minus(nativeAmount,physical.upper()),minus(nativeAmount,physical.lower()));}
        Interval scale(Interval physical,ExactRational factor){var l=times(physical.lower(),factor);var u=times(physical.upper(),factor);return factor.numerator().signum()<0?new Interval(u,l):new Interval(l,u);}
    }

    public static byte[] encodeDeclaration(Declaration declaration) {
        Objects.requireNonNull(declaration);
        try(var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);out.writeInt(FORMAT);writeText(out,declaration.policyVersion());writeText(out,declaration.sediment().mode().name());
            writeText(out,declaration.sediment().declarationId());writeText(out,declaration.sediment().blockId());return bytes.toByteArray();
        }catch(IOException impossible){throw new UncheckedIOException(impossible);}
    }
    public static Declaration decodeDeclaration(byte[] encoded) {
        Objects.requireNonNull(encoded);if(encoded.length>4*MAX_TEXT+32)throw new IllegalArgumentException("Oversized native representation declaration");
        try(var in=new DataInputStream(new ByteArrayInputStream(encoded.clone()))) {
            if(in.readInt()!=MAGIC||in.readInt()!=FORMAT)throw new IllegalArgumentException("Unknown native representation declaration format");
            var result=new Declaration(readText(in),new SedimentDeclaration(SedimentMode.valueOf(readText(in)),readText(in),readText(in)));
            if(in.available()!=0||!Arrays.equals(encoded,encodeDeclaration(result)))throw new IllegalArgumentException("Noncanonical native representation declaration");return result;
        }catch(IOException failure){throw new IllegalArgumentException("Truncated native representation declaration",failure);}
    }
    private static void textId(String value){if(value.length()>MAX_TEXT||!value.matches("[A-Za-z0-9_.:/ -]+")||value.isBlank())throw new IllegalArgumentException("Bounded explicit declaration ID required");}
    private static void writeText(DataOutputStream out,String value)throws IOException{byte[] bytes=value.getBytes(StandardCharsets.US_ASCII);if(bytes.length>MAX_TEXT)throw new IllegalArgumentException("Oversized declaration text");out.writeInt(bytes.length);out.write(bytes);}
    private static String readText(DataInputStream in)throws IOException{int size=in.readInt();if(size<0||size>MAX_TEXT||size>in.available())throw new IllegalArgumentException("Invalid declaration text bound");byte[] bytes=in.readNBytes(size);for(byte b:bytes)if(b<0)throw new IllegalArgumentException("Non-ASCII declaration text");return new String(bytes,StandardCharsets.US_ASCII);}
}
