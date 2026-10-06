package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Post-deposition edits to actual material intervals, never to the original
 * bedrock host. Thaw compaction preserves solid debit exactly; broken fronts
 * and channel cuts require separately budgeted downhill sediment receipts. */
public final class MetreDepositReworking {
    private MetreDepositReworking(){}
    public record Compaction(String id,String depositPrefix,Footprint footprint,double formerGroundIceFraction,double residualPorosity,String evidence){
        public Compaction(String id,String depositPrefix,Footprint footprint,double formerGroundIceFraction,String evidence){this(id,depositPrefix,footprint,formerGroundIceFraction,.2,evidence);}
        public Compaction {MetreGenerationEvents.text(id);MetreGenerationEvents.text(depositPrefix);MetreGenerationEvents.text(evidence);Objects.requireNonNull(footprint);MetreDepositProfiles.finite(formerGroundIceFraction,residualPorosity);MetreErosionInventory.solidDebit(0,residualPorosity);if(formerGroundIceFraction<=0||formerGroundIceFraction>=.8)throw new IllegalArgumentException("Ground ice history required");}
    }
    public record Break(String id,String depositPrefix,List<MetreDepositProfiles.Section> removal,String evidence){
        public Break {MetreGenerationEvents.text(id);MetreGenerationEvents.text(depositPrefix);MetreGenerationEvents.text(evidence);removal=List.copyOf(removal);MetreDepositProfiles.validate(removal);for(var s:removal)if(s.value()<=0)throw new IllegalArgumentException("Positive recorded front removal required");}
    }
    public record Channel(String id,String depositPrefix,MetreSurfaceFlowCompiler.Result diagnostic,String reachId,
                          double durationSeconds,double specificEnergy,double efficiency,double maximumCut,String evidence){
        public Channel {for(String s:List.of(id,depositPrefix,reachId,evidence))MetreGenerationEvents.text(s);Objects.requireNonNull(diagnostic);MetreDepositProfiles.finite(durationSeconds,specificEnergy,efficiency,maximumCut);if(durationSeconds<=0||specificEnergy<=0||efficiency<=0||efficiency>1||maximumCut<=0)throw new IllegalArgumentException("Invalid deposit incision energy");}
    }
    public record Receiver(String sourceId,Point boundary,Point outside,double outsideBedY,double capacitySolidPerSecond,double durationSeconds,String evidence){
        public Receiver {MetreGenerationEvents.text(sourceId);MetreGenerationEvents.text(evidence);Objects.requireNonNull(boundary);Objects.requireNonNull(outside);MetreDepositProfiles.finite(outsideBedY,capacitySolidPerSecond,durationSeconds);if(capacitySolidPerSecond<=0||durationSeconds<=0)throw new IllegalArgumentException("Independent sediment receiver capacity required");}
    }
    public record Receipt(String sourceId,long solidRemoved,Receiver receiver,List<MetreDebrisRouting.Result> routes){public Receipt {routes=List.copyOf(routes);}}
    public record Observation(String id,String mechanism,long changedColumns,long removedBulk,long conservedSolid){}
    public record Result(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,List<Receipt> receipts,List<Observation> observations,MetreGenerationEvents.Lineage materialTrace){
        public Result {receipts=List.copyOf(receipts);observations=List.copyOf(observations);}
        public StagedMetreHydrology solve(List<StagedMetreHydrology.Parent> parents,int maximumColumns,int maximumBasins,long maximumVisits){return StagedMetreHydrology.compileBasins(dry,materials,parents,maximumColumns,maximumBasins,maximumVisits).withMaterialTrace(materialTrace);}
        public SpatialMetrePlanCompiler.Geometry candidate(String slot,String alternative,StagedMetreHydrology water){if(water!=null)water.requireMaterials(materials);return new SpatialMetrePlanCompiler.Geometry(slot,alternative,dry,water,materials,MetreGenerationEvents.candidate(dry,materials,water,slot+"/"+alternative,materialTrace));}
    }
    public static Result compile(StagedMetrePatch dry,SpatialMetreMaterialLedger initial,MetreGenerationEvents.Lineage initialTrace,
            List<Compaction> compactions,List<Break> breaks,List<Channel> channels,List<Receiver> receivers,
            int maximumColumns,int maximumEdits,int maximumSteps,long maximumVisits){
        var b=dry.bounds();int n=Math.multiplyExact(b.width(),b.depth());var common=dry.lineage().orElseThrow().environment();
        if(!initial.binds(dry)||initialTrace.current().stage()!=MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT||!initialTrace.current().artifactFingerprint().equals(initial.fingerprint()))throw new IllegalArgumentException("Reworking needs actual deposited material witness");
        if(n>maximumColumns||maximumEdits<1||compactions.size()+breaks.size()+channels.size()>maximumEdits||maximumSteps<1||maximumVisits<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: deposit reworking");
        if(!compactions.isEmpty()&&!initialTrace.contains(MetreGenerationEvents.Stage.PERMAFROST_CREEP_HISTORY))throw new IllegalArgumentException("Thaw settlement lacks permafrost creep history");
        var ids=new HashSet<String>();var edits=new BitSet(n);double[] cut=new double[n];String[] compacted=new String[n];long visits=0;var observations=new ArrayList<Observation>();
        for(var c:compactions.stream().sorted(Comparator.comparing(Compaction::id)).toList()){
            if(!ids.add(c.id())||!contains(b,c.footprint().bounds()))throw new IllegalArgumentException("Duplicate or incomplete settlement region");long changed=0;
            for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
                if(++visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: compaction survey");int i=MetreAncientIceHistory.index(b,new Point(x,z));if(c.footprint().weight(x,z)<=0||!matches(initial,x,z,c.depositPrefix()))continue;if(edits.get(i))throw new IllegalArgumentException("Overlapping post-deposition edits");
                var layer=initial.layersAt(x,z).get(0);var debit=initial.deposits().stream().filter(d->d.id().equals(layer.depositId())).findFirst().orElseThrow();if(c.formerGroundIceFraction()>debit.voidFraction()+1e-9||c.residualPorosity()>=debit.voidFraction()||(debit.voidFraction()-c.residualPorosity())/(1-c.residualPorosity())>c.formerGroundIceFraction()+1e-9)throw new IllegalArgumentException("Ground ice exceeds initial void budget");
                compacted[i]=c.id();edits.set(i);changed++;
            }if(changed==0)throw new IllegalArgumentException("Settlement edits no actual deposit");observations.add(new Observation(c.id(),"ground_ice_loss_and_compaction",changed,0,0));
        }
        for(var proposal:breaks.stream().sorted(Comparator.comparing(Break::id)).toList()){
            if(!ids.add(proposal.id()))throw new IllegalArgumentException("Duplicate reworking id");MetreDepositProfiles.requireComplete(b,proposal.removal());long changed=0,bulk=0;
            for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
                visits=Math.addExact(visits,proposal.removal().size());if(visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: break survey");if(!matches(initial,x,z,proposal.depositPrefix()))continue;double amount=MetreDepositProfiles.thickness(proposal.removal(),x,z);if(amount<=0)continue;int i=MetreAncientIceHistory.index(b,new Point(x,z));if(edits.get(i))throw new IllegalArgumentException("Overlapping front edits");
                cut[i]=Math.min(amount,initial.finalSurfaceY(dry,x,z)-dry.stagedHeight(x,z));long removed=(long)Math.floor(initial.finalSurfaceY(dry,x,z))-(long)Math.floor(initial.finalSurfaceY(dry,x,z)-cut[i]);if(removed>0){changed++;bulk+=removed;edits.set(i);}
            }if(changed==0)throw new IllegalArgumentException("Recorded break is below metre support");observations.add(new Observation(proposal.id(),"broken_front_sediment_transfer",changed,bulk,0));
        }
        for(var proposal:channels.stream().sorted(Comparator.comparing(Channel::id)).toList()){
            if(!ids.add(proposal.id())||!proposal.diagnostic().dry().witness().patchFingerprint().equals(dry.witness().patchFingerprint())||!proposal.diagnostic().materials().fingerprint().equals(initial.fingerprint()))throw new IllegalArgumentException("Stale deposited-bed stream diagnostic");
            var reach=proposal.diagnostic().reaches().stream().filter(r->r.supply().id().equals(proposal.reachId())).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown cutting reach"));long changed=0,bulk=0;
            for(var s:reach.samples()){
                if(s.next()==null||s.outflow()<=0||s.drop()<=0)continue;var points=new ArrayList<Point>();points.add(s.point());int dx=s.next().x()-s.point().x(),dz=s.next().z()-s.point().z();
                for(int sign:new int[]{-1,1})for(int k=1;k<=128;k++){if(++visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: channel width");var p=new Point(s.point().x()+sign*k*dz,s.point().z()-sign*k*dx);if(!contains(b,p)||initial.finalSurfaceY(dry,p.x(),p.z())>=s.headY())break;points.add(p);}
                double energy=1000*MetreSurfaceFlowCompiler.G*s.outflow()*s.drop()*proposal.durationSeconds()*proposal.efficiency()/points.size();double requested=energy/proposal.specificEnergy();if(requested>proposal.maximumCut())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: material incision depth at="+s.point()+" cut="+requested);
                for(var point:points){int x=point.x(),z=point.z(),i=MetreAncientIceHistory.index(b,point);if(!matches(initial,x,z,proposal.depositPrefix()))continue;if(edits.get(i))throw new IllegalArgumentException("Overlapping material incision");cut[i]=Math.min(requested,initial.finalSurfaceY(dry,x,z)-dry.stagedHeight(x,z));long removed=(long)Math.floor(initial.finalSurfaceY(dry,x,z))-(long)Math.floor(initial.finalSurfaceY(dry,x,z)-cut[i]);if(removed>0){edits.set(i);changed++;bulk+=removed;}}
            }if(changed==0)throw new IllegalArgumentException("No actual material incision");observations.add(new Observation(proposal.id(),"supplied_channel_abrasion",changed,bulk,0));
        }
        var debits=new ArrayList<SpatialMetreMaterialLedger.DepositDebit>();var compactionById=new HashMap<String,Compaction>();for(var c:compactions)compactionById.put(c.id(),c);
        for(var original:initial.deposits()){
            double[] normal=new double[n],packed=new double[n];long normalBulk=0;var affected=new ArrayList<Integer>();var fraction=new HashMap<Integer,Double>();long floorSum=0;double packedPorosity=-1;
            for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
                if(++visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: final material survey");int i=MetreAncientIceHistory.index(b,new Point(x,z));normal[i]=packed[i]=dry.stagedHeight(x,z);var layers=initial.layersAt(x,z);if(layers.isEmpty()||!layers.get(0).depositId().equals(original.id()))continue;double top=initial.finalSurfaceY(dry,x,z);long oldBulk=(long)Math.floor(top)-(long)Math.floor(dry.stagedHeight(x,z));
                if(compacted[i]!=null){affected.add(i);double residual=compactionById.get(compacted[i]).residualPorosity();if(packedPorosity>=0&&packedPorosity!=residual)throw new IllegalArgumentException("One layer needs one residual packing model per chronology");packedPorosity=residual;double solid=oldBulk*(1-original.voidFraction())/(1-residual);long blocks=(long)Math.floor(solid);packed[i]=Math.max(dry.stagedHeight(x,z),Math.floor(dry.stagedHeight(x,z))+blocks);floorSum+=blocks;fraction.put(i,solid-blocks);}
                else {normal[i]=Math.max(dry.stagedHeight(x,z),top-cut[i]);normalBulk+=(long)Math.floor(normal[i])-(long)Math.floor(dry.stagedHeight(x,z));}
            }
            if(!affected.isEmpty()){
                for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++)if(!initial.layersAt(x,z).isEmpty()&&initial.layersAt(x,z).get(0).depositId().equals(original.id())&&cut[MetreAncientIceHistory.index(b,new Point(x,z))]>0)throw new IllegalArgumentException("Compaction and removal require sequential material witnesses");
                // Apportion rounding across this measured layer, preserving its
                // total rock debit exactly. No rock disappears with ground ice.
                long normalSolid=MetreErosionInventory.solidDebit(normalBulk,original.voidFraction());long target=original.solidCubicMetres()-normalSolid;
                long targetBulk=java.math.BigDecimal.valueOf(target).divide(java.math.BigDecimal.ONE.subtract(java.math.BigDecimal.valueOf(packedPorosity)),0,java.math.RoundingMode.DOWN).longValueExact();
                if(MetreErosionInventory.solidDebit(targetBulk,packedPorosity)!=target)throw new IllegalArgumentException("Residual packing cannot represent conserved solid stock");long extra=targetBulk-floorSum;
                if(extra<0||extra>affected.size())throw new IllegalArgumentException("Compaction and erosion require separate chronologies");affected.sort(Comparator.<Integer>comparingDouble(fraction::get).reversed().thenComparingInt(Integer::intValue));for(int k=0;k<extra;k++){int index=affected.get(k);int x=b.minX()+index%b.width(),z=b.minZ()+index/b.width();long blocks=(long)Math.floor(packed[index])-(long)Math.floor(dry.stagedHeight(x,z))+1;packed[index]=Math.floor(dry.stagedHeight(x,z))+blocks;}
            }
            if(normalBulk>0)debits.add(sample(dry,original,original.id()+"/retained",original.voidFraction(),normal,maximumColumns));
            long packedBulk=0;for(int i:affected)packedBulk+=(long)Math.floor(packed[i])-(long)Math.floor(dry.stagedHeight(b.minX()+i%b.width(),b.minZ()+i/b.width()));
            if(packedBulk>0)debits.add(sample(dry,original,original.id()+"/compacted",packedPorosity,packed,maximumColumns));
        }
        var finalMaterials=SpatialMetreMaterialLedger.forPatch(dry,initial.entries(),debits);
        for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
            if(finalMaterials.finalSurfaceY(dry,x,z)>initial.finalSurfaceY(dry,x,z)+1e-9)throw new IllegalArgumentException("Post-deposition history cannot raise the material surface");
            common.requireNatural(finalMaterials.finalSurfaceY(dry,x,z));
        }
        for(var c:compactions){long changed=0,bulk=0,solid=0;for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){int i=MetreAncientIceHistory.index(b,new Point(x,z));if(!c.id().equals(compacted[i]))continue;long difference=(long)Math.floor(initial.finalSurfaceY(dry,x,z))-(long)Math.floor(finalMaterials.finalSurfaceY(dry,x,z));solid+=Math.max(0,(long)Math.floor(finalMaterials.finalSurfaceY(dry,x,z))-(long)Math.floor(dry.stagedHeight(x,z)));if(difference>0){changed++;bulk+=difference;}}
            if(changed==0)throw new IllegalArgumentException("Compaction has no actual voxel lowering");observations.removeIf(o->o.id().equals(c.id()));observations.add(new Observation(c.id(),"ground_ice_loss_and_compaction",changed,bulk,MetreErosionInventory.solidDebit(solid,c.residualPorosity())));
        }
var receiverMap=new HashMap<String,Receiver>();for(var receiver:receivers)if(receiverMap.putIfAbsent(receiver.sourceId(),receiver)!=null)throw new IllegalArgumentException("Duplicate reworked source receiver");
        var receipts=new ArrayList<Receipt>();var capacityUsed=new HashMap<Point,Long>();var capacityModels=new HashMap<Point,Receiver>();
        var routing=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(initial.finalSurfaceY(dry,x,z),finalMaterials.finalSurfaceY(dry,x,z)),MetreGenerationEvents.digest(initial.fingerprint(),finalMaterials.fingerprint()),b,maximumColumns);
        for(var entry:initial.demand().entrySet().stream().sorted(Comparator.comparing(e->e.getKey().sourceId())).toList()){
            long removed=entry.getValue()-finalMaterials.demand().getOrDefault(entry.getKey(),0L);if(removed<0)throw new IllegalArgumentException("Reworking invented rock debit");if(removed==0)continue;String sourceId=entry.getKey().sourceId();var receiver=receiverMap.get(sourceId);if(receiver==null)throw new IllegalStateException("Removed deposited rock has no receiver");
            if(!contains(b,receiver.boundary())||contains(b,receiver.outside())||Math.abs((long)receiver.boundary().x()-receiver.outside().x())+Math.abs((long)receiver.boundary().z()-receiver.outside().z())!=1||common.height(receiver.outside().x(),receiver.outside().z())!=receiver.outsideBedY()||receiver.outsideBedY()>finalMaterials.finalSurfaceY(dry,receiver.boundary().x(),receiver.boundary().z()))throw new IllegalArgumentException("Invalid reworked sediment boundary");
            var old=capacityModels.putIfAbsent(receiver.boundary(),receiver);if(old!=null&&(old.capacitySolidPerSecond()!=receiver.capacitySolidPerSecond()||old.durationSeconds()!=receiver.durationSeconds()||!old.evidence().equals(receiver.evidence())))throw new IllegalArgumentException("Conflicting shared receiver capacity");long total=capacityUsed.merge(receiver.boundary(),removed,Math::addExact);if(total>receiver.capacitySolidPerSecond()*receiver.durationSeconds())throw new IllegalArgumentException("Reworked sediment exceeds receiving capacity");
            var routes=new ArrayList<MetreDebrisRouting.Result>();for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++){
                if(++visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: reworked source paths");var layers=initial.layersAt(x,z);if(layers.isEmpty()||!layers.get(0).source().equals(entry.getKey())||cut[MetreAncientIceHistory.index(b,new Point(x,z))]<=0||Math.floor(initial.finalSurfaceY(dry,x,z))<=Math.floor(finalMaterials.finalSurfaceY(dry,x,z)))continue;
                var route=MetreDebrisRouting.route(routing,new Point(x,z),receiver.boundary(),maximumSteps,maximumVisits-visits);visits+=route.examinedEdges();if(route.status()!=MetreDebrisRouting.Status.FOUND)throw new IllegalStateException("Incomplete post-deposition sediment path: "+route.status());routes.add(route);
            }if(routes.isEmpty())throw new IllegalStateException("Solid removal lacks actual changed columns");receipts.add(new Receipt(sourceId,removed,receiver,routes));
        }
        for(var receiver:receivers)if(initial.demand().keySet().stream().noneMatch(r->r.sourceId().equals(receiver.sourceId())))throw new IllegalArgumentException("Unknown reworking receiver source");
        observations.sort(Comparator.comparing(Observation::id));
        String evidence=MetreGenerationEvents.digest(initial.fingerprint(),finalMaterials.fingerprint(),compactions.stream().sorted(Comparator.comparing(Compaction::id)).toList().toString(),breaks.stream().sorted(Comparator.comparing(Break::id)).toList().toString(),channels.stream().sorted(Comparator.comparing(Channel::id)).map(c->c.id()+"/"+c.diagnostic().fingerprint()+"/"+c.reachId()+"/"+c.durationSeconds()+"/"+c.specificEnergy()+"/"+c.efficiency()+"/"+c.maximumCut()+"/"+c.evidence()).toList().toString(),receipts.toString(),observations.toString());
        var trace=MetreGenerationEvents.append(initialTrace,MetreGenerationEvents.Stage.DEPOSIT_REWORKING,evidence);trace=MetreGenerationEvents.append(trace,MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,finalMaterials.fingerprint());
        return new Result(dry,finalMaterials,receipts,observations,trace);
    }
    private static SpatialMetreMaterialLedger.DepositDebit sample(StagedMetrePatch dry,SpatialMetreMaterialLedger.DepositDebit original,String id,double porosity,double[] tops,int maximumColumns){var b=dry.bounds();return SpatialMetreMaterialLedger.sampleDeposit(dry,id,original.source(),original.material(),porosity,(x,z)->tops[MetreAncientIceHistory.index(b,new Point(x,z))],maximumColumns).inheritSediment(original);}
    private static boolean matches(SpatialMetreMaterialLedger ledger,int x,int z,String prefix){var layers=ledger.layersAt(x,z);return !layers.isEmpty()&&layers.get(0).depositId().startsWith(prefix+"/");}
}
