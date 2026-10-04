package com.geolab.worldgen.natural;

import com.geolab.worldgen.extension.ExtensionTypes;
import com.geolab.worldgen.extension.ExtensionTypes.Cell;
import com.geolab.worldgen.extension.ExtensionTypes.Support;
import com.geolab.worldgen.metre.MetreCatchmentCompiler;
import com.geolab.worldgen.metre.MetreCatchmentDiscovery;
import com.geolab.worldgen.metre.MetreValleyNetwork;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Exact finite support, not a continuous watershed or a water-budget authority. */
public final class ProcessSupport {
    public enum ClosureStatus { DISCRETE_EXACT, CONTINUOUS_UNKNOWN, COMPACT_ANALYTIC }

    public record WorkShard(String id, Set<Cell> cells, long workUnits) {
        public WorkShard {
            text(id);
            if (cells == null || cells.isEmpty() || workUnits < 1)
                throw new IllegalArgumentException("Invalid process work shard");
            cells = Set.copyOf(cells);
        }
    }

    /** Canonical directed D8 crossing. It grants no permission to alter the receiver. */
    public record Port(String id, Cell inside, Cell outside, String hostFingerprint, String networkFingerprint) {
        public Port {
            text(id); text(hostFingerprint); text(networkFingerprint);
            Objects.requireNonNull(inside); Objects.requireNonNull(outside);
            long dx = (long) outside.x() - inside.x(), dz = (long) outside.z() - inside.z();
            if (Math.abs(dx) > 1 || Math.abs(dz) > 1 || dx == 0 && dz == 0)
                throw new IllegalArgumentException("Port is not a native D8 crossing");
        }
    }

    private final String ownerId, basinId, algorithmVersion, hostFingerprint, closureFingerprint;
    private final int stage;
    private final Set<Cell> physicalInfluenceMask, hydrologicMask;
    private final Support queryDomain, observationWindow;
    private final List<WorkShard> workShards;
    private final List<Port> ports;
    private final ClosureStatus closureStatus;
    private final long workUnits, checkedBoundaryColumns;
    private final StagedMetrePatch.Bounds bounds;
    private final MetreCatchmentCompiler.MaskedCompiled masked;

    private ProcessSupport(String ownerId, String basinId, String algorithmVersion, String hostFingerprint,
            int stage, Set<Cell> physical, Set<Cell> hydro, Support queryDomain, Support observationWindow,
            List<WorkShard> shards, long workUnits, long checkedBoundaryColumns, List<Port> ports,
            MetreCatchmentCompiler.MaskedCompiled masked) {
        this.ownerId = text(ownerId); this.basinId = text(basinId);
        this.algorithmVersion = text(algorithmVersion); this.hostFingerprint = text(hostFingerprint);
        if (stage < 0 || workUnits < 1 || checkedBoundaryColumns < 0 || physical == null || physical.isEmpty())
            throw new IllegalArgumentException("Invalid process witness counters or empty physical support");
        this.stage = stage;
        this.physicalInfluenceMask = Set.copyOf(physical); this.hydrologicMask = Set.copyOf(hydro);
        this.queryDomain = Objects.requireNonNull(queryDomain); this.observationWindow = Objects.requireNonNull(observationWindow);
        this.workShards = List.copyOf(shards); this.ports = List.copyOf(ports);
        this.workUnits = workUnits; this.checkedBoundaryColumns = checkedBoundaryColumns; this.masked = masked;
        this.bounds = boundingBox(physicalInfluenceMask);
        // An arbitrary membership mask has no independently discovered drainage closure.
        this.closureStatus = masked == null ? ClosureStatus.CONTINUOUS_UNKNOWN : ClosureStatus.DISCRETE_EXACT;
        if (!contains(queryDomain, observationWindow)
                || physicalInfluenceMask.stream().anyMatch(c -> !queryDomain.contains(c))
                || hydrologicMask.stream().anyMatch(c -> !queryDomain.contains(c)))
            throw new IllegalArgumentException("Observation or mask outside query domain");
        Set<Cell> covered = new HashSet<>(); Set<String> shardIds = new HashSet<>(); long shardWork = 0;
        for (WorkShard shard : workShards) {
            if (!shardIds.add(shard.id())) throw new IllegalArgumentException("Duplicate work shard identity");
            for (Cell cell : shard.cells()) if (!covered.add(cell))
                throw new IllegalArgumentException("Overlapping work shards");
            shardWork = Math.addExact(shardWork, shard.workUnits());
        }
        if (!covered.equals(physicalInfluenceMask)) throw new IllegalArgumentException("Work shards must exactly cover physical mask");
        if (shardWork > workUnits) throw new IllegalArgumentException("Work shards exceed frozen work budget");
        Set<String> portIds = new HashSet<>();
        for (Port port : this.ports) {
            if (!portIds.add(port.id()) || !physicalInfluenceMask.contains(port.inside())
                    || physicalInfluenceMask.contains(port.outside()) || !queryDomain.contains(port.outside())
                    || !hostFingerprint.equals(port.hostFingerprint())
                    || masked == null || !masked.network().fingerprint().equals(port.networkFingerprint()))
                throw new IllegalArgumentException("Port identity/support differs from process witness");
        }
        closureFingerprint = NaturalDigests.digest("native-process-support-v1", ownerId, basinId, algorithmVersion,
                hostFingerprint, Integer.toString(stage), physicalInfluenceMask.stream().sorted().toList().toString(),
                hydrologicMask.stream().sorted().toList().toString(), queryDomain.toString(), observationWindow.toString(),
                this.ports.stream().sorted(java.util.Comparator.comparing(Port::id)).toList().toString(),
                Long.toString(workUnits), Long.toString(checkedBoundaryColumns), closureStatus.name(),
                masked == null ? "no-executor" : masked.evidence().discoveryFingerprint(),
                masked == null ? "no-network" : masked.network().fingerprint());
    }

