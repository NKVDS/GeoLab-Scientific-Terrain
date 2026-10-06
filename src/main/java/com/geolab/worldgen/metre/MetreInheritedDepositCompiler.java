package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Native till cover, ice-margin ridges and exposed transported boulders.
 * Recipient geometry never changes already frozen glacial source credit.
 * Different epochs and named remnants are accepted only at actual former
 * margins. Till fabric uses stable column-scale coarse/fine block proxies. */
public final class MetreInheritedDepositCompiler {
    private MetreInheritedDepositCompiler(){}
    public enum Kind { THIN_COVER, PATCH_COVER, THICK_COVER, LATERAL_MORAINE, TERMINAL_MORAINE, RECESSIONAL_MORAINE, SMALL_REMNANT, ERRATIC }
    public record Fabric(double fines,double coarse,double blocks){public Fabric {MetreDepositProfiles.finite(fines,coarse,blocks);if(fines<0||coarse<0||blocks<0||Math.abs(fines+coarse+blocks-1)>1e-9)throw new IllegalArgumentException("Invalid unsorted till fractions");}}
    public record Body(String id,String sourceId,String epochId,Kind kind,List<MetreDepositProfiles.Section> profile,
                       double porosity,Fabric fabric,double marginTolerance,String preservationEvidence){
        public Body {for(String s:List.of(id,sourceId,epochId,preservationEvidence))MetreGenerationEvents.text(s);Objects.requireNonNull(kind);Objects.requireNonNull(fabric);profile=List.copyOf(profile);MetreDepositProfiles.validate(profile);MetreErosionInventory.solidDebit(0,porosity);if(kind==Kind.ERRATIC&&porosity!=0)throw new IllegalArgumentException("An intact erratic cannot borrow till pore-volume allowance");MetreDepositProfiles.finite(marginTolerance);if(marginTolerance<0)throw new IllegalArgumentException("Invalid margin tolerance");for(var s:profile){if(s.value()<=0||kind==Kind.THIN_COVER&&s.value()>2||kind==Kind.THICK_COVER&&s.value()<3)throw new IllegalArgumentException("Contradictory cover profile");}}
    }
    public record ExportPort(String sourceId,String epochId,Point inside,Point outside,double outsideIceSurfaceY,double outsideBedY,String evidence){
        public ExportPort {MetreGenerationEvents.text(sourceId);MetreGenerationEvents.text(epochId);MetreGenerationEvents.text(evidence);Objects.requireNonNull(inside);Objects.requireNonNull(outside);MetreDepositProfiles.finite(outsideIceSurfaceY,outsideBedY);}
    }
    public record Settlement(String id,Kind kind,String epochId,long columns,long solidDebit,double minimumThickness,double maximumThickness,List<MetreAncientIceHistory.Route> routes,boolean exposedErratic){public Settlement {routes=List.copyOf(routes);}}
    public record Export(ExportPort port,long solidVolume,MetreAncientIceHistory.Route route){}
    public record Balance(long measuredSolid,long depositedSolid,long exportedSolid){}
    public record Result(MetreAncientIceHistory.Frozen history,SpatialMetreMaterialLedger materials,List<Settlement> settlements,List<Export> exports,Map<String,Balance> balances,MetreGenerationEvents.Lineage materialTrace,List<String> withheldBodies){
        public Result(MetreAncientIceHistory.Frozen history,SpatialMetreMaterialLedger materials,List<Settlement> settlements,List<Export> exports,Map<String,Balance> balances,MetreGenerationEvents.Lineage materialTrace){this(history,materials,settlements,exports,balances,materialTrace,List.of());}
        public Result {settlements=List.copyOf(settlements);exports=List.copyOf(exports);balances=Map.copyOf(balances);withheldBodies=List.copyOf(withheldBodies);}
        @Override public String toString(){return "Result[history="+history+", materials="+materials+", settlements="+settlements+", exports="+exports+", balances="+balances+", materialTrace="+materialTrace+(withheldBodies.isEmpty()?"":", withheldBodies="+withheldBodies)+"]";}
        public StagedMetrePatch dry(){return history.dry();}
        public StagedMetreHydrology solve(List<StagedMetreHydrology.Parent> parents,int maximumColumns,int maximumBasins,long maximumVisits){return StagedMetreHydrology.compileBasins(dry(),materials,parents,maximumColumns,maximumBasins,maximumVisits).withMaterialTrace(materialTrace);}
        public SpatialMetrePlanCompiler.Geometry candidate(String slot,String alternative,StagedMetreHydrology water){if(water!=null)water.requireMaterials(materials);return new SpatialMetrePlanCompiler.Geometry(slot,alternative,dry(),water,materials,MetreGenerationEvents.candidate(dry(),materials,water,slot+"/"+alternative,materialTrace));}
    }
    public static Result compile(MetreAncientIceHistory.Frozen history,List<Body> input,List<ExportPort> ports,
                int maximumColumns,int maximumBodies,int maximumSteps,long maximumVisits){
        var dry=history.dry();var b=dry.bounds();int n=Math.multiplyExact(b.width(),b.depth());var common=dry.lineage().orElseThrow().environment();
        if(n>maximumColumns||maximumBodies<1||input.size()>maximumBodies||maximumSteps<1||maximumVisits<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: inherited deposits");
        var bodies=input.stream().sorted(Comparator.comparing(Body::id)).toList();var ids=new HashSet<String>();var occupied=new BitSet(n);var debits=new ArrayList<SpatialMetreMaterialLedger.DepositDebit>();var settlements=new ArrayList<Settlement>();long work=0;
        var allocation=new HashMap<String,com.geolab.worldgen.geology.SedimentAllocation>();var withheld=new ArrayList<String>();
        if(common.geology().isPresent())for(var source:history.sources())allocation.put(source.measured().id(),new com.geolab.worldgen.geology.SedimentAllocation(source.measured(),com.geolab.worldgen.geology.SedimentMaterial.Process.GLACIAL));
        for(var body:bodies){if(!ids.add(body.id()))throw new IllegalArgumentException("Duplicate ancient body");var source=history.source(body.sourceId());var epoch=history.epoch(body.epochId());
            if(!source.proposal().epochId().equals(body.epochId()))throw new IllegalArgumentException("Body source and transport epoch differ");
            if(body.kind()==Kind.RECESSIONAL_MORAINE&&history.epochs().indexOf(epoch)==0)throw new IllegalArgumentException("Recessional ridge requires older extent");
            MetreDepositProfiles.requireComplete(b,body.profile());
            for(var s:body.profile()){
                var cell=history.cell(body.epochId(),s.centre());if(!cell.occupied())throw new IllegalArgumentException("Body profile outside former ice");
                if(body.kind()==Kind.LATERAL_MORAINE&&Math.abs(cell.lateralDistance()-cell.halfWidth())>body.marginTolerance())throw new IllegalArgumentException("Lateral moraine is not on the former side margin");
                var axis=MetreDepositProfiles.sample(epoch.axis(),s.centre().x(),s.centre().z());
                if((body.kind()==Kind.TERMINAL_MORAINE||body.kind()==Kind.RECESSIONAL_MORAINE)&&axis.totalLength()-cell.along()>body.marginTolerance())throw new IllegalArgumentException("End ridge is not at its own epoch terminus");
                if(body.kind()==Kind.SMALL_REMNANT&&Math.min(Math.abs(cell.lateralDistance()-cell.halfWidth()),axis.totalLength()-cell.along())>body.marginTolerance())throw new IllegalArgumentException("Remnant has no parent ice margin");
            }
            var routes=new ArrayList<MetreAncientIceHistory.Route>();
            var donor=source.measured().patch().bounds();for(int z=donor.minZ();z<donor.minZ()+donor.depth();z++)for(int x=donor.minX();x<donor.minX()+donor.width();x++)if(Math.floor(source.measured().patch().stagedHostHeight(x,z))>Math.floor(source.measured().patch().stagedHeight(x,z))){
                var route=history.route(body.epochId(),new Point(x,z),body.profile().get(0).centre(),maximumSteps,maximumVisits-work);work+=route.examinedEdges();routes.add(route);
            }
            var allocator=allocation.get(body.sourceId());var beforeAllocation=allocator==null?null:allocator.copy();
            boolean funded=true;var clasts=new TreeMap<Integer,com.geolab.worldgen.geology.GeologicalMaterial>();
            double[] tops=new double[n];int[] grains=new int[n];Arrays.fill(grains,-1);long columns=0;double min=Double.POSITIVE_INFINITY,max=0;
            for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
                work=Math.addExact(work,body.profile().size());if(work>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete deposit survey");Point p=new Point(x,z);int i=MetreAncientIceHistory.index(b,p);double bed=dry.stagedHeight(x,z),add=MetreDepositProfiles.thickness(body.profile(),x,z);tops[i]=bed;
                if(add<=0||Math.floor(bed+add)<=Math.floor(bed))continue;if(occupied.get(i))throw new IllegalArgumentException("Overlapping inherited deposits need a combined stratigraphic solve");
                if(body.kind()==Kind.LATERAL_MORAINE||body.kind()==Kind.TERMINAL_MORAINE||body.kind()==Kind.RECESSIONAL_MORAINE||body.kind()==Kind.SMALL_REMNANT)
                    for(var younger:history.epochs())if(younger.yearsBeforePresent()<epoch.yearsBeforePresent()&&history.cell(younger.id(),p).occupied())throw new IllegalArgumentException("Preserved old margin was overridden; provide a separate reworking chronology");
                var ice=history.cell(body.epochId(),p);if(!ice.occupied()||bed+add>ice.surfaceY())throw new IllegalArgumentException("Deposit exceeds its actual ancient ice envelope");common.requireNatural(bed+add);
                // Every occupied recipient, not merely the named centre, has
                // an actual route from the independently cut source.
                var route=history.route(body.epochId(),source.start(),p,maximumSteps,maximumVisits-work);work+=route.examinedEdges();routes.add(route);
                double random=stable(common.seed(),body.id(),x,z);
                if(allocator!=null){
                    double solid=((long)Math.floor(bed+add)-(long)Math.floor(bed))*(1-body.porosity());
                    var choice=allocator.take(solid,random,body.kind()==Kind.ERRATIC);
                    if(choice==null){funded=false;continue;}
                    grains[i]=choice.grain();if(choice.clast()!=null)clasts.put(i,choice.clast());
                }else grains[i]=body.kind()==Kind.ERRATIC?3:random<body.fabric().fines()?0:random<body.fabric().fines()+body.fabric().coarse()?1:2;
                tops[i]=bed+add;occupied.set(i);columns++;min=Math.min(min,add);max=Math.max(max,add);
            }
            if(!funded){
                for(int i=0;i<n;i++)if(grains[i]>=0)occupied.clear(i);
                allocation.put(body.sourceId(),beforeAllocation);
                withheld.add(body.id()+": independent grain/clast credit cannot fill complete proposed body; retained stock uses existing export");
                continue;
            }
            if(columns==0)throw new IllegalArgumentException("Body below metre resolution; no forced specimen");long solid=0;
            for(int grain=0;grain<4;grain++){final int selected=grain;boolean any=false;for(int g:grains)if(g==grain){any=true;break;}if(!any)continue;var material=grain==0?SpatialMetreMaterialLedger.DepositMaterial.CLAY:grain==1?SpatialMetreMaterialLedger.DepositMaterial.COARSE_DIRT:grain==2?SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE:source.proposal().lithology();
                var debit=SpatialMetreMaterialLedger.sampleDeposit(dry,body.id()+"/fabric/"+grain,source.measured().resource(),material,body.porosity(),(x,z)->{int i=MetreAncientIceHistory.index(b,new Point(x,z));return grains[i]==selected?tops[i]:dry.stagedHeight(x,z);},maximumColumns);debit=debit.withSediment(source.measured(),com.geolab.worldgen.geology.SedimentMaterial.Process.GLACIAL,grain,clasts);debits.add(debit);solid=Math.addExact(solid,debit.solidCubicMetres());}
            boolean erratic=body.kind()==Kind.ERRATIC&&routes.stream().allMatch(r->r.points().size()>1);if(body.kind()==Kind.ERRATIC&&!erratic)throw new IllegalArgumentException("Erratic has no ice transport displacement");
            settlements.add(new Settlement(body.id(),body.kind(),body.epochId(),columns,solid,min,max,routes,erratic));
        }
        var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",history.fingerprint(),n,n)),debits);
        var bySource=new HashMap<String,ExportPort>();for(var port:ports)if(bySource.putIfAbsent(port.sourceId(),port)!=null)throw new IllegalArgumentException("Repeated ancient export source");
        var exports=new ArrayList<Export>();var balances=new TreeMap<String,Balance>();
        for(var source:history.sources()){
            long spent=materials.demand().getOrDefault(source.measured().resource(),0L),stock=source.measured().solidCubicMetres();if(spent>stock)throw new IllegalArgumentException("Unfunded ancient deposit; no demand-sized erosion");long remaining=stock-spent;
            if(remaining>0){var port=bySource.get(source.measured().id());if(port==null)throw new IllegalStateException("Unplaced ancient stock requires observed export");
                if(!port.epochId().equals(source.proposal().epochId())||!contains(b,port.inside())||contains(b,port.outside())||Math.abs((long)port.inside().x()-port.outside().x())+Math.abs((long)port.inside().z()-port.outside().z())!=1||common.height(port.outside().x(),port.outside().z())!=port.outsideBedY()||port.outsideIceSurfaceY()<=port.outsideBedY()||port.outsideIceSurfaceY()>history.cell(port.epochId(),port.inside()).surfaceY())throw new IllegalArgumentException("Invalid observed ancient ice transfer boundary");
                var route=history.route(port.epochId(),source.start(),port.inside(),maximumSteps,maximumVisits-work);work+=route.examinedEdges();exports.add(new Export(port,remaining,route));
                var donor=source.measured().patch().bounds();for(int z=donor.minZ();z<donor.minZ()+donor.depth();z++)for(int x=donor.minX();x<donor.minX()+donor.width();x++)if(Math.floor(source.measured().patch().stagedHostHeight(x,z))>Math.floor(source.measured().patch().stagedHeight(x,z))){var proof=history.route(port.epochId(),new Point(x,z),port.inside(),maximumSteps,maximumVisits-work);work+=proof.examinedEdges();}

            }balances.put(source.measured().id(),new Balance(stock,spent,remaining));
        }
        for(String id:bySource.keySet())history.source(id); // reject surplus unknown ports
        var sourceTrace=history.sources().stream().map(s->s.measured().patch().lineage().orElseThrow()).toArray(MetreGenerationEvents.Lineage[]::new);
        var trace=MetreGenerationEvents.append(dry.lineage().orElseThrow(),MetreGenerationEvents.Stage.GLACIAL_TRANSPORT,MetreGenerationEvents.digest(history.fingerprint(),bodies.toString(),settlements.toString(),exports.toString(),balances.toString()),sourceTrace);
        trace=MetreGenerationEvents.append(trace,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,materials.fingerprint());
        return new Result(history,materials,settlements,exports,balances,trace,withheld);
    }
    private static double stable(long seed,String id,int x,int z){String digest=MetreGenerationEvents.digest(Long.toString(seed),id,Integer.toString(x),Integer.toString(z));return (Long.parseUnsignedLong(digest.substring(0,16),16)>>>11)*0x1.0p-53;}
}
