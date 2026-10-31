package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.LongConsumer;

/** A bounded, exact-PL single-basin rainfall storage preview.
 *
 * <p>This kernel does not mutate a landscape result, route sediment, or mint
 * hydraulic publication authority.  It surveys one nominated basin and its
 * unique sill/receiver route on each trial bed, then advances only a finite
 * scalar stock through exact clipped-triangle capacity.</p>
 */
public final class SparseSingleBasinReservoir {
    public static final String VERSION = "sparse-single-basin-reservoir-v1";
    private static final double SECONDS_PER_YEAR = SparseLandscapeEvolution.SECONDS_PER_YEAR;
    private static final double HEIGHT_EPS = 1e-12;

    private SparseSingleBasinReservoir() {}

    public static Configuration bind(SparseLandscapeEvolution.Mesh mesh,
                                     List<SparseHistoryReconstruction.Triangle> triangles,
                                     String focusNodeId, String spillNodeId, String receiverNodeId,
                                     String evidence, Limits limits) {
        return Configuration.bind(mesh, triangles, focusNodeId, spillNodeId, receiverNodeId, evidence, limits);
    }

    public static Preview advance(Survey survey, double priorStoredCubicMetres,
                                  double inflowCubicMetresPerSecond, double intervalYears,
                                  LongConsumer work) {
        Objects.requireNonNull(survey);
        return survey.configuration.advance(survey, priorStoredCubicMetres,
                inflowCubicMetresPerSecond, intervalYears, work);
    }

    public static Preview advanceLinearCapacity(Survey acceptedBed, Survey endpointBed,
                                                double priorStoredCubicMetres,
                                                double capturedRateCubicMetresPerSecond,
                                                double intervalYears, LongConsumer work) {
        Objects.requireNonNull(acceptedBed);
        return acceptedBed.configuration.advanceLinearCapacity(acceptedBed, endpointBed,
                priorStoredCubicMetres, capturedRateCubicMetresPerSecond, intervalYears, work);
    }

    public record Limits(int maximumTriangles, int maximumHeadIterations,
                         double relativeVolumeTolerance) {
        public Limits {
            if (maximumTriangles < 1 || maximumHeadIterations < 1 || maximumHeadIterations > 256
                    || !Double.isFinite(relativeVolumeTolerance)
                    || relativeVolumeTolerance <= 0 || relativeVolumeTolerance > 1e-6)
                throw new IllegalArgumentException("Invalid single-basin reservoir limits");
        }
    }

    public static final class Configuration {
        private final SparseLandscapeEvolution.Mesh mesh;
        private final List<SparseHistoryReconstruction.Triangle> triangles;
        private final Map<String, Integer> nodeIndex;
        private final Map<EdgeKey, List<Integer>> triangleEdges;
        private final List<List<Integer>> primalNeighbours;
        private final List<List<RouteEdge>> routeNeighbours;
        private final List<List<SparseLandscapeEvolution.BoundaryPort>> portsByNode;
        private final Set<EdgeKey> primalEdges;
        private final int focusIndex, spillIndex, receiverIndex;
        private final String focusNodeId, spillNodeId, receiverNodeId, evidence, fingerprint;
        private final Limits limits;
        private final boolean linearCapacityEvolution;

        private Configuration(SparseLandscapeEvolution.Mesh mesh,
                             List<SparseHistoryReconstruction.Triangle> triangles,
                             String focusNodeId, String spillNodeId, String receiverNodeId,
                             String evidence, Limits limits) {
            this(mesh, triangles, focusNodeId, spillNodeId, receiverNodeId, evidence, limits, false);
        }

        private Configuration(SparseLandscapeEvolution.Mesh mesh,
                             List<SparseHistoryReconstruction.Triangle> triangles,
                             String focusNodeId, String spillNodeId, String receiverNodeId,
                             String evidence, Limits limits, boolean linearCapacityEvolution) {
            this.mesh = mesh;
            this.triangles = List.copyOf(triangles);
            this.focusNodeId = focusNodeId;
            this.spillNodeId = spillNodeId;
            this.receiverNodeId = receiverNodeId;
            this.evidence = evidence;
            this.limits = limits;
            this.linearCapacityEvolution = linearCapacityEvolution;
            nodeIndex = new TreeMap<>();
            for (int i = 0; i < mesh.nodes().size(); i++) nodeIndex.put(mesh.nodes().get(i).id(), i);
            focusIndex = requireIndex(focusNodeId);
            spillIndex = requireIndex(spillNodeId);
            receiverIndex = requireIndex(receiverNodeId);
            if (focusIndex == spillIndex || focusIndex == receiverIndex || spillIndex == receiverIndex)
                throw new IllegalArgumentException("Focus, sill and receiver must be distinct");

            triangleEdges = new HashMap<>();
            for (int i = 0; i < this.triangles.size(); i++) {
                var t = this.triangles.get(i);
                for (EdgeKey edge : List.of(new EdgeKey(t.a(), t.b()), new EdgeKey(t.b(), t.c()),
                        new EdgeKey(t.c(), t.a())))
                    triangleEdges.computeIfAbsent(edge, unused -> new ArrayList<>()).add(i);
            }
            primalEdges = new HashSet<>();
            primalNeighbours = new ArrayList<>();
            routeNeighbours = new ArrayList<>();
            portsByNode = new ArrayList<>();
            for (int i = 0; i < mesh.nodes().size(); i++) {
                primalNeighbours.add(new ArrayList<>());
                routeNeighbours.add(new ArrayList<>());
                portsByNode.add(new ArrayList<>());
            }
            for (var edge : mesh.edges()) {
                int a = requireIndex(edge.a()), b = requireIndex(edge.b());
                routeNeighbours.get(a).add(new RouteEdge(b, edge.distanceMetres(), "node/" + edge.b()));
                routeNeighbours.get(b).add(new RouteEdge(a, edge.distanceMetres(), "node/" + edge.a()));
            }
            for (EdgeKey edge : triangleEdges.keySet()) {
                int a = requireIndex(edge.a()), b = requireIndex(edge.b());
                primalEdges.add(edge);
                primalNeighbours.get(a).add(b);
                primalNeighbours.get(b).add(a);
            }
            for (var edge : mesh.routingOnlyEdges()) {
                int a = requireIndex(edge.a()), b = requireIndex(edge.b());
                routeNeighbours.get(a).add(new RouteEdge(b, edge.distanceMetres(), "node/" + edge.b()));
                routeNeighbours.get(b).add(new RouteEdge(a, edge.distanceMetres(), "node/" + edge.a()));
            }
            for (var port : mesh.ports()) portsByNode.get(requireIndex(port.inside().nodeId())).add(port);
            boolean receiverAdjacent = routeNeighbours.get(spillIndex).stream()
                    .anyMatch(edge -> edge.other == receiverIndex);
            if (!receiverAdjacent || !triangleEdges.containsKey(new EdgeKey(spillNodeId, receiverNodeId)))
                throw new IllegalArgumentException("Nominated sill receiver must be an actual triangle edge and routable");
            String fixedFingerprint = NaturalDigests.digest(VERSION, mesh.fingerprint(), this.triangles.toString(),
                    focusNodeId, spillNodeId, receiverNodeId, evidence, limits.toString());
            fingerprint = linearCapacityEvolution
                    ? NaturalDigests.digest(VERSION, fixedFingerprint, "linear-scalar-capacity-endpoint-envelope-v1")
                    : fixedFingerprint;
        }

