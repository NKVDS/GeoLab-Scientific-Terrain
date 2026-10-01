package com.geolab.worldgen.metre;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Builds a native-metre drainage skeleton from a frozen parent catchment,
 * not from a rotated list of prescribed valley waypoints. The caller must
 * supply the catchment/divide contract and its one shared outlet for the
 * original rectangular Parent path. The explicit MaskedParent path consumes
 * an independently discovered one-metre upstream mask and its real port,
 * preserving its actual D8 topology instead of flooding excluded cells. This
 * is not a global watershed finder and does not declare arbitrary square tiles
 * to be complete catchments. Rectangular flood potentials decide connectivity only. The
 * bed is independently graded below the unmodified host, never filled to a
 * routing potential or clipped to pass an elevation limit.
 *
 * Original rectangular coarse routing and bilinear interpolation remain
 * declared model proxies. Masked compilation permits exact integer native
 * columns only, retains each channel cell as a node and freezes the true
 * short connection to unchanged external host, with no added outside area.
 * This compiler does not prove player traversal, glacier physics, 3:2,
 * downstream hydrology, or completion of any of the 79 scope groups.
 */
public final class MetreCatchmentCompiler {
    public static final String VERSION = "metre-catchment-v1";
    private MetreCatchmentCompiler() {}

    /** Coordinates locate cell centres; area credits cover distinct cells. */
    public record Grid(int minX, int minZ, int width, int depth, int stepMetres) {
        public Grid {
            if (width < 3 || depth < 3 || stepMetres < 1
                    || (long) width * depth > 262_144
                    || (long) minX + (long) (width - 1) * stepMetres > Integer.MAX_VALUE
                    || (long) minZ + (long) (depth - 1) * stepMetres > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid native catchment grid");
        }
        int count() { return width * depth; }
        int x(int i) { return Math.toIntExact((long) minX + (long) (i % width) * stepMetres); }
        int z(int i) { return Math.toIntExact((long) minZ + (long) (i / width) * stepMetres); }
        boolean boundary(int i) { return i % width == 0 || i % width == width - 1 || i / width == 0 || i / width == depth - 1; }
    }

    public record Parent(String id, String conditionsFingerprint, Grid grid,
                         int outletIndex, String outletId, double outletBedY,
                         MetreValleyNetwork.Settings valleySettings) {
        public Parent {
            text(id); text(conditionsFingerprint); text(outletId);
            java.util.Objects.requireNonNull(grid); java.util.Objects.requireNonNull(valleySettings);
            if (outletIndex < 0 || outletIndex >= grid.count() || !grid.boundary(outletIndex)
                    || !Double.isFinite(outletBedY) || outletBedY < valleySettings.hostMinY()
                    || outletBedY > valleySettings.hostMaxY())
                throw new IllegalArgumentException("Invalid shared boundary outlet");
        }
    }

    public record Conditions(double rockResistance, double historicalIceWork, double lateralContrast) {
        public Conditions {
            if (!Double.isFinite(rockResistance) || rockResistance < 0 || rockResistance > 1
                    || !Double.isFinite(historicalIceWork) || historicalIceWork < 0 || historicalIceWork > 1
                    || !Double.isFinite(lateralContrast) || Math.abs(lateralContrast) > .4)
                throw new IllegalArgumentException("Invalid catchment conditions");
        }
    }
    @FunctionalInterface public interface Environment { Conditions at(double x, double z); }
    public record Settings(double channelAreaSquareMetres, double minimumBedGradient,
                           double incisionMetres, int maximumSamples, int maximumQueuePops) {
        public Settings {
            if (!Double.isFinite(channelAreaSquareMetres) || channelAreaSquareMetres <= 0
                    || !Double.isFinite(minimumBedGradient) || minimumBedGradient <= 0
                    || !Double.isFinite(incisionMetres) || incisionMetres < 0
                    || maximumSamples < 1 || maximumQueuePops < 1)
                throw new IllegalArgumentException("Invalid fixed catchment work budget");
        }
    }
    public enum Failure { SEARCH_EXHAUSTED_UNKNOWN, INVALID_PARENT, NO_CHANNEL_FOR_POOL, UNREALIZABLE_GRADE }
    public static final class CompilationFailure extends IllegalStateException {
        private final Failure reason;
        CompilationFailure(Failure reason, String detail) { super(reason + ": " + detail); this.reason = reason; }
        public Failure reason() { return reason; }
    }
    public record Evidence(String fingerprint, int sampledCells, int channelCells, int headwaters,
                           int junctions, int reaches, double contributingAreaSquareMetres,
                           int routingStepMetres, String scope) {}

