package com.geolab.worldgen.performance;

import java.nio.file.Path;
import jdk.jfr.consumer.RecordingFile;

/** Whole isolated probe recording, sampled allocation weight is not exact allocation. */
public final class PlanningProbeJfrSummary {
    public static void main(String[] args) throws Exception {
        for(String file:args) {
            long samples=0,allocationWeight=0,collections=0,pauses=0;double pauseMs=0,maxPauseMs=0;
            try(var recording=new RecordingFile(Path.of(file))) {
                while(recording.hasMoreEvents()) {
                    var e=recording.readEvent();String name=e.getEventType().getName();
                    if(name.equals("jdk.ExecutionSample"))samples++;
                    if(name.equals("jdk.ObjectAllocationSample"))allocationWeight=Math.addExact(allocationWeight,e.getLong("weight"));
                    if(name.equals("jdk.GarbageCollection"))collections++;
                    if(name.equals("jdk.GCPhasePause")){double ms=e.getDuration().toNanos()/1e6;pauses++;pauseMs+=ms;maxPauseMs=Math.max(maxPauseMs,ms);}
                }
            }
            System.out.println("PLANNING_PROBE_JFR file="+file+" execution_samples="+samples+" allocation_sample_weight_bytes="+allocationWeight
                    +" gc_count="+collections+" gc_pause_events="+pauses+" gc_pause_total_ms="+pauseMs+" gc_pause_max_ms="+maxPauseMs+" client=false");
        }
    }
}