        public static Configuration bind(SparseLandscapeEvolution.Mesh mesh,
                                         List<SparseHistoryReconstruction.Triangle> triangles,
                                         String focusNodeId, String spillNodeId, String receiverNodeId,
                                         String evidence, Limits limits) {
            Objects.requireNonNull(mesh);
            Objects.requireNonNull(triangles);
            Objects.requireNonNull(limits);
            text(focusNodeId); text(spillNodeId); text(receiverNodeId); text(evidence);
            if (triangles.size() > limits.maximumTriangles())
                throw new IllegalArgumentException("Triangulation exceeds single-basin triangle limit");
            var admitted = SparseHistoryReconstruction.admitTriangulation(mesh, triangles, count -> { });
            var configuration = new Configuration(mesh, admitted, focusNodeId, spillNodeId, receiverNodeId, evidence, limits);
            var initial = new ArrayList<SparseLandscapeEvolution.NodeState>();
            for (var node : mesh.nodes())
                initial.add(new SparseLandscapeEvolution.NodeState(node.id(), node.xMetres(), node.zMetres(),
                        node.areaSquareMetres(), node.bedrockYMetres(), node.sedimentBulkThicknessMetres(),
                        node.porosity(), 0, 0));
            configuration.survey(initial, count -> { });
            return configuration;
        }

        public String fingerprint() { return fingerprint; }
        public boolean linearCapacityEvolution() { return linearCapacityEvolution; }
        /** Opt-in scalar approximation; this does not confer hydraulic authority. */
        public Configuration withLinearCapacityEvolution() {
            return linearCapacityEvolution ? this : new Configuration(mesh, triangles, focusNodeId,
                    spillNodeId, receiverNodeId, evidence, limits, true);
        }
        public void requireMesh(SparseLandscapeEvolution.Mesh expected) {
            if (expected == null || !mesh.fingerprint().equals(expected.fingerprint()))
                throw new IllegalArgumentException("Single-basin configuration belongs to another mesh");
        }
        public int focusIndex() { return focusIndex; }
        public int spillIndex() { return spillIndex; }
        public int receiverIndex() { return receiverIndex; }

