package com.geolab.worldgen.metre;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import static com.geolab.worldgen.metre.MetreGenerationEvents.Stage;

/** Funded static floor/shore sediment on a complete native dry bed. Stock is
 * measured independently, transport uses the actual bed, and the final water
 * is solved afterwards. Geometry and declared model-step flux are teaching
 * proxies, not calibrated sediment dynamics or fluid simulation. */
public final class MetreLakeFloorCompiler {
    private MetreLakeFloorCompiler(){}
    public enum Kind { THIN_COVER, THICK_COVER, CONE_INTRUSION, COLLAPSE_BANK, FINE_SHALLOWS, INFLOW_FAN, MORAINE_CONTROL, DEBRIS_CONTROL }
    public record Inflow(StagedMetreHydrology diagnosticWater,double routedRecharge,double solidFluxPerModelStep,int modelSteps) {
        public Inflow {
            java.util.Objects.requireNonNull(diagnosticWater);
            if(!Double.isFinite(routedRecharge)||routedRecharge<=0||routedRecharge>diagnosticWater.witness().netRecharge()
                    ||!Double.isFinite(solidFluxPerModelStep)||solidFluxPerModelStep<=0||modelSteps<1
                    ||!Double.isFinite(solidFluxPerModelStep*modelSteps))throw new IllegalArgumentException("Missing independent inlet water/sediment flux");
        }
    }
    public record Body(String id,String dryFingerprint,Kind kind,String sourceId,Point deliveryStart,
                       MetreDebrisGeometry.Footprint footprint,double maximumThickness,double porosity,
                       SpatialMetreMaterialLedger.DepositMaterial material,String historyEvidence,Optional<Inflow> inflow) {
        public Body {
            for(String s:List.of(id,dryFingerprint,sourceId,historyEvidence))MetreGenerationEvents.text(s);
            java.util.Objects.requireNonNull(kind);java.util.Objects.requireNonNull(deliveryStart);java.util.Objects.requireNonNull(footprint);java.util.Objects.requireNonNull(material);
            inflow=java.util.Objects.requireNonNull(inflow);
            if(!Double.isFinite(maximumThickness)||maximumThickness<=0)throw new IllegalArgumentException("Invalid floor thickness");
            MetreErosionInventory.solidDebit(0,porosity);
            if(kind==Kind.THIN_COVER&&maximumThickness>2||kind==Kind.THICK_COVER&&maximumThickness<3
                    ||kind==Kind.CONE_INTRUSION&&footprint.shape()!=MetreDebrisGeometry.Shape.CONE
                    ||(kind==Kind.FINE_SHALLOWS||kind==Kind.INFLOW_FAN)&&material!=SpatialMetreMaterialLedger.DepositMaterial.CLAY
                    ||(kind==Kind.INFLOW_FAN)!=inflow.isPresent())throw new IllegalArgumentException("Contradictory floor proposal");
        }
    }
    public record ProtectedChannel(String dryFingerprint,List<Point> points) {
        public ProtectedChannel {MetreGenerationEvents.text(dryFingerprint);points=List.copyOf(points);if(points.size()<2)throw new IllegalArgumentException("Channel has no actual path");}
    }
    public record Settlement(String id,Kind proposedKind,String sourceId,long bulkBlocks,long solidDebit,
                             MetreDebrisRouting.Result route,String historyEvidence) {}
    public record ExportIntent(String sourceId,Point sourceStart,Point boundary,Point receiver,double receiverBedY,String conditionsFingerprint,Optional<MetreFluvialSedimentRouting.HydraulicExport> hydraulic) {
        public ExportIntent(String sourceId,Point sourceStart,Point boundary,Point receiver,double receiverBedY,String conditionsFingerprint){this(sourceId,sourceStart,boundary,receiver,receiverBedY,conditionsFingerprint,Optional.empty());}
        public ExportIntent {hydraulic=java.util.Objects.requireNonNull(hydraulic);MetreGenerationEvents.text(sourceId);MetreGenerationEvents.text(conditionsFingerprint);java.util.Objects.requireNonNull(sourceStart);java.util.Objects.requireNonNull(boundary);java.util.Objects.requireNonNull(receiver);if(!Double.isFinite(receiverBedY))throw new IllegalArgumentException("Invalid external receiving bed");}
    }
    public record ExportReceipt(String sourceId,long solidCubicMetres,ExportIntent port,MetreDebrisRouting.Result route) {}
    public record Balance(long measuredSolid,long depositedSolid,long exportedSolid) {}
    public record Result(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,MetreErosionInventory inventory,
                         List<Settlement> settlements,List<ExportReceipt> exports,java.util.Map<String,Balance> balances,MetreGenerationEvents.Lineage materialTrace,int protectedChannelColumns) {
        public Result {settlements=List.copyOf(settlements);exports=List.copyOf(exports);balances=java.util.Map.copyOf(balances);}
        public SpatialMetrePlanCompiler.Geometry candidate(String slotId,String alternative,StagedMetreHydrology water) {
            if(water!=null)water.requireMaterials(materials);
            return new SpatialMetrePlanCompiler.Geometry(slotId,alternative,dry,water,materials,
                    MetreGenerationEvents.candidate(dry,materials,water,slotId+"/"+alternative,materialTrace));
        }
        public StagedMetreHydrology solve(List<StagedMetreHydrology.Parent> parents,int maximumColumns,int maximumBasins,long maximumVisits) {
            return StagedMetreHydrology.compileBasins(dry,materials,parents,maximumColumns,maximumBasins,maximumVisits).withMaterialTrace(materialTrace);
        }
    }
    public static Result compile(StagedMetrePatch dry,MetreErosionInventory inventory,List<Body> proposals,
                                 List<ProtectedChannel> channels,int maximumColumns,int maximumBodies,
                                 int maximumRouteSteps,long maximumRouteEdges,long maximumColumnVisits) {
        return compile(dry,inventory,proposals,channels,List.of(),maximumColumns,maximumBodies,maximumRouteSteps,maximumRouteEdges,maximumColumnVisits);
    }
    public static Result compile(StagedMetrePatch dry,MetreErosionInventory inventory,List<Body> proposals,
                                 List<ProtectedChannel> channels,List<ExportIntent> exportIntents,int maximumColumns,int maximumBodies,
                                 int maximumRouteSteps,long maximumRouteEdges,long maximumColumnVisits) {
        exportIntents=List.copyOf(exportIntents);
        var parent=dry.lineage().orElseThrow(()->new IllegalArgumentException("Lake floor needs shared native environment"));
        var common=parent.environment();var bounds=dry.bounds();long count=(long)bounds.width()*bounds.depth();
        proposals=List.copyOf(proposals);channels=List.copyOf(channels);java.util.Objects.requireNonNull(inventory);
        if(maximumColumns<1||count>maximumColumns||count>com.geolab.worldgen.v3.StaticBasinSolver.MAX_NATIVE_CELLS||maximumBodies<1||proposals.size()>maximumBodies||exportIntents.size()>maximumBodies
                ||maximumColumnVisits<1||count>maximumColumnVisits/Math.max(1,proposals.size()))throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete floor measurement");
        var sources=new java.util.HashMap<String,MetreErosionInventory.Source>();
        for(var source:inventory.sources()){
            var s=source.patch();if(!MetrePeakCrown.contains(bounds,s.bounds())||s.lineage().isEmpty()
                    ||!s.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint()))throw new IllegalArgumentException("Floor source leaves actual shared dry support");
            var b=s.bounds();for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++)
                if(Double.compare(s.stagedHeight(x,z),dry.stagedHeight(x,z))!=0)throw new IllegalArgumentException("Floor source differs from current eroded bed");
            sources.put(source.id(),source);
        }
        var protectedCells=new BitSet((int)count);
        long channelVisits=0;
        for(var channel:channels){
            channelVisits=Math.addExact(channelVisits,channel.points().size());if(channelVisits>maximumColumnVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: channel preservation");
            if(!channel.dryFingerprint().equals(dry.witness().patchFingerprint())||!parent.contains(Stage.VALLEY))throw new IllegalArgumentException("Protected path lacks existing valley parent");
            Point previous=null;for(var point:channel.points()){
                if(!MetreDebrisGeometry.contains(bounds,point)||dry.stagedHeight(point.x(),point.z())>=dry.stagedHostHeight(point.x(),point.z()))throw new IllegalArgumentException("Protected channel must already be incised");
                if(previous!=null&&(Math.abs((long)point.x()-previous.x())+Math.abs((long)point.z()-previous.z())!=1
                        ||dry.stagedHeight(point.x(),point.z())>dry.stagedHeight(previous.x(),previous.z())))throw new IllegalArgumentException("Protected channel is not a descending connected bed path");
                protectedCells.set(index(bounds,point.x(),point.z()));previous=point;
            }
        }
        var ordered=proposals.stream().sorted(java.util.Comparator.comparing(Body::id)).toList();var ids=new HashSet<String>();
        var routes=new ArrayList<MetreDebrisRouting.Result>();var allowed=new ArrayList<BitSet>();var releasedY=new ArrayList<Integer>();
        var trace=parent;long remainingEdges=maximumRouteEdges;
        for(var body:ordered){
            if(!ids.add(body.id())||!body.dryFingerprint().equals(dry.witness().patchFingerprint())||!MetrePeakCrown.contains(bounds,body.footprint().bounds()))throw new IllegalArgumentException("Duplicate, stale or truncated floor proposal");
            var source=sources.get(body.sourceId());if(source==null||source.solidCubicMetres()<1||!MetreDebrisGeometry.contains(source.patch().bounds(),body.deliveryStart()))throw new IllegalArgumentException("Floor delivery lacks measured source stock");
            var sb=source.patch().bounds();int minimumReleased=Integer.MAX_VALUE;
            for(int z=sb.minZ();z<sb.minZ()+sb.depth();z++)for(int x=sb.minX();x<sb.minX()+sb.width();x++)
                if(Math.floor(source.patch().stagedHostHeight(x,z))>Math.floor(source.patch().stagedHeight(x,z)))minimumReleased=Math.min(minimumReleased,(int)Math.floor(source.patch().stagedHeight(x,z))+1);
            if(Math.floor(source.patch().stagedHostHeight(body.deliveryStart().x(),body.deliveryStart().z()))<=Math.floor(dry.stagedHeight(body.deliveryStart().x(),body.deliveryStart().z())))throw new IllegalArgumentException("Delivery starts outside actual released rock");
            if(body.kind()==Kind.MORAINE_CONTROL){if(!body.historyEvidence().equals(common.ancientIceEvidence())||common.sample(body.deliveryStart().x(),body.deliveryStart().z()).ancientIce()<=0)throw new IllegalArgumentException("Moraine lacks shared ancient-ice source");}
            else if(!body.historyEvidence().equals(common.fingerprint()))throw new IllegalArgumentException("Floor structure/history belongs to another environment");
            if(remainingEdges<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: floor delivery edges");
            var route=MetreDebrisRouting.route(dry,body.deliveryStart(),body.footprint().centre(),maximumRouteSteps,remainingEdges);
            remainingEdges-=route.examinedEdges();if(route.status()!=MetreDebrisRouting.Status.FOUND||route.descentMetres()<=0)throw new IllegalStateException("Floor source has no complete downhill delivery route: "+route.status());
            routes.add(route);releasedY.add(minimumReleased);
            if(body.inflow().isPresent()){
                var diagnostic=body.inflow().orElseThrow().diagnosticWater();if(!diagnostic.witness().dryFingerprint().equals(dry.witness().patchFingerprint())||diagnostic.dry().lineage().isEmpty()
                        ||!diagnostic.dry().lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint())||diagnostic.finalBedMaterials().isPresent())throw new IllegalArgumentException("Inlet diagnostic must precede this exact bare dry bed settlement");
                if(diagnostic.stagedColumn(body.footprint().centre().x(),body.footprint().centre().z()).waterFirstAirY().isEmpty())throw new IllegalArgumentException("Inlet fan does not reach an existing water receiver");
                trace=MetreGenerationEvents.append(trace,Stage.BASIN_WATER_DIAGNOSTIC,MetreGenerationEvents.digest(diagnostic.witness().fingerprint(),Double.toHexString(body.inflow().orElseThrow().routedRecharge()),Double.toHexString(body.inflow().orElseThrow().solidFluxPerModelStep()),Integer.toString(body.inflow().orElseThrow().modelSteps())));
            }
            allowed.add(reachable(dry,body,(int)count));
        }
        double[] finalTop=new double[(int)count];int[] owner=new int[(int)count];java.util.Arrays.fill(owner,-1);
        for(int z=0;z<bounds.depth();z++)for(int x=0;x<bounds.width();x++){
            int ax=bounds.minX()+x,az=bounds.minZ()+z,i=z*bounds.width()+x;double base=dry.stagedHeight(ax,az),best=0;
            if(!protectedCells.get(i))for(int k=0;k<ordered.size();k++){
                var body=ordered.get(k);if(!allowed.get(k).get(i))continue;
                double add=body.maximumThickness()*body.footprint().weight(ax,az);if(add>best){best=add;owner[i]=k;}
            }
            finalTop[i]=base+best;common.requireNatural(finalTop[i]);
            if(owner[i]>=0&&finalTop[i]>releasedY.get(owner[i]))throw new IllegalArgumentException("Deposit top rises above independently released source stock");
        }
        var debits=new ArrayList<SpatialMetreMaterialLedger.DepositDebit>();var settlements=new ArrayList<Settlement>();
        for(int k=0;k<ordered.size();k++){
            final int slot=k;var body=ordered.get(k);boolean occupied=false;
            for(int i=0;i<owner.length;i++)if(owner[i]==k&&Math.floor(finalTop[i])>Math.floor(dry.stagedHeight(bounds.minX()+i%bounds.width(),bounds.minZ()+i/bounds.width()))){occupied=true;break;}
            if(!occupied)continue;
            var debit=SpatialMetreMaterialLedger.sampleDeposit(dry,body.id(),sources.get(body.sourceId()).resource(),body.material(),body.porosity(),
                    (x,z)->owner[index(bounds,x,z)]==slot?finalTop[index(bounds,x,z)]:dry.stagedHeight(x,z),maximumColumns);
            debit=debit.withSediment(sources.get(body.sourceId()),body.kind()==Kind.MORAINE_CONTROL?
                    com.geolab.worldgen.geology.SedimentMaterial.Process.GLACIAL:com.geolab.worldgen.geology.SedimentMaterial.Process.LAKE_FLOOR,-1);
            if(body.inflow().isPresent()&&debit.solidCubicMetres()>body.inflow().orElseThrow().solidFluxPerModelStep()*body.inflow().orElseThrow().modelSteps())throw new IllegalArgumentException("Inlet sediment exceeds independently declared model-step flux");
            debits.add(debit);settlements.add(new Settlement(body.id(),body.kind(),body.sourceId(),debit.bulkCubicMetres(),debit.solidCubicMetres(),routes.get(k),body.historyEvidence()));
        }
        var ledger=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",common.fingerprint(),count,count)),debits);
        for(var demand:ledger.demand().entrySet())if(demand.getValue()>inventory.supplies().getOrDefault(demand.getKey(),0L))throw new IllegalArgumentException("Floor deposits exceed independently measured solid stock");
        var ports=new java.util.HashMap<String,ExportIntent>();for(var port:exportIntents)if(!sources.containsKey(port.sourceId())||ports.putIfAbsent(port.sourceId(),port)!=null)throw new IllegalArgumentException("Unknown or duplicate floor export source");
        var exports=new ArrayList<ExportReceipt>();var balances=new java.util.TreeMap<String,Balance>();
        var receiverUsed=new java.util.HashMap<Point,Long>();var receiverModels=new java.util.HashMap<Point,String>();
        for(var source:inventory.sources()){
            long used=ledger.demand().getOrDefault(source.resource(),0L),remainder=source.solidCubicMetres()-used;
            if(remainder>0){
                var port=ports.get(source.id());if(port==null)throw new IllegalStateException("Floor has unplaced measured stock; provide an observed external transfer port");
                if(!port.conditionsFingerprint().equals(common.fingerprint())||!MetreDebrisGeometry.contains(source.patch().bounds(),port.sourceStart())
                        ||Math.floor(source.patch().stagedHostHeight(port.sourceStart().x(),port.sourceStart().z()))<=Math.floor(source.patch().stagedHeight(port.sourceStart().x(),port.sourceStart().z()))
                        ||!MetreDebrisGeometry.contains(bounds,port.boundary())||MetreDebrisGeometry.contains(bounds,port.receiver())
                        ||Math.abs((long)port.boundary().x()-port.receiver().x())+Math.abs((long)port.boundary().z()-port.receiver().z())!=1
                        ||Double.compare(common.height(port.receiver().x(),port.receiver().z()),port.receiverBedY())!=0
                        ||port.receiverBedY()>dry.stagedHeight(port.boundary().x(),port.boundary().z()))throw new IllegalArgumentException("Invalid observed floor export port");
                if(remainingEdges<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: floor export edges");
                if(port.hydraulic().isPresent()){
                    var model=port.hydraulic().orElseThrow();String old=receiverModels.putIfAbsent(port.boundary(),model.fingerprint());
                    if(old!=null&&!old.equals(model.fingerprint()))throw new IllegalArgumentException("One receiver cannot have conflicting residual capacities");
                    long total=receiverUsed.merge(port.boundary(),remainder,Math::addExact);
                    if(total>model.residualSolidCapacity()*model.durationSeconds())throw new IllegalArgumentException("Hydraulic export exceeds shared residual capacity");
                    trace=MetreGenerationEvents.append(trace,Stage.BASIN_WATER_DIAGNOSTIC,model.fingerprint());
                }
                var route=port.hydraulic().isPresent()?MetreFluvialSedimentRouting.route(dry,source,port,maximumRouteSteps,remainingEdges):MetreDebrisRouting.route(dry,port.sourceStart(),port.boundary(),maximumRouteSteps,remainingEdges);remainingEdges-=route.examinedEdges();
                if(route.status()!=MetreDebrisRouting.Status.FOUND)throw new IllegalStateException("Floor export route incomplete: "+route.status());
                exports.add(new ExportReceipt(source.id(),remainder,port,route));
            }
            balances.put(source.id(),new Balance(source.solidCubicMetres(),used,remainder));
        }
        var sourceTraces=inventory.sources().stream().map(s->s.patch().lineage().orElseThrow()).toArray(MetreGenerationEvents.Lineage[]::new);
        trace=MetreGenerationEvents.append(trace,Stage.BASIN_SEDIMENT_TRANSPORT,MetreGenerationEvents.digest(settlements.toString(),protectedCells.toString(),exports.toString(),balances.toString()),sourceTraces);
        trace=MetreGenerationEvents.append(trace,Stage.MATERIAL_SETTLEMENT,ledger.fingerprint());
        return new Result(dry,ledger,inventory,settlements,exports,balances,trace,protectedCells.cardinality());
    }
    private static BitSet reachable(StagedMetrePatch dry,Body body,int count){
        var b=dry.bounds();var seen=new BitSet(count);var queue=new ArrayDeque<Point>();queue.add(body.deliveryStart());seen.set(index(b,body.deliveryStart().x(),body.deliveryStart().z()));
        while(!queue.isEmpty()){
            var p=queue.remove();for(int[] d:NEIGHBOURS){int x=p.x()+d[0],z=p.z()+d[1];var next=new Point(x,z);
                if(!MetreDebrisGeometry.contains(b,next))continue;int i=index(b,x,z);if(seen.get(i))continue;
                boolean submerged=body.inflow().isPresent()&&body.inflow().orElseThrow().diagnosticWater().stagedColumn(x,z).waterFirstAirY().isPresent()
                        &&body.inflow().orElseThrow().diagnosticWater().stagedColumn(p.x(),p.z()).waterFirstAirY().equals(body.inflow().orElseThrow().diagnosticWater().stagedColumn(x,z).waterFirstAirY());
                if(dry.stagedHeight(x,z)>dry.stagedHeight(p.x(),p.z())&&!submerged)continue;
                seen.set(i);queue.add(next);
            }
        }
        return seen;
    }
    private static final int[][] NEIGHBOURS={{1,0},{-1,0},{0,1},{0,-1}};
    private static int index(StagedMetrePatch.Bounds b,int x,int z){return (z-b.minZ())*b.width()+x-b.minX();}
}
