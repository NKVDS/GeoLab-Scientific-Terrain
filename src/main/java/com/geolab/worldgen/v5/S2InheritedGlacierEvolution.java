package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseGlacialHistory;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * A bounded, conditional palaeoclimate experiment on the actual S2 inherited bed.
 * Starts ice-free; evolves climate, ice flow, rock debit and debris together using
 * the existing sparse solver. This is not the modern seasonal-snow surface.
 * Climate, sliding, removable rock and every exterior face are explicit hypotheses,
 * not observations authenticated by their evidence strings. Snowfall enters as
 * ice-equivalent mass immediately: no firn, thermal or headwall model is implied.
 *
 * Cell-centred square finite volumes use midpoint bed elevations, cardinal faces
 * and area size^2. They do not resolve subcell walls or grant voxel publication.
 * This entry point is deliberately absent from the chunk-generation hot path.
 */
public final class S2InheritedGlacierEvolution {
    public static final String VERSION = "s2-inherited-glacier-evolution-v1";
    public static final int MAX_CELLS = 256, MAX_STEPS = 512, MAX_EPOCHS = 16;
    public static final long MAX_WORK = 2_000_000, MAX_TRANSFER_BOUND = 262_144;
    public static final long MAX_SURVEY_FACE_VISITS = 32_768;
    private static final ElevationMappingMatrix.RegionalProfile ORIGINAL_HOST = ElevationMappingMatrix.defaultProfile();
    private static final SparseLandscapeEvolution.Parameters INERT = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
    // Conditional, uncalibrated cover entrainment K and volumetric transport concentration.
    private static final SparseLandscapeEvolution.Parameters TILL_RUNOFF = new SparseLandscapeEvolution.Parameters(0, 10, .08, 0);
    private S2InheritedGlacierEvolution() {}

    public enum Side {
        WEST(-1, 0), EAST(1, 0), NORTH(0, -1), SOUTH(0, 1);
        final int dx, dz;
        Side(int dx, int dz) { this.dx = dx; this.dz = dz; }
    }
    /** A nominated rain outlet, independent of ice boundary conditions. */
    public record RainOutlet(int gridX, int gridZ, Side side) {
        public RainOutlet { Objects.requireNonNull(side); }
        private String portId() { return S2InheritedGlacierEvolution.portId(gridX, gridZ, side); }
    }

    public enum Status { COMPLETE, REJECTED, UNSUPPORTED, WORK_BUDGET, CANCELLED }

    /** Global half-open cells [gx*s,(gx+1)*s) by [gz*s,(gz+1)*s). */
    public record Domain(long seed, int minGridX, int minGridZ, int width, int depth,
                         int cellSizeMetres, ElevationMappingMatrix.RegionalProfile regionalProfile) {
        public Domain(long seed, int minGridX, int minGridZ, int width, int depth, int cellSizeMetres) {
            this(seed, minGridX, minGridZ, width, depth, cellSizeMetres, ORIGINAL_HOST);
        }
        public Domain {
            Objects.requireNonNull(regionalProfile);
            require(regionalProfile.regionalMinY() >= TallWorldSpec.NATURAL_MIN_Y
                    && regionalProfile.regionalMaxY() <= TallWorldSpec.NATURAL_MAX_Y
                    && regionalProfile.regionalMinY() < regionalProfile.regionalMaxY()
                    && regionalProfile.regionalMinY() == PlanetaryCoordinateSystem.toBlockY(regionalProfile.minElevationMetres())
                    && regionalProfile.regionalMaxY() == PlanetaryCoordinateSystem.toBlockY(regionalProfile.maxElevationMetres()),
                    "Invalid inherited regional elevation envelope");
            require(width >= 2 && depth >= 2 && (long) width * depth <= MAX_CELLS,
                    "Domain exceeds bounded cell support");
            require(cellSizeMetres >= 4 && cellSizeMetres <= 64 && cellSizeMetres % 4 == 0,
                    "Use a declared 4 m multiple, at most 64 m");
            // One exterior centre is needed on every side for canonical faces.
            for (long coordinate : new long[] {(long) minGridX - 1, (long) minGridZ - 1,
                    (long) minGridX + width + 1, (long) minGridZ + depth + 1})
                require(Math.abs(coordinate * cellSizeMetres) <= 30_000_000,
                        "Domain or exterior support exceeds world coordinates");
        }
        public String sourceIdentity() {
            String original = S2InheritedRelief.VERSION + "/seed=" + seed + "/uncalibrated-pre-ice-hypothesis";
            return ORIGINAL_HOST.equals(regionalProfile) ? original : original + "/regional-profile=" + regionalProfile;
        }
        public S2InheritedRelief inheritedRelief() { return new S2InheritedRelief(seed, regionalProfile); }

        @Override public String toString() {
            // Historical port contracts included this representation. Keep the existing receipt identity.
            String coordinates = "Domain[seed=" + seed + ", minGridX=" + minGridX + ", minGridZ=" + minGridZ
                    + ", width=" + width + ", depth=" + depth + ", cellSizeMetres=" + cellSizeMetres;
            return ORIGINAL_HOST.equals(regionalProfile) ? coordinates + "]" : coordinates + ", regionalProfile=" + regionalProfile + "]";
        }
    }

