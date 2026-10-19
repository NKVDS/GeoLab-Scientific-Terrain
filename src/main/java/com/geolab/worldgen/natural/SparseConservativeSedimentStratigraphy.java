package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;
import static com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy.*;

/** Explicit conservative reconstruction, NOT an equivalent optimization of the
 * historical binary areal/contact law. Old geometry is never silently reused. */
public final class SparseConservativeSedimentStratigraphy {
    public static final String MODEL="inventory-basis-exact-porosity-sediment-wedges-v1";
    public static final String EXECUTOR="original-stock-support-exact-contacts-input-bound-v1";
    public static final String QUERY="inventory-basis-positive-moment-slab-v1";
    public static final String FOOTPRINT="inventory-basis-shared-exact-contact-footprint-v1";
    public static final String DEMAND_FOOTPRINT="inventory-basis-demand-source-exact-contact-footprint-v1";
    public static final String COMPILED_QUERY="inventory-basis-compiled-source-exact-moment-slab-v1";
    public static final String BOUNDED_MOMENT_QUERY="inventory-basis-height-marginal-directed-log-slab-v1";
    public static final String SHARED_MARGINAL_QUERY="inventory-basis-shared-height-marginal-directed-log-slab-v1";
    public static final String SCALED_SHARED_QUERY="inventory-basis-scaled-series-shared-height-marginal-slab-v1";
    public static final String REUSED_SCALED_SHARED_QUERY="inventory-basis-reused-scaled-series-shared-height-marginal-slab-v1";
    public static final String CONTACT_QUERY="inventory-basis-geometric-contacts-only-slab-v1";
    private SparseConservativeSedimentStratigraphy() { }
    public record Source(String id,GeologicalMaterial rock,ExactRational solidStockM3,ExactRational massStockKg,
            ExactRational solidPerM2,ExactRational massPerM2,ExactRational inputDensityResidualKg) { }
    public record Layer(Event event,ExactRational lowY,ExactRational heightM,ExactRational bulkStockM3,
            ExactRational poreStockM3,List<Source> sources) {
        public Layer {sources=List.copyOf(sources);}
    }
    public record Column(String nodeId,ExactRational declaredAreaM2,ExactRational basisAreaM2,ExactRational porosity,
            ExactRational bedY,ExactRational surfaceY,ExactRational historicalSourceSurfaceDifferenceM,
            ExactRational executedSurfaceDifferenceM,List<Layer> layers) {
        public Column {layers=List.copyOf(layers);}
    }
    public record Outcome(Optional<Program> program,String reason,long workConsumed) {
        public Program requireComplete(){return program.orElseThrow(()->new IllegalStateException("UNKNOWN conservative sediment: "+reason));}
    }
    public record QueryOutcome(Optional<CertifiedGeometrySlice> slice,String reason,long workConsumed) {
        public CertifiedGeometrySlice requireComplete(){return slice.orElseThrow(()->new IllegalStateException("UNKNOWN conservative sediment query: "+reason));}
    }
    public record FootprintOutcome(Optional<Footprint> footprint,String reason,long workConsumed) {
        public Footprint requireComplete(){return footprint.orElseThrow(()->new IllegalStateException("UNKNOWN conservative footprint: "+reason));}
    }
    public record Slab(double minY,double maxY) {
        public Slab {if(!Double.isFinite(minY)||!Double.isFinite(maxY)||minY>=maxY)throw new IllegalArgumentException("Finite positive slab required");}
    }
    /** Geometric substrate is NOT an intact-rock source receipt. Open volume
     * remains unclassified until water is solved against these exact contacts. */
    public record JointSlice(String footprintFingerprint,Slab slab,ExactRational substrateBulkM3,
            CertifiedGeometrySlice sediment,ExactRational unclassifiedOpenM3,ExactRational totalM3) {
        public boolean waterAirClassificationProved(){return false;}
        public boolean intactRockSourcesResolved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record JointOutcome(Optional<List<JointSlice>> slices,String reason,long workConsumed) {
        public JointOutcome {slices=slices.map(List::copyOf);}
        public List<JointSlice> requireComplete(){return slices.orElseThrow(()->new IllegalStateException("UNKNOWN conservative joint slices: "+reason));}
    }
    public record ContactSlice(String footprintFingerprint,String queryModel,Slab slab,ExactRational substrateBulkM3,
            ExactRational sedimentBulkM3,ExactRational unclassifiedOpenM3,ExactRational totalM3) {
        public boolean sourceInventoryIntegrated(){return false;}
        public boolean waterAirClassificationProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record ContactOutcome(Optional<List<ContactSlice>> slices,String reason,long workConsumed) {
        public ContactOutcome {slices=slices.map(List::copyOf);}
        public List<ContactSlice> requireComplete(){return slices.orElseThrow(()->new IllegalStateException("UNKNOWN geometric contacts: "+reason));}
    }
    record WaterContactSlice(ContactSlice contacts,ExactRational lowerWaterM3,ExactRational upperWaterM3,
            ExactRational lowerAirM3,ExactRational upperAirM3) { }
    record WaterContactOutcome(Optional<List<WaterContactSlice>> slices,String reason,long workConsumed) {
        WaterContactOutcome {slices=slices.map(List::copyOf);}
    }
    record FacePool(String id,ExactRational lowerHead,ExactRational upperHead) { }
    record WaterBounds(ExactRational lowerM3,ExactRational upperM3) { }
    record BasinContactSlice(WaterContactSlice phase,Map<String,WaterBounds> pools) {
        BasinContactSlice {pools=Collections.unmodifiableMap(new TreeMap<>(pools));}
    }
    record BasinContactOutcome(Optional<List<BasinContactSlice>> slices,String reason,long workConsumed) {
        BasinContactOutcome {slices=slices.map(List::copyOf);}
    }
    record BasinWaterOutcome(Optional<BasinWater> water,String reason,long workConsumed) { }
    private static final class Halt extends RuntimeException {final String reason;Halt(String reason){this.reason=reason;}}
    private static final class Work {
        final long maximum;long used;Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
    }
    static Outcome compile(SparseSpatialSedimentStratigraphy.Program historical,SparseHistoryReconstruction.FrozenField field,
            Map<String,NodeColumn> oldColumns,SparseSedimentStratigraphy.StockProgram stock,SparseSedimentStockProjection.Limits limits) {
        Objects.requireNonNull(stock);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        var work=new Work(limits.maximumWork());
        try {
            if(!historical.executor().equals(STOCK_EXECUTOR)||!historical.sourceTraceFingerprint().equals(stock.fingerprint()))throw new Halt("FOREIGN_STOCK_TRACE");
            if(oldColumns.size()>limits.maximumNodes()||oldColumns.size()!=stock.columns().size())throw new Halt("NODE_LIMIT_OR_MISMATCH");
            var a=new Arithmetic(limits.maximumRationalBits(),work::add,true,false,true);
            var areas=SparseSedimentStockProjection.basisAreas(field,oldColumns.keySet(),limits,work::add,a);
            var columns=new TreeMap<String,Column>();Q totalSolid=ZERO,totalMass=ZERO,totalBulk=ZERO,totalPore=ZERO;
            var identities=new HashMap<SourceKey,SourceIdentity>();int layersCount=0,entriesCount=0;
            for(var entry:stock.columns().entrySet()) {
                var original=entry.getValue();var old=oldColumns.get(entry.getKey());
                if(old==null||!entry.getKey().equals(original.nodeId())||!same(old.area(),original.areaSquareMetres())||!same(old.bedrockY(),original.bedrockY())
                        ||old.layers().size()!=original.layers().size())throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                work.add(1);Q basis=areas.get(original.nodeId()),p=a.of(original.porosity());
                if(basis==null||basis.signum()<=0)throw new Halt("SOURCE_SUPPORT_UNRESOLVED");
                if(p.signum()<0||p.compareTo(ONE)>=0)throw new Halt("POROSITY_UNRESOLVED");
                Q packing=a.sub(ONE,p),bed=a.of(original.bedrockY()),low=bed,oldTop=bed;
                var layers=new ArrayList<Layer>();int previousEvent=-1;
                for(int i=0;i<original.layers().size();i++) {
                    work.add(1);var originalLayer=original.layers().get(i);var oldLayer=old.layers().get(i);
                    if(++layersCount>limits.maximumLayers())throw new Halt("LAYER_LIMIT");
                    var event=oldLayer.event();var arrival=originalLayer.arrival();
                    if(!event.epoch().equals(arrival.epoch())||event.step()!=arrival.step()||event.kind()!=arrival.kind()||event.firstAcceptedTransfer()<=previousEvent
                            ||oldLayer.sources().size()!=originalLayer.components().size())throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                    previousEvent=event.firstAcceptedTransfer();var seenSources=new HashSet<String>();int sourceIndex=0;
                    Q solid=ZERO,mass=ZERO;var sources=new ArrayList<Source>();
                    for(var source:originalLayer.components()) {
                        if(++entriesCount>limits.maximumEntries())throw new Halt("SOURCE_ENTRY_LIMIT");
                        var oldSource=oldLayer.sources().get(sourceIndex++);
                        if(!seenSources.add(source.id())||!source.id().equals(oldSource.id())||!source.sourceRock().equals(oldSource.sourceRock())
                                ||!same(source.solidM3()/original.areaSquareMetres(),oldSource.solidMetres())||!same(source.massKg()/original.areaSquareMetres(),oldSource.massKgPerSquareMetre()))
                            throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                        var identity=new SourceIdentity(event,source.sourceRock());var before=identities.putIfAbsent(new SourceKey(event.firstAcceptedTransfer(),source.id()),identity);
                        if(before!=null&&!before.equals(identity))throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                        work.add(1);Q s=a.of(source.solidM3()),m=a.of(source.massKg()),sd=a.div(s,basis),md=a.div(m,basis);
                        if(s.signum()<0||m.signum()<0||(s.signum()==0)!=(m.signum()==0))throw new Halt("SOURCE_STOCK_MISMATCH");
                        if(!a.mul(sd,basis).equals(s)||!a.mul(md,basis).equals(m))throw new Halt("SOURCE_CONSERVATION_MISMATCH");
                        Q inputResidual=a.sub(m,a.mul(s,a.of(source.sourceRock().properties().grainDensityKgM3())));
                        sources.add(new Source(source.id(),source.sourceRock(),exact(s),exact(m),exact(sd),exact(md),exact(inputResidual)));
                        solid=a.add(solid,s);mass=a.add(mass,m);
                    }
                    if(solid.signum()<=0)throw new Halt("EMPTY_POSITIVE_LAYER");
                    Q bulk=a.div(solid,packing),height=a.div(bulk,basis),pore=a.sub(bulk,solid);
                    if(!a.mul(height,basis).equals(bulk)||!a.mul(bulk,packing).equals(solid)||!a.mul(bulk,p).equals(pore))
                        throw new Halt("POROSITY_CONSERVATION_MISMATCH");
                    layers.add(new Layer(oldLayer.event(),exact(low),exact(height),exact(bulk),exact(pore),sources));
                    low=a.add(low,height);oldTop=a.add(oldTop,a.of(oldLayer.bulkMetres()));
                    totalSolid=a.add(totalSolid,solid);totalMass=a.add(totalMass,mass);totalBulk=a.add(totalBulk,bulk);totalPore=a.add(totalPore,pore);
                }
                columns.put(original.nodeId(),new Column(original.nodeId(),exact(a.of(original.areaSquareMetres())),exact(basis),exact(p),exact(bed),exact(low),
                        exact(a.sub(low,oldTop)),exact(a.sub(low,a.of(original.executedSurfaceY()))),layers));
            }
            if(!a.add(totalSolid,totalPore).equals(totalBulk))throw new Halt("SOURCE_CONSERVATION_MISMATCH");
            work.add(1L+columns.size()+entriesCount);PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Program(field,historical.fingerprint(),stock.fingerprint(),stock.executionFingerprint(),columns,exact(totalSolid),exact(totalMass),exact(totalBulk),exact(totalPore))),"NONE",work.used);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
        catch(Refusal failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
    public static final class Program {
        private final SparseHistoryReconstruction.FrozenField field;
        private final String historical,stock,execution,fingerprint;
        private final Map<String,Column> columns;
        private final ExactRational solid,mass,bulk,pore;
        private Program(SparseHistoryReconstruction.FrozenField field,String historical,String stock,String execution,Map<String,Column> columns,
                ExactRational solid,ExactRational mass,ExactRational bulk,ExactRational pore) {
            this.field=field;this.historical=historical;this.stock=stock;this.execution=execution;this.columns=Collections.unmodifiableMap(new TreeMap<>(columns));
            this.solid=solid;this.mass=mass;this.bulk=bulk;this.pore=pore;
            // Both immutable input owners already hash all source/porosity,
            // chronological contact and geometry inputs. No output text cache.
            fingerprint=NaturalDigests.digest(MODEL,EXECUTOR,historical,stock,field.fingerprint());
        }
        public String model(){return MODEL;}
        public String executor(){return EXECUTOR;}
        public String fingerprint(){return fingerprint;}
        public String historicalSpatialFingerprint(){return historical;}
        public String stockFingerprint(){return stock;}
        public Map<String,Column> columns(){return columns;}
        public ExactRational solidStockM3(){return solid;}
        public ExactRational massStockKg(){return mass;}
        public ExactRational bulkStockM3(){return bulk;}
        public ExactRational poreStockM3(){return pore;}
        public boolean wholeSupportStockConserved(){return true;}
        public boolean historicalPhaseGeometryReused(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean nativeRepresentationResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
        public SparseConservativeHydraulicDomain.Outcome prepareHydraulicDomain(SparseLandscapeEvolution.Result history,
                SparseConservativeHydraulicDomain.Limits limits) {
            return SparseConservativeHydraulicDomain.compile(fingerprint,execution,field,columns,history,limits);
        }
        public FootprintOutcome prepareFootprint(double minX,double minZ,double maxX,double maxZ,QueryLimits limits,IntegrationPolicy policy) {
            return prepareFootprint(minX,minZ,maxX,maxZ,limits,policy,false);
        }
        /** All original sources are still admitted. Only fixed-policy moment
         * coefficients are deferred until an exact nonempty vertical demand. */
        public FootprintOutcome prepareDemandSourceFootprint(double minX,double minZ,double maxX,double maxZ,QueryLimits limits,IntegrationPolicy policy) {
            return prepareFootprint(minX,minZ,maxX,maxZ,limits,policy,true);
        }
        private FootprintOutcome prepareFootprint(double minX,double minZ,double maxX,double maxZ,QueryLimits limits,IntegrationPolicy policy,boolean demandSources) {
            Objects.requireNonNull(limits);Objects.requireNonNull(policy);PlanningCancellation.checkpoint();
            requireRectangle(minX,minZ,maxX,maxZ);var work=new Work(limits.maximumWork());
            try {
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                var w=new Window(a.of(minX),a.of(minZ),a.of(maxX),a.of(maxZ),ZERO,ONE);
                var input=collect(w,minX,minZ,maxX,maxZ,limits,policy,work,a,true);
                var prepared=new ArrayList<PreparedGroup>();var identities=new TreeMap<Integer,TreeMap<String,Identity>>();
                Q divisor=a.of(4L*Math.max(1,input.entries)),se=a.div(a.of(policy.maximumSolidWidthM3()),divisor),me=a.div(a.of(policy.maximumMassWidthKg()),divisor);
                for(var group:input.groups) {
                    work.add(1);var geometry=compileColumnGeometry(group.horizontal,group.sources.getFirst(),a);
                    var sources=demandSources?null:compileSourceGroup(geometry,group.sources,se,me,a);
                    prepared.add(new PreparedGroup(group.event,group.identities,sources,demandSources?group.sources:List.of(),tightenClippedColumn(geometry,a)));
                    var eventSources=identities.computeIfAbsent(group.event.firstAcceptedTransfer(),k->new TreeMap<>());
                    for(var id:group.identities){work.add(1);var previous=eventSources.putIfAbsent(id.id,id);if(previous!=null&&!previous.equals(id))throw new Halt("SOURCE_MISMATCH");}
                }
                var eventSources=new TreeMap<Integer,List<Identity>>();
                for(var entry:identities.entrySet()){work.add(1L+entry.getValue().size());eventSources.put(entry.getKey(),List.copyOf(entry.getValue().values()));}
                work.add(1L+prepared.size()+input.contacts.size()+eventSources.size());PlanningCancellation.checkpoint();
                return new FootprintOutcome(Optional.of(new Footprint(demandSources?DEMAND_FOOTPRINT:FOOTPRINT,fingerprint,minX,minZ,maxX,maxZ,policy,input.area,input.entries,prepared,input.contacts,eventSources)),"NONE",work.used);
            }catch(Halt failure){return new FootprintOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new FootprintOutcome(Optional.empty(),failure.reason,work.used);}
        }
        private Inputs collect(Window w,double minX,double minZ,double maxX,double maxZ,QueryLimits limits,IntegrationPolicy policy,
                Work work,Arithmetic a,boolean prepared) {
            var candidates=field.originalRectangleTriangles(minX,minZ,maxX,maxZ,work::add,n->{if(n>limits.maximumCandidates())throw new Halt("STRUCTURE_LIMIT");});
            var groups=new ArrayList<Group>();var contacts=new ArrayList<Contacts>();var events=new TreeMap<Integer,Event>();Q covered=ZERO;int entries=0;
            for(var triangle:candidates) {
                work.add(1);var nodes=triangle.nodes();var vertices=new ArrayList<Vertex>();var localEvents=new TreeMap<Integer,Event>();var roof=new ArrayList<Q>();
                for(var node:nodes) {
                    work.add(1);var column=columns.get(node.id());if(column==null)throw new Halt("SOURCE_MISMATCH");
                    vertices.add(new Vertex(a.of(node.x()),a.of(node.z()),checked(column.bedY,policy,work),ZERO,ZERO,ZERO));
                    if(prepared)roof.add(checked(column.surfaceY,policy,work));
                    for(var layer:column.layers) {
                        work.add(1);var event=layer.event;var before=localEvents.putIfAbsent(event.firstAcceptedTransfer(),event);
                        if(before!=null&&!before.equals(event))throw new Halt("SOURCE_MISMATCH");
                        if(localEvents.size()>limits.maximumLayers())throw new Halt("STRUCTURE_LIMIT");
                    }
                }
                HorizontalFootprint horizontal=prepared?prepareHorizontal(vertices,w,a):null;
                Q area=prepared?horizontalIntegral(horizontal,List.of(ONE,ONE,ONE),a):footprintArea(vertices,w,a);
                if(area.signum()==0)continue;covered=a.add(covered,area);
                var lows=new Q[]{vertices.get(0).low(),vertices.get(1).low(),vertices.get(2).low()};int[] next={0,0,0};
                if(prepared)contacts.add(new Contacts(triangle.id(),prepareContact(horizontal,List.of(lows[0],lows[1],lows[2]),a),prepareContact(horizontal,roof,a)));
                for(var event:localEvents.values()) {
                    work.add(1);var previous=events.putIfAbsent(event.firstAcceptedTransfer(),event);
                    if(previous!=null&&!previous.equals(event))throw new Halt("SOURCE_MISMATCH");
                    if(events.size()>limits.maximumLayers())throw new Halt("STRUCTURE_LIMIT");
                    var sources=new TreeMap<String,Source[]>();var heights=new Q[3];
                    for(int i=0;i<3;i++) {
                        work.add(1);var column=columns.get(nodes.get(i).id());heights[i]=ZERO;
                        if(next[i]<column.layers.size()&&column.layers.get(next[i]).event.firstAcceptedTransfer()==event.firstAcceptedTransfer()) {
                            var layer=column.layers.get(next[i]++);work.add(1);
                            if(!lows[i].equals(checked(layer.lowY,policy,work)))throw new Halt("SOURCE_CONTACT_MISMATCH");
                            heights[i]=checked(layer.heightM,policy,work);
                            for(var source:layer.sources) {
                                work.add(1);if(++entries>limits.maximumEntries())throw new Halt("STRUCTURE_LIMIT");
                                var values=sources.get(source.id);
                                if(values==null){values=new Source[3];sources.put(source.id,values);}
                                if(values[i]!=null)throw new Halt("SOURCE_MISMATCH");values[i]=source;
                            }
                        }
                    }
                    var sourceVertices=new ArrayList<List<Vertex>>();var identities=new ArrayList<Identity>();
                    for(var source:sources.entrySet()) {
                        work.add(1);var input=new ArrayList<Vertex>();GeologicalMaterial rock=null;
                        for(int i=0;i<3;i++) {
                            work.add(1);var value=source.getValue()[i];
                            if(value!=null){if(rock!=null&&!rock.equals(value.rock))throw new Halt("SOURCE_MISMATCH");rock=value.rock;}
                            var v=vertices.get(i);input.add(new Vertex(v.x(),v.z(),lows[i],heights[i],value==null?ZERO:checked(value.solidPerM2,policy,work),value==null?ZERO:checked(value.massPerM2,policy,work)));
                        }
                        sourceVertices.add(List.copyOf(input));identities.add(new Identity(source.getKey(),Objects.requireNonNull(rock)));
                    }
                    if(!sourceVertices.isEmpty()){validateSourceGroup(sourceVertices,a);groups.add(new Group(event,List.copyOf(identities),List.copyOf(sourceVertices),horizontal));}
                    for(int i=0;i<3;i++)lows[i]=a.add(lows[i],heights[i]);
                }
                if(prepared)for(int i=0;i<3;i++)if(!lows[i].equals(roof.get(i)))throw new Halt("SOURCE_CONTACT_MISMATCH");
            }
            if(!covered.equals(a.mul(a.sub(w.maxX(),w.minX()),a.sub(w.maxZ(),w.minZ()))))throw new Halt("SUPPORT_UNKNOWN");
            return new Inputs(covered,entries,List.copyOf(groups),List.copyOf(contacts));
        }
        public QueryOutcome slice(double minX,double minZ,double maxX,double maxZ,double minY,double maxY,QueryLimits limits,IntegrationPolicy policy) {
            Objects.requireNonNull(limits);Objects.requireNonNull(policy);PlanningCancellation.checkpoint();
            if(!Double.isFinite(minX)||!Double.isFinite(minZ)||!Double.isFinite(maxX)||!Double.isFinite(maxZ)
                    ||!Double.isFinite(minY)||!Double.isFinite(maxY)||minX>=maxX||minZ>=maxZ||minY>=maxY)
                throw new IllegalArgumentException("Finite positive footprint and slab required");
            var work=new Work(limits.maximumWork());
            try {
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                var w=new Window(a.of(minX),a.of(minZ),a.of(maxX),a.of(maxZ),a.of(minY),a.of(maxY));
                var input=collect(w,minX,minZ,maxX,maxZ,limits,policy,work,a,false);
                var groups=input.groups;var covered=input.area;int entries=input.entries;
                Q divisor=a.of(4L*Math.max(1,entries)),se=a.div(a.of(policy.maximumSolidWidthM3()),divisor),me=a.div(a.of(policy.maximumMassWidthKg()),divisor);
                var totals=new TreeMap<Integer,LayerSum>();
                for(var group:groups) {
                    work.add(1);var first=group.sources.getFirst();var geometry=prepare(first,w,a);
                    var values=integratePreparedGroup(geometry,group.sources,se,me,policy.maximumDepth(),policy.maximumTerms(),a);
                    var sum=totals.computeIfAbsent(group.event.firstAcceptedTransfer(),k->new LayerSum(group.event));Q groupBulk=null;
                    for(int i=0;i<values.size();i++) {
                        work.add(1);var value=values.get(i);if(groupBulk==null)groupBulk=value.bulk();else if(!groupBulk.equals(value.bulk()))throw new Halt("GEOMETRY_MISMATCH");
                        var id=group.identities.get(i);var source=sum.sources.get(id.id);
                        if(source==null){source=new SourceSum(id);sum.sources.put(id.id,source);}else if(!source.identity.equals(id))throw new Halt("SOURCE_MISMATCH");
                        source.solid=source.solid.plus(compact(value.solid(),se,a),a);source.mass=source.mass.plus(compact(value.mass(),me,a),a);
                    }
                    sum.bulk=a.add(sum.bulk,Objects.requireNonNull(groupBulk));
                }
                var output=receipt(QUERY,fingerprint,minX,minZ,maxX,maxZ,minY,maxY,policy,covered,totals,work,a);
                return new QueryOutcome(Optional.of(output),"NONE",work.used);
            }catch(Halt failure){return new QueryOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new QueryOutcome(Optional.empty(),failure.reason,work.used);}
        }
    }
    /** Explicit caller-owned immutable footprint. No global cache, parent
     * program, solver, arithmetic callback or mutable per-query cache escapes. */
    public static final class Footprint {
        private final String executor,programFingerprint,fingerprint;
        private final double minX,minZ,maxX,maxZ;
        private final IntegrationPolicy policy;
        private final Q area;
        private final int entries;
        private final List<PreparedGroup> groups;
        private final List<Contacts> contacts;
        private final Map<Integer,List<Identity>> eventSources;
        private Footprint(String executor,String program,double minX,double minZ,double maxX,double maxZ,IntegrationPolicy policy,Q area,
                int entries,List<PreparedGroup> groups,List<Contacts> contacts,Map<Integer,List<Identity>> eventSources) {
            this.executor=executor;programFingerprint=program;this.minX=minX;this.minZ=minZ;this.maxX=maxX;this.maxZ=maxZ;this.policy=policy;this.area=area;this.entries=entries;
            this.groups=List.copyOf(groups);this.contacts=List.copyOf(contacts);
            this.eventSources=Map.copyOf(eventSources);
            fingerprint=NaturalDigests.digest(executor,COMPILED_QUERY,program,policy.toString(),Double.toHexString(minX),Double.toHexString(minZ),Double.toHexString(maxX),Double.toHexString(maxZ));
        }
        public String fingerprint(){return fingerprint;}
        public String programFingerprint(){return programFingerprint;}
        public String executor(){return executor;}
        public ExactRational areaM2(){return exact(area);}
        public boolean publicationAuthorized(){return false;}
        public boolean waterAirClassificationProved(){return false;}
        public record SubstrateBox(com.geolab.worldgen.geology.GeologicalHistory.Box box,
                                   ExactRational substrateBulkM3,ExactRational totalM3) { }
        public record SubstrateBoxes(Optional<List<SubstrateBox>> boxes,String reason,long workConsumed) {
            public List<SubstrateBox> requireComplete(){return boxes.orElseThrow(()->new IllegalStateException("UNKNOWN substrate boxes: "+reason));}
        }
        /** Exact intersection of each contained box with this owner's bed.
         * This is geometry only, not geological source or native authority. */
        public SubstrateBoxes measureSubstrateBoxes(List<com.geolab.worldgen.geology.GeologicalHistory.Box> requested,
                                                    int maximumBoxes,long maximumWork) {
            Objects.requireNonNull(requested);PlanningCancellation.checkpoint();
            if(maximumBoxes<1||maximumBoxes>1_000_001||maximumWork<1)throw new IllegalArgumentException("Bounded substrate boxes required");
            int size=requested.size();if(size>maximumBoxes)return new SubstrateBoxes(Optional.empty(),"STRUCTURE_LIMIT",0);
            var work=new Work(maximumWork);
            try {
                work.add(1L+size);var input=List.copyOf(requested);var output=new ArrayList<SubstrateBox>(size);
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                for(var box:input) {
                    work.add(1);
                    if(box.minX()<minX||box.maxX()>maxX||box.minZ()<minZ||box.maxZ()>maxZ)
                        throw new Halt("BOX_OUTSIDE_FOOTPRINT");
                    var w=new Window(a.of(box.minX()),a.of(box.minZ()),a.of(box.maxX()),a.of(box.maxZ()),a.of(box.minY()),a.of(box.maxY()));
                    Q covered=ZERO,substrate=ZERO;
                    for(var contact:contacts) {
                        work.add(1);var clipped=clipContact(contact.bed,w,a);
                        covered=a.add(covered,contactArea(clipped,a));
                        substrate=a.add(substrate,belowContact(clipped,w.minY(),w.maxY(),a));
                    }
                    Q expectedArea=a.mul(a.sub(w.maxX(),w.minX()),a.sub(w.maxZ(),w.minZ()));
                    Q total=a.mul(expectedArea,a.sub(w.maxY(),w.minY()));
                    if(!covered.equals(expectedArea)||substrate.signum()<0||substrate.compareTo(total)>0)
                        throw new Halt("SUBSTRATE_BOX_SUPPORT_MISMATCH");
                    work.add(2);output.add(new SubstrateBox(box,exact(substrate),exact(total)));
                }
                work.add(1L+output.size());PlanningCancellation.checkpoint();
                return new SubstrateBoxes(Optional.of(List.copyOf(output)),"NONE",work.used);
            }catch(Halt failure){return new SubstrateBoxes(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new SubstrateBoxes(Optional.empty(),failure.reason,work.used);}
        }
        int contactCount(){return contacts.size();}
        BasinWaterOutcome prepareBasinWater(Map<String,String> faceBasin,Map<String,Optional<FacePool>> basinPool,long maximumWork) {
            Objects.requireNonNull(faceBasin);Objects.requireNonNull(basinPool);if(maximumWork<1)throw new IllegalArgumentException("Positive basin contact work required");
            PlanningCancellation.checkpoint();var work=new Work(maximumWork);
            try {
                work.add(1L+contacts.size());var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                var heads=new TreeMap<String,PreparedHead>();var prepared=new ArrayList<PreparedWaterContact>();var seen=new HashSet<String>();Q covered=ZERO;
                for(var patch:contacts) {
                    work.add(1);if(!seen.add(patch.faceId))throw new Halt("DUPLICATE_CONTACT_FACE");
                    String basin=faceBasin.get(patch.faceId);if(basin==null)throw new Halt("FOREIGN_CONTACT_FACE");
                    var selected=basinPool.get(basin);if(selected==null)throw new Halt("UNRESOLVED_CONTACT_BASIN");
                    PreparedHead head=null;
                    if(selected.isPresent()) {
                        var pool=selected.orElseThrow();head=heads.get(pool.id);
                        if(head==null) {
                            Q low=checked(pool.lowerHead,policy,work),high=checked(pool.upperHead,policy,work);
                            if(low.compareTo(high)>0)throw new Halt("INVALID_HEAD_BRACKET");
                            head=new PreparedHead(pool,low,high);heads.put(pool.id,head);
                        }else if(!head.pool.equals(pool))throw new Halt("CONFLICTING_POOL_HEAD");
                    }
                    Q patchArea=contactArea(patch.roof,a);
                    if(patchArea.signum()<=0||!patchArea.equals(contactArea(patch.bed,a)))throw new Halt("CONTACT_SUPPORT_MISMATCH");
                    covered=a.add(covered,patchArea);prepared.add(new PreparedWaterContact(patch,patchArea,head));
                }
                if(!covered.equals(area))throw new Halt("CONTACT_SUPPORT_MISMATCH");
                work.add(1L+prepared.size()+heads.size());PlanningCancellation.checkpoint();
                return new BasinWaterOutcome(Optional.of(new BasinWater(fingerprint,policy,area,prepared,heads.keySet())),"NONE",work.used);
            }catch(Halt failure){return new BasinWaterOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new BasinWaterOutcome(Optional.empty(),failure.reason,work.used);}
        }
        // Package-private numeric observer. Only the bound finite-pool adapter
        // assigns conditional phase meaning; arbitrary heads confer no authority.
        WaterContactOutcome measureWaterContacts(List<Slab> slabs,int maximumSlabs,long maximumWork,
                ExactRational lowerHead,ExactRational upperHead) {
            Objects.requireNonNull(slabs);Objects.requireNonNull(lowerHead);Objects.requireNonNull(upperHead);PlanningCancellation.checkpoint();
            if(maximumSlabs<1||maximumSlabs>65536||maximumWork<1)throw new IllegalArgumentException("Invalid water slab admission");
            if(slabs.size()>maximumSlabs)return new WaterContactOutcome(Optional.empty(),"STRUCTURE_LIMIT",0);
            var work=new Work(maximumWork);
            try {
                work.add(1L+slabs.size());var input=List.copyOf(slabs);var result=new ArrayList<WaterContactSlice>(input.size());
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                Q headLow=checked(lowerHead,policy,work),headHigh=checked(upperHead,policy,work);
                if(headLow.compareTo(headHigh)>0)throw new Halt("INVALID_HEAD_BRACKET");
                for(var slab:input) {
                    work.add(1);Q low=a.of(slab.minY),high=a.of(slab.maxY),substrate=ZERO,cover=ZERO;
                    for(var patch:contacts){work.add(1);substrate=a.add(substrate,belowContact(patch.bed,low,high,a));cover=a.add(cover,belowContact(patch.roof,low,high,a));}
                    Q total=a.mul(area,a.sub(high,low)),sediment=a.sub(cover,substrate),open=a.sub(total,cover);
                    Q waterLow=waterBelow(headLow,low,high,open,a),waterHigh=headLow.equals(headHigh)?waterLow:waterBelow(headHigh,low,high,open,a);
                    Q airLow=a.sub(open,waterHigh),airHigh=a.sub(open,waterLow);
                    if(substrate.signum()<0||sediment.signum()<0||open.signum()<0||waterLow.signum()<0||airLow.signum()<0
                            ||waterLow.compareTo(waterHigh)>0||!a.add(a.add(substrate,sediment),open).equals(total))throw new Halt("JOINT_GEOMETRY_MISMATCH");
                    work.add(2);var geometry=new ContactSlice(fingerprint,CONTACT_QUERY,slab,exact(substrate),exact(sediment),exact(open),exact(total));
                    result.add(new WaterContactSlice(geometry,exact(waterLow),exact(waterHigh),exact(airLow),exact(airHigh)));
                }
                work.add(1L+result.size());PlanningCancellation.checkpoint();
                return new WaterContactOutcome(Optional.of(result),"NONE",work.used);
            }catch(Halt failure){return new WaterContactOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new WaterContactOutcome(Optional.empty(),failure.reason,work.used);}
        }
        private Q waterBelow(Q head,Q low,Q high,Q open,Arithmetic a) {
            a.charge(1);if(head.compareTo(low)<=0)return ZERO;if(head.compareTo(high)>=0)return open;
            Q result=ZERO;
            for(var patch:contacts){a.charge(1);result=a.add(result,a.sub(aboveContact(patch.roof,head,a),aboveContact(patch.roof,low,a)));}
            return result;
        }
        /** No source moments or stock receipts: suitable for geometric storage
         * comparison, never a substitute for a material-source query. */
        public ContactOutcome measureContactSlabs(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            Objects.requireNonNull(slabs);PlanningCancellation.checkpoint();
            if(maximumSlabs<1||maximumSlabs>65536||maximumWork<1)throw new IllegalArgumentException("Invalid contact slab admission");
            if(slabs.size()>maximumSlabs)return new ContactOutcome(Optional.empty(),"STRUCTURE_LIMIT",0);
            var work=new Work(maximumWork);
            try {
                work.add(1L+slabs.size());var input=List.copyOf(slabs);var result=new ArrayList<ContactSlice>(input.size());
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                for(var slab:input) {
                    work.add(1);Q low=a.of(slab.minY),high=a.of(slab.maxY),substrate=ZERO,cover=ZERO;
                    for(var patch:contacts){work.add(1);substrate=a.add(substrate,belowContact(patch.bed,low,high,a));cover=a.add(cover,belowContact(patch.roof,low,high,a));}
                    Q total=a.mul(area,a.sub(high,low)),sediment=a.sub(cover,substrate),open=a.sub(total,cover);
                    if(substrate.signum()<0||sediment.signum()<0||open.signum()<0||!a.add(a.add(substrate,sediment),open).equals(total))throw new Halt("JOINT_GEOMETRY_MISMATCH");
                    work.add(1);result.add(new ContactSlice(fingerprint,CONTACT_QUERY,slab,exact(substrate),exact(sediment),exact(open),exact(total)));
                }
                work.add(1L+result.size());PlanningCancellation.checkpoint();
                return new ContactOutcome(Optional.of(result),"NONE",work.used);
            }catch(Halt failure){return new ContactOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new ContactOutcome(Optional.empty(),failure.reason,work.used);}
        }
        public JointOutcome measureSlabs(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,false);
        }
        public JointOutcome measureSlabsBoundedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,true);
        }
        public JointOutcome measureSlabsSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,true,true);
        }
        public JointOutcome measureSlabsScaledSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,true,true,true);
        }
        public JointOutcome measureSlabsReusedScaledSharedMoments(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,true,true,true,true);
        }
        private JointOutcome measureSlabs(List<Slab> slabs,int maximumSlabs,long maximumWork,boolean boundedMoments) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,boundedMoments,false);
        }
        private JointOutcome measureSlabs(List<Slab> slabs,int maximumSlabs,long maximumWork,boolean boundedMoments,boolean sharedMoments) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,boundedMoments,sharedMoments,false);
        }
        private JointOutcome measureSlabs(List<Slab> slabs,int maximumSlabs,long maximumWork,boolean boundedMoments,boolean sharedMoments,boolean scaledSeries) {
            return measureSlabs(slabs,maximumSlabs,maximumWork,boundedMoments,sharedMoments,scaledSeries,false);
        }
        private JointOutcome measureSlabs(List<Slab> slabs,int maximumSlabs,long maximumWork,boolean boundedMoments,boolean sharedMoments,boolean scaledSeries,boolean reusedIntegrals) {
            Objects.requireNonNull(slabs);PlanningCancellation.checkpoint();
            if(maximumSlabs<1||maximumSlabs>65536||maximumWork<1)throw new IllegalArgumentException("Invalid joint slab admission");
            if(slabs.size()>maximumSlabs)return new JointOutcome(Optional.empty(),"STRUCTURE_LIMIT",0);
            var work=new Work(maximumWork);
            try {
                work.add(1L+slabs.size());var input=List.copyOf(slabs);
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true,scaledSeries,reusedIntegrals);
                Q x0=a.of(minX),z0=a.of(minZ),x1=a.of(maxX),z1=a.of(maxZ);
                Q divisor=a.of(4L*Math.max(1,entries)),se=a.div(a.of(policy.maximumSolidWidthM3()),divisor),me=a.div(a.of(policy.maximumMassWidthKg()),divisor);
                // Expansion is invocation-local and delayed until a layer is
                // not provably disjoint. Repeated slabs reuse it, not stocks.
                var expansions=new ColumnExpansion[groups.size()];var compiledSources=new CompiledSourceGroup[groups.size()];
                var result=new ArrayList<JointSlice>(input.size());
                for(var slab:input) {
                    work.add(1);var w=new Window(x0,z0,x1,z1,a.of(slab.minY),a.of(slab.maxY));
                    var totals=new TreeMap<Integer,LayerSum>();
                    for(int g=0;g<groups.size();g++) {
                        work.add(1);var group=groups.get(g);
                        if(columnDisjoint(group.geometry,w,a))continue;
                        if(expansions[g]==null)expansions[g]=expandColumn(group.geometry,a);
                        var geometry=prepareColumnSlab(expansions[g],w,a);
                        if(geometry.empty())continue;
                        var sources=group.sources;
                        if(sources==null) {
                            if(compiledSources[g]==null)compiledSources[g]=compileSourceGroup(group.geometry,group.pendingSources,se,me,a);
                            sources=compiledSources[g];
                        }
                        var sum=totals.get(group.event.firstAcceptedTransfer());
                        if(sum==null) {
                            sum=new LayerSum(group.event);
                            for(var id:eventSources.get(group.event.firstAcceptedTransfer())){work.add(1);sum.sources.put(id.id,new SourceSum(id));}
                            totals.put(group.event.firstAcceptedTransfer(),sum);
                        }
                        var values=sharedMoments?integrateSharedCompiledGroup(geometry,sources,policy.maximumDepth(),policy.maximumTerms(),a)
                                :boundedMoments?integrateBoundedCompiledGroup(geometry,sources,policy.maximumDepth(),policy.maximumTerms(),a)
                                :integrateCompiledGroup(geometry,sources,policy.maximumDepth(),policy.maximumTerms(),a);Q groupBulk=null;
                        for(int i=0;i<values.size();i++) {
                            work.add(1);var value=values.get(i);if(groupBulk==null)groupBulk=value.bulk();else if(!groupBulk.equals(value.bulk()))throw new Halt("GEOMETRY_MISMATCH");
                            var source=sum.sources.get(group.identities.get(i).id);
                            source.solid=source.solid.plus(boundedMoments?compactPositive(value.solid(),se,a):compact(value.solid(),se,a),a);
                            source.mass=source.mass.plus(boundedMoments?compactPositive(value.mass(),me,a):compact(value.mass(),me,a),a);
                        }
                        sum.bulk=a.add(sum.bulk,Objects.requireNonNull(groupBulk));
                    }
                    var sources=receipt(reusedIntegrals?REUSED_SCALED_SHARED_QUERY:scaledSeries?SCALED_SHARED_QUERY:sharedMoments?SHARED_MARGINAL_QUERY:boundedMoments?BOUNDED_MOMENT_QUERY:COMPILED_QUERY,programFingerprint,minX,minZ,maxX,maxZ,slab.minY,slab.maxY,policy,area,totals,work,a);
                    Q substrate=ZERO,cover=ZERO;
                    for(var patch:contacts){work.add(1);substrate=a.add(substrate,belowContact(patch.bed,w.minY(),w.maxY(),a));cover=a.add(cover,belowContact(patch.roof,w.minY(),w.maxY(),a));}
                    Q total=a.mul(area,a.sub(w.maxY(),w.minY())),sediment=a.sub(cover,substrate),open=a.sub(total,cover);
                    if(substrate.signum()<0||sediment.signum()<0||open.signum()<0||!sediment.equals(q(sources.bulkM3()))
                            ||!a.add(a.add(substrate,sediment),open).equals(total))throw new Halt("JOINT_GEOMETRY_MISMATCH");
                    work.add(1);result.add(new JointSlice(fingerprint,slab,exact(substrate),sources,exact(open),exact(total)));
                }
                work.add(1L+result.size());PlanningCancellation.checkpoint();
                return new JointOutcome(Optional.of(result),"NONE",work.used);
            }catch(Halt failure){return new JointOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new JointOutcome(Optional.empty(),failure.reason,work.used);}
        }
    }
    private static CertifiedGeometrySlice receipt(String query,String fingerprint,double minX,double minZ,double maxX,double maxZ,double minY,double maxY,
            IntegrationPolicy policy,Q covered,TreeMap<Integer,LayerSum> totals,Work work,Arithmetic a) {
        var layers=new ArrayList<CertifiedLayer>();var exactLayers=new ArrayList<ExactLayerGeometry>();Q bulk=ZERO;Bound solid=Bound.zero(),mass=Bound.zero();
        for(var sum:totals.values()) {
            work.add(1);if(sum.bulk.signum()==0)continue;var sources=new ArrayList<CertifiedSource>();
            for(var source:sum.sources.values()) {
                work.add(1);sources.add(new CertifiedSource(source.identity.id,source.identity.rock,enclose(source.solid,a),enclose(source.mass,a)));
                solid=solid.plus(source.solid,a);mass=mass.plus(source.mass,a);
            }
            bulk=a.add(bulk,sum.bulk);layers.add(new CertifiedLayer(sum.event,enclose(new Bound(sum.bulk,sum.bulk),a),sources));exactLayers.add(new ExactLayerGeometry(sum.event,exact(sum.bulk)));
        }
        var sb=enclose(solid,a);var mb=enclose(mass,a);
        if(a.sub(a.of(sb.upper()),a.of(sb.lower())).compareTo(a.of(policy.maximumSolidWidthM3()))>0
                ||a.sub(a.of(mb.upper()),a.of(mb.lower())).compareTo(a.of(policy.maximumMassWidthKg()))>0)throw new Halt("OUTPUT_PRECISION_UNRESOLVED");
        String observer=NaturalDigests.digest(query,fingerprint,policy.toString(),Double.toHexString(minX),Double.toHexString(minZ),Double.toHexString(maxX),Double.toHexString(maxZ),Double.toHexString(minY),Double.toHexString(maxY));
        work.add(1L+layers.size()+exactLayers.size());PlanningCancellation.checkpoint();
        var output=new CertifiedFootprintSlice(fingerprint,query,observer,policy,minX,minZ,maxX,maxZ,minY,maxY,enclose(new Bound(covered,covered),a),enclose(new Bound(bulk,bulk),a),sb,mb,layers);
        return new CertifiedGeometrySlice(output,exact(bulk),exactLayers);
    }
    private record Identity(String id,GeologicalMaterial rock) { }
    private record SourceKey(int event,String id) { }
    private record SourceIdentity(Event event,GeologicalMaterial rock) { }
    private record Group(Event event,List<Identity> identities,List<List<Vertex>> sources,HorizontalFootprint horizontal) { }
    private record PreparedGroup(Event event,List<Identity> identities,CompiledSourceGroup sources,List<List<Vertex>> pendingSources,ColumnGeometry geometry) { }
    private record Contacts(String faceId,ContactField bed,ContactField roof) { }
    private record PreparedHead(FacePool pool,Q lower,Q upper) { }
    private record PreparedWaterContact(Contacts patch,Q area,PreparedHead head) { }
    static final class BasinWater {
        private final String footprint;
        private final IntegrationPolicy policy;
        private final Q area;
        private final List<PreparedWaterContact> contacts;
        private final Set<String> poolIds;
        private BasinWater(String footprint,IntegrationPolicy policy,Q area,List<PreparedWaterContact> contacts,Set<String> poolIds) {
            this.footprint=footprint;this.policy=policy;this.area=area;this.contacts=List.copyOf(contacts);this.poolIds=Collections.unmodifiableSet(new TreeSet<>(poolIds));
        }
        Set<String> poolIds(){return poolIds;}
        BasinContactOutcome measure(List<Slab> slabs,int maximumSlabs,long maximumWork) {
            Objects.requireNonNull(slabs);if(maximumSlabs<1||maximumSlabs>65536||maximumWork<1)throw new IllegalArgumentException("Invalid basin contact limits");
            PlanningCancellation.checkpoint();if(slabs.size()>maximumSlabs)return new BasinContactOutcome(Optional.empty(),"STRUCTURE_LIMIT",0);
            var work=new Work(maximumWork);
            try {
                work.add(1L+slabs.size());var input=List.copyOf(slabs);var result=new ArrayList<BasinContactSlice>();
                var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
                for(var slab:input) {
                    work.add(1);Q low=a.of(slab.minY),high=a.of(slab.maxY),depth=a.sub(high,low),substrate=ZERO,cover=ZERO,waterLow=ZERO,waterHigh=ZERO;
                    var sums=new TreeMap<String,Q[]>();for(String id:poolIds){work.add(1);sums.put(id,new Q[]{ZERO,ZERO});}
                    for(var prepared:contacts) {
                        work.add(1);var patch=prepared.patch;Q bed=belowContact(patch.bed,low,high,a),roof=belowContact(patch.roof,low,high,a);
                        Q open=a.sub(a.mul(prepared.area,depth),roof);if(open.signum()<0||roof.compareTo(bed)<0)throw new Halt("JOINT_GEOMETRY_MISMATCH");
                        substrate=a.add(substrate,bed);cover=a.add(cover,roof);var head=prepared.head;if(head==null)continue;
                        Q wl=waterAt(patch.roof,head.lower,low,high,open,a),wh=head.lower.equals(head.upper)?wl:waterAt(patch.roof,head.upper,low,high,open,a);
                        if(wl.signum()<0||wl.compareTo(wh)>0||wh.compareTo(open)>0)throw new Halt("JOINT_GEOMETRY_MISMATCH");
                        var sum=sums.get(head.pool.id);sum[0]=a.add(sum[0],wl);sum[1]=a.add(sum[1],wh);waterLow=a.add(waterLow,wl);waterHigh=a.add(waterHigh,wh);
                    }
                    Q total=a.mul(area,depth),sediment=a.sub(cover,substrate),open=a.sub(total,cover),airLow=a.sub(open,waterHigh),airHigh=a.sub(open,waterLow);
                    if(substrate.signum()<0||sediment.signum()<0||open.signum()<0||airLow.signum()<0||waterLow.compareTo(waterHigh)>0
                            ||!a.add(a.add(substrate,sediment),open).equals(total))throw new Halt("JOINT_GEOMETRY_MISMATCH");
                    var perPool=new TreeMap<String,WaterBounds>();for(var entry:sums.entrySet()){work.add(1);perPool.put(entry.getKey(),new WaterBounds(exact(entry.getValue()[0]),exact(entry.getValue()[1])));}
                    var geometry=new ContactSlice(footprint,CONTACT_QUERY,slab,exact(substrate),exact(sediment),exact(open),exact(total));
                    work.add(2);result.add(new BasinContactSlice(new WaterContactSlice(geometry,exact(waterLow),exact(waterHigh),exact(airLow),exact(airHigh)),perPool));
                }
                work.add(1L+result.size());PlanningCancellation.checkpoint();return new BasinContactOutcome(Optional.of(result),"NONE",work.used);
            }catch(Halt failure){return new BasinContactOutcome(Optional.empty(),failure.reason,work.used);}
            catch(Refusal failure){return new BasinContactOutcome(Optional.empty(),failure.reason,work.used);}
        }
        private static Q waterAt(ContactField roof,Q head,Q low,Q high,Q open,Arithmetic a) {
            a.charge(1);if(head.compareTo(low)<=0)return ZERO;if(head.compareTo(high)>=0)return open;
            return a.sub(aboveContact(roof,head,a),aboveContact(roof,low,a));
        }
    }
    private record Inputs(Q area,int entries,List<Group> groups,List<Contacts> contacts) { }
    private static final class SourceSum {final Identity identity;Bound solid=Bound.zero(),mass=Bound.zero();SourceSum(Identity identity){this.identity=identity;}}
    private static final class LayerSum {final Event event;Q bulk=ZERO;final TreeMap<String,SourceSum> sources=new TreeMap<>();LayerSum(Event event){this.event=event;}}
    private static Q checked(ExactRational r,IntegrationPolicy policy,Work work) {
        work.add(1L+(r.numerator().bitLength()+(long)r.denominator().bitLength())/64);
        if(r.numerator().bitLength()>policy.maximumRationalBits()||r.denominator().bitLength()>policy.maximumRationalBits())throw new Refusal("RATIONAL_BITS_EXHAUSTED");return q(r);
    }
    private static Bound compact(Bound b,Q error,Arithmetic a){return b.lower().equals(b.upper())?b:a.dyadicEnclosure(b,error);}
    private static Bound compactPositive(Bound b,Q error,Arithmetic a){return compact(b,b.lower().signum()>0?a.min(error,b.lower()):error,a);}
    private static Enclosure enclose(Bound b,Arithmetic a){return new Enclosure(a.rounded(b.lower(),false),a.rounded(b.upper(),true));}
    private static ExactRational exact(Q q){return new ExactRational(q.n(),q.d());}
    private static Q q(ExactRational r){return new Q(r.numerator(),r.denominator());}
    private static boolean same(double a,double b){return Double.doubleToLongBits(a)==Double.doubleToLongBits(b);}
    private static void requireRectangle(double minX,double minZ,double maxX,double maxZ) {
        if(!Double.isFinite(minX)||!Double.isFinite(minZ)||!Double.isFinite(maxX)||!Double.isFinite(maxZ)||minX>=maxX||minZ>=maxZ)
            throw new IllegalArgumentException("Finite positive footprint required");
    }
}