    /** Frozen host and graph are reused by staging; no calls to mutable input callbacks. */
    public static final class Compiled {
        private final Parent parent;
        private final double[] host;
        private final MetreValleyNetwork network;
        private final Evidence evidence;
        private MetreRegionalEnvironment common;
        private Compiled(Parent parent, double[] host, MetreValleyNetwork network, Evidence evidence) {
            this.parent = parent; this.host = host; this.network = network; this.evidence = evidence;
        }
        public Parent parent() { return parent; }
        public MetreValleyNetwork network() { return network; }
        public Evidence evidence() { return evidence; }
        /** Reuse frozen discovery/host; final staging fingerprint includes the new profiles. */
        public Compiled withGrades(Map<String, MetreValleyGrade> profiles) {
            requireGradeParent(profiles, evidence.fingerprint());
            return inherit(new Compiled(parent, host, network.withGrades(profiles), evidence));
        }
        public Compiled withSections(Map<String, MetreValleySection> profiles) {
            requireSectionParent(profiles, evidence.fingerprint());
            return inherit(new Compiled(parent, host, network.withSections(profiles), evidence));
        }
        public Compiled withMorphology(Map<String, MetreValleyGrade> grades, Map<String, MetreValleySection> sections) {
            requireGradeParent(grades, evidence.fingerprint()); requireSectionParent(sections, evidence.fingerprint());
            return inherit(new Compiled(parent, host, network.withMorphology(grades, sections), evidence));
        }
        private Compiled inherit(Compiled next) { next.common=common; return next; }
        public java.util.Optional<MetreRegionalEnvironment> commonEnvironment() { return java.util.Optional.ofNullable(common); }
        public double hostHeight(double x, double z) {
            Grid g = parent.grid;
            double u = (x - g.minX) / g.stepMetres, v = (z - g.minZ) / g.stepMetres;
            if (!Double.isFinite(u) || !Double.isFinite(v) || u < 0 || v < 0 || u > g.width - 1 || v > g.depth - 1)
                throw new IllegalArgumentException("Outside frozen parent support; no legacy fallback");
            int ix = Math.min((int) Math.floor(u), g.width - 2), iz = Math.min((int) Math.floor(v), g.depth - 2);
            double tx = u - ix, tz = v - iz;
            double a = host[iz * g.width + ix] * (1 - tx) + host[iz * g.width + ix + 1] * tx;
            double b = host[(iz + 1) * g.width + ix] * (1 - tx) + host[(iz + 1) * g.width + ix + 1] * tx;
            return a * (1 - tz) + b * tz;
        }
        public MetreValleyNetwork.Column column(double x, double z) {
            return network.column(x, z, this::hostHeight, evidence.fingerprint);
        }
        public StagedMetrePatch stage(StagedMetrePatch.Bounds bounds, int maximumColumns) {
            var dry=StagedMetrePatch.sample(network, this::hostHeight, evidence.fingerprint, bounds, maximumColumns);
            return common==null?dry:common.adopt(dry,MetreGenerationEvents.append(common.lineage(),MetreGenerationEvents.Stage.CATCHMENT,evidence.fingerprint()),MetreGenerationEvents.Stage.VALLEY,dry.witness().patchFingerprint(),true);
        }
    }
    private record Pending(int index, double potential) {}