    /** Lists must enumerate every exterior face, including corner cells' two faces. */
    public record Request(Domain domain, double precipitationWaterMetresPerYear,
                          double removableRockThicknessMetres, double depositPorosity,
                          SparseGlacialHistory.Parameters parameters,
                          SparseGlacialHistory.Physics physics,
                          List<SparseGlacialHistory.IceBoundary> boundaries,
                          List<SparseGlacialHistory.Epoch> epochs,
                          SparseLandscapeEvolution.Limits limits, String hypothesisEvidence) {
        public Request {
            if (boundaries != null) boundaries = List.copyOf(boundaries);
            if (epochs != null) epochs = List.copyOf(epochs);
        }
    }

    /** Failure exposes counters/reason only, never a partial terrain/history. */
    public record Result(Status status, String detail, long workConsumed, int acceptedSteps,
                         Completed completed) {
        public Result {
            Objects.requireNonNull(status); Objects.requireNonNull(detail);
            require((status == Status.COMPLETE) == (completed != null), "Atomic result required");
        }
    }

    /** A numerical bed-applicability survey, NOT ice occupancy or a glacier boundary survey. */
    public record BedSurvey(Status status, Domain selected, double maximumBedSlope,
                            int sampledCells, long faceVisits) {
        public BedSurvey {
            Objects.requireNonNull(status);
            require((status == Status.COMPLETE) == (selected != null), "Atomic bed selection required");
        }
    }

    /**
     * Sample one fixed bounded window once, then rank its fixed-size subwindows by
     * their steepest internal cardinal bed face. The one-cell exterior halo supplies
     * the bare-bed datum for margins; actual ice-surface slopes are checked by the
     * solver as ice evolves. No solver is run here, no height is altered and no
     * search radius is retried.
     */
    public static BedSurvey surveyBed(Domain window, int width, int depth,
                                      double maximumBedSlope, BooleanSupplier cancelled) {
        return surveyBed(window, width, depth, maximumBedSlope, null, cancelled);
    }

    /**
     * Rank the same fixed subwindows using internal faces AND every exterior
     * bare-bed face of a proposed ice-free margin. The land-obstacle mode uses
     * only outward downhill bed slopes at exterior faces; its higher bare-bed
     * faces may become exposed as ice rises and are still checked by the solver.
     * This is a geometric filter,
     * not evidence of a past glacier or approval of subsequent ice evolution.
     * Ice thickness and the evolving ice-surface slopes remain solver checks.
     */
    public static BedSurvey surveyIceFreeMarginBed(Domain window, int width, int depth,
                                                   double maximumBedSlope,
                                                   SparseGlacialHistory.IceBoundaryMode mode,
                                                   BooleanSupplier cancelled) {
        if (mode == null || !mode.isIceFreeMargin())
            return new BedSurvey(Status.REJECTED, null, -1, 0, 0);
        return surveyBed(window, width, depth, maximumBedSlope, mode, cancelled);
    }

