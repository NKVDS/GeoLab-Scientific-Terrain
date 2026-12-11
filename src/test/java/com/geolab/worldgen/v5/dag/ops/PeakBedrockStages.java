package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.FrozenMacroPatch;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Arrays;
import java.util.Locale;

/** Fixed-coordinate relief through the production stages, before metre-scale voxel rounding. */
final class PeakBedrockStages {
    private static final int RADIUS = 100;
    private static final int CELL = GeoStateWindow.GRID_SPACING_METRES;
    private static final int PATCH = FrozenMacroPatch.CORE_SIDE - 1;

    private PeakBedrockStages() {}

    static void wallTransect(S2MacroPatchEngine terrain,int x,int z) {
        for (var e : new S2MacroPatchEngine[]{terrain,terrain.withoutCirqueOccupation()}) {
            var solver=e.solver();
            var ctx=new GeoOperator.Context(e.worldIdentity().seed(),e.worldIdentity(),()->false);
            for(int px=Math.floorDiv(x-12,128);px<=Math.floorDiv(x+24,128);px++) {
                int pz=Math.floorDiv(z,128);
                var w=new GeoStateWindow(px,pz,solver.totalHalo4m());
                for(var op:solver.operators()) {
                    op.apply(w,ctx);
                    var bed=w.channel(FieldKey.Z_BEDROCK);
                    for(int d=-12;d<=24;d+=4) {
                        int wx=x+d,wz=z+d;
                        if(Math.floorDiv(wx,128)!=px) continue;
                        if(Math.floorDiv(wz,128)!=pz) throw new IllegalArgumentException("transect crosses z patch");
                        int gx=Math.floorDiv(wx,CELL),gz=Math.floorDiv(wz,CELL);
                        double y=bed[w.index(gx-w.windowMinGridX(),gz-w.windowMinGridZ())];
                        System.out.printf(Locale.ROOT,"WALL_STAGE active=%b stage=%s x=%d z=%d y=%.6f%n",e==terrain,op.id(),wx,wz,y);
                    }
                }
                var frozen=e.macroPatch(px,pz);
                for(int d=-12;d<=24;d+=4) {
                    int wx=x+d,wz=z+d;
                    if(Math.floorDiv(wx,128)!=px) continue;
                    int gx=wx>>2,gz=wz>>2;
                    var y=w.channel(FieldKey.Z_BEDROCK)[w.index(gx-w.windowMinGridX(),gz-w.windowMinGridZ())];
                    if((float)y!=frozen.zBedrock(frozen.nodeIndex(gx,gz))) throw new AssertionError("publication mismatch");
                    System.out.printf("WALL_COLUMN active=%b x=%d z=%d bedrock=%d%n",e==terrain,wx,wz,e.projectColumn(wx,wz).bedrockTop());
                }
            }
        }
    }

    static void survey(S2MacroPatchEngine terrain, int centreX, int centreZ) {
        int minX = Math.floorDiv(centreX - RADIUS, CELL), maxX = Math.floorDiv(centreX + RADIUS, CELL) + 1;
        int minZ = Math.floorDiv(centreZ - RADIUS, CELL), maxZ = Math.floorDiv(centreZ + RADIUS, CELL) + 1;
        int width = maxX - minX + 1, depth = maxZ - minZ + 1;
        var solver = terrain.solver();
        var stages = solver.operators();
        double[][] rock = new double[stages.size()][width * depth];
        var context = new GeoOperator.Context(terrain.worldIdentity().seed(), terrain.worldIdentity(), () -> false);
        for (int pz = Math.floorDiv(minZ, PATCH); pz <= Math.floorDiv(maxZ, PATCH); pz++) {
            for (int px = Math.floorDiv(minX, PATCH); px <= Math.floorDiv(maxX, PATCH); px++) {
                var window = new GeoStateWindow(px, pz, solver.totalHalo4m());
                int x0 = Math.max(minX, px * PATCH), x1 = Math.min(maxX + 1, (px + 1) * PATCH);
                int z0 = Math.max(minZ, pz * PATCH), z1 = Math.min(maxZ + 1, (pz + 1) * PATCH);
                for (int phase = 0; phase < stages.size(); phase++) {
                    var stage = stages.get(phase);
                    int inset = window.activeInset4m();
                    stage.apply(window, context);
                    if (window.activeInset4m() != inset + stage.causalHaloRings4m())
                        throw new AssertionError("invalid stage support: " + stage.id());
                    var bed = window.channel(FieldKey.Z_BEDROCK);
                    for (int z = z0; z < z1; z++) {
                        int source = window.index(x0 - window.windowMinGridX(), z - window.windowMinGridZ());
                        System.arraycopy(bed, source, rock[phase], (z - minZ) * width + x0 - minX, x1 - x0);
                    }
                }
                // Verify the final snapshot against the non-instrumented publication path.
                var frozen = terrain.macroPatch(px, pz);
                for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) {
                    double actual = rock[stages.size()-1][(z - minZ) * width + x - minX];
                    if ((float) actual != frozen.zBedrock(frozen.nodeIndex(x, z)))
                        throw new AssertionError("stage transect differs from production at " + x + "," + z);
                }
            }
        }
        double sampleX = (double) centreX / CELL - minX, sampleZ = (double) centreZ / CELL - minZ;
        System.out.printf("PEAK_STAGE_SITE model=%s seed=%d fixed_centre=%d,%d verified_nodes=%d%n",
                terrain.worldIdentity().model(), context.seed(), centreX, centreZ, width * depth);
        for (int phase = 0; phase < stages.size(); phase++) {
            double[] current = rock[phase];
            double centreY = sample(current, width, sampleX, sampleZ);
            double deepest = 0, highest = 0;
            if (phase > 0) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
                if (Math.hypot(x - sampleX, z - sampleZ) * CELL > RADIUS) continue;
                int i = z * width + x;
                double delta = current[i] - rock[phase - 1][i];
                deepest = Math.max(deepest, -delta);
                highest = Math.max(highest, delta);
            }
            System.out.printf(Locale.ROOT,
                    "PEAK_STAGE id=%s centre_y=%.4f drop25=%.4f drop50=%.4f drop100=%.4f"
                            + " max_stage_cut=%.4f max_stage_raise=%.4f%n",
                    stages.get(phase).id(), centreY, ring(current, width, sampleX, sampleZ, centreY, 25),
                    ring(current, width, sampleX, sampleZ, centreY, 50),
                    ring(current, width, sampleX, sampleZ, centreY, 100), deepest, highest);
        }
    }

    private static double ring(double[] rock, int width, double x, double z, double top, int metres) {
        double[] drops = new double[72];
        for (int i = 0; i < drops.length; i++) {
            double angle = Math.toRadians(5 * i), radius = (double) metres / CELL;
            drops[i] = top - sample(rock, width, x + radius * Math.sin(angle), z - radius * Math.cos(angle));
        }
        Arrays.sort(drops);
        return (drops[35] + drops[36]) / 2;
    }

    private static double sample(double[] grid, int width, double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz;
        int i = iz * width + ix;
        return (1 - fz) * ((1 - fx) * grid[i] + fx * grid[i + 1])
                + fz * ((1 - fx) * grid[i + width] + fx * grid[i + width + 1]);
    }
}
