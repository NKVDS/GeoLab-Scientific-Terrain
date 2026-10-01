package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Native incremental source -> downhill route -> typed final deposit chain.
 * All geometry is bounded/frozen. No demand-sized source, uphill placement,
 * overlapping material interval, artificial recharge or release certification.
 * Bodies are explicit static proxies, not final geological classifications. */
public final class MetreDebrisBatchCompiler {
    private MetreDebrisBatchCompiler() {}
    public record Feed(String sourceId, Footprint footprint) {
        public Feed { text(sourceId);java.util.Objects.requireNonNull(footprint); }
    }
    public record ValleyContext(String parentDryFingerprint, MetreValleyNetwork network, String reachId, double fraction) {
        public ValleyContext { text(parentDryFingerprint);text(reachId);java.util.Objects.requireNonNull(network);
            if(!Double.isFinite(fraction)||fraction<0||fraction>1)throw new IllegalArgumentException("Invalid native receiving valley fraction"); }
    }
    public record Body(String id, String parentDryFingerprint, Shape shape, double maximumThicknessMetres,
                       double voidFraction, SpatialMetreMaterialLedger.DepositMaterial material, List<Feed> feeds,
                       Optional<ValleyContext> valley, double minimumConfinementReliefMetres, double maximumArrivalGradient) {
        public Body {
            text(id);text(parentDryFingerprint);java.util.Objects.requireNonNull(shape);java.util.Objects.requireNonNull(material);
            java.util.Objects.requireNonNull(valley);feeds=List.copyOf(feeds);
            if(shape==Shape.SOURCE_SCAR||feeds.isEmpty()||feeds.size()>8||shape==Shape.APRON&&feeds.size()<2
                    ||!Double.isFinite(maximumThicknessMetres)||maximumThicknessMetres<=0
                    ||!Double.isFinite(minimumConfinementReliefMetres)||minimumConfinementReliefMetres<0
                    ||!Double.isFinite(maximumArrivalGradient)||maximumArrivalGradient<0)
                throw new IllegalArgumentException("Invalid native sediment proposal");
            MetreErosionInventory.solidDebit(0,voidFraction);
            if(feeds.stream().map(Feed::sourceId).distinct().count()!=feeds.size()
                    ||feeds.stream().anyMatch(f->f.footprint().shape()!=shape))throw new IllegalArgumentException("Duplicate or incompatible feeders");
            if((shape==Shape.VALLEY_FILL||shape==Shape.CONFINED_TONGUE)&&valley.isEmpty()
                    ||shape==Shape.CONFINED_TONGUE&&minimumConfinementReliefMetres<=0)
                throw new IllegalArgumentException("Fill/tongue needs a real receiving valley, not only a shape name");
        }
    }
    /** Frozen observed external host, not a fabricated export allowance.
     * Validity/provenance of a caller-created port is an upstream obligation. */
    public record BoundaryPort(String id, String parentDryFingerprint, Point inside, Point outside,
                               double frozenOutsideSurfaceY, String evidence) {
        public BoundaryPort {
            text(id);text(parentDryFingerprint);text(evidence);java.util.Objects.requireNonNull(inside);java.util.Objects.requireNonNull(outside);
            long dx=Math.abs((long)inside.x()-outside.x()),dz=Math.abs((long)inside.z()-outside.z());
            if(!Double.isFinite(frozenOutsideSurfaceY)||Math.max(dx,dz)!=1)throw new IllegalArgumentException("Export needs an observed neighbouring external port");
        }
        public static BoundaryPort fromMasked(StagedMetrePatch base,MetreCatchmentCompiler.MaskedCompiled catchment) {
            var c=catchment.outletConnection();
            return new BoundaryPort(catchment.parent().outletId(),base.witness().patchFingerprint(),
                    new Point(c.outlet().x(),c.outlet().z()),new Point(c.downstream().x(),c.downstream().z()),
                    c.unchangedDownstreamBedY(),catchment.evidence().discoveryFingerprint());
        }
    }
    public record ExportIntent(String sourceId, BoundaryPort port) {
        public ExportIntent { text(sourceId);java.util.Objects.requireNonNull(port); }
    }
    public record Request(List<MetreDebrisDetachment.Proposal> sources, List<Body> bodies, List<ExportIntent> exports,
                          List<SpatialMetreMaterialLedger.Entry> substrateMaterials,
                          int maximumColumns,int maximumSources,int maximumBodies,long maximumSourceColumns,
                          long maximumBodyColumnVisits,int maximumRouteSteps,long maximumRouteEdges) {
        public Request {
            sources=List.copyOf(sources);bodies=List.copyOf(bodies);exports=List.copyOf(exports);substrateMaterials=List.copyOf(substrateMaterials);
            if(maximumColumns<1||maximumSources<1||maximumBodies<1||bodies.size()>maximumBodies
                    ||maximumSourceColumns<1||maximumBodyColumnVisits<1||maximumRouteSteps<1||maximumRouteEdges<1)
                throw new IllegalArgumentException("Invalid native sediment batch budget");
        }
    }
    public record Settlement(String id, Shape proposedShape,long occupiedColumns,long bulkCubicMetres,long solidCubicMetres,
                             List<MetreDebrisRouting.Result> routes) {
        public Settlement { routes=List.copyOf(routes); }
    }
    public record Export(String sourceId,BoundaryPort port,long solidCubicMetres,MetreDebrisRouting.Result route) {}
    public record Balance(long measuredSolid,long depositedSolid,long exportedSolid,long unplacedSolid) {}
    public record Result(MetreDebrisDetachment.Result detachment,SpatialMetreMaterialLedger materials,
                         List<Settlement> settlements,List<Export> exports,Map<String,Balance> balances,String transportFingerprint) {
        public Result { settlements=List.copyOf(settlements);exports=List.copyOf(exports);balances=Map.copyOf(balances); }
        public StagedMetrePatch dry(){return detachment.dry();}
        public java.util.Optional<MetreGenerationEvents.Lineage> eventTree(){
            return dry().lineage().map(p->MetreGenerationEvents.append(MetreGenerationEvents.append(p,
                    MetreGenerationEvents.Stage.TRANSPORT,transportFingerprint),MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,materials.fingerprint()));
        }
        public SpatialMetrePlanCompiler.Geometry candidate(String slotId,String alternativeId,StagedMetreHydrology water) {
            if(balances.values().stream().anyMatch(b->b.unplacedSolid()!=0))throw new IllegalStateException("Unplaced measured stock requires a witnessed transport/export decision before approval");
            if(water!=null) {
                if(!water.witness().dryFingerprint().equals(dry().witness().patchFingerprint()))throw new IllegalArgumentException("Re-solve water on post-detachment dry geometry");
                var b=dry().bounds();
                for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++)
                    if(!materials.layersAt(b.minX()+x,b.minZ()+z).isEmpty()
                            &&water.stagedColumn(b.minX()+x,b.minZ()+z).waterFirstAirY().isPresent())
                        throw new IllegalArgumentException("Deposit/water intersection needs a new coupled candidate");
            }
            return new SpatialMetrePlanCompiler.Geometry(slotId,alternativeId,dry(),water,materials,
                    MetreGenerationEvents.candidate(dry(),materials,water,slotId+"/"+alternativeId,eventTree().orElse(null)));
        }
    }

    public static Result compile(StagedMetrePatch base,Request request) {
        java.util.Objects.requireNonNull(base);java.util.Objects.requireNonNull(request);
        long columns=(long)base.bounds().width()*base.bounds().depth();
        long visits=0;Set<String> bodyIds=new HashSet<>();
        for(Body body:request.bodies()) {
            if(!bodyIds.add(body.id())||!body.parentDryFingerprint().equals(base.witness().patchFingerprint()))throw new IllegalArgumentException("Duplicate body or wrong frozen parent");
            visits=Math.addExact(visits,Math.multiplyExact(columns,body.feeds().size()));
            if(visits>request.maximumBodyColumnVisits())throw new IllegalArgumentException("Body survey budget exhausted");
        }
        // Supply is now immutable; recipient geometry cannot change source cuts.
        var detached=MetreDebrisDetachment.freeze(base,request.sources(),request.maximumSources(),request.maximumColumns(),request.maximumSourceColumns());
        var dry=detached.dry();Map<String,MetreDebrisDetachment.Source> sources=new TreeMap<>();
        detached.sources().forEach(s->sources.put(s.proposal().id(),s));
        List<SpatialMetreMaterialLedger.DepositDebit> deposits=new ArrayList<>();List<Settlement> settlements=new ArrayList<>();
        Map<String,Long> spent=new TreeMap<>();long[] remainingEdges={request.maximumRouteEdges()};
        for(Body body:request.bodies().stream().sorted(Comparator.comparing(Body::id)).toList()) {
            List<Feed> feeds=body.feeds().stream().sorted(Comparator.comparing(Feed::sourceId)).toList();
            List<MetreDebrisRouting.Result> routes=new ArrayList<>();List<BitSet> reachable=new ArrayList<>();long maximumSupply=0;
            for(Feed feed:feeds) {
                var source=sources.get(feed.sourceId());
                if(source==null||!contains(dry.bounds(),feed.footprint().bounds()))throw new IllegalArgumentException("Unknown source or incomplete receiving footprint");
                for(var donor:detached.sources())if(overlaps(feed.footprint().bounds(),donor.proposal().scar().bounds()))throw new IllegalArgumentException("Source and recipient supports must be distinct");
                checkValley(base,dry,body,feed);
                var route=findRoute(dry,source.exit(),feed.footprint().centre(),request,remainingEdges);
                if(route.points().size()<2||route.descentMetres()<=0)throw new IllegalArgumentException("Recipient needs positive actual source relief");
                var last=route.points().get(route.points().size()-1);var before=route.points().get(route.points().size()-2);
                double arrival=(dry.stagedHeight(before.x(),before.z())-dry.stagedHeight(last.x(),last.z()))
                        /Math.hypot((double)last.x()-before.x(),(double)last.z()-before.z());
                if(arrival>body.maximumArrivalGradient())throw new IllegalArgumentException("Recipient does not meet its declared stopping-slope proxy");
                routes.add(route);reachable.add(reachableFootprint(dry,feed.footprint(),route,remainingEdges));
                maximumSupply=Math.max(maximumSupply,source.measured().solidCubicMetres());
            }
            int[] owners=new int[(int)columns];java.util.Arrays.fill(owners,-1);double[] additions=new double[(int)columns];
            long occupied=0;var b=dry.bounds();
            for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++) {
                int ax=b.minX()+x,az=b.minZ()+z,index=z*b.width()+x;double remaining=1,best=0;
                for(int i=0;i<feeds.size();i++) {
                    Feed feed=feeds.get(i);double w=(reachable.get(i).get(index)?feed.footprint().weight(ax,az):0)
                            *sources.get(feed.sourceId()).measured().solidCubicMetres()/maximumSupply;
                    remaining*=1-w;
                    if(w>best){best=w;owners[index]=i;}
                }
                additions[index]=body.maximumThicknessMetres()*(1-remaining);
                if(Math.floor(dry.stagedHeight(ax,az)+additions[index])>Math.floor(dry.stagedHeight(ax,az))) {
                    if(dry.stagedHeight(ax,az)+additions[index]>sources.get(feeds.get(owners[index]).sourceId()).minimumReleasedBlockY())
                        throw new IllegalArgumentException("Recipient top exceeds the supplying source's lowest released block elevation");
                    occupied++;
                }
                else owners[index]=-1;
            }
            if(occupied==0)throw new IllegalArgumentException("Recipient is below block resolution; no forced display body");
            long bulk=0,solid=0;
            for(int i=0;i<feeds.size();i++) {
                final int owner=i;if(!hasOwner(owners,owner))continue;
                Feed feed=feeds.get(i);var source=sources.get(feed.sourceId());
                var deposit=SpatialMetreMaterialLedger.sampleDeposit(dry,body.id()+"/"+body.shape()+"/"+feed.sourceId(),source.measured().resource(),
                        body.material(),body.voidFraction(),(x,z)->{
                            int index=(z-b.minZ())*b.width()+x-b.minX();double ground=dry.stagedHeight(x,z);
                            return ground+(owners[index]==owner?additions[index]:0);
                        },request.maximumColumns());
                deposits.add(deposit);bulk=Math.addExact(bulk,deposit.bulkCubicMetres());solid=Math.addExact(solid,deposit.solidCubicMetres());
                spent.merge(feed.sourceId(),deposit.solidCubicMetres(),Math::addExact);
                if(spent.get(feed.sourceId())>source.measured().solidCubicMetres())throw new IllegalArgumentException("Insufficient measured source; no demand-sized replenishment");
            }
            settlements.add(new Settlement(body.id(),body.shape(),occupied,bulk,solid,routes));
        }
        List<Export> exports=new ArrayList<>();Map<String,Long> exported=new HashMap<>();Map<String,BoundaryPort> ports=new HashMap<>();
        Set<String> exportSources=new HashSet<>();
        for(ExportIntent intent:request.exports().stream().sorted(Comparator.comparing(ExportIntent::sourceId)).toList()) {
            var source=sources.get(intent.sourceId());var port=intent.port();
            if(source==null||!exportSources.add(intent.sourceId())||!port.parentDryFingerprint().equals(base.witness().patchFingerprint())
                    ||!contains(dry.bounds(),port.inside())||contains(dry.bounds(),port.outside())
                    ||dry.stagedHeight(port.inside().x(),port.inside().z())<port.frozenOutsideSurfaceY())
                throw new IllegalArgumentException("Missing, duplicate or uphill observed external export port");
            var previous=ports.putIfAbsent(port.id(),port);if(previous!=null&&!previous.equals(port))throw new IllegalArgumentException("Conflicting shared export port evidence");
            long residual=source.measured().solidCubicMetres()-spent.getOrDefault(intent.sourceId(),0L);
            if(residual==0)continue;
            var route=findRoute(dry,source.exit(),port.inside(),request,remainingEdges);
            exports.add(new Export(intent.sourceId(),port,residual,route));exported.put(intent.sourceId(),residual);
        }
        Map<String,Balance> balances=new TreeMap<>();
        for(var entry:sources.entrySet()) {
            long stock=entry.getValue().measured().solidCubicMetres(),debit=spent.getOrDefault(entry.getKey(),0L),out=exported.getOrDefault(entry.getKey(),0L);
            balances.put(entry.getKey(),new Balance(stock,debit,out,stock-debit-out));
        }
        // Carry the actual route/export contract into the existing approval
        // material witness, not merely a loose diagnostic next to it.
        List<String> facts=new ArrayList<>(List.of("native-debris-batch-v1",base.witness().patchFingerprint(),dry.witness().patchFingerprint()));
        for(var source:detached.sources()) {
            facts.add(source.proposal().toString());
            facts.add(source.measured().resource().toString());
            facts.add(source.measured().patch().witness().toString());
            facts.add(source.exit()+"/"+source.changedColumns()+"/"+source.minimumReleasedBlockY());
        }
        for(var body:request.bodies().stream().sorted(Comparator.comparing(Body::id)).toList()) {
            facts.add(body.id()+"/"+body.parentDryFingerprint()+"/"+body.shape()+"/"+body.maximumThicknessMetres()+"/"+body.voidFraction()
                    +"/"+body.material()+"/"+body.minimumConfinementReliefMetres()+"/"+body.maximumArrivalGradient());
            facts.add(body.feeds().stream().sorted(Comparator.comparing(Feed::sourceId)).toList().toString());
            if(body.valley().isPresent()) {
                var context=body.valley().orElseThrow();
                facts.add(context.parentDryFingerprint()+"/"+context.network().fingerprint()+"/"+context.reachId()+"/"+context.fraction());
            }
        }
        facts.add(settlements.toString());facts.add(exports.toString());facts.add(balances.toString());
        String transport=transportDigest(facts);
        var entries=request.substrateMaterials().stream().map(e->new SpatialMetreMaterialLedger.Entry(e.materialId(),
                e.evidenceId()+"/native-transport/"+transport,e.columns(),e.solidVolume())).toList();
        var materials=SpatialMetreMaterialLedger.forPatch(dry,entries,deposits);
        return new Result(detached,materials,settlements,exports,balances,transport);
    }
    private static MetreDebrisRouting.Result findRoute(StagedMetrePatch dry,Point start,Point end,Request request,long[] remaining) {
        if(remaining[0]<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: total transport work exhausted");
        var route=MetreDebrisRouting.route(dry,start,end,request.maximumRouteSteps(),remaining[0]);remaining[0]-=route.examinedEdges();
        if(route.status()!=MetreDebrisRouting.Status.FOUND)throw new IllegalStateException("Native transport failed: "+route.status());
        return route;
    }
    private static boolean hasOwner(int[] owners,int expected){for(int owner:owners)if(owner==expected)return true;return false;}
    private static BitSet reachableFootprint(StagedMetrePatch dry,Footprint footprint,MetreDebrisRouting.Result route,long[] remaining) {
        var b=dry.bounds();BitSet reached=new BitSet();ArrayDeque<Point> queue=new ArrayDeque<>();
        for(Point p:route.points())if(footprint.weight(p.x(),p.z())>0) {
            int index=(p.z()-b.minZ())*b.width()+p.x()-b.minX();
            if(!reached.get(index)){reached.set(index);queue.add(p);}
        }
        while(!queue.isEmpty()) {
            Point p=queue.remove();double high=dry.stagedHeight(p.x(),p.z());
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                if(dx==0&&dz==0)continue;
                if(remaining[0]<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: receiving footprint work exhausted");
                remaining[0]--;
                long nx=(long)p.x()+dx,nz=(long)p.z()+dz;
                if(nx<Integer.MIN_VALUE||nx>Integer.MAX_VALUE||nz<Integer.MIN_VALUE||nz>Integer.MAX_VALUE)continue;
                Point next=new Point((int)nx,(int)nz);
                if(!contains(b,next)||footprint.weight(next.x(),next.z())<=0)continue;
                int index=(next.z()-b.minZ())*b.width()+next.x()-b.minX();
                if(reached.get(index)||dry.stagedHeight(next.x(),next.z())>high)continue;
                if(dx!=0&&dz!=0&&(dry.stagedHeight(p.x()+dx,p.z())>high||dry.stagedHeight(p.x(),p.z()+dz)>high))continue;
                reached.set(index);queue.add(next);
            }
        }
        return reached;
    }
    private static void checkValley(StagedMetrePatch base,StagedMetrePatch dry,Body body,Feed feed) {
        if(body.valley().isPresent()) {
            var context=body.valley().orElseThrow();
            if(!context.parentDryFingerprint().equals(base.witness().patchFingerprint()))throw new IllegalArgumentException("Unrelated receiving valley evidence");
            var frame=context.network().frame(context.reachId(),context.fraction());var section=context.network().section(context.reachId(),context.fraction());
            double dx=feed.footprint().centre().x()-frame.position().x(),dz=feed.footprint().centre().z()-frame.position().z();
            if(Math.abs(-frame.tangentZ()*dx+frame.tangentX()*dz)>section.floorHalfWidthMetres()
                    ||Math.abs(frame.tangentX()*dx+frame.tangentZ()*dz)>feed.footprint().halfLengthMetres())
                throw new IllegalArgumentException("Deposit is outside its actual receiving valley floor");
        }
        if(body.shape()==Shape.CONFINED_TONGUE) {
            var f=feed.footprint();double tx=Math.cos(f.axisRadians()),tz=Math.sin(f.axisRadians());
            for(double along:new double[]{-.5,0,.5})for(int side:new int[]{-1,1}) {
                int x=(int)Math.round(f.centre().x()+tx*along*f.halfLengthMetres()-tz*side*(f.halfWidthMetres()+1));
                int z=(int)Math.round(f.centre().z()+tz*along*f.halfLengthMetres()+tx*side*(f.halfWidthMetres()+1));
                int cx=(int)Math.round(f.centre().x()+tx*along*f.halfLengthMetres()),cz=(int)Math.round(f.centre().z()+tz*along*f.halfLengthMetres());
                if(!contains(dry.bounds(),new Point(x,z))||dry.stagedHeight(x,z)<dry.stagedHeight(cx,cz)+body.maximumThicknessMetres()+body.minimumConfinementReliefMetres())
                    throw new IllegalArgumentException("Tongue lacks observed lateral confinement above proposed fill");
            }
        }
    }
    private static void text(String s){if(s==null||s.isBlank())throw new IllegalArgumentException("Missing native material/transport evidence");}
    private static String transportDigest(List<String> facts) {
        try {
            var digest=java.security.MessageDigest.getInstance("SHA-256");
            for(String fact:facts){byte[] bytes=fact.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());digest.update(bytes);}
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
}