        /** Package-level survey to keep the public API from exposing mutable work hooks. */
        Survey survey(List<SparseLandscapeEvolution.NodeState> exactTrialNodes, LongConsumer work) {
            Objects.requireNonNull(exactTrialNodes);
            Objects.requireNonNull(work);
            if (triangles.size() > limits.maximumTriangles())
                throw new IllegalArgumentException("Survey triangulation exceeds single-basin triangle limit");
            var nodes = new TreeMap<String, SparseLandscapeEvolution.NodeState>();
            for (var state : exactTrialNodes) {
                meter(work);
                if (nodes.put(state.id(), state) != null) throw new IllegalArgumentException("Repeated trial node identity");
            }
            if (!nodes.keySet().equals(nodeIndex.keySet()))
                throw new IllegalArgumentException("Trial node set does not exactly match the bound mesh");
            double[] surface = new double[mesh.nodes().size()];
            for (var entry : nodeIndex.entrySet()) {
                meter(work);
                var base = mesh.nodes().get(entry.getValue());
                var state = nodes.get(entry.getKey());
                if (!same(base.xMetres(), state.xMetres()) || !same(base.zMetres(), state.zMetres())
                        || !same(base.areaSquareMetres(), state.areaSquareMetres())
                        || !same(base.porosity(), state.porosity()))
                    throw new IllegalArgumentException("Trial node geometry/material differs from bound mesh: " + entry.getKey());
                finite(state.bedrockYMetres(), state.sedimentBulkThicknessMetres(), state.surfaceYMetres());
                if (state.sedimentBulkThicknessMetres() < 0)
                    throw new IllegalArgumentException("Negative trial sediment thickness: " + entry.getKey());
                surface[entry.getValue()] = state.surfaceYMetres();
            }
            double sillY = surface[spillIndex];
            if (!(sillY > surface[receiverIndex] + heightTolerance(sillY)))
                throw new IllegalArgumentException("Nominated receiver is not strictly below the current sill");
            if (!(surface[focusIndex] < sillY - heightTolerance(sillY)))
                throw new IllegalArgumentException("Focus is not strictly below the current sill");

            boolean[] basin = new boolean[surface.length];
            var queue = new ArrayDeque<Integer>();
            basin[focusIndex] = true; queue.add(focusIndex);
            while (!queue.isEmpty()) {
                meter(work);
                int at = queue.remove();
                for (int next : primalNeighbours.get(at)) {
                    meter(work);
                    if (!basin[next] && surface[next] < sillY) {
                        basin[next] = true; queue.add(next);
                    }
                }
            }
            if (basin[receiverIndex])
                throw new IllegalArgumentException("Receiver belongs to the focus lower-star component at the current sill");
            requireUniqueFocus(basin, surface, work);
            var naturalTargets = new HashMap<Integer, String>();
            naturalTargets.put(focusIndex, "none");
            requireDescendingRoutes(basin, surface, naturalTargets, work);

            var componentTriangles = new ArrayList<Integer>();
            for (int i = 0; i < triangles.size(); i++) {
                meter(work);
                var t = triangles.get(i);
                if (basin[index(t.a())] || basin[index(t.b())] || basin[index(t.c())]) {
                    componentTriangles.add(i);
                    for (EdgeKey edge : List.of(new EdgeKey(t.a(), t.b()), new EdgeKey(t.b(), t.c()),
                            new EdgeKey(t.c(), t.a()))) {
                        meter(work);
                        int a = index(edge.a()), b = index(edge.b());
                        double low = Math.min(surface[a], surface[b]);
                        if (triangleEdges.getOrDefault(edge, List.of()).size() != 2
                                && low < sillY - heightTolerance(sillY))
                            throw new IllegalArgumentException("Basin touches an exterior triangle boundary");
                    }
                }
            }
            if (componentTriangles.isEmpty())
                throw new IllegalArgumentException("Focus lower-star component has no supplied triangle support");
            for (int i = 0; i < basin.length; i++) {
                meter(work);
                if (basin[i] && mesh.boundaryNodeIds().contains(mesh.nodes().get(i).id()))
                    throw new IllegalArgumentException("Basin touches a declared mesh boundary node");
            }
            requireUniqueFrontier(basin, surface, sillY, work);
            requireSingleLowerReceiver(basin, surface, sillY, work);
            int sillDrain = uniqueLowerNeighbour(spillIndex, basin, surface, work);
            if (sillDrain < 0) throw new IllegalArgumentException("Sill has no unique descending route into the basin");
            naturalTargets.put(spillIndex, "node/" + mesh.nodes().get(sillDrain).id());
            Set<Integer> receiverRoute = requireReceiverRoute(basin, surface, naturalTargets, work);
            rejectUnsupportedBoundarySources(basin, receiverRoute, work);

            double capacity = volume(surface, componentTriangles, sillY, work);
            finite(capacity);
            String geometry = NaturalDigests.digest(VERSION, fingerprint, componentTriangles.toString(),
                    BooleanArrayString.of(basin), nodeSurfaceString(surface), Double.toHexString(sillY),
                    Double.toHexString(capacity), receiverRoute.toString());
            return new Survey(this, surface, basin, componentTriangles, receiverRoute, naturalTargets,
                    sillY, capacity, geometry);
        }