    private static BedSurvey surveyBed(Domain window, int width, int depth,
                                       double maximumBedSlope, SparseGlacialHistory.IceBoundaryMode marginMode,
                                       BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled);
            return PlanningCancellation.run(cancelled, () -> {
                Objects.requireNonNull(window);
                require(width >= 2 && depth >= 2 && width <= window.width() - 2
                                && depth <= window.depth() - 2,
                        "Candidate and one exterior bed cell must fit the fixed survey window");
                require(Double.isFinite(maximumBedSlope) && maximumBedSlope > 0 && maximumBedSlope <= .3,
                        "Survey cannot relax the shallow bed-face bound");
                var relief = window.inheritedRelief();
                double[] bed = new double[window.width() * window.depth()];
                int size = window.cellSizeMetres();
                for (int z = 0; z < window.depth(); z++) {
                    PlanningCancellation.checkpoint();
                    for (int x = 0; x < window.width(); x++)
                        bed[z * window.width() + x] = relief.elevation(
                                (window.minGridX() + x + .5) * size,
                                (window.minGridZ() + z + .5) * size);
                }
                long visits = 0;
                double best = Double.POSITIVE_INFINITY;
                Domain selected = null;
                for (int z = 1; z <= window.depth() - depth - 1; z++) {
                    for (int x = 1; x <= window.width() - width - 1; x++) {
                        PlanningCancellation.checkpoint();
                        double steepest = 0;
                        for (int dz = 0; dz < depth; dz++) for (int dx = 0; dx < width; dx++) {
                            int i = (z + dz) * window.width() + x + dx;
                            if (dx + 1 < width) {
                                if (visits == MAX_SURVEY_FACE_VISITS)
                                    return new BedSurvey(Status.WORK_BUDGET, null, -1, bed.length, visits);
                                visits++;
                                steepest = Math.max(steepest, Math.abs(bed[i + 1] - bed[i]) / size);
                            }
                            if (dz + 1 < depth) {
                                if (visits == MAX_SURVEY_FACE_VISITS)
                                    return new BedSurvey(Status.WORK_BUDGET, null, -1, bed.length, visits);
                                visits++;
                                steepest = Math.max(steepest, Math.abs(bed[i + window.width()] - bed[i]) / size);
                            }
                            if (marginMode != null) for (Side side : Side.values()) {
                                int ox = dx + side.dx, oz = dz + side.dz;
                                if (ox >= 0 && ox < width && oz >= 0 && oz < depth) continue;
                                if (visits == MAX_SURVEY_FACE_VISITS)
                                    return new BedSurvey(Status.WORK_BUDGET, null, -1, bed.length, visits);
                                visits++;
                                int outside = (z + oz) * window.width() + x + ox;
                                double slope = (bed[i] - bed[outside]) / size;
                                steepest = Math.max(steepest,
                                        marginMode == SparseGlacialHistory.IceBoundaryMode.ICE_FREE_LAND_MARGIN
                                                ? slope : Math.abs(slope));
                            }
                        }
                        if (steepest < best) {
                            best = steepest;
                            selected = new Domain(window.seed(), window.minGridX() + x,
                                    window.minGridZ() + z, width, depth, size, window.regionalProfile());
                        }
                    }
                }
                return new BedSurvey(best <= maximumBedSlope ? Status.COMPLETE : Status.UNSUPPORTED,
                        best <= maximumBedSlope ? selected : null, best, bed.length, visits);
            });
        } catch (PlanningCancellation.Cancelled stopped) {
            return new BedSurvey(Status.CANCELLED, null, -1, 0, 0);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return new BedSurvey(Status.REJECTED, null, -1, 0, 0);
        }
    }

    /** Constructor is private: accepted geometry can only come from a complete execution. */
    public static final class Completed {
        private final Domain domain;
        private final SparseLandscapeEvolution.Mesh mesh;
        private final SparseGlacialHistory.Result history;
        private Completed(Domain domain, SparseLandscapeEvolution.Mesh mesh, SparseGlacialHistory.Result history) {
            history.requireComplete(); this.domain = domain; this.mesh = mesh; this.history = history;
        }
        public Domain domain() { return domain; }
        public String sourceIdentity() { return domain.sourceIdentity(); }
        public String fingerprint() { return history.fingerprint(); }
        /** Prepare once per accepted finite history, outside the column sampling path. */
        public S2DeglaciatedGround reconstructRetreatedGround() {
            return new S2DeglaciatedGround(this);
        }
        /** Execute one day on the fully retreated control mesh. Historical meltwater remains parked. */
        public SparseLandscapeEvolution.Result reworkTillByRain(double precipitationMultiplier) {
            require(Double.isFinite(precipitationMultiplier) && precipitationMultiplier >= 0
                    && precipitationMultiplier <= 365.25, "Rainfall multiplier outside one-day experiment");
            if (!mesh.nodes().getFirst().parameters().equals(TILL_RUNOFF))
                throw new IllegalStateException("Runoff parameters must be bound before glaciation");
            double day = 1.0 / 365.25;
            var pulse = new SparseLandscapeEvolution.Epoch("post-retreat-till-rain-v1", day,
                    precipitationMultiplier, Set.of(SparseLandscapeEvolution.Process.STREAM_SEDIMENT_REWORKING));
            var limits = new SparseLandscapeEvolution.Limits(mesh.nodes().size(), mesh.edges().size(),
                    16, MAX_WORK, day, day / 1024, .2, 1e-10);
            var checkpoint = history.checkpoint();
            var result = SparseLandscapeEvolution.evolve(mesh, checkpoint, checkpoint.fingerprint(),
                    new SparseLandscapeEvolution.Plan(List.of(pulse), limits));
            result.requireComplete();
            return result;
        }
        public S2DeglaciatedGround.RainCover reconstructRainReworkedGround(double precipitationMultiplier) {
            return S2DeglaciatedGround.reconstructRainCover(this, precipitationMultiplier);
        }

        public SparseLandscapeEvolution.Mesh inheritedMesh() { return mesh; }
        public SparseGlacialHistory.Result history() { return history; }
        public SparseGlacialHistory.NodeState cell(int gridX, int gridZ) {
            require(gridX >= domain.minGridX() && gridX < (long) domain.minGridX() + domain.width()
                    && gridZ >= domain.minGridZ() && gridZ < (long) domain.minGridZ() + domain.depth(),
                    "Cell is outside completed domain");
            return history.node(cellId(gridX, gridZ));
        }
    }

    public static String cellId(int gridX, int gridZ) { return gridX + ":" + gridZ; }
    public static String portId(int gridX, int gridZ, Side side) {
        return cellId(gridX, gridZ) + "/" + Objects.requireNonNull(side).name();
    }

    public static Result evaluate(Request request, BooleanSupplier cancelled) {
        return evaluate(request, false, null, cancelled);
    }

    /** Bind runoff constitutive parameters into the original mesh identity before running the ice history. */
    public static Result preparePostRetreatRunoff(Request request, BooleanSupplier cancelled) {
        return evaluate(request, true, null, cancelled);
    }

    public static Result preparePostRetreatRunoff(Request request, RainOutlet outlet, BooleanSupplier cancelled) {
        return evaluate(request, true, Objects.requireNonNull(outlet), cancelled);
    }

    private static Result evaluate(Request request, boolean postRetreatRunoff, RainOutlet outlet, BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled, "Cancellation supplier required");
            return PlanningCancellation.run(cancelled, () -> execute(request, postRetreatRunoff, outlet));
        } catch (PlanningCancellation.Cancelled stopped) {
            return new Result(Status.CANCELLED, "Cancelled; no terrain published", 0, 0, null);
        } catch (IllegalArgumentException | NullPointerException invalid) {
            return new Result(Status.REJECTED, String.valueOf(invalid.getMessage()), 0, 0, null);
        }
    }

    private static Result execute(Request r, boolean postRetreatRunoff, RainOutlet outlet) {
        validate(r);
        Domain d = r.domain();
        int size = d.cellSizeMetres(); double area = (double) size * size;
        var relief = d.inheritedRelief();
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        var borderNodes = new HashSet<String>();
        var boundaryById = new HashMap<String, SparseGlacialHistory.IceBoundary>();
        for (var b : r.boundaries()) {
            require(b != null && boundaryById.put(b.portId(), b) == null, "Duplicate exterior ice face");
            require(b.faceWidthMetres() == size, "Exterior face width must match the square cell");
        }
        if (outlet != null) require(boundaryById.containsKey(outlet.portId()), "Rain outlet must identify a declared exterior face");
        String contract = VERSION + "/" + d;
        var context = new SparseLandscapeEvolution.Context(VERSION, d.sourceIdentity(),
                "conditional-palaeoclimate", contract, TallWorldSpec.scientificBareRock());
        for (int z = d.minGridZ(); z < d.minGridZ() + d.depth(); z++) {
            PlanningCancellation.checkpoint();
            for (int x = d.minGridX(); x < d.minGridX() + d.width(); x++) {
                double cx = (x + .5) * size, cz = (z + .5) * size;
                double bed = relief.elevation(cx, cz);
                require(r.removableRockThicknessMetres() <= bed - context.world().naturalMinY(),
                        "Declared removable rock exceeds inherited column support");
                var node = new SparseLandscapeEvolution.Node(cellId(x, z), cx, cz, area, bed, 0,
                        r.depositPorosity(), r.precipitationWaterMetresPerYear(), postRetreatRunoff ? .65 : 0,
                        postRetreatRunoff ? TILL_RUNOFF : INERT);
                nodes.add(node);
                if (x + 1 < d.minGridX() + d.width())
                    edges.add(new SparseLandscapeEvolution.Edge(node.id() + "/east", node.id(), cellId(x + 1, z), size, size));
                if (z + 1 < d.minGridZ() + d.depth())
                    edges.add(new SparseLandscapeEvolution.Edge(node.id() + "/south", node.id(), cellId(x, z + 1), size, size));
                for (Side side : Side.values()) {
                    int ox = x + side.dx, oz = z + side.dz;
                    if (ox >= d.minGridX() && ox < d.minGridX() + d.width()
                            && oz >= d.minGridZ() && oz < d.minGridZ() + d.depth()) continue;
                    String id = portId(x, z, side);
                    var b = boundaryById.remove(id);
                    require(b != null, "Missing explicit exterior ice face: " + id);
                    borderNodes.add(node.id());
                    var outside = new SparseLandscapeEvolution.Endpoint(cellId(ox, oz), (ox + .5) * size, (oz + .5) * size);
                    double outsideBed = relief.elevation(outside.xMetres(), outside.zMetres());
                    if (outlet != null && id.equals(outlet.portId())) {
                        // Require a measured descent through this face and a second exterior station.
                        // This is a finite free-outflow hypothesis, not a catchment or a sea-level datum.
                        double nextX = outside.xMetres() + side.dx * size;
                        double nextZ = outside.zMetres() + side.dz * size;
                        require(Math.abs(nextX) <= 30_000_000 && Math.abs(nextZ) <= 30_000_000,
                                "Rain outlet support outside world coordinates");
                        double nextBed = relief.elevation(nextX, nextZ);
                        require(bed > outsideBed && outsideBed > nextBed, "Rain outlet lacks two descending inherited reaches");
                        String support = "Conditional free outflow over two inherited reaches; downstream bed at "
                                + nextX + "," + nextZ + "=" + nextBed;
                        ports.add(new SparseLandscapeEvolution.BoundaryPort(id, contract, support, node.endpoint(), outside,
                                SparseLandscapeEvolution.BoundaryMode.SUPPORTED, outsideBed, 0,
                                true, true, 0, 0, TILL_RUNOFF.transportConcentration()));
                        continue;
                    }
                    var mode = b.mode() == SparseGlacialHistory.IceBoundaryMode.UNKNOWN
                            ? SparseLandscapeEvolution.BoundaryMode.UNKNOWN : SparseLandscapeEvolution.BoundaryMode.NO_FLUX;
                    ports.add(new SparseLandscapeEvolution.BoundaryPort(id, contract,
                            "Ground/water exchange disabled by experiment; not inferred from ice: " + r.hypothesisEvidence(),
                            node.endpoint(), outside, mode,
                            outsideBed, 0, false, false, 0, 0, 0));
                }
            }
        }
        require(boundaryById.isEmpty(), "Foreign or non-exterior ice face");
        PlanningCancellation.checkpoint();
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, borderNodes, ports,
                "Disjoint half-open square supports; midpoint bed; area=" + area, true,
                "All rectangle exterior faces enumerated; physical conditions are explicit hypotheses");
        var cells = new ArrayList<SparseGlacialHistory.Cell>();
        for (var node : mesh.nodes()) cells.add(new SparseGlacialHistory.Cell(node.id(), 0,
                r.removableRockThicknessMetres(), r.parameters(), r.hypothesisEvidence()));
        var plan = new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions(mesh.fingerprint(),
                r.hypothesisEvidence(), cells), r.physics(), r.boundaries(), r.epochs(), r.limits());
        var history = SparseGlacialHistory.evolve(mesh, plan);
        PlanningCancellation.checkpoint();
        if (history.status() != SparseGlacialHistory.Status.COMPLETE) {
            Status status = switch (history.unknownReason()) {
                case WORK_EXHAUSTED, STEP_EXHAUSTED -> Status.WORK_BUDGET;
                default -> Status.UNSUPPORTED;
            };
            return new Result(status, history.unknownReason() + ": " + history.detail(),
                    history.workConsumed(), history.acceptedSteps(), null);
        }
        return new Result(Status.COMPLETE, "Conditional inherited-bed history; not natural-glacier or world approval",
                history.workConsumed(), history.acceptedSteps(), new Completed(d, mesh, history));
    }

    private static void validate(Request r) {
        Objects.requireNonNull(r); Domain d = Objects.requireNonNull(r.domain());
        Objects.requireNonNull(r.parameters()); Objects.requireNonNull(r.physics());
        Objects.requireNonNull(r.boundaries()); Objects.requireNonNull(r.epochs());
        var limits = Objects.requireNonNull(r.limits());
        require(r.hypothesisEvidence() != null && !r.hypothesisEvidence().isBlank(), "Explicit hypothesis required");
        require(Double.isFinite(r.precipitationWaterMetresPerYear()) && r.precipitationWaterMetresPerYear() >= 0
                && Double.isFinite(r.removableRockThicknessMetres()) && r.removableRockThicknessMetres() >= 0,
                "Invalid precipitation or finite rock support");
        require(Double.isFinite(r.depositPorosity()) && r.depositPorosity() >= 0 && r.depositPorosity() < 1,
                "Invalid deposit porosity");
        int n = d.width() * d.depth(), p = 2 * (d.width() + d.depth());
        int e = (d.width() - 1) * d.depth() + (d.depth() - 1) * d.width();
        require(r.boundaries().size() == p, "Every exterior face must be declared exactly once");
        require(!r.epochs().isEmpty() && r.epochs().size() <= MAX_EPOCHS, "Too many climate epochs");
        require(limits.maximumNodes() >= n && limits.maximumNodes() <= MAX_CELLS
                && limits.maximumEdges() >= e + p && limits.maximumEdges() <= 4 * MAX_CELLS,
                "Invalid node/face resource bounds");
        require(limits.maximumSteps() <= MAX_STEPS && limits.maximumWork() <= MAX_WORK,
                "Execution exceeds hard resource bounds");
        // Budget retained audit records as well as CPU visits, before allocating history.
        require((8L * n + 4L * (e + p)) * limits.maximumSteps() <= MAX_TRANSFER_BOUND,
                "Retained transfer history exceeds hard memory bound");
        require(r.boundaries().stream().allMatch(b -> b.sourceIceCubicMetres() == 0
                && b.deliveryIceCubicMetresPerYear() == 0), "This climate-from-zero scenario cannot import prescribed ice");
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new IllegalArgumentException(detail);
    }
}
