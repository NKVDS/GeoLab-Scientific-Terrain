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
    public record Node(String id,Stage stage,List<String> parents,String artifactFingerprint){
        public Node {text(id);java.util.Objects.requireNonNull(stage);parents=parents.stream().distinct().sorted().toList();text(artifactFingerprint);}
    }
    public static final class Lineage {
        private final MetreRegionalEnvironment environment;
        private final Map<String,Node> nodes;
        private final String focus,fingerprint;
        private Lineage(MetreRegionalEnvironment environment,Map<String,Node> nodes,String focus){
            this.environment=environment;this.nodes=Map.copyOf(nodes);this.focus=focus;
            if(nodes.size()>environment.maximumEvents())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete native event graph");
            var keys=new TreeMap<>(nodes);fingerprint=digest("native-v4-events-v1",environment.fingerprint(),keys.toString(),focus);
        }
        public MetreRegionalEnvironment environment(){return environment;}public String focus(){return focus;}public String fingerprint(){return fingerprint;}
        public List<Node> nodes(){
            var remaining=new java.util.HashMap<String,Integer>();var children=new java.util.HashMap<String,List<String>>();
            var ready=new java.util.PriorityQueue<Node>(Comparator.comparingInt((Node n)->n.stage().phase()).thenComparing(Node::id));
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
        for(var stage:List.of(Stage.STRUCTURE,Stage.MATERIAL_FIELD,Stage.ANCIENT_ICE,Stage.CURRENT_CLIMATE))host=add(e,nodes,stage,List.of(datum),digest(e.fingerprint(),stage.name()));
        host=add(e,nodes,Stage.HOST,new ArrayList<>(nodes.keySet()),e.fingerprint());
        return new Lineage(e,nodes,host);
    }
    static Lineage append(Lineage parent,Stage stage,String artifact,Lineage... additional){
        text(artifact);var e=parent.environment();var nodes=new TreeMap<>(parent.nodes);var inputs=new ArrayList<String>();
        inputs.add(parent.focus);
        for(var sibling:additional){if(!e.fingerprint().equals(sibling.environment().fingerprint()))throw new IllegalArgumentException("Mixed native environment/event identities");
            for(var n:sibling.nodes.values()){var old=nodes.putIfAbsent(n.id(),n);if(old!=null&&!old.equals(n))throw new IllegalArgumentException("Conflicting event node");}inputs.add(sibling.focus);}
        if(stage.phase()<2)throw new IllegalArgumentException("Common roots may not be forged by content operators");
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
        for(String id:inputs)if(nodes.get(id).stage().phase()>stage.phase())throw new IllegalArgumentException("Backward native event dependency");
        String focus=add(e,nodes,stage,inputs,artifact);return new Lineage(e,nodes,focus);
    }
    /** Called only after the actual approved reader and final directory bind successfully. */
    public static Lineage publication(Lineage selection,Lineage observations,String approval){
        return observations==null?append(selection,Stage.PUBLICATION,approval):append(selection,Stage.PUBLICATION,approval,observations);
    }
    private static String add(MetreRegionalEnvironment e,Map<String,Node> nodes,Stage stage,List<String> parents,String artifact){
        var sorted=parents.stream().distinct().sorted().toList();String id=stage.name().toLowerCase(java.util.Locale.ROOT)+"/"+digest(e.fingerprint(),stage.name(),sorted.toString(),artifact);
        nodes.put(id,new Node(id,stage,sorted,artifact));return id;
    }
    /** Common derivation path for existing and future native dry operators. */
    public static StagedMetrePatch derive(StagedMetrePatch base,StagedMetrePatch output,Stage stage,String evidence){
        if(stage.type()!=Type.DRY)throw new IllegalArgumentException("Dry derivation needs a dry process stage");
        if(base.lineage().isEmpty())return output;
        validateDerivation(base,output,false);
        var parent=base.lineage().orElseThrow();return parent.environment().adopt(output,parent,stage,evidence,false);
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
    static Lineage candidate(StagedMetrePatch dry,SpatialMetreMaterialLedger materials,StagedMetreHydrology water,String id,Lineage materialTrace){
        if(dry.lineage().isEmpty())return null;
        if(materials==null||!materials.binds(dry))throw new IllegalArgumentException("Tracked candidate needs exact final materials");
        var p=dry.lineage().orElseThrow();var b=dry.bounds();
        for(var deposit:materials.deposits())p.environment().requireNatural(deposit.maxSurfaceY());
        var m=materialTrace==null?append(p,Stage.MATERIAL_SETTLEMENT,materials.fingerprint()):materialTrace;
        if(m.current().stage()!=Stage.MATERIAL_SETTLEMENT||!m.current().artifactFingerprint().equals(materials.fingerprint())||!m.nodes.containsKey(p.focus()))
            throw new IllegalArgumentException("Material event does not describe this exact final dry geometry and ledger");
        if(water==null)return append(p,Stage.CANDIDATE,digest(id,dry.witness().patchFingerprint(),materials.fingerprint()),m);
        water.requireMaterials(materials);
        var w=water.lineage().orElseThrow(()->new IllegalArgumentException("Tracked candidate has untracked water"));
        if(!water.witness().dryFingerprint().equals(dry.witness().patchFingerprint()))throw new IllegalArgumentException("Tracked candidate has stale water");
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){var y=water.stagedColumn(b.minX()+x,b.minZ()+z).waterFirstAirY();if(y.isPresent())p.environment().requireNatural(y.getAsInt()-1);}
        return append(p,Stage.CANDIDATE,digest(id,dry.witness().patchFingerprint(),materials.fingerprint(),water.witness().fingerprint()),m,w);
    }
    static String digest(String... values){try{var d=MessageDigest.getInstance("SHA-256");for(String s:values){byte[] b=s.getBytes(StandardCharsets.UTF_8);d.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);}return java.util.HexFormat.of().formatHex(d.digest());}catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}}
    static void text(String s){if(s==null||s.isBlank())throw new IllegalArgumentException("Missing native event identity");}
}