        public Preview advance(Survey survey, double priorStoredCubicMetres,
                               double inflowCubicMetresPerSecond, double intervalYears,
                               LongConsumer work) {
            Objects.requireNonNull(survey);
            Objects.requireNonNull(work);
            if (survey.configuration != this)
                throw new IllegalArgumentException("Survey belongs to another single-basin configuration");
            finite(priorStoredCubicMetres, inflowCubicMetresPerSecond, intervalYears);
            if (priorStoredCubicMetres < 0 || inflowCubicMetresPerSecond < 0 || intervalYears <= 0)
                throw new IllegalArgumentException("Invalid finite reservoir advance input");
            if (priorStoredCubicMetres > survey.capacityCubicMetres())
                throw new IllegalStateException("Prior stock exceeds current surveyed sill capacity; geometry displacement is unsupported"
                        + " prior_stock_m3=" + Double.toString(priorStoredCubicMetres)
                        + " current_capacity_m3=" + Double.toString(survey.capacityCubicMetres()));
            double seconds = intervalYears * SECONDS_PER_YEAR;
            double input = inflowCubicMetresPerSecond * seconds;
            finite(seconds, input);
            if (inflowCubicMetresPerSecond > 0 && input <= 0)
                throw new IllegalStateException("Positive reservoir inflow underflowed its finite interval");
            double candidate = priorStoredCubicMetres + input;
            finite(candidate);
            if (input > 0 && candidate <= priorStoredCubicMetres)
                throw new IllegalStateException("Positive reservoir inflow disappeared in stock accumulation");
            double stored = candidate;
            double spill = 0;
            double fillYears = intervalYears;
            double spillingYears = 0;
            double spillRate = 0;
            double head;
            if (candidate > survey.capacityCubicMetres()) {
                stored = survey.capacityCubicMetres();
                spill = candidate - stored;
                if (!(spill > 0) || !Double.isFinite(spill))
                    throw new IllegalStateException("Positive reservoir spill is not representable");
                if (inflowCubicMetresPerSecond > 0) {
                    double fillSeconds = Math.max(0, survey.capacityCubicMetres() - priorStoredCubicMetres)
                            / inflowCubicMetresPerSecond;
                    fillYears = Math.min(intervalYears, fillSeconds / SECONDS_PER_YEAR);
                } else {
                    fillYears = 0;
                }
                spillingYears = intervalYears - fillYears;
                if (!(spillingYears > 0)) throw new IllegalStateException("Spill interval is not representable");
                spillRate = spill / (spillingYears * SECONDS_PER_YEAR);
                head = survey.spillYMetres();
            } else {
                candidate = Math.max(0, candidate);
                stored = candidate;
                head = invertHead(survey, stored, work);
            }
            finite(stored, spill, fillYears, spillingYears, spillRate, head);
            if (Math.abs((fillYears + spillingYears) - intervalYears)
                    > 1e-12 * Math.max(1, intervalYears))
                throw new IllegalStateException("Fill/spill duration does not close the interval");
            boolean[] submerged = new boolean[survey.surface.length];
            for (int triangleIndex : survey.componentTriangles) {
                meter(work);
                var t = triangles.get(triangleIndex);
                if (dualTriangleVolume(survey.surface, t.a(), t.b(), t.c(), head) > 0)
                    submerged[index(t.a())] = true;
                if (dualTriangleVolume(survey.surface, t.b(), t.c(), t.a(), head) > 0)
                    submerged[index(t.b())] = true;
                if (dualTriangleVolume(survey.surface, t.c(), t.a(), t.b(), head) > 0)
                    submerged[index(t.c())] = true;
            }
            return new Preview(priorStoredCubicMetres, input, stored, spill, head, fillYears,
                    spillingYears, spillRate, submerged, survey.geometryFingerprint(),
                    survey.capacityCubicMetres(), survey.capacityCubicMetres());
        }

        /**
         * Advances a scalar stock with capacity interpolated linearly between two
         * surveyed beds. Scalar capacity is not a geometric inundation proof.
         * Changed surfaces explicitly assume that the union of both endpoint
         * full-sill dual-triangle wet envelopes bounds the intermediate wet bed.
         * This is an approximation, not a hydraulic solver or publication authority.
         */
        public Preview advanceLinearCapacity(Survey acceptedBed, Survey endpointBed,
                                             double priorStoredCubicMetres,
                                             double capturedRateCubicMetresPerSecond,
                                             double intervalYears, LongConsumer work) {
            Objects.requireNonNull(acceptedBed);
            Objects.requireNonNull(endpointBed);
            Objects.requireNonNull(work);
            if (!linearCapacityEvolution)
                throw new IllegalStateException("Linear scalar capacity evolution is not enabled");
            if (acceptedBed.configuration != this || endpointBed.configuration != this)
                throw new IllegalArgumentException("Linear capacity surveys belong to another configuration");
            if (!Arrays.equals(acceptedBed.basinNodes, endpointBed.basinNodes)
                    || !acceptedBed.componentTriangles.equals(endpointBed.componentTriangles)
                    || !acceptedBed.naturalRouteTargets.equals(endpointBed.naturalRouteTargets)
                    || !acceptedBed.receiverRoute.equals(endpointBed.receiverRoute))
                throw new IllegalStateException("Linear capacity endpoints changed basin membership, support or routing");
            double initialCapacity = acceptedBed.capacityCubicMetres();
            double finalCapacity = endpointBed.capacityCubicMetres();
            finite(priorStoredCubicMetres, capturedRateCubicMetresPerSecond, intervalYears,
                    initialCapacity, finalCapacity);
            if (priorStoredCubicMetres < 0 || capturedRateCubicMetresPerSecond < 0 || intervalYears <= 0
                    || initialCapacity < 0 || finalCapacity < 0)
                throw new IllegalArgumentException("Invalid finite linear capacity advance input");
            if (priorStoredCubicMetres > initialCapacity)
                throw new IllegalStateException("Prior stock exceeds accepted-bed sill capacity");
            double seconds = intervalYears * SECONDS_PER_YEAR;
            double input = capturedRateCubicMetresPerSecond * seconds;
            finite(seconds, input);
            if (!(seconds > 0) || (capturedRateCubicMetresPerSecond > 0 && !(input > 0)))
                throw new IllegalStateException("Linear capacity interval or positive inflow is not representable");
            double candidate = priorStoredCubicMetres + input;
            finite(candidate);
            if (input > 0 && candidate <= priorStoredCubicMetres)
                throw new IllegalStateException("Positive reservoir inflow disappeared in stock accumulation");

            if (Arrays.equals(acceptedBed.surface, endpointBed.surface)) {
                Preview fixed = advance(endpointBed, priorStoredCubicMetres,
                        capturedRateCubicMetresPerSecond, intervalYears, work);
                return fixed;
            }

            double stored = candidate;
            double spill = 0;
            double fillYears = intervalYears;
            double spillingYears = 0;
            double spillRate = 0;
            if (candidate > finalCapacity) {
                stored = finalCapacity;
                spill = candidate - stored;
                double gap = initialCapacity - priorStoredCubicMetres;
                double capacityLoss = initialCapacity - finalCapacity;
                double effectiveFillVolume = input + capacityLoss;
                finite(gap, capacityLoss, effectiveFillVolume, spill);
                if (!(spill > 0) || !(effectiveFillVolume > 0)
                        || (input > 0 && effectiveFillVolume == capacityLoss)
                        || (capacityLoss != 0 && effectiveFillVolume == input))
                    throw new IllegalStateException("Linear capacity effective fill or spill is not representable");
                double fillFraction = gap / effectiveFillVolume;
                if (fillFraction < 0 || !(fillFraction < 1)
                        || (gap > 0 && !(fillFraction > 0)))
                    throw new IllegalStateException("Linear capacity fill fraction is not representable");
                fillYears = intervalYears * fillFraction;
                spillingYears = intervalYears - fillYears;
                double spillingSeconds = spillingYears * SECONDS_PER_YEAR;
                if ((gap > 0 && !(fillYears > 0)) || !(spillingYears > 0) || !(spillingSeconds > 0))
                    throw new IllegalStateException("Linear capacity spill interval is not representable");
                spillRate = spill / spillingSeconds;
                double effectiveRate = effectiveFillVolume / seconds;
                finite(spillRate, effectiveRate);
                if (!(spillRate > 0) || !(effectiveRate > 0)
                        || !withinUlps(spillRate, effectiveRate, 8)
                        || !withinUlps(spillRate * spillingSeconds, spill, 2))
                    throw new IllegalStateException("Linear capacity phase rate does not represent inflow minus capacity change");
            }
            double head = spill > 0 ? endpointBed.spillYMetres() : invertHead(endpointBed, stored, work);
            boolean[] submerged = new boolean[endpointBed.surface.length];
            addFullSillEnvelope(acceptedBed, submerged, work);
            addFullSillEnvelope(endpointBed, submerged, work);
            String geometry = NaturalDigests.digest(VERSION, fingerprint,
                    acceptedBed.geometryFingerprint(), endpointBed.geometryFingerprint(),
                    "linear-scalar-capacity-endpoint-envelope-v1");
            Preview result = new Preview(priorStoredCubicMetres, input, stored, spill, head,
                    fillYears, spillingYears, spillRate, submerged, geometry, initialCapacity, finalCapacity);
            requireLinearClosure(result, candidate, intervalYears);
            return result;
        }