    /** Scope metadata only. It cannot manufacture closure or an executable network. */
    public static ProcessSupport exactDiscrete(String ownerId, String algorithmVersion, int stage,
            Set<Cell> physical, Set<Cell> hydro, Support queryDomain, Support observationWindow,
            List<WorkShard> shards, long workUnits) {
        return exactDiscrete(ownerId, ownerId, algorithmVersion, "unbound-host", stage, physical, hydro,
                queryDomain, observationWindow, shards, workUnits);
    }

    public static ProcessSupport exactDiscrete(String ownerId, String basinId, String algorithmVersion,
            String hostFingerprint, int stage, Set<Cell> physical, Set<Cell> hydro, Support queryDomain,
            Support observationWindow, List<WorkShard> shards, long workUnits) {
        return new ProcessSupport(ownerId, basinId, algorithmVersion, hostFingerprint, stage, physical, hydro,
                queryDomain, observationWindow, shards, workUnits, 0, List.of(), null);
    }

    /** Bind frozen exact-mask execution to the common host, including the sampled search halo. */
    public static ProcessSupport fromMasked(MetreCatchmentCompiler.MaskedCompiled compiled, NaturalTerrainField host,
            String ownerId, String algorithmVersion, int stage, Support queryDomain, Support observationWindow,
            List<WorkShard> shards, long workUnits) {
        return fromMasked(compiled, host, ownerId, compiled.parent().id(), algorithmVersion, stage,
                queryDomain, observationWindow, shards, workUnits);
    }

    public static ProcessSupport fromMasked(MetreCatchmentCompiler.MaskedCompiled compiled, NaturalTerrainField host,
            String ownerId, String basinId, String algorithmVersion, int stage, Support queryDomain,
            Support observationWindow, List<WorkShard> shards, long workUnits) {
        Objects.requireNonNull(compiled); Objects.requireNonNull(host); Objects.requireNonNull(queryDomain);
        var discovered = compiled.parent().catchment(); var search = discovered.search();
        var sampledDomain = new Support(search.minX() - 1, search.minZ() - 1,
                Math.addExact(search.minX(), search.width()), Math.addExact(search.minZ(), search.depth()),
                queryDomain.scale());
        if (!contains(queryDomain, sampledDomain)) throw new IllegalArgumentException("Missing frozen discovery halo");
        long validationWork = Math.addExact(sampledDomain.cells(),
                Math.addExact(discovered.evidence().contributingCells(), compiled.boundary().size()));
        if (validationWork > workUnits)
            throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: frozen process validation budget exhausted");
        // Closure uses every observed routing sample, not just members of the selected basin.
        for (long z = sampledDomain.minZ(); z <= sampledDomain.maxZ(); z++)
            for (long x = sampledDomain.minX(); x <= sampledDomain.maxX(); x++) {
                double expected = discovered.observation((int) x, (int) z).sample().hostY();
                if (Double.compare(expected, host.height(x, z)) != 0)
                    throw new IllegalArgumentException("Discovery/halo was observed on another common host");
            }
        Set<Cell> physical = new HashSet<>();
        for (var p : discovered.cells()) {
            if (Double.compare(discovered.sample(p.x(), p.z()).hostY(), compiled.hostHeight(p.x(), p.z())) != 0)
                throw new IllegalArgumentException("Compiled frozen host differs from discovery");
            physical.add(new Cell(p.x(), p.z()));
        }
        var connection = compiled.outletConnection(); var outlet = discovered.outlet();
        if (!connection.outlet().equals(outlet.cell()) || !connection.downstream().equals(outlet.downstream())
                || Double.compare(connection.outletHostY(), outlet.hostY()) != 0
                || Double.compare(connection.downstreamHostY(), outlet.downstreamHostY()) != 0
                || Double.compare(connection.unchangedDownstreamBedY(), outlet.downstreamHostY()) != 0
                || !(connection.outletBedY() > connection.unchangedDownstreamBedY())
                || compiled.boundary().size() != discovered.boundary().size())
            throw new IllegalArgumentException("Frozen native boundary/outlet contract changed");
        for (int i = 0; i < compiled.boundary().size(); i++) {
            var boundary = compiled.boundary().get(i); var edge = discovered.boundary().get(i);
            if (!edge.equals(boundary.edge())
                    || !boundary.inside().equals(discovered.observation(edge.inside().x(), edge.inside().z()))
                    || !boundary.outside().equals(discovered.observation(edge.outside().x(), edge.outside().z())))
                throw new IllegalArgumentException("Frozen boundary observations differ from discovery");
        }
        Cell inside = cell(outlet.cell()), outside = cell(outlet.downstream());
        String portId = "geolab:native-port/" + NaturalDigests.digest(host.fingerprint(), inside.toString(), outside.toString());
        Port port = new Port(portId, inside, outside, host.fingerprint(), compiled.network().fingerprint());
        return new ProcessSupport(ownerId, basinId, algorithmVersion, host.fingerprint(), stage, physical, Set.of(),
                queryDomain, observationWindow, shards, workUnits, compiled.boundary().size(), List.of(port), compiled);
    }

