package com.geolab.worldgen.metre;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Immutable executed native V4 dependencies. Operators run their existing
 * bounded compilers; only successful actual outputs acquire graph nodes.
 * Shared conditions make this a DAG, not a one-parent historical event tree.
 * No placement permit, source stock, water budget or absence is manufactured. */
public final class MetreGenerationEvents {
    private MetreGenerationEvents(){}
    public enum Type { CONTEXT, DRY, MATERIAL, WATER, OBSERVATION, CANDIDATE, APPROVAL }
    public enum Stage {
        DATUM(0,Type.CONTEXT), STRUCTURE(1,Type.CONTEXT), MATERIAL_FIELD(1,Type.CONTEXT), ANCIENT_ICE(1,Type.CONTEXT), CURRENT_CLIMATE(1,Type.CONTEXT),
        HOST(2,Type.DRY), REGIONAL_ORGANISATION(2,Type.CONTEXT), REGIONAL_DRAINAGE(3,Type.CONTEXT), CATCHMENT(3,Type.CONTEXT), VALLEY(4,Type.DRY), CIRQUES(5,Type.DRY), CROWN(6,Type.DRY), RIDGE(7,Type.DRY), FINAL_DRY(8,Type.DRY),
        ANCIENT_ICE_EXECUTION(9,Type.CONTEXT), GLACIAL_EROSION(9,Type.DRY), FLUVIAL_DRIVER(9,Type.CONTEXT), FLUVIAL_DRY(9,Type.DRY), GEOMORPHIC_DRY(9,Type.DRY), BASIN_DRY(9,Type.DRY), BASIN_WATER_DIAGNOSTIC(9,Type.CONTEXT), DETACHMENT(9,Type.DRY), GLACIAL_TRANSPORT(10,Type.CONTEXT), PERMAFROST_CREEP_HISTORY(10,Type.CONTEXT), TRANSPORT(10,Type.CONTEXT), BASIN_SEDIMENT_TRANSPORT(10,Type.CONTEXT), MATERIAL_SETTLEMENT(11,Type.MATERIAL), DEPOSIT_REWORKING(11,Type.MATERIAL), WATER(12,Type.WATER), SURFACE_FLOW(12,Type.WATER), OBSERVATION(13,Type.OBSERVATION), LAKE_HISTORY(13,Type.OBSERVATION),
        CANDIDATE(14,Type.CANDIDATE), SELECTION(15,Type.APPROVAL), PUBLICATION(16,Type.APPROVAL);
        final int phase;final Type type;Stage(int phase,Type type){this.phase=phase;this.type=type;}
        public int phase(){return phase;}public Type type(){return type;}
    }
    /** A caller-named historical period. Order zero is the unchanged V4 history. */
    public record Epoch(String id,int order) {
        public Epoch {text(id);if(order<0||order==0&&!id.equals("initial"))throw new IllegalArgumentException("Invalid native historical epoch");}
        public static Epoch initial(){return new Epoch("initial",0);}
    }
    public record Node(String id,Stage stage,List<String> parents,String artifactFingerprint,Epoch epoch){
        public Node(String id,Stage stage,List<String> parents,String artifactFingerprint){this(id,stage,parents,artifactFingerprint,Epoch.initial());}
        public Node {text(id);java.util.Objects.requireNonNull(stage);java.util.Objects.requireNonNull(epoch);parents=parents.stream().distinct().sorted().toList();text(artifactFingerprint);}
        @Override public String toString(){
            String original="Node[id="+id+", stage="+stage+", parents="+parents+", artifactFingerprint="+artifactFingerprint;
            return epoch.order()==0?original+"]":original+", epoch="+epoch+"]";
        }
    }
    public static final class Lineage {
        private final MetreRegionalEnvironment environment;
        private final Map<String,Node> nodes;
        private final Map<Integer,String> epochPredecessors;
        private final String focus,fingerprint;
        private Lineage(MetreRegionalEnvironment environment,Map<String,Node> nodes,String focus){
            this(environment,nodes,focus,Map.of());
        }
        private Lineage(MetreRegionalEnvironment environment,Map<String,Node> nodes,String focus,Map<Integer,String> epochPredecessors){
            this.environment=environment;this.nodes=Map.copyOf(nodes);this.focus=focus;
            this.epochPredecessors=Map.copyOf(epochPredecessors);
            if(nodes.size()>environment.maximumEvents())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete native event graph");
            var keys=new TreeMap<>(nodes);fingerprint=epochPredecessors.isEmpty()?digest("native-v4-events-v1",environment.fingerprint(),keys.toString(),focus)
                    :digest("native-v4-events-v2",environment.fingerprint(),keys.toString(),new TreeMap<>(epochPredecessors).toString(),focus);
        }
        public MetreRegionalEnvironment environment(){return environment;}public String focus(){return focus;}public String fingerprint(){return fingerprint;}
        public Epoch currentEpoch(){return current().epoch();}
        public List<Node> nodes(){
            var remaining=new java.util.HashMap<String,Integer>();var children=new java.util.HashMap<String,List<String>>();
            var ready=new java.util.PriorityQueue<Node>(Comparator.comparingInt((Node n)->n.epoch().order()).thenComparingInt(n->n.stage().phase()).thenComparing(Node::id));
            for(var n:nodes.values()){remaining.put(n.id(),n.parents().size());if(n.parents().isEmpty())ready.add(n);for(String p:n.parents())children.computeIfAbsent(p,k->new ArrayList<>()).add(n.id());}
            var ordered=new ArrayList<Node>();while(!ready.isEmpty()){var n=ready.remove();ordered.add(n);for(String c:children.getOrDefault(n.id(),List.of()))if(remaining.compute(c,(k,v)->v-1)==0)ready.add(nodes.get(c));}
            if(ordered.size()!=nodes.size())throw new IllegalStateException("Incomplete or cyclic native dependencies");return List.copyOf(ordered);
        }
        public Node current(){return nodes.get(focus);}
        public boolean contains(Stage stage){return nodes.values().stream().anyMatch(n->n.stage()==stage);}
        public double random(String salt,int draw){text(salt);if(draw<0)throw new IllegalArgumentException("Negative stable event draw");long bits=Long.parseUnsignedLong(digest(Long.toString(environment.seed()),environment.fingerprint(),focus,salt,Integer.toString(draw)).substring(0,16),16);return (bits>>>11)*0x1.0p-53;}
    }
    static Lineage root(MetreRegionalEnvironment e){
        var nodes=new TreeMap<String,Node>();String datum=add(e,nodes,Stage.DATUM,List.of(),digest(e.reference().toString()));
        String host=null;
        for(var stage:List.of(Stage.STRUCTURE,Stage.MATERIAL_FIELD,Stage.ANCIENT_ICE,Stage.CURRENT_CLIMATE))host=add(e,nodes,stage,List.of(datum),
                stage==Stage.MATERIAL_FIELD&&e.geology().isPresent()?e.geology().orElseThrow().fingerprint():digest(e.fingerprint(),stage.name()));
        host=add(e,nodes,Stage.HOST,new ArrayList<>(nodes.keySet()),e.fingerprint());
        return new Lineage(e,nodes,host);
    }
    public static Lineage append(Lineage parent,Stage stage,String artifact,Lineage... additional){
        return appendAtEpoch(parent,parent.currentEpoch(),stage,artifact,additional);
    }
    /** Explicitly continue the same epoch, or start its exact successor. A
     * successor is anchored to this complete prior lineage fingerprint; it
     * never repairs a backward same-epoch append by advancing automatically.
     * Parallel branches may join only when their epoch identities and exact
     * predecessor agree. Historical inputs cannot be added retroactively. */
    public static Lineage appendAtEpoch(Lineage parent,Epoch epoch,Stage stage,String artifact,Lineage... additional){
        java.util.Objects.requireNonNull(parent);java.util.Objects.requireNonNull(epoch);java.util.Objects.requireNonNull(stage);
        var previous=parent.currentEpoch();boolean advancing=epoch.order()>previous.order();
        if(epoch.order()<previous.order()||advancing&&(long)epoch.order()!=previous.order()+1L||!advancing&&!epoch.equals(previous))
            throw new IllegalArgumentException("Historical epoch must be unchanged or its explicit exact successor");
        text(artifact);var e=parent.environment();var nodes=new TreeMap<>(parent.nodes);var inputs=new ArrayList<String>();
        var predecessors=new TreeMap<>(parent.epochPredecessors);
        if(advancing)predecessors.put(epoch.order(),parent.fingerprint());
        requireEpochIdentity(nodes,epoch);
        inputs.add(parent.focus);
        for(var sibling:additional){if(!e.fingerprint().equals(sibling.environment().fingerprint()))throw new IllegalArgumentException("Mixed native environment/event identities");
            if(sibling.currentEpoch().order()>epoch.order())throw new IllegalArgumentException("Future native historical dependency");
            if(advancing||epoch.order()>0&&sibling.currentEpoch().order()<epoch.order())requireExactHistory(parent,sibling);
            for(var entry:sibling.epochPredecessors.entrySet()){
                var old=predecessors.putIfAbsent(entry.getKey(),entry.getValue());
                if(old!=null&&!old.equals(entry.getValue()))throw new IllegalArgumentException("Historical epoch has conflicting exact prior lineage");
            }
            for(var n:sibling.nodes.values()){requireEpochIdentity(nodes,n.epoch());var old=nodes.putIfAbsent(n.id(),n);if(old!=null&&!old.equals(n))throw new IllegalArgumentException("Conflicting event node");}inputs.add(sibling.focus);}
        requireEpochIdentity(nodes,epoch);
        if(stage.phase()<2)throw new IllegalArgumentException("Common roots may not be forged by content operators");
        if(epoch.order()>0&&stage==Stage.HOST)throw new IllegalArgumentException("Historical operators may not replace the frozen host");
        // Every content operator sees the same frozen fields and datum.
        nodes.values().stream().filter(n->n.stage().phase()<=2).map(Node::id).forEach(inputs::add);
        boolean dry=inputs.stream().anyMatch(id->nodes.get(id).stage().type()==Type.DRY);
        switch(stage){
            case CATCHMENT -> {if(!parent.contains(Stage.HOST))throw new IllegalArgumentException("Catchment needs the shared host");}
            case VALLEY,CIRQUES,CROWN,RIDGE,FINAL_DRY,GLACIAL_EROSION,FLUVIAL_DRY,GEOMORPHIC_DRY,BASIN_DRY,DETACHMENT,WATER -> {if(!dry)throw new IllegalArgumentException("Native process needs actual prior dry geometry");}
            case TRANSPORT -> {if(parent.current().stage()!=Stage.DETACHMENT)throw new IllegalArgumentException("Transport needs measured detachment");}
            case MATERIAL_SETTLEMENT -> {if(!dry&&parent.current().stage()!=Stage.TRANSPORT)throw new IllegalArgumentException("Material settlement needs geometry or transport");}
            case CANDIDATE -> {if(inputs.stream().noneMatch(id->nodes.get(id).stage().type()==Type.MATERIAL))throw new IllegalArgumentException("Candidate needs final material evidence");}
            case SELECTION -> {if(inputs.stream().noneMatch(id->nodes.get(id).stage()==Stage.CANDIDATE))throw new IllegalArgumentException("Selection needs candidate geometry");}
            case PUBLICATION -> {if(parent.current().stage()!=Stage.SELECTION)throw new IllegalArgumentException("Publication needs actual selected approval");}
            default -> {}
        }
        for(String id:inputs){var input=nodes.get(id);
            if(input.epoch().order()>epoch.order()||input.epoch().equals(epoch)&&input.stage().phase()>stage.phase())throw new IllegalArgumentException("Backward native event dependency");}
        String focus=add(e,nodes,stage,inputs,artifact,epoch);return new Lineage(e,nodes,focus,predecessors);
    }
    /** Called only after the actual approved reader and final directory bind successfully. */
    public static Lineage publication(Lineage selection,Lineage observations,String approval){
        return observations==null?append(selection,Stage.PUBLICATION,approval):append(selection,Stage.PUBLICATION,approval,observations);
    }
    private static String add(MetreRegionalEnvironment e,Map<String,Node> nodes,Stage stage,List<String> parents,String artifact){
        return add(e,nodes,stage,parents,artifact,Epoch.initial());
    }
    private static String add(MetreRegionalEnvironment e,Map<String,Node> nodes,Stage stage,List<String> parents,String artifact,Epoch epoch){
        var sorted=parents.stream().distinct().sorted().toList();String identity=epoch.order()==0?digest(e.fingerprint(),stage.name(),sorted.toString(),artifact)
                :digest(e.fingerprint(),epoch.id(),Integer.toString(epoch.order()),stage.name(),sorted.toString(),artifact);
        String id=stage.name().toLowerCase(java.util.Locale.ROOT)+"/"+identity;
        var n=new Node(id,stage,sorted,artifact,epoch);var old=nodes.putIfAbsent(id,n);
        if(old!=null&&!old.equals(n))throw new IllegalArgumentException("Conflicting event node");return id;
    }
    private static void requireEpochIdentity(Map<String,Node> nodes,Epoch epoch){
        for(var n:nodes.values())if(n.epoch().order()==epoch.order()&&!n.epoch().equals(epoch)
                ||n.epoch().id().equals(epoch.id())&&n.epoch().order()!=epoch.order())
            throw new IllegalArgumentException("Conflicting historical epoch identity/order");
    }
    private static void requireExactHistory(Lineage complete,Lineage required){
        if(!complete.environment().fingerprint().equals(required.environment().fingerprint())
                ||required.nodes.entrySet().stream().anyMatch(n->!n.getValue().equals(complete.nodes.get(n.getKey())))
                ||required.epochPredecessors.entrySet().stream().anyMatch(n->!n.getValue().equals(complete.epochPredecessors.get(n.getKey()))))
            throw new IllegalArgumentException("Historical continuation needs the exact prior lineage");
    }
    private static boolean ancestor(Lineage history,String descendant,String required){
        var pending=new java.util.ArrayDeque<String>();var seen=new java.util.HashSet<String>();pending.add(descendant);
        while(!pending.isEmpty()){String id=pending.remove();if(id.equals(required))return true;if(seen.add(id))pending.addAll(history.nodes.get(id).parents());}
        return false;
    }
    /** Common derivation path for existing and future native dry operators. */
    public static StagedMetrePatch derive(StagedMetrePatch base,StagedMetrePatch output,Stage stage,String evidence){
        if(stage.type()!=Type.DRY)throw new IllegalArgumentException("Dry derivation needs a dry process stage");
        if(base.lineage().isEmpty())return output;
        validateDerivation(base,output,false);
        var parent=base.lineage().orElseThrow();return parent.environment().adopt(output,parent,stage,evidence,false);
    }
    /** Attach an actual newly sampled incremental dry result after the exact
     * prior settled bed (and any supplied prior water), at an explicit next
     * epoch. Bounds and original host remain fixed; no material/source receipt
     * is fabricated, and the result must have a fresh final ledger/water later.
     * This handles dry substrate change, not erosion of deposited intervals. */
    public static StagedMetrePatch continueDryAtEpoch(StagedMetrePatch base,SpatialMetreMaterialLedger priorMaterials,
            Lineage priorHistory,StagedMetrePatch output,Epoch epoch,Stage stage,String evidence){
        java.util.Objects.requireNonNull(base);java.util.Objects.requireNonNull(output);java.util.Objects.requireNonNull(priorHistory);
        java.util.Objects.requireNonNull(epoch);java.util.Objects.requireNonNull(stage);text(evidence);
        if(stage.type()!=Type.DRY||stage==Stage.HOST)throw new IllegalArgumentException("Historical dry continuation needs an actual dry process stage");
        var dryHistory=validateHistoricalCarryForward(base,priorMaterials,priorHistory,epoch);
        if(output.lineage().isPresent()||!base.bounds().equals(output.bounds()))throw new IllegalArgumentException("Historical dry result must be newly sampled on the exact prior bounds");
        validateDerivation(base,output,false);var b=base.bounds();boolean changed=false;
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++)if(output.stagedHeight(b.minX()+x,b.minZ()+z)<base.stagedHeight(b.minX()+x,b.minZ()+z))changed=true;
        if(!changed)throw new IllegalArgumentException("Historical continuation cannot relabel unchanged dry geometry");
        var environment=priorHistory.environment();environment.requireSupport(output.bounds());
        environment.requireNatural(output.witness().minSurface());environment.requireNatural(output.witness().maxSurface());
        String artifact=digest("native-historical-dry-v1",base.witness().patchFingerprint(),priorMaterials.fingerprint(),output.witness().patchFingerprint(),evidence);
        return output.withLineage(appendAtEpoch(priorHistory,epoch,stage,artifact));
    }
    /**
     * Validate a native compiler's unchanged carry-forward input and return its
     * exact next-period lineage. The physical patch is intentionally unchanged
     * and therefore cannot mint a new material, water, or source receipt.
     * Callers that need a patch plus lineage should retain this returned lineage
     * alongside the unchanged {@code base}; the existing immutable patch type
     * does not support relabeling an already tracked witness.
     */
    public static Lineage beginDryEpochLineage(StagedMetrePatch base,SpatialMetreMaterialLedger priorMaterials,
            Lineage priorHistory,Epoch next){
        var dryHistory=validateHistoricalCarryForward(base,priorMaterials,priorHistory,next);
        return appendAtEpoch(priorHistory,next,Stage.FINAL_DRY,
                digest("native-historical-dry-carry-v1",base.witness().patchFingerprint(),priorMaterials.fingerprint(),next.id(),Integer.toString(next.order())));
    }
    /**
     * Public input carry-forward entry point. It performs all validation and
     * returns the exact unchanged patch; use {@link #beginDryEpochLineage} for
     * the deterministic FINAL_DRY event that accompanies this same patch.
     */
    public static StagedMetrePatch beginDryEpoch(StagedMetrePatch base,SpatialMetreMaterialLedger priorMaterials,
            Lineage priorHistory,Epoch next){
        beginDryEpochLineage(base,priorMaterials,priorHistory,next);
        return base;
    }
    private static Lineage validateHistoricalCarryForward(StagedMetrePatch base,SpatialMetreMaterialLedger priorMaterials,
            Lineage priorHistory,Epoch next){
        java.util.Objects.requireNonNull(base);java.util.Objects.requireNonNull(priorMaterials);java.util.Objects.requireNonNull(priorHistory);java.util.Objects.requireNonNull(next);
        var dryHistory=base.lineage().orElseThrow(()->new IllegalArgumentException("Historical dry continuation needs tracked prior geometry"));
        requireExactHistory(priorHistory,dryHistory);
        if(!priorHistory.currentEpoch().equals(dryHistory.currentEpoch())||(long)next.order()!=priorHistory.currentEpoch().order()+1L
                ||!priorMaterials.binds(base)
                ||priorHistory.current().stage()!=Stage.MATERIAL_SETTLEMENT&&priorHistory.current().stage().type()!=Type.WATER
                ||priorHistory.nodes.values().stream().noneMatch(n->n.stage()==Stage.MATERIAL_SETTLEMENT&&n.epoch().equals(dryHistory.currentEpoch())
                    &&n.artifactFingerprint().equals(priorMaterials.fingerprint())&&ancestor(priorHistory,n.id(),dryHistory.focus())))
            throw new IllegalArgumentException("Historical dry continuation needs the exact prior settled material bed and next epoch");
        var environment=priorHistory.environment();environment.requireSupport(base.bounds());
        var b=base.bounds();for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
            int ax=b.minX()+x,az=b.minZ()+z;double host=base.stagedHostHeight(ax,az);environment.requireNatural(host);
            if(Double.compare(host,environment.height(ax,az))!=0)throw new IllegalArgumentException("Historical carry-forward changed its frozen natural host");
            environment.requireNatural(base.stagedHeight(ax,az));
        }
        return dryHistory;
    }
    static StagedMetrePatch incrementalSource(StagedMetrePatch base,StagedMetrePatch output){
        if(base.lineage().isEmpty())return output;
        validateDerivation(base,output,true);var p=base.lineage().orElseThrow();
        return p.environment().adopt(output,p,Stage.DETACHMENT,output.witness().patchFingerprint(),false);
    }
    private static void validateDerivation(StagedMetrePatch base,StagedMetrePatch output,boolean incremental){
        if(!MetrePeakCrown.contains(base.bounds(),output.bounds()))throw new IllegalArgumentException("Native process expands beyond its frozen host support");
        var b=output.bounds();for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
            int ax=b.minX()+x,az=b.minZ()+z;double host=incremental?base.stagedHeight(ax,az):base.stagedHostHeight(ax,az);
            if(Double.compare(output.stagedHostHeight(ax,az),host)!=0||output.stagedHeight(ax,az)>base.stagedHeight(ax,az))
                throw new IllegalArgumentException("Native dry process replaced its original host or invented rock");
        }
    }
    public static Lineage candidate(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,StagedMetreHydrology water,String id,Lineage materialTrace){
        if(dry.lineage().isEmpty())return null;
        if(materials==null||!materials.binds(dry))throw new IllegalArgumentException("Tracked candidate needs exact final materials");
        var p=dry.lineage().orElseThrow();var b=dry.bounds();
        for(var deposit:materials.deposits())p.environment().requireNatural(deposit.maxSurfaceY());
        // If this historical period has an explicit FINAL_DRY checkpoint, a
        // candidate must consume that exact checkpoint rather than an older
        // branch of the same period. Earlier periods may retain their own
        // FINAL_DRY nodes without constraining the current one.
        var latestFinalDry=p.nodes.values().stream().filter(n->n.epoch().equals(p.currentEpoch())&&n.stage()==Stage.FINAL_DRY).toList();
        if(!latestFinalDry.isEmpty()&&latestFinalDry.stream().noneMatch(n->ancestor(p,p.focus(),n.id())))
            throw new IllegalArgumentException("Candidate does not consume the latest exact FINAL_DRY checkpoint");
        var m=materialTrace==null?append(p,Stage.MATERIAL_SETTLEMENT,materials.fingerprint()):materialTrace;
        requireExactHistory(m,p);
        if(m.current().stage()!=Stage.MATERIAL_SETTLEMENT||!m.currentEpoch().equals(p.currentEpoch())
                ||!m.current().artifactFingerprint().equals(materials.fingerprint())||!ancestor(m,m.focus(),p.focus()))
            throw new IllegalArgumentException("Material event does not describe this exact final dry geometry and ledger");
        if(water==null)return append(p,Stage.CANDIDATE,digest(id,dry.witness().patchFingerprint(),materials.fingerprint()),m);
        water.requireMaterials(materials);
        var w=water.lineage().orElseThrow(()->new IllegalArgumentException("Tracked candidate has untracked water"));
        requireExactHistory(w,p);
        if(!w.currentEpoch().equals(p.currentEpoch()))throw new IllegalArgumentException("Tracked candidate has stale historical water");
        if(!water.witness().dryFingerprint().equals(dry.witness().patchFingerprint()))throw new IllegalArgumentException("Tracked candidate has stale water");
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){var y=water.stagedColumn(b.minX()+x,b.minZ()+z).waterFirstAirY();if(y.isPresent())p.environment().requireNatural(y.getAsInt()-1);}
        return append(p,Stage.CANDIDATE,digest(id,dry.witness().patchFingerprint(),materials.fingerprint(),water.witness().fingerprint()),m,w);
    }
    /** Stable length-delimited digest for event identities and downstream
     * evidence reports.  It is public so aggregators cannot introduce a
     * second, incompatible identity algorithm. */
    public static String digest(String... values){try{var d=MessageDigest.getInstance("SHA-256");for(String s:values){byte[] b=s.getBytes(StandardCharsets.UTF_8);d.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);}return java.util.HexFormat.of().formatHex(d.digest());}catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}}
    static void text(String s){if(s==null||s.isBlank())throw new IllegalArgumentException("Missing native event identity");}
}