        private void addFullSillEnvelope(Survey survey, boolean[] submerged, LongConsumer work) {
            for (int triangleIndex : survey.componentTriangles) {
                meter(work);
                var t = triangles.get(triangleIndex);
                if (dualTriangleVolume(survey.surface, t.a(), t.b(), t.c(), survey.spillYMetres()) > 0)
                    submerged[index(t.a())] = true;
                if (dualTriangleVolume(survey.surface, t.b(), t.c(), t.a(), survey.spillYMetres()) > 0)
                    submerged[index(t.b())] = true;
                if (dualTriangleVolume(survey.surface, t.c(), t.a(), t.b(), survey.spillYMetres()) > 0)
                    submerged[index(t.c())] = true;
            }
        }

        private static void requireLinearClosure(Preview preview, double candidate, double intervalYears) {
            finite(preview.storedCubicMetres, preview.spillCubicMetres, preview.headYMetres,
                    preview.fillYears, preview.spillingYears, preview.spillRateCubicMetresPerSecond);
            if (preview.storedCubicMetres < 0 || preview.spillCubicMetres < 0 || preview.fillYears < 0
                    || preview.spillingYears < 0 || preview.spillRateCubicMetresPerSecond < 0
                    || !withinUlps(preview.storedCubicMetres + preview.spillCubicMetres, candidate, 1)
                    || !withinUlps(preview.fillYears + preview.spillingYears, intervalYears, 1)
                    || (preview.spillCubicMetres > 0 && !(preview.spillRateCubicMetresPerSecond > 0)))
                throw new IllegalStateException("Linear capacity stock or phase duration does not conserve represented quantities");
        }

        private double invertHead(Survey survey, double stock, LongConsumer work) {
            if (stock == 0) return survey.focusSurface();
            if (Math.abs(stock - survey.capacityCubicMetres()) <= limits.relativeVolumeTolerance()
                    * Math.max(1, survey.capacityCubicMetres()))
                return survey.spillYMetres();
            double low = survey.focusSurface(), high = survey.spillYMetres();
            for (int iteration = 0; iteration < limits.maximumHeadIterations(); iteration++) {
                meter(work);
                double middle = low + (high - low) * .5;
                double volume = volume(survey.surface, survey.componentTriangles, middle, work);
                double tolerance = limits.relativeVolumeTolerance() * Math.max(1, stock);
                if (Math.abs(volume - stock) <= tolerance) return middle;
                if (middle == low || middle == high) break;
                if (volume < stock) low = middle; else high = middle;
            }
            double selected = low + (high - low) * .5;
            double nearest = volume(survey.surface, survey.componentTriangles, selected, work);
            if (Math.abs(nearest - stock) > limits.relativeVolumeTolerance() * Math.max(1, stock))
                throw new IllegalStateException("Finite reservoir head inversion exceeded the declared iteration/tolerance bound");
            return selected;
        }

        private void requireUniqueFocus(boolean[] basin, double[] surface, LongConsumer work) {
            double focusY = surface[focusIndex];
            for (int i = 0; i < basin.length; i++) if (basin[i]) {
                meter(work);
                if (i != focusIndex && surface[i] <= focusY + heightTolerance(focusY))
                    throw new IllegalArgumentException("Focus is not the unique lower-star minimum");
            }
        }