    /** Explicit discovered irregular support; no rectangular area contract. */
    public record MaskedParent(String id, String conditionsFingerprint,
                               MetreCatchmentDiscovery.Discovered catchment, String outletId,
                               MetreValleyNetwork.Settings valleySettings) {
        public MaskedParent {
            text(id); text(conditionsFingerprint); text(outletId);
            java.util.Objects.requireNonNull(catchment); java.util.Objects.requireNonNull(valleySettings);
        }
    }
    public record FrozenBoundary(MetreCatchmentDiscovery.BoundaryEdge edge,
                                 MetreCatchmentDiscovery.RoutingObservation inside,
                                 MetreCatchmentDiscovery.RoutingObservation outside) {}
    /**
     * Real sampled short cross-port, NOT a fabricated far-away outlet. Outside
     * host stays unchanged and receives NO added catchment area credit. The
     * valley graph terminates at the actual mask outlet; this frozen connection
     * proves its grade to the existing downstream host. It is not permission to
     * excavate, approve water, or claim the remainder of an external watershed.
     */
    public record OutletConnection(MetreCatchmentDiscovery.Point outlet,
                                   MetreCatchmentDiscovery.Point downstream,
                                   double outletHostY, double downstreamHostY,
                                   double outletBedY, double unchangedDownstreamBedY,
                                   double lengthMetres, MetreCatchmentDiscovery.DiscoveryKind discoveryKind) {}
    public record MaskedEvidence(Evidence drainage, String discoveryFingerprint, int frozenBoundaryCrossings,
                                 OutletConnection outletConnection, String authority) {
        public boolean authorizesWaterBudget() { return false; }
    }
    /** Exact integer columns in the mask only; there is no bilinear rectangle fallback. */
    public static final class MaskedCompiled {
        private final MaskedParent parent;
        private final Map<MetreCatchmentDiscovery.Point, Double> host;
        private final MetreValleyNetwork network;
        private final List<FrozenBoundary> boundary;
        private final MaskedEvidence evidence;
        private MetreRegionalEnvironment common;
        private MetreGenerationEvents.Lineage regionalContext;
        private MaskedCompiled(MaskedParent parent, Map<MetreCatchmentDiscovery.Point, Double> host,
                               MetreValleyNetwork network, List<FrozenBoundary> boundary, MaskedEvidence evidence) {
            this.parent = parent; this.host = Map.copyOf(host); this.network = network;
            this.boundary = List.copyOf(boundary); this.evidence = evidence;
        }
        public MaskedParent parent() { return parent; }
        public MetreValleyNetwork network() { return network; }
        public MaskedEvidence evidence() { return evidence; }
        /** No new rectangle, local-area credit or invented recharge when adding a native grade. */
        public MaskedCompiled withGrades(Map<String, MetreValleyGrade> profiles) {
            requireGradeParent(profiles, evidence.drainage().fingerprint());
            return inherit(new MaskedCompiled(parent, host, network.withGrades(profiles), boundary, evidence));
        }
        public MaskedCompiled withSections(Map<String, MetreValleySection> profiles) {
            requireSectionParent(profiles, evidence.drainage().fingerprint());
            return inherit(new MaskedCompiled(parent, host, network.withSections(profiles), boundary, evidence));
        }
        public MaskedCompiled withMorphology(Map<String, MetreValleyGrade> grades, Map<String, MetreValleySection> sections) {
            String fingerprint = evidence.drainage().fingerprint();
            requireGradeParent(grades, fingerprint); requireSectionParent(sections, fingerprint);
            return inherit(new MaskedCompiled(parent, host, network.withMorphology(grades, sections), boundary, evidence));
        }
        private MaskedCompiled inherit(MaskedCompiled next) { next.common=common; next.regionalContext=regionalContext; return next; }
        MaskedCompiled withRegionalContext(MetreGenerationEvents.Lineage context) {
            if(common==null||!common.fingerprint().equals(context.environment().fingerprint())
                    ||context.current().stage()!=MetreGenerationEvents.Stage.REGIONAL_DRAINAGE
                    ||!context.current().artifactFingerprint().equals(evidence.discoveryFingerprint()))
                throw new IllegalArgumentException("Regional context must describe this exact common discovery");
            regionalContext=context; return this;
        }
        public java.util.Optional<MetreRegionalEnvironment> commonEnvironment() { return java.util.Optional.ofNullable(common); }
        public List<FrozenBoundary> boundary() { return boundary; }
        public OutletConnection outletConnection() { return evidence.outletConnection; }
        public double hostHeight(double x, double z) {
            if (!Double.isFinite(x) || !Double.isFinite(z) || x != Math.rint(x) || z != Math.rint(z)
                    || x < Integer.MIN_VALUE || x > Integer.MAX_VALUE || z < Integer.MIN_VALUE || z > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Exact mask source requires integer native metre columns");
            Double y = host.get(new MetreCatchmentDiscovery.Point((int)x,(int)z));
            if (y == null) throw new IllegalArgumentException("Outside actual upstream mask; no rectangle fallback");
            return y;
        }
        public MetreValleyNetwork.Column column(int x, int z) {
            return network.column(x,z,this::hostHeight,evidence.drainage.fingerprint);
        }
        /** A patch may be rectangular only when EVERY actual column is in the mask. */
        public StagedMetrePatch stage(StagedMetrePatch.Bounds bounds, int maximumColumns) {
            if ((long)bounds.width()*bounds.depth() > maximumColumns || maximumColumns < 1)
                throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN,"exact mask staging budget exhausted");
            for (int z = 0; z < bounds.depth(); z++) for (int x = 0; x < bounds.width(); x++)
                hostHeight(bounds.minX()+x,bounds.minZ()+z);
            var dry=StagedMetrePatch.sample(network,this::hostHeight,evidence.drainage.fingerprint,bounds,maximumColumns);
            return common==null?dry:common.adopt(dry,MetreGenerationEvents.append(regionalContext==null?common.lineage():regionalContext,MetreGenerationEvents.Stage.CATCHMENT,evidence.toString()),MetreGenerationEvents.Stage.VALLEY,dry.witness().patchFingerprint(),true);
        }
    }

