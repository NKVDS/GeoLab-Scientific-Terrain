package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Ice-free static relict of formerly creeping permafrost debris. A former
 * glacier flag or a long talus apron cannot substitute for creep history.
 * Explicit nonuniform section profiles express actual relief, not textures. */
public final class MetreRelictTongueCompiler {
    private MetreRelictTongueCompiler(){}
    public record CreepHistory(String id,double formerTemperatureC,int frozenYears,double cumulativeDisplacement,
                               double formerGroundIceFraction,boolean presentlyIceFreeAndStationary,String evidence){
        public CreepHistory {MetreGenerationEvents.text(id);MetreGenerationEvents.text(evidence);MetreDepositProfiles.finite(formerTemperatureC,cumulativeDisplacement,formerGroundIceFraction);if(formerTemperatureC>=0||frozenYears<2||cumulativeDisplacement<=0||formerGroundIceFraction<=0||formerGroundIceFraction>=.8||!presentlyIceFreeAndStationary)throw new IllegalArgumentException("Relict needs former frozen creep and present inactive ice-free history");}
    }
    public record Body(String id,String sourceId,List<MetreDepositProfiles.Section> profile,double porosity,
                       double minimumConfinement,CreepHistory history){
        public Body {MetreGenerationEvents.text(id);MetreGenerationEvents.text(sourceId);profile=List.copyOf(profile);MetreDepositProfiles.validate(profile);Objects.requireNonNull(history);MetreErosionInventory.solidDebit(0,porosity);MetreDepositProfiles.finite(minimumConfinement);if(minimumConfinement<=0||history.formerGroundIceFraction()>porosity)throw new IllegalArgumentException("Tongue needs actual confinement and pore/ground-ice budget");for(var s:profile)if(s.value()<=0)throw new IllegalArgumentException("Positive former body thickness required");}
    }
    public record Port(String sourceId,Point boundary,Point outside,double outsideBedY,String evidence){public Port {MetreGenerationEvents.text(sourceId);MetreGenerationEvents.text(evidence);Objects.requireNonNull(boundary);Objects.requireNonNull(outside);MetreDepositProfiles.finite(outsideBedY);}}
    public record Observation(String id,long columns,long solidDebit,int visibleRidges,int visibleTroughs,double frontRelief,List<MetreDebrisRouting.Result> routes){public Observation {routes=List.copyOf(routes);}}
    public record Balance(long measuredSolid,long bodySolid,long exportedSolid){}
    public record Export(String sourceId,long solidVolume,Port port,MetreDebrisRouting.Result route){}
    public record Result(MetreDebrisDetachment.Result source,SpatialMetreMaterialLedger materials,List<Observation> observations,List<Export> exports,Map<String,Balance> balances,List<Body> bodies,MetreGenerationEvents.Lineage materialTrace){
        public Result {observations=List.copyOf(observations);exports=List.copyOf(exports);balances=Map.copyOf(balances);bodies=List.copyOf(bodies);}
        public StagedMetrePatch dry(){return source.dry();}
        public SpatialMetrePlanCompiler.Geometry candidate(String slot,String alternative,StagedMetreHydrology water){if(water!=null)water.requireMaterials(materials);return new SpatialMetrePlanCompiler.Geometry(slot,alternative,dry(),water,materials,MetreGenerationEvents.candidate(dry(),materials,water,slot+"/"+alternative,materialTrace));}
        public MetreDepositReworking.Result rework(List<MetreDepositReworking.Compaction> compactions,List<MetreDepositReworking.Break> breaks,List<MetreDepositReworking.Channel> channels,List<MetreDepositReworking.Receiver> receivers,int maximumColumns,int maximumEdits,int maximumSteps,long maximumVisits){
            for(var c:compactions){var body=bodies.stream().filter(b->b.id().equals(c.depositPrefix())).findFirst().orElseThrow(()->new IllegalArgumentException("Settlement lacks its actual parent tongue"));if(c.formerGroundIceFraction()>body.history().formerGroundIceFraction())throw new IllegalArgumentException("Settlement exceeds recorded former ground-ice fraction");}
            for(var cut:breaks){var body=bodies.stream().filter(b->b.id().equals(cut.depositPrefix())).findFirst().orElseThrow(()->new IllegalArgumentException("Broken front lacks actual parent tongue"));for(var section:cut.removal()){var location=MetreDepositProfiles.sample(body.profile(),section.centre().x(),section.centre().z());if(location.along()<location.totalLength()-2*location.halfWidth())throw new IllegalArgumentException("A central hole cannot be called a broken tongue front");}}
            return MetreDepositReworking.compile(dry(),materials,materialTrace,compactions,breaks,channels,receivers,maximumColumns,maximumEdits,maximumSteps,maximumVisits);
        }
    }
    public static Result compile(MetreDebrisDetachment.Result sources,List<Body> input,List<Port> ports,int maximumColumns,int maximumBodies,int maximumSteps,long maximumVisits){
        var dry=sources.dry();var b=dry.bounds();int n=Math.multiplyExact(b.width(),b.depth());var common=dry.lineage().orElseThrow().environment();
        if(n>maximumColumns||maximumBodies<1||input.size()>maximumBodies||maximumSteps<1||maximumVisits<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: relict tongue");
        var ids=new HashSet<String>();var occupied=new BitSet(n);var debits=new ArrayList<SpatialMetreMaterialLedger.DepositDebit>();var observations=new ArrayList<Observation>();long visits=0;
        for(var body:input.stream().sorted(Comparator.comparing(Body::id)).toList()){
            if(!ids.add(body.id()))throw new IllegalArgumentException("Duplicate relict tongue");var source=sources.sources().stream().filter(s->s.measured().id().equals(body.sourceId())).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown debris feeder"));
            MetreDepositProfiles.requireComplete(b,body.profile());
            for(int k=0;k<body.profile().size();k++){
                var section=body.profile().get(k);if(!contains(b,section.centre()))throw new IllegalArgumentException("Tongue centre outside support");var sampled=MetreDepositProfiles.sample(body.profile(),section.centre().x(),section.centre().z());int nx=(int)Math.round(-sampled.directionZ()*section.halfWidth()),nz=(int)Math.round(sampled.directionX()*section.halfWidth());Point left=new Point(section.centre().x()+nx,section.centre().z()+nz),right=new Point(section.centre().x()-nx,section.centre().z()-nz);
                if(!contains(b,left)||!contains(b,right)||Math.min(dry.stagedHeight(left.x(),left.z()),dry.stagedHeight(right.x(),right.z()))-dry.stagedHeight(section.centre().x(),section.centre().z())<body.minimumConfinement())throw new IllegalArgumentException("No actual receiving-valley confinement");
                if(k>0&&dry.stagedHeight(section.centre().x(),section.centre().z())>dry.stagedHeight(body.profile().get(k-1).centre().x(),body.profile().get(k-1).centre().z()))throw new IllegalArgumentException("Tongue axis climbs actual substrate");
            }
            double[] top=new double[n];long columns=0;var routes=new ArrayList<MetreDebrisRouting.Result>();
            for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
                visits=Math.addExact(visits,body.profile().size());if(visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: tongue survey");Point p=new Point(x,z);int i=MetreAncientIceHistory.index(b,p);double bed=dry.stagedHeight(x,z),add=MetreDepositProfiles.thickness(body.profile(),x,z);top[i]=bed;
                if(add<=0||Math.floor(bed+add)<=Math.floor(bed))continue;if(occupied.get(i)||sources.sources().stream().anyMatch(s->contains(s.proposal().scar().bounds(),p)))throw new IllegalArgumentException("Overlapping tongue or feeder support");
                if(bed+add>source.minimumReleasedBlockY())throw new IllegalArgumentException("Tongue top exceeds actual feeder release height");common.requireNatural(bed+add);
                var route=MetreDebrisRouting.route(dry,source.exit(),p,maximumSteps,maximumVisits-visits);visits+=route.examinedEdges();if(route.status()!=MetreDebrisRouting.Status.FOUND)throw new IllegalStateException("No actual debris-to-tongue route: "+route.status()+" from="+source.exit()+" to="+p);routes.add(route);top[i]=bed+add;occupied.set(i);columns++;
            }
            if(columns==0)throw new IllegalArgumentException("Relict body below metre resolution");var debit=SpatialMetreMaterialLedger.sampleDeposit(dry,body.id()+"/relict-debris",source.measured().resource(),SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,body.porosity(),(x,z)->top[MetreAncientIceHistory.index(b,new Point(x,z))],maximumColumns);debit=debit.withSediment(source.measured(),com.geolab.worldgen.geology.SedimentMaterial.Process.COLLUVIAL,-1);debits.add(debit);
            int ridges=0,troughs=0;for(int k=1;k<body.profile().size()-1;k++){
                var a=body.profile().get(k-1).centre();var c=body.profile().get(k).centre();var d=body.profile().get(k+1).centre();double ya=top[MetreAncientIceHistory.index(b,a)],yc=top[MetreAncientIceHistory.index(b,c)],yd=top[MetreAncientIceHistory.index(b,d)];if(Math.floor(yc)>Math.max(Math.floor(ya),Math.floor(yd)))ridges++;if(Math.floor(yc)<Math.min(Math.floor(ya),Math.floor(yd)))troughs++;
            }
            var front=body.profile().get(body.profile().size()-1).centre();observations.add(new Observation(body.id(),columns,debit.solidCubicMetres(),ridges,troughs,top[MetreAncientIceHistory.index(b,front)]-dry.stagedHeight(front.x(),front.z()),routes));
        }
        var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",common.fingerprint(),n,n)),debits);var portMap=new HashMap<String,Port>();for(var port:ports)if(portMap.putIfAbsent(port.sourceId(),port)!=null)throw new IllegalArgumentException("Duplicate feeder export");
        var balances=new TreeMap<String,Balance>();var exports=new ArrayList<Export>();
        for(var source:sources.sources()){
            long spent=materials.demand().getOrDefault(source.measured().resource(),0L),stock=source.measured().solidCubicMetres();if(spent>stock)throw new IllegalArgumentException("Relict tongue exceeds independent feeder stock");long out=stock-spent;
            if(out>0){var port=portMap.get(source.measured().id());if(port==null||!contains(b,port.boundary())||contains(b,port.outside())||Math.abs((long)port.boundary().x()-port.outside().x())+Math.abs((long)port.boundary().z()-port.outside().z())!=1||common.height(port.outside().x(),port.outside().z())!=port.outsideBedY()||port.outsideBedY()>dry.stagedHeight(port.boundary().x(),port.boundary().z()))throw new IllegalArgumentException("Missing or invalid feeder transfer boundary");var route=MetreDebrisRouting.route(dry,source.exit(),port.boundary(),maximumSteps,maximumVisits-visits);visits+=route.examinedEdges();if(route.status()!=MetreDebrisRouting.Status.FOUND)throw new IllegalStateException("Feeder export route incomplete");exports.add(new Export(source.measured().id(),out,port,route));}
            balances.put(source.measured().id(),new Balance(stock,spent,out));
        }
        for(var id:portMap.keySet())if(sources.sources().stream().noneMatch(s->s.measured().id().equals(id)))throw new IllegalArgumentException("Unknown feeder export source");
        var trace=MetreGenerationEvents.append(dry.lineage().orElseThrow(),MetreGenerationEvents.Stage.PERMAFROST_CREEP_HISTORY,MetreGenerationEvents.digest(input.stream().sorted(Comparator.comparing(Body::id)).toList().toString(),observations.toString(),exports.toString(),balances.toString()),sources.sources().stream().map(s->s.measured().patch().lineage().orElseThrow()).toArray(MetreGenerationEvents.Lineage[]::new));
        trace=MetreGenerationEvents.append(trace,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,materials.fingerprint());return new Result(sources,materials,observations,exports,balances,input.stream().sorted(Comparator.comparing(Body::id)).toList(),trace);
    }
}