        private void requireDescendingRoutes(boolean[] basin, double[] surface,
                                               Map<Integer, String> targets, LongConsumer work) {
            for (int start = 0; start < basin.length; start++) if (basin[start] && start != focusIndex) {
                var seen = new HashSet<Integer>();
                int at = start;
                while (at != focusIndex) {
                    meter(work);
                    if (!seen.add(at)) throw new IllegalArgumentException("Basin descending route cycles");
                    int next = uniqueLowerNeighbour(at, basin, surface, work);
                    if (next < 0) throw new IllegalArgumentException("Basin contains a non-focus sink");
                    targets.put(at, "node/" + mesh.nodes().get(next).id());
                    at = next;
                }
            }
            for (RouteEdge edge : routeNeighbours.get(focusIndex)) {
                meter(work);
                if (surface[focusIndex] > surface[edge.other] + heightTolerance(surface[focusIndex]))
                    throw new IllegalArgumentException("Focus has an unmodeled lower route");
            }
        }

        private int uniqueLowerNeighbour(int at, boolean[] basin, double[] surface, LongConsumer work) {
            double maximumSlope = Double.NEGATIVE_INFINITY;
            for (RouteEdge edge : routeNeighbours.get(at)) {
                meter(work);
                if (!basin[edge.other] || !(surface[at] > surface[edge.other] + heightTolerance(surface[at])))
                    continue;
                double slope = (surface[at] - surface[edge.other]) / edge.distance;
                maximumSlope = Math.max(maximumSlope, slope);
            }
            if (!Double.isFinite(maximumSlope)) return -1;
            int selected = -1, steepestCount = 0;
            for (RouteEdge edge : routeNeighbours.get(at)) {
                meter(work);
                if (!basin[edge.other] || !(surface[at] > surface[edge.other] + heightTolerance(surface[at])))
                    continue;
                double slope = (surface[at] - surface[edge.other]) / edge.distance;
                if (maximumSlope - slope <= HEIGHT_EPS) {
                    selected = edge.other;
                    steepestCount++;
                }
            }
            if (steepestCount != 1)
                throw new IllegalArgumentException("Basin descending route has a steepest-neighbour tie");
            return selected;
        }

        private void requireUniqueFrontier(boolean[] basin, double[] surface, double sillY, LongConsumer work) {
            var frontierNodes = new TreeSet<Integer>();
            for (var edge : primalEdges) {
                int a = index(edge.a), b = index(edge.b);
                if (basin[a] == basin[b]) continue;
                meter(work);
                int outside = basin[a] ? b : a;
                frontierNodes.add(outside);
            }
            if (!frontierNodes.contains(spillIndex))
                throw new IllegalArgumentException("Nominated sill is not adjacent to the focus basin component");
            double minimum = Double.POSITIVE_INFINITY;
            int minimumCount = 0, minimumNode = -1;
            for (int outside : frontierNodes) {
                meter(work);
                if (surface[outside] < minimum) {
                    minimum = surface[outside]; minimumCount = 1; minimumNode = outside;
                } else if (Double.compare(surface[outside], minimum) == 0) minimumCount++;
            }
            if (minimumCount != 1 || minimumNode != spillIndex
                    || Math.abs(minimum - sillY) > heightTolerance(sillY))
                throw new IllegalArgumentException("Nominated sill is not the unique lowest basin frontier");
        }

        /**
         * The coupled executor is a single-flow graph approximation: it cannot
         * partition overflow across several descending edges. Therefore the
         * nominated receiver must be the unique steepest strictly descending
         * route outside the captured basin, using the same tie tolerance as
         * downstream route selection. This is not a split-flow lake solver.
         */
        private void requireSingleLowerReceiver(boolean[] basin, double[] surface, double sillY, LongConsumer work) {
            double maximumSlope = Double.NEGATIVE_INFINITY;
            for (RouteEdge edge : routeNeighbours.get(spillIndex)) {
                meter(work);
                if (basin[edge.other] || !(surface[edge.other] < sillY - heightTolerance(sillY))) continue;
                double slope = (sillY - surface[edge.other]) / edge.distance;
                maximumSlope = Math.max(maximumSlope, slope);
            }
            int steepestCount = 0;
            int steepestNode = -1;
            for (RouteEdge edge : routeNeighbours.get(spillIndex)) {
                meter(work);
                if (basin[edge.other] || !(surface[edge.other] < sillY - heightTolerance(sillY))) continue;
                double slope = (sillY - surface[edge.other]) / edge.distance;
                if (maximumSlope - slope <= HEIGHT_EPS) {
                    steepestCount++;
                    steepestNode = edge.other;
                }
            }
            if (steepestCount != 1 || steepestNode != receiverIndex)
                throw new IllegalArgumentException("Nominated receiver is not the unique steepest strictly descending outside-basin sill route");
        }

