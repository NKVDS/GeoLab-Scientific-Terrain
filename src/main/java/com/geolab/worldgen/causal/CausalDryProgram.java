package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.FrozenTerrainPlan;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Immutable analytical queries. No regional column arrays, cache, worker or write authority. */
public final class CausalDryProgram {
    private final CausalDryCompiler.Declaration declaration;
    private final FrozenTerrainPlan approval;
    private final CausalDryCompiler.Removal removal;
    private final double minimumSurface, maximumSurface;

    CausalDryProgram(CausalDryCompiler.Declaration declaration, FrozenTerrainPlan approval,
                     CausalDryCompiler.Removal removal, double minimumSurface, double maximumSurface) {
        this.declaration = declaration; this.approval = approval; this.removal = removal;
        this.minimumSurface = minimumSurface; this.maximumSurface = maximumSurface;
        approval.requireMaterializableCandidate();
    }

    public FrozenTerrainPlan approval() { return approval; }
    public CausalDryCompiler.Declaration declaration() { return declaration; }
    public CausalDryCompiler.Removal removal() { return removal; }
    public double minimumSurface() { return minimumSurface; }
    public double maximumSurface() { return maximumSurface; }
    public String fingerprint() { return approval.fingerprint().hex(); }

    public double surfaceY(double x, double z) {
        requireSupport(x, z);
        // The same deformation drives both the roof and the 3D material field.
        return declaration.history().frame().presentY(x,
                declaration.history().paleoSurfaceY() - declaration.stripping().thicknessMetres(), z, 0);
    }

    /** Strict voxel-centre occupancy: a centre exactly on the cut belongs to air. */
    public int solidTopY(int x, int z) { return (int) Math.ceil(surfaceY(x + .5, z + .5) - .5) - 1; }

    public Optional<GeologicalMaterial> material(double x, double y, double z) {
        requireSupport(x, z);
        if (!Double.isFinite(y) || y < TallWorldSpec.MIN_Y || y >= TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Point exceeds output envelope");
        return y >= surfaceY(x, z) ? Optional.empty() : Optional.of(declaration.history().sample(x, y, z));
    }

    public List<GeologicalHistory.RockInterval> column(int x, int z) {
        PlanningCancellation.checkpoint();
        return declaration.history().column(x, z, TallWorldSpec.MIN_Y, solidTopY(x, z));
    }

    /** A QA artifact, not an approval-provider handle for the Minecraft world writer. */
    public static final class RealizedChunk {
        private final String programFingerprint;
        private final ChunkColumnSnapshot occupancy;
        private final List<List<GeologicalHistory.RockInterval>> rocks;
        private RealizedChunk(String programFingerprint, ChunkColumnSnapshot occupancy,
                              List<List<GeologicalHistory.RockInterval>> rocks) {
            this.programFingerprint = programFingerprint; this.occupancy = occupancy;
            this.rocks = rocks.stream().map(List::copyOf).toList();
        }
        public String programFingerprint() { return programFingerprint; }
        public ChunkColumnSnapshot occupancy() { return occupancy; }
        public List<List<GeologicalHistory.RockInterval>> rocks() { return rocks; }
    }

    public RealizedChunk realize(int chunkX, int chunkZ) {
        PlanningCancellation.checkpoint();
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        int maxX = Math.addExact(minX, 15), maxZ = Math.addExact(minZ, 15);
        requireSupport(minX + .5, minZ + .5); requireSupport(maxX + .5, maxZ + .5);
        var occupancy = new ArrayList<List<ChunkColumnSnapshot.Interval>>(256);
        var rocks = new ArrayList<List<GeologicalHistory.RockInterval>>(256);
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            PlanningCancellation.checkpoint();
            int top = solidTopY(x, z);
            var ray = column(x, z);
            int next = TallWorldSpec.MIN_Y;
            for (var span : ray) {
                if (span.minY() != next || span.maxY() > top)
                    throw new IllegalStateException("Geological ray disagrees with approved occupancy");
                next = Math.addExact(span.maxY(), 1);
            }
            if (next != top + 1) throw new IllegalStateException("Geological ray is incomplete");
            rocks.add(ray);
            occupancy.add(List.of(new ChunkColumnSnapshot.Interval(TallWorldSpec.MIN_Y, top,
                            ChunkColumnSnapshot.Occupancy.SUBSTRATE, null),
                    new ChunkColumnSnapshot.Interval(top + 1, TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT - 1,
                            ChunkColumnSnapshot.Occupancy.AIR, null)));
        }
        var result = new RealizedChunk(fingerprint(), ChunkColumnSnapshot.immutableIntervals(chunkX, chunkZ,
                TallWorldSpec.MIN_Y, TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT, occupancy), rocks);
        PlanningCancellation.checkpoint();
        return result;
    }

    private void requireSupport(double x, double z) {
        if (!declaration.outputDomain().contains(x, z))
            throw new IllegalArgumentException("Outside approved causal support; no implicit edge or fallback");
    }
}
