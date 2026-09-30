package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Local, generation-time solid-volume accounting. Bulk deposits consume
 * solid volume after applying an explicit void fraction. Nothing is imported
 * implicitly; all credits and debits retain source and consumer identities. */
public final class MaterialLedger {
    public record Source(String id,String process,double solidVolume,Map<String,Double> components) {
        public Source(String id,String process,double solidVolume){this(id,process,solidVolume,Map.of());}
        public Source {
            identity(id);identity(process);nonnegative(solidVolume);components=Map.copyOf(components);
            if(components.containsKey(id))throw new IllegalArgumentException("Source cannot contain itself");
            for(var entry:components.entrySet()){identity(entry.getKey());nonnegative(entry.getValue());}
            if(!components.isEmpty()&&Math.abs(components.values().stream().mapToDouble(Double::doubleValue).sum()-solidVolume)>1e-8*Math.max(1,solidVolume))
                throw new IllegalArgumentException("Composite material source does not reconcile");
        }
    }
    public record Transfer(String sourceId,String consumerId,double solidVolume,double bulkVolume,double voidFraction) {
        public Transfer {
            identity(sourceId);identity(consumerId);nonnegative(solidVolume);nonnegative(bulkVolume);porosity(voidFraction);
            if(Math.abs(solidVolume-bulkVolume*(1-voidFraction))>1e-8*Math.max(1,solidVolume))
                throw new IllegalArgumentException("Material solid/bulk units disagree");
        }
    }
    public record Snapshot(List<Source> sources,List<Transfer> transfers,Map<String,Double> remaining) {
        public Snapshot { sources=List.copyOf(sources);transfers=List.copyOf(transfers);remaining=Map.copyOf(remaining); }
        public double credited(){return sources.stream().mapToDouble(Source::solidVolume).sum();}
        public double consumed(){return transfers.stream().mapToDouble(Transfer::solidVolume).sum();}
        public double unallocated(){return remaining.values().stream().mapToDouble(Double::doubleValue).sum();}
        public double residual(){return credited()-consumed()-unallocated();}
    }
    private final Map<String,Source> sources=new java.util.LinkedHashMap<>();
    private final Map<String,Double> remaining=new java.util.LinkedHashMap<>();
    private final Map<String,Boolean> consumers=new HashMap<>();
    private final List<Transfer> transfers=new ArrayList<>();
    private final java.util.Set<String> creditedOrigins=new java.util.HashSet<>();

    public void credit(Source source){
        var origins=new java.util.HashSet<>(source.components.keySet());origins.add(source.id);
        if(origins.stream().anyMatch(creditedOrigins::contains))throw new IllegalArgumentException("Duplicate material origin "+source.id);
        creditedOrigins.addAll(origins);sources.put(source.id,source);
        remaining.put(source.id,source.solidVolume);
    }
    /** Returns the volume actually available, never the requested volume with
     * a fabricated top-up. A consumer has one explicit source in this API. */
    public double allocate(String sourceId,String consumerId,double desiredBulk,double voidFraction){
        identity(consumerId);nonnegative(desiredBulk);porosity(voidFraction);
        if(!sources.containsKey(sourceId))throw new IllegalArgumentException("Unknown material source "+sourceId);
        if(consumers.putIfAbsent(consumerId,true)!=null)throw new IllegalArgumentException("Consumer booked twice "+consumerId);
        double need=desiredBulk*(1-voidFraction);
        if(!Double.isFinite(need))throw new IllegalArgumentException("Material volume overflow");
        double solid=Math.min(need,remaining.get(sourceId)),bulk=solid/(1-voidFraction);
        remaining.put(sourceId,Math.max(0,remaining.get(sourceId)-solid));
        transfers.add(new Transfer(sourceId,consumerId,solid,bulk,voidFraction));
        return bulk;
    }
    public Snapshot snapshot(){
        Snapshot result=new Snapshot(new ArrayList<>(sources.values()),transfers,remaining);
        if(Math.abs(result.residual())>1e-7*Math.max(1,result.credited()))throw new IllegalStateException("Material budget failed to close");
        return result;
    }
    private static void identity(String s){if(s==null||s.isBlank())throw new IllegalArgumentException("Material provenance is required");}
    private static void nonnegative(double v){if(!Double.isFinite(v)||v<0)throw new IllegalArgumentException("Invalid material volume");}
    private static void porosity(double p){if(!Double.isFinite(p)||p<0||p>=.8)throw new IllegalArgumentException("Invalid void fraction");}
}