        private Set<Integer> requireReceiverRoute(boolean[] basin, double[] surface,
                                                   Map<Integer, String> targets, LongConsumer work) {
            var visited = new TreeSet<Integer>();
            int at = receiverIndex;
            while (true) {
                meter(work);
                if (basin[at]) throw new IllegalArgumentException("Receiver route re-enters the basin");
                if (!visited.add(at)) throw new IllegalArgumentException("Receiver route cycles");
                var candidates = new ArrayList<Candidate>();
                for (RouteEdge edge : routeNeighbours.get(at)) {
                    meter(work);
                    if (basin[edge.other] || !(surface[at] > surface[edge.other] + heightTolerance(surface[at])))
                        continue;
                    double slope = (surface[at] - surface[edge.other]) / edge.distance;
                    candidates.add(new Candidate(edge.other, slope, edge.key));
                }
                for (var port : portsByNode.get(at)) {
                    meter(work);
                    if (port.mode() != SparseLandscapeEvolution.BoundaryMode.SUPPORTED || !port.allowWaterExport())
                        continue;
                    double distance = distance(port.inside(), port.outside());
                    double drop = surface[at] - port.externalSurfaceYMetres();
                    if (!(drop > heightTolerance(surface[at]))) continue;
                    candidates.add(new Candidate(-1, drop / distance, "port/" + port.id()));
                }
                if (candidates.isEmpty())
                    throw new IllegalArgumentException("Receiver route reaches a lower sink without supported export");
                double maximumSlope = Double.NEGATIVE_INFINITY;
                for (Candidate candidate : candidates) {
                    meter(work);
                    maximumSlope = Math.max(maximumSlope, candidate.slope);
                }
                Candidate best = null;
                int steepestCount = 0;
                for (Candidate candidate : candidates) {
                    meter(work);
                    if (maximumSlope - candidate.slope <= HEIGHT_EPS) {
                        best = candidate;
                        steepestCount++;
                    }
                }
                if (steepestCount != 1)
                    throw new IllegalArgumentException("Receiver route has an equal steepest-route tie");
                targets.put(at, best.key);
                if (best.other < 0) return visited;
                at = best.other;
            }
        }

        private void rejectUnsupportedBoundarySources(boolean[] basin, Set<Integer> route, LongConsumer work) {
            for (int i = 0; i < portsByNode.size(); i++) {
                if (!basin[i] && !route.contains(i)) continue;
                for (var port : portsByNode.get(i)) {
                    meter(work);
                    if (port.inflowWaterCubicMetresPerSecond() != 0 || port.sourceSolidCubicMetres() != 0
                            || port.sourceDeliveryCubicMetresPerYear() != 0)
                        throw new IllegalArgumentException("Boundary water/solid source is unsupported on the basin or receiver route");
                }
            }
        }

        private double volume(double[] surface, List<Integer> componentTriangles, double head, LongConsumer work) {
            double total = 0;
            for (int triangleIndex : componentTriangles) {
                meter(work);
                var t = triangles.get(triangleIndex);
                total += triangleVolume(surfacePoint(surface, t.a()), surfacePoint(surface, t.b()),
                        surfacePoint(surface, t.c()), head);
            }
            finite(total);
            return total;
        }

        private SparseFinalHydrology.Point surfacePoint(double[] surface, String id) {
            int index = requireIndex(id);
            var node = mesh.nodes().get(index);
            return new SparseFinalHydrology.Point(node.xMetres(), node.zMetres(), surface[index]);
        }

        private double dualTriangleVolume(double[] surface, String vertexId, String nextId,
                                          String previousId, double head) {
            int vertex = requireIndex(vertexId);
            int next = requireIndex(nextId);
            int previous = requireIndex(previousId);
            var v = mesh.nodes().get(vertex);
            var n = mesh.nodes().get(next);
            var p = mesh.nodes().get(previous);
            var a = new SparseFinalHydrology.Point(v.xMetres(), v.zMetres(), surface[vertex]);
            var edgeMidpoint = new SparseFinalHydrology.Point(
                    (v.xMetres() + n.xMetres()) * .5,
                    (v.zMetres() + n.zMetres()) * .5,
                    (surface[vertex] + surface[next]) * .5);
            var centroid = new SparseFinalHydrology.Point(
                    (v.xMetres() + n.xMetres() + p.xMetres()) / 3.0,
                    (v.zMetres() + n.zMetres() + p.zMetres()) / 3.0,
                    (surface[vertex] + surface[next] + surface[previous]) / 3.0);
            var previousMidpoint = new SparseFinalHydrology.Point(
                    (v.xMetres() + p.xMetres()) * .5,
                    (v.zMetres() + p.zMetres()) * .5,
                    (surface[vertex] + surface[previous]) * .5);
            return triangleVolume(a, edgeMidpoint, centroid, head)
                    + triangleVolume(a, centroid, previousMidpoint, head);
        }

        private int requireIndex(String id) {
            Integer index = nodeIndex.get(id);
            if (index == null) throw new IllegalArgumentException("Unknown single-basin node: " + id);
            return index;
        }

        private int index(String id) { return requireIndex(id); }
    }

    public static final class Survey {
        private final Configuration configuration;
        private final double[] surface;
        private final boolean[] basinNodes;
        private final List<Integer> componentTriangles;
        private final Set<Integer> receiverRoute;
        private final Map<Integer, String> naturalRouteTargets;
        private final double spillYMetres, capacityCubicMetres;
        private final String fingerprint;

        private Survey(Configuration configuration, double[] surface, boolean[] basinNodes,
                       List<Integer> componentTriangles, Set<Integer> receiverRoute,
                       Map<Integer, String> naturalRouteTargets,
                       double spillYMetres, double capacityCubicMetres, String fingerprint) {
            this.configuration = configuration;
            this.surface = surface.clone();
            this.basinNodes = basinNodes.clone();
            this.componentTriangles = List.copyOf(componentTriangles);
            this.receiverRoute = Collections.unmodifiableSet(new TreeSet<>(receiverRoute));
            this.naturalRouteTargets = Map.copyOf(naturalRouteTargets);
            this.spillYMetres = spillYMetres;
            this.capacityCubicMetres = capacityCubicMetres;
            this.fingerprint = fingerprint;
        }
        public String fingerprint() { return fingerprint; }
        public double capacityCubicMetres() { return capacityCubicMetres; }
        public double spillYMetres() { return spillYMetres; }
        public String geometryFingerprint() { return fingerprint; }
        public boolean[] basinNodes() { return basinNodes.clone(); }
        public boolean[] receiverRouteNodes() {
            boolean[] result = new boolean[surface.length];
            for (int index : receiverRoute) result[index] = true;
            return result;
        }
        String naturalRouteTargetKey(int index) { return naturalRouteTargets.get(index); }
        double focusSurface() { return surface[configuration.focusIndex]; }
    }