    /** A C2 host does not by itself prove drainage closure. */
    public static ProcessSupport freeze(NaturalTerrainField field) { Objects.requireNonNull(field); throw unavailable(); }
    public String basinId() { return basinId; }
    public String ownerId() { return ownerId; }
    public String algorithmVersion() { return algorithmVersion; }
    public int stage() { return stage; }
    public StagedMetrePatch.Bounds bounds() { return bounds; }
    public MetreValleyNetwork network() { if (masked == null) throw unavailable(); return masked.network(); }
    public String hostFingerprint() { return hostFingerprint; }
    public String closureFingerprint() { return closureFingerprint; }
    public long checkedBoundaryColumns() { return checkedBoundaryColumns; }
    public long workUnits() { return workUnits; }
    public List<Port> ports() { return ports; }
    public boolean authorizesWaterBudget() { return false; }

    public double height(NaturalTerrainField field, double x, double z) {
        Objects.requireNonNull(field);
        if (masked == null) throw unavailable();
        if (!hostFingerprint.equals(field.fingerprint())) throw new IllegalArgumentException("Common host identity changed");
        if (x == Math.rint(x) && z == Math.rint(z) && x >= Integer.MIN_VALUE && x <= Integer.MAX_VALUE
                && z >= Integer.MIN_VALUE && z <= Integer.MAX_VALUE && containsPhysical((int) x, (int) z))
            return masked.column((int) x, (int) z).surfaceY();
        // Exact native support grants no interpolated excavation outside its cells.
        return field.height(x, z);
    }

    public boolean intersects(StagedMetrePatch.Bounds region) {
        Objects.requireNonNull(region);
        long maxX = (long) region.minX() + region.width(), maxZ = (long) region.minZ() + region.depth();
        for (Cell cell : physicalInfluenceMask)
            if (cell.x() >= region.minX() && cell.x() < maxX && cell.z() >= region.minZ() && cell.z() < maxZ)
                return true;
        return false;
    }
    public Set<Cell> physicalInfluenceMask() { return physicalInfluenceMask; }
    public Set<Cell> hydrologicMask() { return hydrologicMask; }
    public Support queryDomain() { return queryDomain; }
    public Support observationWindow() { return observationWindow; }
    public List<WorkShard> workShards() { return workShards; }
    public ClosureStatus closureStatus() { return closureStatus; }
    public boolean containsPhysical(int x, int z) { return physicalInfluenceMask.contains(new Cell(x, z)); }
    public boolean containsHydrology(int x, int z) { return hydrologicMask.contains(new Cell(x, z)); }
    private static Cell cell(MetreCatchmentDiscovery.Point point) { return new Cell(point.x(), point.z()); }
    private static boolean contains(Support outer, Support inner) {
        return outer.minX() <= inner.minX() && outer.minZ() <= inner.minZ()
                && outer.maxX() >= inner.maxX() && outer.maxZ() >= inner.maxZ();
    }
    private static String text(String value) { return ExtensionTypes.text(value, "process witness identity"); }
    private static StagedMetrePatch.Bounds boundingBox(Set<Cell> cells) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Cell cell : cells) {
            minX = Math.min(minX, cell.x()); minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x()); maxZ = Math.max(maxZ, cell.z());
        }
        return new StagedMetrePatch.Bounds(minX, minZ, Math.toIntExact((long) maxX - minX + 1),
                Math.toIntExact((long) maxZ - minZ + 1));
    }
    private static IllegalStateException unavailable() {
        return new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: no certified executable native-process witness");
    }
}
