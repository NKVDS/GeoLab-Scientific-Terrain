package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One dry, shallow weakened-layer release on the runoff-modified surface, followed
 * by one conservative cover relaxation. No renewed rock stock, iterative equilibrium,
 * toe-support mechanics, pore pressure or glacial valley origin is implied. */
public final class S2PostRunoffSlabHistory {
    public static final String VERSION = "s2-post-runoff-slab-feedback-v16";
    public record Frozen(S2RockfallHistory.Column terrain, double rockFloorY,
                         double cohesionPa, double erodibilityMultiplier) {
        public Frozen {
            Objects.requireNonNull(terrain);
            if (!Double.isFinite(rockFloorY) || !Double.isFinite(cohesionPa) || cohesionPa < 0
                    || !Double.isFinite(erodibilityMultiplier) || erodibilityMultiplier < 0)
                throw new IllegalArgumentException("Invalid post-runoff material");
        }
        S2BedrockRunoffHistory.Frozen runoffSource() {
            return new S2BedrockRunoffHistory.Frozen(terrain, rockFloorY, erodibilityMultiplier);
        }
    }
    @FunctionalInterface public interface Source { Frozen sample(int gridX, int gridZ); }
    public record Node(S2DistributedRunoff.Node runoff, S2DrySlabHistory.Node slab,
                       double finalCoverMetres, double incomingTalusSolid, double outgoingTalusSolid) {
        public double bedrockY() { return slab.bedrockY(); }
        public double cutMetres() { return runoff.cutMetres() + slab.ledger().outgoingRockSolid() / 16; }
    }
    public record Patch(int minGridX, int minGridZ, int width, int depth, List<Node> nodes) {
        public Patch { nodes = List.copyOf(nodes); }
        public Node node(int x, int z) {
            long dx = (long)x - minGridX, dz = (long)z - minGridZ;
            if (dx < 0 || dz < 0 || dx >= width || dz >= depth)
                throw new IllegalArgumentException("Outside post-runoff slab patch");
            return nodes.get((int)dz * width + (int)dx);
        }
    }
    private record Key(int x, int z) {}
    private record Surface(double[] cut, double[] cover) {
        Surface(Patch patch) {
            this(patch.nodes().stream().mapToDouble(Node::cutMetres).toArray(),
                    patch.nodes().stream().mapToDouble(Node::finalCoverMetres).toArray());
        }
    }
    private final S2TalusRedistribution source;
    private final S2InheritedRelief inherited;
    private final S2InheritedRockMass materials;
    private final S2BoundedPatchCache<Key, Surface> patches = new S2BoundedPatchCache<>(256);