    public static final class Preview {
        private final double priorStoredCubicMetres, inputCubicMetres, storedCubicMetres,
                spillCubicMetres, headYMetres, fillYears, spillingYears,
                spillRateCubicMetresPerSecond, initialCapacityCubicMetres, finalCapacityCubicMetres;
        private final boolean[] submergedNodes;
        private final String geometryFingerprint;

        private Preview(double priorStoredCubicMetres, double inputCubicMetres,
                        double storedCubicMetres, double spillCubicMetres, double headYMetres,
                        double fillYears, double spillingYears, double spillRateCubicMetresPerSecond,
                        boolean[] submergedNodes, String geometryFingerprint,
                        double initialCapacityCubicMetres, double finalCapacityCubicMetres) {
            this.priorStoredCubicMetres = priorStoredCubicMetres;
            this.inputCubicMetres = inputCubicMetres;
            this.storedCubicMetres = storedCubicMetres;
            this.spillCubicMetres = spillCubicMetres;
            this.headYMetres = headYMetres;
            this.fillYears = fillYears;
            this.spillingYears = spillingYears;
            this.spillRateCubicMetresPerSecond = spillRateCubicMetresPerSecond;
            this.initialCapacityCubicMetres = initialCapacityCubicMetres;
            this.finalCapacityCubicMetres = finalCapacityCubicMetres;
            this.submergedNodes = submergedNodes.clone();
            this.geometryFingerprint = geometryFingerprint;
        }
        public double priorStoredCubicMetres() { return priorStoredCubicMetres; }
        public double inputCubicMetres() { return inputCubicMetres; }
        public double storedCubicMetres() { return storedCubicMetres; }
        public double spillCubicMetres() { return spillCubicMetres; }
        public double headYMetres() { return headYMetres; }
        public double fillYears() { return fillYears; }
        public double spillingYears() { return spillingYears; }
        public double spillRateCubicMetresPerSecond() { return spillRateCubicMetresPerSecond; }
        public double initialCapacityCubicMetres() { return initialCapacityCubicMetres; }
        public double finalCapacityCubicMetres() { return finalCapacityCubicMetres; }
        public boolean[] submergedNodes() { return submergedNodes.clone(); }
        public String geometryFingerprint() { return geometryFingerprint; }
        /**
         * Bounded endpoint-forcing convergence. Numeric scalar fields use a
         * tight relative tolerance; the discrete wet envelope remains exact.
         * This is a fixed-point stopping criterion, not a water-balance clamp.
         */
        public boolean sameForcing(Preview other) {
            return other != null
                    && closeForcing(priorStoredCubicMetres, other.priorStoredCubicMetres)
                    && closeForcing(inputCubicMetres, other.inputCubicMetres)
                    && closeForcing(storedCubicMetres, other.storedCubicMetres)
                    && closeForcing(spillCubicMetres, other.spillCubicMetres)
                    && closeForcing(fillYears, other.fillYears)
                    && closeForcing(spillingYears, other.spillingYears)
                    && closeForcing(spillRateCubicMetresPerSecond, other.spillRateCubicMetresPerSecond)
                    && Arrays.equals(submergedNodes, other.submergedNodes);
        }

        private static boolean closeForcing(double a, double b) {
            return same(a, b) || (Double.isFinite(a) && Double.isFinite(b)
                    && Math.abs(a - b) <= 1e-10 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))));
        }
    }

    private record EdgeKey(String a, String b) {
        EdgeKey {
            if (a.compareTo(b) > 0) { String swap = a; a = b; b = swap; }
        }
    }
    private record RouteEdge(int other, double distance, String key) {}
    private record Candidate(int other, double slope, String key) {}

    private static double triangleVolume(SparseFinalHydrology.Point a,
                                         SparseFinalHydrology.Point b,
                                         SparseFinalHydrology.Point c, double head) {
        return SparseFinalHydrology.triangleWaterVolume(a, b, c, head);
    }

    private static double distance(SparseLandscapeEvolution.Endpoint a, SparseLandscapeEvolution.Endpoint b) {
        double dx = a.xMetres() - b.xMetres(), dz = a.zMetres() - b.zMetres();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static double heightTolerance(double y) { return HEIGHT_EPS * Math.max(1, Math.abs(y)); }
    private static boolean same(double a, double b) { return Double.doubleToLongBits(a) == Double.doubleToLongBits(b); }
    private static boolean withinUlps(double a, double b, int ulps) {
        return Double.isFinite(a) && Double.isFinite(b)
                && Math.abs(a - b) / Math.max(Math.ulp(a), Math.ulp(b)) <= ulps;
    }
    private static void finite(double... values) {
        for (double value : values) if (!Double.isFinite(value))
            throw new IllegalArgumentException("Nonfinite single-basin reservoir quantity");
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing single-basin reservoir identity");
    }
    private static void meter(LongConsumer work) {
        PlanningCancellation.checkpoint();
        work.accept(1);
    }
    private static String nodeSurfaceString(double[] surface) {
        var value = new StringBuilder();
        for (double y : surface) value.append(Double.toHexString(y)).append(';');
        return value.toString();
    }
    private static final class BooleanArrayString {
        static String of(boolean[] values) {
            var value = new StringBuilder(values.length);
            for (boolean v : values) value.append(v ? '1' : '0');
            return value.toString();
        }
    }
}