    /**
     * Preserve the discovered D8 tree and charge each actual mask square metre
     * once. No priority flood across excluded holes, no rectangular area fill.
     * Channel nodes retain every native cell, so sampled bed constraints are
     * not replaced by long endpoint-linear grade proxies. External boundary
     * neighbours may follow many different paths; only this mask's real outlet
     * is credited to its one drainage terminal. Dry topographic input is valid.
     */
    /** Common V4 entry; old callback overloads remain explicit isolated prototypes. */
    public static Compiled compile(Parent parent,MetreRegionalEnvironment common,Settings settings) {
        java.util.Objects.requireNonNull(common);
        if(!parent.conditionsFingerprint().equals(common.fingerprint())||parent.grid().stepMetres()!=1)
            throw new IllegalArgumentException("Common catchment needs its exact environment identity and one-metre grid");
        var g=parent.grid();common.requireSupport(new StagedMetrePatch.Bounds(g.minX(),g.minZ(),g.width(),g.depth()));
        var result=compile(parent,common::height,common::conditions,settings);result.common=common;return result;
    }
    public static MaskedCompiled compile(MaskedParent parent,MetreRegionalEnvironment common,Settings settings) {
        java.util.Objects.requireNonNull(common);
        if(!parent.conditionsFingerprint().equals(common.fingerprint()))throw new IllegalArgumentException("Foreign masked environment identity");
        for(var p:parent.catchment().cells())if(Double.compare(parent.catchment().sample(p.x(),p.z()).hostY(),common.height(p.x(),p.z()))!=0)
            throw new IllegalArgumentException("Mask discovered on another regional host");
        var result=compile(parent,common::conditions,settings);
        for(var boundary:result.boundary())for(var observation:List.of(boundary.inside(),boundary.outside()))
            if(Double.compare(observation.sample().hostY(),common.height(observation.cell().x(),observation.cell().z()))!=0)
                throw new IllegalArgumentException("External mask port differs from common regional host");
        result.common=common;return result;
    }