    public S2PostRunoffSlabHistory(S2TalusRedistribution source, S2InheritedRelief inherited,
                                   S2InheritedRockMass materials) {
        this.source = Objects.requireNonNull(source);
        this.inherited = Objects.requireNonNull(inherited);
        this.materials = Objects.requireNonNull(materials);
    }
    public S2RockfallHistory.Column sample(int x, int z) {
        return sample(x, z, () -> Thread.currentThread().isInterrupted());
    }
    public S2RockfallHistory.Column sample(int x, int z, BooleanSupplier cancelled) {
        poll(cancelled);
        return column(x, z, source.sample(x, z, cancelled), cancelled);
    }
    public S2RockfallHistory.Column sampleSupport(int x, int z, BooleanSupplier cancelled) {
        poll(cancelled);
        return column(x, z, source.sampleSupport(x, z, cancelled), cancelled);
    }
    private S2RockfallHistory.Column column(int x, int z, S2RockfallHistory.Column base,
                                           BooleanSupplier cancelled) {
        int gx = Math.floorDiv(x, 4), gz = Math.floorDiv(z, 4);
        var key = new Key(Math.floorDiv(gx, 16), Math.floorDiv(gz, 16));
        var patch = patches.get(key, cancelled, () -> new Surface(evolve((ix, iz) -> {
            int wx = Math.multiplyExact(ix, 4), wz = Math.multiplyExact(iz, 4);
            var material = materials.sampleSupport(wx, wz);
            return new Frozen(source.sampleSupport(wx, wz, cancelled),
                    inherited.supportElevation(wx, wz) - material.verticalThicknessMetres(),
                    material.cohesionPa(),
                    S2MaterialAwareRunoffHistory.erodibilityMultiplier(material.cohesionPa()));
        }, key.x() * 16, key.z() * 16, 17, 17, cancelled)));
        int lx = Math.floorMod(gx, 16), lz = Math.floorMod(gz, 16);
        double tx = Math.floorMod(x, 4) / 4., tz = Math.floorMod(z, 4) / 4., cut = 0, cover = 0;
        for (int dz = 0; dz < 2; dz++) for (int dx = 0; dx < 2; dx++) {
            double weight = (dx == 0 ? 1 - tx : tx) * (dz == 0 ? 1 - tz : tz);
            int i = (lz + dz) * 17 + lx + dx;
            cut += weight * patch.cut()[i];
            cover += weight * patch.cover()[i];
        }
        poll(cancelled);
        return new S2RockfallHistory.Column(base.bedrockY() - cut, cover);
    }

    public static Patch evolve(Source source, int gx, int gz, int width, int depth,
                               BooleanSupplier cancelled) {
        Objects.requireNonNull(source);
        poll(cancelled);
        if (width < 1 || depth < 1 || width > 17 || depth > 17
                || gx <= Integer.MIN_VALUE + 256 || gz <= Integer.MIN_VALUE + 256
                || gx >= Integer.MAX_VALUE - 256 || gz >= Integer.MAX_VALUE - 256)
            throw new IllegalArgumentException("Unsupported post-runoff slab extent");
        // One talus ring + four slab rings. Retain only this small metadata window;
        // all runoff/closure sampling is still done once by the same routing solve.
        int rx = gx - 5, rz = gz - 5, rw = width + 10, rd = depth + 10;
        var metadata = new Frozen[rw * rd];
        var runoff = S2DistributedRunoff.evolveForSlopeFeedback((x, z) -> {
            var frozen = Objects.requireNonNull(source.sample(x, z));
            long dx = (long)x - rx, dz = (long)z - rz;
            if (dx >= 0 && dz >= 0 && dx < rw && dz < rd)
                metadata[(int)dz * rw + (int)dx] = frozen;
            return frozen.runoffSource();
        }, rx, rz, rw, rd, cancelled);
        var slab = S2DrySlabHistory.evolveAtYear((x, z) -> {
            var n = runoff.node(x, z);
            var original = Objects.requireNonNull(metadata[(z - rz) * rw + x - rx]);
            return new S2DrySlabHistory.Frozen(
                    new S2RockfallHistory.Column(n.bedrockY(), n.finalCoverMetres()),
                    original.rockFloorY(), original.cohesionPa());
        }, gx - 1, gz - 1, width + 2, depth + 2, S2BedrockRunoffHistory.END_YEAR, cancelled);
        var talus = S2TalusRedistribution.evolve((x, z) -> {
            var n = slab.node(x, z);
            return new S2RockfallHistory.Column(n.bedrockY(), n.coverMetres());
        }, gx, gz, width, depth, 1, cancelled);
        var nodes = new ArrayList<Node>(width * depth);
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            poll(cancelled);
            var t = talus.node(gx + x, gz + z);
            nodes.add(new Node(runoff.node(gx + x, gz + z), slab.node(gx + x, gz + z),
                    t.coverMetres(), t.incomingSolidCubicMetres(), t.outgoingSolidCubicMetres()));
        }
        poll(cancelled);
        return new Patch(gx, gz, width, depth, nodes);
    }
    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new CancellationException("Post-runoff slab feedback cancelled");
    }
}
