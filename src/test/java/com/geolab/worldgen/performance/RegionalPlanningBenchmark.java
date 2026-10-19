package com.geolab.worldgen.performance;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificPublicationBootstrap;
import com.geolab.worldgen.height.*;
import com.geolab.worldgen.natural.*;
import java.nio.file.Path;
import jdk.jfr.Recording;

/** Actual regional compiler CPU baseline; not a playable-world or client acceptance test. */
public final class RegionalPlanningBenchmark {
    public static void main(String[] args) throws Exception {
        long seed = args.length > 0 ? Long.parseLong(args[0]) : 73;
        String run = args.length > 1 ? args[1] : "current";
        boolean crossBoundary=args.length>2&&Boolean.parseBoolean(args[2]);
        String profile = args.length > 3 ? args[3] : "materials";
        boolean compiledTopology = args.length > 4 ? Boolean.parseBoolean(args[4])
                : com.geolab.worldgen.metre.SeededV4WetAssembler.compiledCatchmentTopologyEnabled();
        boolean propertyProgram = args.length > 5 ? Boolean.parseBoolean(args[5])
                : com.geolab.worldgen.geology.GeologicalField.propertyProgramEnabled();
        if (!run.matches("[a-zA-Z0-9_-]+")) throw new IllegalArgumentException("Invalid run name");
        var defaults = NaturalExtensionRegistry.defaults();
        var options = switch (profile) {
            case "materials" -> ScientificGenerationOptions.regionalAlpineMaterials(defaults.naturalSelections(), defaults.definitionsFingerprint());
            case "remediation" -> ScientificGenerationOptions.regionalAlpineRemediation(defaults.naturalSelections(), defaults.definitionsFingerprint());
            default -> throw new IllegalArgumentException("Unknown benchmark scientific profile");
        };
        System.setProperty("geolab.compiledCatchmentTopology", Boolean.toString(compiledTopology));
        System.setProperty("geolab.planningGeologicalPropertyProgram", Boolean.toString(propertyProgram));
        try (var recording = new Recording(jdk.jfr.Configuration.getConfiguration("profile"))) {
            recording.setMaxSize(128L * 1024 * 1024);
            recording.start();
            long started = System.nanoTime();
            var source = new RegionalAlpinePlanSource(options);
            var plan = source.prepare(seed);
            long prepared = System.nanoTime();
            var world = plan.frozen().world();
            var pending = ScientificPlanningLifecycle.planning(world.fingerprint(), ScientificPlanningBootstrap.pendingApproval(world));
            var bridge = ScientificPublicationBootstrap.preparePublication(seed, TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                    pending, plan.frozen(), plan.candidates(), plan.observations(), plan.peakRidges());
            long compiled = System.nanoTime();
            var regionalBind=com.geolab.worldgen.ScientificGenerationBridge.class.getDeclaredMethod("bindRegions",
                    com.geolab.worldgen.ScientificGenerationBridge.RegionalPlanSource.class);
            regionalBind.setAccessible(true);
            regionalBind.invoke(bridge,(com.geolab.worldgen.ScientificGenerationBridge.RegionalPlanSource)(s,r)->
                    source.prepare(s,new NaturalMetrePlanSource.RegionKey(r.x(),r.z())));
            long checksum = 0;
            for (int z = -4; z <= 4; z++) for (int x = -4; x <= 4; x++) {
                var snapshot = bridge.chunkSnapshot(x, z);
                for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++)
                    checksum = checksum * 31 + snapshot.column(dx, dz).solidTopY();
            }
            long sampled = System.nanoTime();
            long boundaryNs=0;
            if(crossBoundary) {
                long boundaryStarted=System.nanoTime();
                bridge.chunkSnapshot(0,32); // First chunk beyond the positive-Z anchor edge.
                boundaryNs=System.nanoTime()-boundaryStarted;
            }
            recording.stop();
            recording.dump(Path.of("build", "planning-" + run + ".jfr"));
            System.out.printf(java.util.Locale.ROOT,
                    "REGIONAL_PLANNING_BENCHMARK run=%s seed=%d model=%s prepare_ms=%.3f compile_ms=%.3f snapshots_ms=%.3f total_ms=%.3f checksum=%016x recipe=%s approval=%s gameplay=false client=false%n",
                    run, seed, options.modelId(), (prepared-started)/1e6, (compiled-prepared)/1e6,
                    (sampled-compiled)/1e6, (sampled-started)/1e6, checksum, world.fingerprint(), bridge.approvalFingerprint());
            System.out.printf(java.util.Locale.ROOT,
                    "REGIONAL_PLANNING_CONTROL run=%s profile=%s compiled_topology=%s property_program=%s jfr_profile=true fresh_jvm=true visible_throughput=UNMEASURED%n",
                    run, profile, compiledTopology, propertyProgram);
            if(crossBoundary)System.out.printf(java.util.Locale.ROOT,
                    "REGIONAL_BOUNDARY_DEMAND run=%s seed=%d first_miss_ms=%.3f ahead8_at_40mps_budget_ms=3200 gameplay=false client=false prefetch=false%n",run,seed,boundaryNs/1e6);
        }
    }
}