    public static MaskedCompiled compile(MaskedParent parent, Environment environment, Settings settings) {
        java.util.Objects.requireNonNull(parent); java.util.Objects.requireNonNull(environment);
        java.util.Objects.requireNonNull(settings);
        var discovered = parent.catchment; var cells = discovered.cells(); int n = cells.size();
        if (n > settings.maximumSamples || n > settings.maximumQueuePops)
            throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN,"actual mask cells exceed frozen compile budget");
        Map<MetreCatchmentDiscovery.Point,Integer> indices = new HashMap<>();
        Map<MetreCatchmentDiscovery.Point,Double> frozenHost = new HashMap<>();
        double[] host = new double[n], ceiling = new double[n], bed = new double[n], area = new double[n];
        Conditions[] conditions = new Conditions[n]; int[] downstream = new int[n], incoming = new int[n], order = new int[n];
        for (int i = 0; i < n; i++) {
            var p = cells.get(i); indices.put(p,i);
            host[i] = discovered.sample(p.x(),p.z()).hostY(); frozenHost.put(p,host[i]);
            if (host[i] < parent.valleySettings.hostMinY() || host[i] > parent.valleySettings.hostMaxY())
                throw fail(Failure.INVALID_PARENT,"mask host exceeds declared native envelope at " + p);
            conditions[i] = java.util.Objects.requireNonNull(environment.at(p.x(),p.z()));
        }
        int root = indices.get(discovered.outlet().cell());
        for (int i = 0; i < n; i++) {
            var p = cells.get(i); var d = discovered.downstream(p.x(),p.z()); Integer target = indices.get(d);
            if (i == root) {
                if (target != null || !d.equals(discovered.outlet().downstream()))
                    throw fail(Failure.INVALID_PARENT,"mask outlet does not cross actual support boundary");
                downstream[i] = -1;
            } else {
                if (target == null) throw fail(Failure.INVALID_PARENT,"non-outlet mask leak at " + p);
                downstream[i] = target; incoming[target]++;
            }
        }
        var ready = new PriorityQueue<Integer>();
        for (int i = 0; i < n; i++) if (incoming[i] == 0) ready.add(i);
        Arrays.fill(area,1); System.arraycopy(host,0,ceiling,0,n); int visited = 0;
        while (!ready.isEmpty()) {
            if (visited >= settings.maximumQueuePops)
                throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN,"mask topological grade budget exhausted");
            int i = ready.remove(); order[visited++] = i; int d = downstream[i];
            if (d < 0) continue;
            double rise = settings.minimumBedGradient * distance(cells.get(i),cells.get(d));
            area[d] += area[i]; ceiling[d] = Math.min(ceiling[d],ceiling[i]-rise);
            if (--incoming[d] == 0) ready.add(d);
        }
        if (visited != n || area[root] != n)
            throw fail(Failure.INVALID_PARENT,"mask tree cyclic, disconnected or area duplicated");
        Conditions cRoot = conditions[root];
        bed[root] = Math.min(ceiling[root],host[root]-settings.incisionMetres*cRoot.historicalIceWork/(.5+cRoot.rockResistance));
        var outside = discovered.observation(discovered.outlet().downstream().x(),discovered.outlet().downstream().z());
        double outsideHost = outside.sample().hostY(), outletLength = distance(cells.get(root),outside.cell());
        if (outsideHost < parent.valleySettings.hostMinY() || outsideHost > parent.valleySettings.hostMaxY()
                || bed[root] < outsideHost + settings.minimumBedGradient*outletLength
                || bed[root] < parent.valleySettings.hostMinY())
            throw fail(Failure.UNREALIZABLE_GRADE,"real short outlet cannot drain to unchanged sampled downstream host");
        for (int k = n-2; k >= 0; k--) {
            int i = order[k], d = downstream[i]; Conditions c = conditions[i];
            double rise = settings.minimumBedGradient*distance(cells.get(i),cells.get(d));
            double preferred = host[i]-settings.incisionMetres*c.historicalIceWork/(.5+c.rockResistance);
            bed[i] = Math.max(bed[d]+rise,Math.min(preferred,ceiling[i]));
            if (bed[i] > host[i]+1e-8 || bed[i] <= bed[d] || bed[i] < parent.valleySettings.hostMinY())
                throw fail(Failure.UNREALIZABLE_GRADE,"mask bed requires fill, envelope breach or nondescending edge");
        }
        return buildMasked(parent,settings,cells,downstream,area,bed,conditions,frozenHost,root,outsideHost,outletLength);
    }

    public static Compiled compile(Parent parent, MetreValleyNetwork.Host source,
                                   Environment environment, Settings settings) {
        java.util.Objects.requireNonNull(parent); java.util.Objects.requireNonNull(source);
        java.util.Objects.requireNonNull(environment); java.util.Objects.requireNonNull(settings);
        Grid g = parent.grid; int n = g.count();
        if (n > settings.maximumSamples)
            throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN, "parent samples exceed budget");
        double[] host = new double[n], potential = new double[n], ceiling = new double[n], bed = new double[n];
        Conditions[] conditions = new Conditions[n];
        for (int i = 0; i < n; i++) {
            host[i] = source.height(g.x(i), g.z(i));
            if (!Double.isFinite(host[i]) || host[i] < parent.valleySettings.hostMinY()
                    || host[i] > parent.valleySettings.hostMaxY())
                throw fail(Failure.INVALID_PARENT, "host outside declared envelope at " + i);
            conditions[i] = java.util.Objects.requireNonNull(environment.at(g.x(i), g.z(i)));
        }
        if (host[parent.outletIndex] < parent.outletBedY)
            throw fail(Failure.UNREALIZABLE_GRADE, "outlet would require adding rock");
        int[] downstream = new int[n], order = new int[n];
        Arrays.fill(downstream, -2); Arrays.fill(potential, Double.POSITIVE_INFINITY);
        var queue = new PriorityQueue<Pending>(Comparator.comparingDouble(Pending::potential).thenComparingInt(Pending::index));
        int root = parent.outletIndex; downstream[root] = -1; potential[root] = host[root];
        queue.add(new Pending(root, potential[root]));
        int visited = 0;
        while (!queue.isEmpty()) {
            if (visited == settings.maximumQueuePops)
                throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN, "routing budget exhausted");
            int i = queue.remove().index; order[visited++] = i;
            // Cardinal edges cannot cross without sharing a node. Unlike a
            // fixed valley polyline, flow topology follows the sampled host.
            int[] adjacent = { i % g.width > 0 ? i - 1 : -1, i % g.width < g.width - 1 ? i + 1 : -1,
                    i >= g.width ? i - g.width : -1, i < n - g.width ? i + g.width : -1 };
            for (int j : adjacent) if (j >= 0 && downstream[j] == -2) {
                downstream[j] = i; potential[j] = Math.max(host[j], potential[i]);
                queue.add(new Pending(j, potential[j]));
            }
        }
        if (visited != n) throw fail(Failure.INVALID_PARENT, "disconnected parent support");
        double areaPerCell = (double) g.stepMetres * g.stepMetres;
        double[] area = new double[n]; Arrays.fill(area, areaPerCell);
        System.arraycopy(host, 0, ceiling, 0, n);
        double rise = settings.minimumBedGradient * g.stepMetres;
        for (int k = n - 1; k > 0; k--) {
            int i = order[k], d = downstream[i]; area[d] += area[i];
            ceiling[d] = Math.min(ceiling[d], ceiling[i] - rise);
        }
        if (parent.outletBedY > ceiling[root])
            throw fail(Failure.UNREALIZABLE_GRADE, "shared outlet too high for the frozen parent and grade");
        bed[root] = parent.outletBedY;
        for (int k = 1; k < n; k++) {
            int i = order[k]; Conditions c = conditions[i];
            double preferred = host[i] - settings.incisionMetres * c.historicalIceWork / (.5 + c.rockResistance);
            bed[i] = Math.max(bed[downstream[i]] + rise, Math.min(preferred, ceiling[i]));
            if (bed[i] > host[i] + 1e-8 || bed[i] <= bed[downstream[i]])
                throw fail(Failure.UNREALIZABLE_GRADE, "bed cannot descend without filling at " + i);
        }
        boolean[] channel = new boolean[n], retained = new boolean[n]; int[] incoming = new int[n];
        int channelCount = 0, heads = 0, junctions = 0;
        for (int i = 0; i < n; i++) {
            channel[i] = i == root || area[i] >= settings.channelAreaSquareMetres;
            if (channel[i]) channelCount++;
        }
        for (int i = 0; i < n; i++) if (channel[i] && downstream[i] >= 0) incoming[downstream[i]]++;
        for (int i = 0; i < n; i++) if (channel[i]) {
            retained[i] = i == root || incoming[i] != 1;
            if (i != root && incoming[i] == 0) heads++;
            if (incoming[i] > 1) junctions++;
        }
        if (heads == 0) throw fail(Failure.NO_CHANNEL_FOR_POOL, "area threshold has no nonterminal channel");
        Map<Integer, Double> localArea = new HashMap<>();
        for (int i = 0; i < n; i++) if (retained[i]) localArea.put(i, area[i]);
        List<MetreValleyNetwork.Reach> reaches = new ArrayList<>();
        for (int i = 0; i < n; i++) if (retained[i] && i != root) {
            List<MetreValleyNetwork.Point> points = new ArrayList<>(); int j = i;
            points.add(point(g, j));
            do { j = downstream[j]; points.add(point(g, j)); } while (!retained[j]);
            localArea.put(j, localArea.get(j) - area[i]);
            reaches.add(new MetreValleyNetwork.Reach(parent.id + "/reach/" + i, nodeId(parent, i), nodeId(parent, j), points));
        }
        List<MetreValleyNetwork.Node> nodes = new ArrayList<>();
        for (int i = 0; i < n; i++) if (retained[i]) {
            Conditions c = conditions[i];
            nodes.add(new MetreValleyNetwork.Node(nodeId(parent, i), point(g, i), bed[i], localArea.get(i),
                    c.rockResistance, c.historicalIceWork, c.lateralContrast));
        }
        String fingerprint = fingerprint(parent, settings, host, conditions);
        MetreValleyNetwork network = new MetreValleyNetwork(nodes, reaches, parent.valleySettings, fingerprint);
        if (network.contributingAreas().get(parent.outletId) != n * areaPerCell)
            throw fail(Failure.INVALID_PARENT, "catchment area was lost or credited twice");
        return new Compiled(parent, host, network, new Evidence(fingerprint, n, channelCount, heads, junctions,
                reaches.size(), n * areaPerCell, g.stepMetres, "native_metre_frozen_parent_not_world_blocks"));
    }
    private static MaskedCompiled buildMasked(MaskedParent parent, Settings settings,
                                              List<MetreCatchmentDiscovery.Point> cells, int[] downstream,
                                              double[] area, double[] bed, Conditions[] conditions,
                                              Map<MetreCatchmentDiscovery.Point,Double> frozenHost,
                                              int root, double outsideHost, double outletLength) {
        int n = cells.size(); boolean[] channel = new boolean[n]; int[] incoming = new int[n];
        double[] local = new double[n]; int channelCount = 0, heads = 0, junctions = 0;
        for (int i = 0; i < n; i++) {
            channel[i] = i == root || area[i] >= settings.channelAreaSquareMetres;
            if (channel[i]) { channelCount++; local[i] = area[i]; }
        }
        for (int i = 0; i < n; i++) if (channel[i] && downstream[i] >= 0) {
            int d = downstream[i];
            if (!channel[d]) throw fail(Failure.INVALID_PARENT,"channel area is not monotone");
            incoming[d]++; local[d] -= area[i];
        }
        if (channelCount < 2) throw fail(Failure.NO_CHANNEL_FOR_POOL,"mask threshold produces no nonterminal channel");
        if (channelCount-1 > parent.valleySettings.maximumSegments())
            throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN,"exact native channel segments exceed valley budget; no coarsening fallback");
        var nodes = new ArrayList<MetreValleyNetwork.Node>(); var reaches = new ArrayList<MetreValleyNetwork.Reach>();
        for (int i = 0; i < n; i++) if (channel[i]) {
            if (i != root && incoming[i] == 0) heads++;
            if (incoming[i] > 1) junctions++;
            Conditions c = conditions[i]; var p = cells.get(i);
            nodes.add(new MetreValleyNetwork.Node(maskNodeId(parent,i,root),new MetreValleyNetwork.Point(p.x(),p.z()),
                    bed[i],local[i],c.rockResistance,c.historicalIceWork,c.lateralContrast));
            if (i != root) {
                int d = downstream[i]; var q = cells.get(d);
                reaches.add(new MetreValleyNetwork.Reach(parent.id+"/mask-reach/"+i,maskNodeId(parent,i,root),
                        maskNodeId(parent,d,root),List.of(new MetreValleyNetwork.Point(p.x(),p.z()),
                        new MetreValleyNetwork.Point(q.x(),q.z()))));
            }
        }
        String fingerprint = maskedFingerprint(parent,settings,conditions);
        final MetreValleyNetwork network;
        try { network = new MetreValleyNetwork(nodes,reaches,parent.valleySettings,fingerprint); }
        catch (IllegalArgumentException e) {
            throw fail(e.getMessage().contains("budget") ? Failure.SEARCH_EXHAUSTED_UNKNOWN : Failure.INVALID_PARENT,
                    "actual mask network rejected: " + e.getMessage());
        }
        if (network.contributingAreas().get(parent.outletId) != n)
            throw fail(Failure.INVALID_PARENT,"network expanded or lost actual mask square-metre area");
        var discovered = parent.catchment;
        var boundary = new ArrayList<FrozenBoundary>();
        for (var edge : discovered.boundary()) boundary.add(new FrozenBoundary(edge,
                discovered.observation(edge.inside().x(),edge.inside().z()),
                discovered.observation(edge.outside().x(),edge.outside().z())));
        var connection = new OutletConnection(discovered.outlet().cell(),discovered.outlet().downstream(),
                frozenHost.get(discovered.outlet().cell()),outsideHost,bed[root],outsideHost,outletLength,discovered.kind());
        var evidence = new Evidence(fingerprint,n,channelCount,heads,junctions,reaches.size(),n,1,
                "exact_sampled_one_metre_irregular_D8_mask_not_rectangle_not_world_blocks");
        return new MaskedCompiled(parent,frozenHost,network,boundary,
                new MaskedEvidence(evidence,discovered.evidence().fingerprint(),boundary.size(),connection,
                        "GEOMETRY_ONLY_NO_RECHARGE_OR_LAKE_APPROVAL_EXTERNAL_HOST_UNCHANGED"));
    }
    private static double distance(MetreCatchmentDiscovery.Point a, MetreCatchmentDiscovery.Point b) {
        return Math.hypot((double)a.x()-b.x(),(double)a.z()-b.z());
    }
    private static void requireSectionParent(Map<String, MetreValleySection> profiles, String fingerprint) {
        if (profiles == null || profiles.values().stream().anyMatch(p -> !p.parentEvidence().equals(fingerprint)))
            throw new IllegalArgumentException("Native sections must reference the same frozen catchment evidence");
    }
    private static void requireGradeParent(Map<String, MetreValleyGrade> profiles, String fingerprint) {
        if (profiles == null || profiles.values().stream().anyMatch(g -> g == null || !fingerprint.equals(g.parentEvidence())))
            throw new IllegalArgumentException("Longitudinal grade does not identify the frozen catchment evidence");
    }
    private static String maskNodeId(MaskedParent p, int i, int root) { return i == root ? p.outletId : p.id+"/mask-node/"+i; }
    private static String maskedFingerprint(MaskedParent p, Settings settings, Conditions[] conditions) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String s : List.of(VERSION,"explicit-irregular-mask-v1",p.id,p.conditionsFingerprint,p.outletId,
                    p.catchment.evidence().fingerprint(),p.valleySettings.toString(),settings.toString())) {
                byte[] bytes = s.getBytes(StandardCharsets.UTF_8); md.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); md.update(bytes);
            }
            ByteBuffer bytes = ByteBuffer.allocate(24);
            for (Conditions c : conditions) {
                bytes.clear(); bytes.putDouble(c.rockResistance).putDouble(c.historicalIceWork).putDouble(c.lateralContrast); md.update(bytes.array());
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static String nodeId(Parent p, int i) { return i == p.outletIndex ? p.outletId : p.id + "/node/" + i; }
    private static MetreValleyNetwork.Point point(Grid g, int i) { return new MetreValleyNetwork.Point(g.x(i), g.z(i)); }
    private static String fingerprint(Parent p, Settings s, double[] host, Conditions[] c) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (String text : List.of(VERSION, p.toString(), s.toString())) {
                byte[] b = text.getBytes(StandardCharsets.UTF_8);
                md.update(ByteBuffer.allocate(4).putInt(b.length).array()); md.update(b);
            }
            ByteBuffer b = ByteBuffer.allocate(32);
            for (int i = 0; i < host.length; i++) {
                b.clear(); b.putDouble(host[i]).putDouble(c[i].rockResistance).putDouble(c[i].historicalIceWork).putDouble(c[i].lateralContrast);
                md.update(b.array());
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static CompilationFailure fail(Failure reason, String detail) { return new CompilationFailure(reason, detail); }
    private static void text(String s) { if (s == null || s.isBlank()) throw new IllegalArgumentException("Missing parent identity"); }
}
