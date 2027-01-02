package com.geolab.worldgen.v6.mainbatch;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.spi.ContactTransitionOperators;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;

/**
 * Global halo-invariant mesoscale ridge and valley geometry with catchment-weighted provenance
 * and bounded compact-support summit nuclei.
 *
 * <p>Uses an irregular jittered summit nucleus lattice (cell spacing {@code 600m}, jitter
 * {@code [0.26, 0.74]}, guaranteeing minimum inter-summit separation {@code >= 312m} and minimum
 * distance to nuclei outside the {@code 3x3} stencil {@code >= 756m}). Every kernel (massif pedestals
 * {@code <= 540m}, summit crowns {@code <= 388m}, divide chords
 * {@code <= 152m < 156m}, and cirque armchair bowls {@code <= 154m < 156m}) vanishes smoothly to
 * identically {@code 0.0} strictly inside the active stencil. Format 6 composes elongated cirques
 * across that stencil instead of truncating each cirque at the nearest-nucleus Voronoi boundary.
 * Overlapping massif and arête lifts
 * combine via a smooth {@code L^6} norm, eliminating Voronoi cell-switching tears across all
 * {@code 512m} and {@code 2048m} boundaries while preserving unflattened sharp horn apices
 * (zero {@code Math.tanh}).</p>
 */
public final class TectonicSkeletonExtractor {
    public static final int NUCLEUS_GRID_M = RegionalLandscape.MASSIF_SPACING;

    private static final double PEDESTAL_RADIUS_M = 540.0;
    private static final double CHORD_HALF_WIDTH_M = 152.0;
    private static final double WEIGHT_RADIUS_M = 700.0;
    private static final int ROCK_TYPE_COUNT = ScientificRockType.values().length;
    private static final ThreadLocal<SampleScratch> THREAD_SCRATCH = ThreadLocal.withInitial(SampleScratch::new);

    public enum Geometry {
        ORIGINAL, REVISED, SCULPTED, VALLEY, DIVERSE, STRUCTURAL, CIRQUE_BASINS;

        public static Geometry forWorld(V6WorldIdentity id) {
            if (id.usesCirqueBasins()) return CIRQUE_BASINS;
            if (id.usesStructuralCrownErosion()) return STRUCTURAL;
            if (id.usesDiverseAlpineGeometry()) return DIVERSE;
            if (id.usesValleyFacets()) return VALLEY;
            if (id.usesSculptedCrowns()) return SCULPTED;
            return id.usesRevisedTerrain() ? REVISED : ORIGINAL;
        }
    }

    public record SkeletonSample(
            double summitElevationM,
            double valleyFloorBaseM,
            double distToSummitM,
            double ridgeCrestAffinity,
            double colSaddleAffinity,
            double cirqueBowlAffinity,
            double cirqueSpillSillM,
            boolean cirqueTarnEligible,
            int cirqueOpeningCount,
            double cirqueOpeningAzimuthRad,
            double cirqueOuterReachM,
            double cirqueElongation,
            double cirqueOverdeepeningM,
            double troughCrossDistM,
            double troughHalfWidthM,
            double longitudinalProgress01,
            double longitudinalSlope,
            double supraElaIceSupply,
            double hangingTributaryAffinity,
            double hangingDropM,
            double aspectAngleRad,
            int multiCirqueFacetCount,
            double primarySummitX,
            double primarySummitZ,
            LithologyProvenanceVector upstreamProvenance,
            RegionalEvidence region
    ) {}

    public record RegionalEvidence(RegionalLandscape.History history, int erodedSides,
                                   boolean opposedHeadwalls, double inheritedScour, ValleyNetwork.Profile valley) {}

    public enum BedEnd { REGIONAL_MINIMUM, OBSTRUCTED, LIMIT }
    public record BedTrace(ValleyNetwork.Node end, double lengthM, BedEnd status) {}

    /** Verify the regional candidate against the inherited bed at each node.
     * This read-only survey does not carve water through an intervening sill. */
    public static BedTrace traceBed(FoundationFieldBus bus, ValleyNetwork.Node start, int limit) {
        if (limit < 1 || limit > 512) throw new IllegalArgumentException("Trace length outside 1..512");
        var network = RegionalLandscape.from(bus).network();
        var node = start;
        double length = 0;
        double bed = evaluateBedrockElevationOnly(bus, node.worldX(), node.worldZ(), Geometry.CIRQUE_BASINS);
        for (int i = 0; i < limit && !node.sink(); i++) {
            var next = network.node(node.nextX(), node.nextZ());
            double downstream = evaluateBedrockElevationOnly(bus, next.worldX(), next.worldZ(), Geometry.CIRQUE_BASINS);
            if (downstream >= bed) return new BedTrace(node, length, BedEnd.OBSTRUCTED);
            length += node.lengthM();
            node = next;
            bed = downstream;
        }
        return new BedTrace(node, length, node.sink() ? BedEnd.REGIONAL_MINIMUM : BedEnd.LIMIT);
    }

    public enum SummitStyle {
        BROAD_CAP, NARROW_MONOLITH, STOCKY_POLYHEDRAL, ASYMMETRIC, SYMMETRIC
    }

    public record SampledTerrainPoint(
            SkeletonSample skeleton, double continuousBedrockElevationM, SummitStyle summitStyle,
            CirqueErosion.Site cirqueSite, double cirqueCutM) {
        public SampledTerrainPoint(SkeletonSample skeleton, double elevationM, SummitStyle style) {
            this(skeleton, elevationM, style, null, 0.0);
        }
    }

    private record Nucleus(
            int cellX,
            int cellZ,
            double x,
            double z,
            double peakElevationM,
            double valleyBaseM,
            double effectiveReliefM,
            double localElaM,
            RegionalLandscape.History history,
            RegionalLandscape.Massif massif,
            int facetCount,
            int cirqueCount,
            double spokePhaseRad,
            double cirquePhaseRad,
            double cirqueAxisRad,
            double cirqueOuterReachM,
            double cirqueElongation,
            double cirqueDepthM,
            double cirqueSnowErosion,
            double cirqueHardness,
            double cirqueWindAzimuthRad,
            double cirqueWindStrength,
            double crownAngularWarp,
            double crownToeFactor,
            double tarnSillM,
            boolean tarnImpermeable,
            double thrustProximity,
            ScientificRockType summitRock,
            ScientificRockType wallRock,
            double wallUcsMpa,
            double beddingDipDeg,
            double jointDipDeg,
            SummitStyle summitStyle,
            double crownRadiusM,
            double crownShare,
            double capShoulderM,
            double apexGrade,
            double gradeExcess,
            double jointX,
            double jointZ,
            double erosionAzimuthRad,
            double erosionAsymmetry
    ) {}

    private record Sites(Nucleus nucleus, List<CirqueErosion.Site> forms) {}

    private static final class SampleScratch {
        // An 8x8 direct-mapped cache covers the 3x3 stencil and nearby chunk/domain queries.
        private final Nucleus[] nuclei = new Nucleus[64];
        private final Sites[] sites = new Sites[64];
        private final int[] erodedSides = new int[64];
        private CirqueErosion.Site currentSite;
        private double cirqueCutM;
        private final Nucleus[] stencil = new Nucleus[9];
        private final double[] distances = new double[9];
        private final double[] cirqueAffinities = new double[9];
        private final double[] cirqueInfluences = new double[9];
        private final double[] cirqueReaches = new double[9];
        private final double[] cirqueElongations = new double[9];
        private final double[] cirqueDepths = new double[9];
        private final double[] cirqueAzimuths = new double[9];
        private final double[] provenanceWeights = new double[ROCK_TYPE_COUNT];
        private WeakReference<FoundationFieldBus> owner = new WeakReference<>(null);
        private boolean revisedGeometry;
        private boolean sculptedCrowns;
        private boolean diverseAlpineGeometry;
        private boolean inUse;
        private SkeletonSample skeleton;
        private SummitStyle summitStyle;
        private double currentCirqueReachM;
        private double currentCirqueElongation;
        private double currentCirqueDepthM;
        private double currentCirqueAzimuthRad;

        void prepare(FoundationFieldBus bus, boolean revised, boolean sculpted, boolean diverse) {
            if (owner.get() != bus || revisedGeometry != revised || sculptedCrowns != sculpted
                    || diverseAlpineGeometry != diverse) {
                owner = new WeakReference<>(bus);
                revisedGeometry = revised;
                sculptedCrowns = sculpted;
                diverseAlpineGeometry = diverse;
                Arrays.fill(nuclei, null);
                Arrays.fill(sites, null);
            }
        }

        List<CirqueErosion.Site> sitesAt(FoundationFieldBus bus, Nucleus nucleus) {
            int slot = ((nucleus.cellX() & 7) << 3) | (nucleus.cellZ() & 7);
            var existing = sites[slot];
            if (existing == null || existing.nucleus() != nucleus) {
                existing = new Sites(nucleus, planCirques(bus, nucleus));
                sites[slot] = existing;
            }
            return existing.forms();
        }

        Nucleus nucleusAt(FoundationFieldBus bus, long seed, int cellX, int cellZ) {
            int slot = ((cellX & 7) << 3) | (cellZ & 7);
            Nucleus cached = nuclei[slot];
            if (cached == null || cached.cellX() != cellX || cached.cellZ() != cellZ) {
                cached = resolveNucleus(bus, seed, cellX, cellZ, revisedGeometry, sculptedCrowns,
                        diverseAlpineGeometry);
                nuclei[slot] = cached;
                erodedSides[slot] = -1;
            }
            return cached;
        }

        int headwalls(Nucleus n, long seed) {
            if (n.cirqueCount() == 0) return 0;
            int slot = ((n.cellX() & 7) << 3) | (n.cellZ() & 7);
            if (erodedSides[slot] >= 0) return erodedSides[slot];
            // Count separated lobes of the actual erosion kernel on a ring, not crown facets.
            int count = 0;
            boolean last = false;
            for (int i = 0; i <= 48; i++) {
                double a = (i % 48) * Math.PI / 24;
                double affinity = cirqueAffinity(n, seed, 176 * Math.cos(a), 176 * Math.sin(a), this);
                double cut = currentCirqueDepthM * affinity * (0.66 + 0.34 * affinity);
                boolean wall = affinity >= 0.46 && cut >= 18;
                if (i > 0 && wall && !last) count++;
                last = wall;
            }
            return erodedSides[slot] = Math.min(count, n.cirqueCount());
        }

        boolean opposedHeadwalls(Nucleus n, long seed, double bearing) {
            if (headwalls(n, seed) < 2) return false;
            // Both sides of this particular spur must face excavated sectors.
            // Reject a ray down a hollow even if the massif has several bowls.
            double centre = cutOnRing(n, seed, bearing);
            if (centre >= 18) return false;
            for (int side = -1; side <= 1; side += 2) {
                double flank = 0;
                for (int step = 2; step <= 10; step++) {
                    flank = Math.max(flank, cutOnRing(n, seed, bearing + side * step * Math.PI / 24));
                    if (flank >= centre + 18) break;
                }
                if (flank < centre + 18) return false;
            }
            return true;
        }

        private double cutOnRing(Nucleus n, long seed, double angle) {
            double a = cirqueAffinity(n, seed, 176 * Math.cos(angle), 176 * Math.sin(angle), this);
            return currentCirqueDepthM * a * (0.66 + 0.34 * a);
        }
    }

    private static final int[][] HORIZONTAL_CHORD_PAIRS = {
            {0, 1}, {1, 2},
            {3, 4}, {4, 5},
            {6, 7}, {7, 8}
    };

    private static final int[][] VERTICAL_CHORD_PAIRS = {
            {0, 3}, {3, 6},
            {1, 4}, {4, 7},
            {2, 5}, {5, 8}
    };

    private TectonicSkeletonExtractor() {}

    public static SkeletonSample sampleAt(FoundationFieldBus bus, int worldX, int worldZ) {
        return sampleAt(bus, worldX, worldZ, false);
    }

    public static SkeletonSample sampleAt(FoundationFieldBus bus, int worldX, int worldZ, boolean revisedGeometry) {
        return sampleAt(bus, worldX, worldZ, revisedGeometry ? Geometry.REVISED : Geometry.ORIGINAL);
    }

    public static SkeletonSample sampleAt(
            FoundationFieldBus bus, int worldX, int worldZ, Geometry geometry
    ) {
        SampleScratch scratch = acquireScratch();
        try {
            evaluate(bus, worldX, worldZ, true, geometry, scratch);
            return scratch.skeleton;
        } finally {
            releaseScratch(scratch);
        }
    }

    public static double evaluateBedrockElevationOnly(FoundationFieldBus bus, int worldX, int worldZ) {
        return evaluateBedrockElevationOnly(bus, worldX, worldZ, false);
    }

    public static double evaluateBedrockElevationOnly(
            FoundationFieldBus bus, int worldX, int worldZ, boolean revisedGeometry
    ) {
        return evaluateBedrockElevationOnly(bus, worldX, worldZ, revisedGeometry ? Geometry.REVISED : Geometry.ORIGINAL);
    }

    public static double evaluateBedrockElevationOnly(
            FoundationFieldBus bus, int worldX, int worldZ, Geometry geometry
    ) {
        SampleScratch scratch = acquireScratch();
        try {
            return evaluate(bus, worldX, worldZ, false, geometry, scratch);
        } finally {
            releaseScratch(scratch);
        }
    }

    public static SampledTerrainPoint evaluatePoint(FoundationFieldBus bus, int worldX, int worldZ) {
        return evaluatePoint(bus, worldX, worldZ, false);
    }

    public static SampledTerrainPoint evaluatePoint(
            FoundationFieldBus bus, int worldX, int worldZ, boolean revisedGeometry
    ) {
        return evaluatePoint(bus, worldX, worldZ, revisedGeometry ? Geometry.REVISED : Geometry.ORIGINAL);
    }

    public static SampledTerrainPoint evaluatePoint(
            FoundationFieldBus bus, int worldX, int worldZ, Geometry geometry
    ) {
        SampleScratch scratch = acquireScratch();
        try {
            double elevationM = evaluate(bus, worldX, worldZ, true, geometry, scratch);
            return new SampledTerrainPoint(scratch.skeleton, elevationM, scratch.summitStyle,
                    scratch.currentSite, scratch.cirqueCutM);
        } finally {
            releaseScratch(scratch);
        }
    }

    /** Deterministic inventory for survey and verification, independent of loaded chunks. */
    public static List<CirqueErosion.Site> cirquesInCell(FoundationFieldBus bus, int cellX, int cellZ) {
        var scratch = acquireScratch();
        try {
            scratch.prepare(bus, true, true, true);
            return scratch.sitesAt(bus, scratch.nucleusAt(bus, bus.worldSeed(), cellX, cellZ));
        } finally {
            releaseScratch(scratch);
        }
    }

    private static List<CirqueErosion.Site> planCirques(FoundationFieldBus bus, Nucleus n) {
        if (n.cirqueCount() == 0) return List.of();
        double[] openings = new double[n.cirqueCount()];
        double period = 2.0 * Math.PI / n.cirqueCount();
        for (int i = 0; i < openings.length; i++) {
            double bearing = n.cirquePhaseRad() + (i + 0.5) * period;
            double offset = 0.28 * period * (cirqueSectorNoise(n, bus.worldSeed(), i) - 0.5)
                    + 0.10 * Math.sin(bearing - n.cirqueAxisRad());
            openings[i] = bearing + offset - 0.15 * Math.sin((2 * i + 1) * period + n.crownAngularWarp());
        }

        // A separate scratch buffer reads the inherited terrain. No call below can plan another basin.
        var base = new SampleScratch();
        return CirqueErosion.choose(bus, new CirqueErosion.Inherited() {
            @Override public CirqueErosion.Flank at(int x, int z) {
                double bed = evaluate(bus, x, z, true, Geometry.CIRQUE_BASINS, base, false);
                double next = Double.POSITIVE_INFINITY;
                for (int i = 0; i < base.stencil.length; i++) {
                    var other = base.stencil[i];
                    if (other.cellX() != n.cellX() || other.cellZ() != n.cellZ()) {
                        next = Math.min(next, base.distances[i]);
                    }
                }
                return new CirqueErosion.Flank(base.skeleton, bed, next - base.skeleton.distToSummitM());
            }

            @Override public double height(int x, int z) {
                return evaluate(bus, x, z, false, Geometry.CIRQUE_BASINS, base, false);
            }
        }, n.x(), n.z(), openings, n.cirqueSnowErosion());
    }

    private static SampleScratch acquireScratch() {
        SampleScratch scratch = THREAD_SCRATCH.get();
        if (scratch.inUse) {
            scratch = new SampleScratch();
        }
        scratch.inUse = true;
        return scratch;
    }

    private static void releaseScratch(SampleScratch scratch) {
        scratch.skeleton = null;
        scratch.inUse = false;
    }

    private static double evaluate(
            FoundationFieldBus bus, int worldX, int worldZ, boolean full, Geometry geometry, SampleScratch scratch
    ) {
        return evaluate(bus, worldX, worldZ, full, geometry, scratch, true);
    }

    private static double evaluate(
            FoundationFieldBus bus, int worldX, int worldZ, boolean full, Geometry geometry, SampleScratch scratch,
            boolean includeShoulder
    ) {
        java.util.Objects.requireNonNull(geometry, "terrain geometry");
        boolean revisedGeometry = geometry != Geometry.ORIGINAL;
        boolean basins = geometry == Geometry.CIRQUE_BASINS;
        boolean structuralCrownErosion = basins || geometry == Geometry.STRUCTURAL;
        boolean diverseAlpineGeometry = structuralCrownErosion || geometry == Geometry.DIVERSE;
        boolean sculptedCrowns = diverseAlpineGeometry || geometry == Geometry.SCULPTED || geometry == Geometry.VALLEY;
        scratch.currentSite = null;
        scratch.cirqueCutM = 0.0;
        scratch.prepare(bus, revisedGeometry, sculptedCrowns, diverseAlpineGeometry);
        long seed = bus.worldSeed();
        var localCrust = bus.crustAt(worldX, worldZ);
        var localStress = bus.stressAt(worldX, worldZ);
        var localMagma = bus.magmaAt(worldX, worldZ);

        int baseCellX = Math.floorDiv(worldX, NUCLEUS_GRID_M);
        int baseCellZ = Math.floorDiv(worldZ, NUCLEUS_GRID_M);

        Nucleus[] stencil = scratch.stencil;
        double[] dists = scratch.distances;
        Nucleus n1 = null;
        double d1 = Double.POSITIVE_INFINITY;
        double d2 = Double.POSITIVE_INFINITY;
        double d3 = Double.POSITIVE_INFINITY;

        int idx = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int cxOff = -1; cxOff <= 1; cxOff++) {
                Nucleus cand = scratch.nucleusAt(bus, seed, baseCellX + cxOff, baseCellZ + dz);
                double dist = Math.hypot(worldX - cand.x(), worldZ - cand.z());
                stencil[idx] = cand;
                dists[idx] = dist;
                idx++;
                if (dist < d1) {
                    d3 = d2;
                    d2 = d1;
                    d1 = dist;
                    n1 = cand;
                } else if (dist < d2) {
                    d3 = d2;
                    d2 = dist;
                } else if (dist < d3) {
                    d3 = dist;
                }
            }
        }

        RegionalLandscape region = RegionalLandscape.from(bus);
        var valley = region == null ? null : region.network().profile(worldX, worldZ);
        double longitudinalProgress01, longitudinalSlope, valleyFloorBaseM;
        if (valley != null) {
            longitudinalProgress01 = valley.progress();
            longitudinalSlope = Math.min(1.5, valley.grade());
            valleyFloorBaseM = localCrust.isostaticBaseElevationM() + 50.0 - valley.incision()
                    - 98 * longitudinalProgress01;
        } else {
            // 1. Globally C2 longitudinal valley progress [0.0, 0.98] & regional valley floor base
            double outletField = V6DeterministicHash.fbm2D(
                    seed ^ 0x8812_34AAL, worldX / 820.0, worldZ / 820.0, 2, 2.0, 0.5);
            double rawOutlet01 = V6DeterministicHash.smoothRamp(-0.34, 0.34, outletField);
            double headwaterPull = 1.0 - V6DeterministicHash.smoothRamp(55.0, 235.0, d1);
            longitudinalProgress01 = V6DeterministicHash.clamp(
                    rawOutlet01 * (1.0 - 0.65 * headwaterPull), 0.0, 0.98);

            double valleyWaveM = 40.0 * V6DeterministicHash.fbm2D(
                    seed ^ 0x4A11_E701L, worldX / 960.0, worldZ / 960.0, 2, 2.0, 0.5);
            valleyFloorBaseM = localCrust.isostaticBaseElevationM()
                    + 110.0 - 180.0 * longitudinalProgress01 + valleyWaveM;
            longitudinalSlope = V6DeterministicHash.clamp(
                    0.22 * (1.0 - longitudinalProgress01) + 0.016, 0.012, 0.30);
        }

        // 2. Smooth compactly-supported catchment weighting across all 9 stencil nuclei
        double weightSum = 0.0;
        double weightedSupraElaM = 0.0;
        double headwaterSupplySecondMoment = 0.0;
        double weightedRockStrength = 0.0;
        double weightedScour = 0;
        double weightedJointDip = 0.0;
        double[] rawProvWeights = scratch.provenanceWeights;
        if (full) Arrays.fill(rawProvWeights, 0.0);

        for (int i = 0; i < 9; i++) {
            double r = dists[i];
            if (r >= WEIGHT_RADIUS_M) continue;
            double w = 1.0 - V6DeterministicHash.smoothRamp(0.0, WEIGHT_RADIUS_M, r);
            double w2 = w * w;
            Nucleus ni = stencil[i];
            weightSum += w2;
            double localSupply = w2 * Math.max(0.0, ni.peakElevationM() - ni.localElaM());
            if (region != null) {
                localSupply *= ni.history().supply();
                weightedScour += w2 * ni.history().scour();
            }
            weightedSupraElaM += localSupply;
            if (revisedGeometry) headwaterSupplySecondMoment += localSupply * localSupply;
            if (revisedGeometry) {
                weightedRockStrength += w2 * ni.wallUcsMpa();
                weightedJointDip += w2 * ni.jointDipDeg();
            }
            if (full) {
                rawProvWeights[ni.summitRock().ordinal()] += 0.58 * w2;
                rawProvWeights[ni.wallRock().ordinal()] += 0.42 * w2;
            }
        }

        double meanSupraElaM = weightSum > 1e-9 ? (weightedSupraElaM / weightSum) : 0.0;
        double supraElaSupply = V6DeterministicHash.clamp(meanSupraElaM / 820.0, 0.0, 1.6);
        double inheritedScour = region == null ? 1 : weightedScour / Math.max(weightSum, 1e-9);

        // 3. Multi-nucleus radial arête spokes + compactly-supported connecting structural divide chords
        double maxSpokeRidge = 0.0;
        double innerSupport = 1e6, outerSupport = 1e6;
        double east = region == null ? 0 : region.warpX(worldX, worldZ);
        double south = region == null ? 0 : region.warpZ(worldX, worldZ);
        double sumLiftP6 = 0.0;
        double strikeAzimuth = localStress.principalAzimuthRad();

        for (int i = 0; i < 9; i++) {
            double r = dists[i];
            Nucleus ni = stencil[i];
            if (region != null) {
                double distance = ni.massif().radius(worldX - ni.x(), worldZ - ni.z(), east, south);
                // A weak shoulder should occupy less of the divide than a high, resistant summit.
                double margin = distance - 0.095 * Math.min(1350, ni.effectiveReliefM());
                outerSupport = Math.min(outerSupport, Math.max(margin, innerSupport));
                innerSupport = Math.min(innerSupport, margin);
                r = distance;
            }
            if (r >= PEDESTAL_RADIUS_M) continue;
            double theta = Math.atan2(worldZ - ni.z(), worldX - ni.x());

            double totalLift = Math.max(0.0, ni.peakElevationM() - valleyFloorBaseM);
            if (region!=null && region.relief()!=null) {
                // The relief sustainable above the valley depends on the exposed root
                // and on the width of the competent crown along this flank.
                double primary=Math.max(0,ni.peakElevationM()-ni.valleyBaseM());
                double flank=ni.crownRadiusM()*(1-ni.erosionAsymmetry()*Math.cos(theta-ni.erosionAzimuthRad()));
                double limit=primary+flank*V6DeterministicHash.smoothRamp(82,244,ni.wallUcsMpa());
                totalLift=Math.min(totalLift,Math.max(primary,limit));
            }
            double pedShare = revisedGeometry ? 1.0 - ni.crownShare() : 0.56;
            double pedLift = (pedShare * totalLift) * (1.0 - V6DeterministicHash.smoothRamp(24.0, PEDESTAL_RADIUS_M, r));

            double towerLift = 0.0;
            double towerAmp = (revisedGeometry ? ni.crownShare() : 0.44) * totalLift;
            double crownRadiusM = ni.crownRadiusM();
            if (revisedGeometry && ni.erosionAsymmetry() > 0.0) {
                // Windward headwall retreat narrows one flank and leaves a broader resistant flank.
                crownRadiusM *= 1.0 - ni.erosionAsymmetry() * Math.cos(theta - ni.erosionAzimuthRad());
            }
            if (ni.facetCount() <= 2) {
                if (r < crownRadiusM) {
                    // Broad beveled low-glaciation caprock summit dome
                    double capProfile = 1.0 - V6DeterministicHash.smoothRamp(ni.capShoulderM(), crownRadiusM, r);
                    towerLift = towerAmp * capProfile;
                }
            } else if (r < crownRadiusM) {
                double u = r / crownRadiusM;
                double facetAngle = theta - ni.spokePhaseRad();
                if (diverseAlpineGeometry) {
                    double secondHarmonic = structuralCrownErosion ? 0.24 : 0.16;
                    facetAngle += secondHarmonic * Math.sin(2.0 * facetAngle + ni.cirquePhaseRad())
                            + ni.crownAngularWarp() * Math.sin(3.0 * facetAngle + ni.cirqueAxisRad())
                            + (structuralCrownErosion
                                ? 0.07 * Math.sin(4.0 * facetAngle + ni.cirqueWindAzimuthRad()) : 0.0);
                }
                double spokeCos = Math.cos(ni.facetCount() * facetAngle);
                double oneMinusU = 1.0 - u;
                double toeFactor = diverseAlpineGeometry ? ni.crownToeFactor() : 0.7;
                double cone = oneMinusU * oneMinusU * (1.0 + toeFactor * u);
                // Scale facet sagitta O(r) away from apex so near-summit arcs never tear tangentially
                double apexFade = V6DeterministicHash.smoothRamp(22.0, 145.0, r);
                double flankAzimuth = revisedGeometry ? ni.spokePhaseRad() : strikeAzimuth;

                double irregularAspect = diverseAlpineGeometry
                        ? (structuralCrownErosion ? 0.13 : 0.055) * Math.cos(theta - ni.cirqueAxisRad())
                                + (structuralCrownErosion ? 0.10 : 0.045)
                                    * Math.sin(2.0 * theta + ni.cirquePhaseRad())
                        : 0.0;
                double spokeRelief = region != null ? 0.135 : structuralCrownErosion ? 0.20 : 0.12;
                double thrustRelief = region != null ? 0.105 : structuralCrownErosion ? 0.15 : 0.08;
                double azimuthMod = 1.0 + apexFade * (spokeRelief * spokeCos
                        + thrustRelief * ni.thrustProximity() * Math.cos(theta - flankAzimuth) + irregularAspect);
                if (region!=null && region.structural()) {
                    // Opposed cirques attack along joints. Gently dipping beds retain a
                    // bench on the dip slope; steeply jointed crowns split into buttresses.
                    double dx=worldX-ni.x(), dz=worldZ-ni.z();
                    double strike=dx*ni.jointX()+dz*ni.jointZ();
                    double normal=dz*ni.jointX()-dx*ni.jointZ();
                    double steep=V6DeterministicHash.smoothRamp(60,78,ni.jointDipDeg());
                    double attack=ni.cirqueSnowErosion()*steep;
                    double cleft=1-V6DeterministicHash.smoothRamp(1.5,15,Math.abs(normal+0.08*strike));
                    double back=V6DeterministicHash.smoothRamp(-30,55,strike);
                    double shelf=V6DeterministicHash.smoothRamp(0.15,0.27,u)
                            *(1-V6DeterministicHash.smoothRamp(0.31,0.49,u));
                    double dip=V6DeterministicHash.smoothRamp(12,50,ni.beddingDipDeg());
                    azimuthMod+=0.15*shelf*back*(1-dip)-0.13*attack*cleft
                            *V6DeterministicHash.smoothRamp(6,42,r)*(1-0.5*back);
                }
                if (ni.gradeExcess() > 0.0) {
                    // Monotone cubic Hermite flank: rock-dependent apex grade, zero slope at the toe.
                    double grade = ni.apexGrade() * (1.0 - 0.35 * spokeCos);
                    double k = Math.clamp(grade * crownRadiusM / Math.max(1.0, towerAmp), 0.12, 1.3);
                    cone += ni.gradeExcess() * (1.3 - k) * u * oneMinusU * oneMinusU;
                }
                towerLift = towerAmp * V6DeterministicHash.clamp(cone * azimuthMod, 0.0, 1.20);
                // Frost chutes belong to the exposed headwall, not the valley glacier bed.
                if (sculptedCrowns && r < 154.0) {
                    double fade = V6DeterministicHash.smoothRamp(2.0, 22.0, r)
                            * (1.0 - V6DeterministicHash.smoothRamp(75.0, 154.0, r));
                    double erosionLine = region == null ? ni.localElaM() : ni.history().formerElaM();
                    if (ni.tarnImpermeable() && ni.tarnSillM() < erosionLine - 45.0) {
                        fade *= V6DeterministicHash.smoothRamp(-0.2, 0.6, spokeCos);
                    }
                    towerLift += fade * fractureRelief(ni, seed, worldX - ni.x(), worldZ - ni.z(), spokeCos);
                }

                if (structuralCrownErosion) {
                    double exposedFlank = V6DeterministicHash.smoothRamp(24.0, 72.0, r)
                            * (1.0 - V6DeterministicHash.smoothRamp(0.78, 0.98, u));
                    if (exposedFlank > 0.0) {
                        double fracture = crownFractureRelief(ni, seed, worldX - ni.x(), worldZ - ni.z(), spokeCos);
                        double competence = 0.62 + 0.38 * V6DeterministicHash.smoothRamp(80.0, 225.0, ni.wallUcsMpa());
                        double glacialWork = 0.58 + 0.42 * ni.cirqueSnowErosion();
                        towerLift += exposedFlank * competence * glacialWork * fracture;
                    }
                }

                if (full) {
                    double spokeAffinity = V6DeterministicHash.smoothRamp(0.28, 0.94, spokeCos)
                            * V6DeterministicHash.smoothRamp(28.0, 62.0, r)
                            * (1.0 - V6DeterministicHash.smoothRamp(175.0, 265.0, r));
                    maxSpokeRidge = Math.max(maxSpokeRidge, spokeAffinity);
                }
            }

            double massifLift = pedLift + towerLift;
            if (massifLift > 0.0) {
                sumLiftP6 += pow6(massifLift);
            }
        }

        double maxChordRidge = 0.0;
        double maxChordCol = 0.0;
        double maxChordEnvelope = 0.0;

        for (int pass = 0; pass < 2; pass++) {
            int[][] pairs = (pass == 0) ? HORIZONTAL_CHORD_PAIRS : VERTICAL_CHORD_PAIRS;
            for (int[] pair : pairs) {
                Nucleus na = stencil[pair[0]];
                Nucleus nb = stencil[pair[1]];
                if (region!=null && region.relief()!=null ? !sharedDivide(na,nb)
                        : !isStructuralDividePair(seed, na.cellX(), na.cellZ(), nb.cellX(), nb.cellZ())) {
                    continue;
                }
                double vx = nb.x() - na.x();
                double vz = nb.z() - na.z();
                double lenSq = vx * vx + vz * vz;
                if (lenSq < 1.0) continue;
                double t = V6DeterministicHash.clamp(
                        ((worldX - na.x()) * vx + (worldZ - na.z()) * vz) / lenSq, 0.0, 1.0);
                double qx = na.x() + t * vx;
                double qz = na.z() + t * vz;
                double dPerp = Math.hypot(worldX - qx, worldZ - qz);
                if (dPerp >= CHORD_HALF_WIDTH_M) continue;

                double env = 1.0 - V6DeterministicHash.smoothRamp(0.0, CHORD_HALF_WIDTH_M, dPerp);
                if (env > maxChordEnvelope) {
                    maxChordEnvelope = env;
                }

                double sinMid = Math.sin(Math.PI * t);
                double midFactor = sinMid * sinMid;
                if (full) {
                    double crestBand = 1.0 - V6DeterministicHash.smoothRamp(0.0, 76.0, dPerp);
                    maxChordRidge = Math.max(maxChordRidge, crestBand);
                    double colHere = crestBand * V6DeterministicHash.smoothRamp(0.54, 0.90, midFactor);
                    maxChordCol = Math.max(maxChordCol, colHere);
                }

                double liftA = 0.58 * Math.max(0.0, na.peakElevationM() - valleyFloorBaseM);
                double liftB = 0.58 * Math.max(0.0, nb.peakElevationM() - valleyFloorBaseM);
                double crestLift = V6DeterministicHash.lerp(liftA, liftB, V6DeterministicHash.quinticSmoothstep(t));
                double colNotch = 1.0 - 0.26 * midFactor;
                double uPerp = dPerp / CHORD_HALF_WIDTH_M;
                if (revisedGeometry) {
                    double thrust = 0.5 * (na.thrustProximity() + nb.thrustProximity());
                    double beddingDip = 0.5 * (na.beddingDipDeg() + nb.beddingDipDeg());
                    double asymmetry = V6DeterministicHash.smoothRamp(0.44, 0.80, thrust)
                            * V6DeterministicHash.smoothRamp(16.0, 48.0, beddingDip);
                    double signedPerp = ((worldX - qx) * -vz + (worldZ - qz) * vx) / Math.sqrt(lenSq);
                    double steepSide = V6DeterministicHash.smoothRamp(-40.0, 40.0, signedPerp);
                    double flankWidthM = CHORD_HALF_WIDTH_M * (1.0 - 0.36 * asymmetry * steepSide);
                    if (region!=null && region.structural()) {
                        double opposed=Math.min(na.cirqueSnowErosion(),nb.cirqueSnowErosion());
                        double along=t*Math.sqrt(lenSq);
                        double spacing=46+0.65*beddingDip;
                        double crossJoint=1-V6DeterministicHash.smoothRamp(1,15,
                                Math.abs(Math.IEEEremainder(along+19*thrust,spacing)));
                        double exposure=opposed*midFactor;
                        colNotch-=exposure*(0.085*crossJoint+0.11*asymmetry);
                        flankWidthM*=1-exposure*(0.16+0.18*steepSide);
                    }
                    uPerp = Math.min(1.0, dPerp / flankWidthM);
                }
                double omPerp = 1.0 - uPerp;
                double crossProfile = omPerp * omPerp * (1.0 + 0.7 * uPerp);
                if (region!=null && region.relief()!=null) {
                    double competence=V6DeterministicHash.smoothRamp(80,220,
                            Math.min(na.wallUcsMpa(),nb.wallUcsMpa()));
                    double availableWidth=CHORD_HALF_WIDTH_M*(1-0.22*midFactor);
                    double supported=availableWidth*(2.45+1.26*competence);
                    crestLift=CirqueErosion.limitedCut(crestLift,supported);
                }
                double chordLift = crestLift * colNotch * crossProfile;
                if (chordLift > 0.0) {
                    sumLiftP6 += pow6(chordLift);
                }
            }
        }

        double ridgeCrestAffinity = V6DeterministicHash.clamp(Math.max(maxSpokeRidge, maxChordRidge), 0.0, 1.0);
        double colSaddleAffinity = V6DeterministicHash.clamp(maxChordCol, 0.0, 1.0);

        // 4. Cirque hollows. Formats 1-5 keep their compact, nearest-nucleus footprint;
        // format 6 blends irregular, elongated cirques across the full local stencil.
        double aspectRad = Math.atan2(worldZ - n1.z(), worldX - n1.x());
        double cirqueBowlAffinity = 0.0;
        double cirqueSpillSillM = n1.tarnSillM();
        boolean cirqueTarnEligible = n1.tarnImpermeable();
        double cirqueOverdeepeningM = 14.0;
        int cirqueOpeningCount = n1.cirqueCount();
        double cirqueOpeningAzimuthRad = n1.cirqueAxisRad();
        double cirqueOuterReachM = n1.cirqueOuterReachM();
        double cirqueElongation = n1.cirqueElongation();
        if (diverseAlpineGeometry) {
            double influenceSum = 0.0;
            double affinitySum = 0.0;
            double sillWeightSum = 0.0;
            double sillWeightedSum = 0.0;
            double eligibleWeight = 0.0;
            double depthWeightedSum = 0.0;
            double reachWeightedSum = 0.0;
            double elongationWeightedSum = 0.0;
            double axisWeightedX = 0.0;
            double axisWeightedZ = 0.0;
            double dominantWeight = 0.0;
            Nucleus dominant = n1;
            for (int i = 0; i < 9; i++) {
                Nucleus ni = stencil[i];
                double affinity = cirqueAffinity(ni, seed, worldX - ni.x(), worldZ - ni.z(), scratch);
                double reach = scratch.currentCirqueReachM;
                double influence = cirqueInfluence(ni, dists[i], reach);
                scratch.cirqueAffinities[i] = affinity;
                scratch.cirqueInfluences[i] = influence;
                scratch.cirqueReaches[i] = reach;
                scratch.cirqueElongations[i] = scratch.currentCirqueElongation;
                scratch.cirqueDepths[i] = scratch.currentCirqueDepthM;
                scratch.cirqueAzimuths[i] = scratch.currentCirqueAzimuthRad;
                if (influence <= 0.0) continue;
                influenceSum += influence;
                affinitySum += influence * affinity;
                double sillWeight = influence * affinity * affinity;
                sillWeightSum += sillWeight;
                sillWeightedSum += sillWeight * ni.tarnSillM();
                depthWeightedSum += sillWeight * scratch.currentCirqueDepthM;
                reachWeightedSum += sillWeight * reach;
                elongationWeightedSum += sillWeight * scratch.currentCirqueElongation;
                axisWeightedX += sillWeight * Math.cos(scratch.currentCirqueAzimuthRad);
                axisWeightedZ += sillWeight * Math.sin(scratch.currentCirqueAzimuthRad);
                if (ni.tarnImpermeable()) eligibleWeight += sillWeight;
                if (sillWeight > dominantWeight) {
                    dominantWeight = sillWeight;
                    dominant = ni;
                }
            }
            if (influenceSum > 1.0e-9) {
                double weight = basins ? CirqueErosion.supportWeight(influenceSum) : influenceSum;
                cirqueBowlAffinity = V6DeterministicHash.clamp(affinitySum / weight, 0.0, 1.0);
            }
            if (sillWeightSum > 1.0e-9) {
                cirqueSpillSillM = sillWeightedSum / sillWeightSum;
                cirqueOverdeepeningM = depthWeightedSum / sillWeightSum;
                cirqueTarnEligible = eligibleWeight / sillWeightSum >= 0.55;
                cirqueOpeningCount = dominant.cirqueCount();
                cirqueOpeningAzimuthRad = Math.atan2(axisWeightedZ, axisWeightedX);
                cirqueOuterReachM = reachWeightedSum / sillWeightSum;
                cirqueElongation = elongationWeightedSum / sillWeightSum;
            }
        } else if (n1.facetCount() >= 3 && d1 < (revisedGeometry ? 154.0 : 145.0)) {
            double n1SpokeCos = Math.cos(n1.facetCount() * (aspectRad - n1.spokePhaseRad()));
            double cirqueHollowAngular = revisedGeometry
                    ? 0.5 - 0.5 * n1SpokeCos
                    : V6DeterministicHash.smoothRamp(0.16, 0.88, -n1SpokeCos);
            double cirqueRadialBand = V6DeterministicHash.smoothRamp(
                    revisedGeometry ? 30.0 : 48.0, revisedGeometry ? 90.0 : 96.0, d1)
                    * (1.0 - V6DeterministicHash.smoothRamp(
                            revisedGeometry ? 100.0 : 116.0, revisedGeometry ? 154.0 : 144.0, d1));
            cirqueBowlAffinity = V6DeterministicHash.clamp(cirqueHollowAngular * cirqueRadialBand, 0.0, 1.0);
        }

        // 5. Continuous U-trough cross-valley distance & hanging tributary steps (zero n2/n3 flip jumps)
        double voronoiMargin12 = Math.max(0.0, d2 - d1);
        if (region != null) {
            double support = Math.max(0, outerSupport - innerSupport);
            double bend = V6DeterministicHash.gradientNoise2D(seed ^ 0xBE707L, worldX / 223.0, worldZ / 223.0);
            voronoiMargin12 = support * (0.82 + 0.25 * bend);
        }
        double voronoiMargin23 = Math.max(0.0, d3 - d2);
        double troughHalfWidthM = V6DeterministicHash.clamp(48.0 + 48.0 * supraElaSupply, 42.0, 120.0);
        double troughCrossDistM = 0.78 * voronoiMargin12 + 125.0 * maxChordEnvelope;
        double rockStrengthMpa = revisedGeometry && weightSum > 1e-9 ? weightedRockStrength / weightSum : 145.0;
        double jointDipDeg = revisedGeometry && weightSum > 1e-9 ? weightedJointDip / weightSum : 65.0;
        double hardRock = V6DeterministicHash.smoothRamp(82.0, 230.0, rockStrengthMpa);
        double gorgeBlend = 0.0;
        if (revisedGeometry) {
            double outletMaturity = V6DeterministicHash.smoothRamp(0.80, 0.95, longitudinalProgress01);
            double gorgePotential = 0.60 * localStress.shearProximity() + 0.5 * rockStrengthMpa / 250.0;
            gorgeBlend = outletMaturity * V6DeterministicHash.smoothRamp(0.62, 0.81, gorgePotential)
                    * (1.0 - maxChordEnvelope);
            double glacialWidthM = 70.0 + 43.0 * supraElaSupply - 28.0 * hardRock;
            if (valley != null) {
                double iceWidth = 56 + 43 * inheritedScour + 24 * valley.strength() - 23 * hardRock;
                glacialWidthM = V6DeterministicHash.lerp(46 + 16 * valley.strength(), iceWidth, inheritedScour);
                gorgeBlend = Math.max(gorgeBlend, 1 - V6DeterministicHash.smoothRamp(0.08, 0.62, inheritedScour));
            }
            troughHalfWidthM = V6DeterministicHash.clamp(glacialWidthM * (1.0 - 0.28 * gorgeBlend),
                    region == null ? 46.0 : 73.0, 125.0);
        }


        double tripleProx = (1.0 - V6DeterministicHash.smoothRamp(0.0, 68.0, voronoiMargin23))
                * (1.0 - maxChordEnvelope);
        double hangingBenchNoise = 0.5 + 0.5 * V6DeterministicHash.gradientNoise2D(
                seed ^ 0x4A96_B31CL, worldX / 310.0, worldZ / 310.0);
        double sideCirqueBench = V6DeterministicHash.smoothRamp(0.60, 0.86, hangingBenchNoise)
                * (0.35 + 0.65 * localStress.thrustProximity());
        double hangingAffinity = V6DeterministicHash.clamp(
                Math.max(tripleProx * 0.85, sideCirqueBench * 0.82), 0.0, 1.0);
        double hangingDropM = 34.0 * V6DeterministicHash.quinticSmoothstep(hangingAffinity);
        if (revisedGeometry) {
            // Local ice-producing headwater support approximates differential tributary erosion.
            double tributaryShare = weightedSupraElaM > 1e-9
                    ? V6DeterministicHash.clamp(headwaterSupplySecondMoment
                            / (weightedSupraElaM * weightedSupraElaM), 0.0, 1.0) : 1.0;
            hangingDropM = 80.0 * V6DeterministicHash.quinticSmoothstep(hangingAffinity)
                    * (1.0 - Math.sqrt(tributaryShare));
        }

        if (valley != null) {
            hangingAffinity = V6DeterministicHash.smoothRamp(0.06, 0.50, valley.junction()) * inheritedScour;
            hangingDropM = 94 * hangingAffinity * valley.junction();
        }

        // 6. Parabolic U-shaped valley floor & aureole riegel step integrated smoothly with massif L^6 envelope
        double normD = troughCrossDistM / Math.max(36.0, troughHalfWidthM);
        double wallRiseM;
        double riegelStepM;
        double channelIncisionM = 0.0;
        if (revisedGeometry) {
            double steepJointWeight = V6DeterministicHash.smoothRamp(56.0, 78.0, jointDipDeg);
            double exponentB = 1.65 + 0.48 * hardRock + 0.10 * steepJointWeight
                    + 0.12 * V6DeterministicHash.clamp(region == null ? supraElaSupply : inheritedScour, 0.0, 1.0);
            double x = Math.min(1.0, normD / 2.2);
            double glacialWall = Math.pow(x, exponentB);
            double gorgeWall = x * (1.35 - 0.35 * x);
            // Preserve the power-law shape inside the trough and taper at its outer shoulder.
            double outerShoulder = V6DeterministicHash.smoothRamp(0.74, 1.0, x);
            double wall = V6DeterministicHash.lerp(glacialWall, gorgeWall, gorgeBlend);
            wallRiseM = (173.0 + 76.0 * hardRock) * V6DeterministicHash.lerp(wall, 1.0, outerShoulder);
            if (region != null) wallRiseM *= 0.46 + 0.33 * valley.strength();

            double valleyCenter = 1.0 - V6DeterministicHash.smoothRamp(0.26, 1.46, normD);
            double outsideCirque = 1.0 - V6DeterministicHash.smoothRamp(
                    diverseAlpineGeometry ? 0.46 : 0.0,
                    diverseAlpineGeometry ? 0.78 : 0.38,
                    cirqueBowlAffinity);
            double contactDistance = localMagma.nearestContactDistanceM();
            double contactRim = 1.0 - V6DeterministicHash.smoothRamp(18.0, 95.0, Math.abs(contactDistance - 190.0));
            double hardSill = 39.0 * hardRock * contactRim * (1.0 - gorgeBlend);
            double softOverdeepening = 12.0 * (1.0 - hardRock)
                    * V6DeterministicHash.smoothRamp(205.0, 267.0, contactDistance)
                    * (1.0 - V6DeterministicHash.smoothRamp(285.0, 350.0, contactDistance));
            riegelStepM = outsideCirque * valleyCenter * (hardSill - softOverdeepening);
            if (region!=null && region.relief()!=null) {
                // The intrusive contact is an index of alteration, not a measured
                // distance along the ground. Sills need lateral rock support as well.
                double exposure=V6DeterministicHash.smoothRamp(0.12,0.68,valley.strength());
                riegelStepM*=0.28+0.50*exposure*hardRock;
            }
            channelIncisionM = 47.0 * gorgeBlend * outsideCirque * valleyCenter;
        } else {
            double regionalHardness01 = V6DeterministicHash.clamp(
                    0.35 + 0.45 * localMagma.plutonIntensity()
                            + 0.20 * (0.5 + 0.5 * V6DeterministicHash.fbm2D(
                                    seed ^ 0xC0C0_9900L, worldX / 2600.0, worldZ / 2600.0, 2, 2.0, 0.5)),
                    0.15, 1.0);
            double exponentB = 1.72 + 0.34 * regionalHardness01
                    + 0.16 * V6DeterministicHash.clamp(supraElaSupply, 0.0, 1.0);
            double smoothNorm01 = V6DeterministicHash.smoothRamp(0.0, 2.2, normD);
            wallRiseM = 195.0 * Math.pow(smoothNorm01, exponentB);

            double aureoleRiegelWeight =
                    1.0 - V6DeterministicHash.smoothRamp(135.0, 235.0, localMagma.nearestContactDistanceM());
            double stepWave = V6DeterministicHash.smoothRamp(0.28, 0.72,
                    0.5 + 0.5 * V6DeterministicHash.gradientNoise2D(seed ^ 0x21E6_E101L, worldX / 110.0, worldZ / 110.0));
            riegelStepM = 20.0 * aureoleRiegelWeight * stepWave
                    * (1.0 - V6DeterministicHash.smoothRamp(0.45, 1.45, normD));
        }

        double troughLift = revisedGeometry
                ? Math.max(0.0, wallRiseM + hangingDropM)
                : Math.max(0.0, wallRiseM + riegelStepM + hangingDropM);
        sumLiftP6 += pow6(troughLift);

        double combinedM = valleyFloorBaseM + (sumLiftP6 > 0.0 ? Math.pow(sumLiftP6, 1.0 / 6.0) : 0.0);
        if (revisedGeometry) {
            if (region != null) {
                // Temper coincident basin-wall, shoulder and ridge cuts on steep inherited flanks.
                riegelStepM *= inheritedScour;
                channelIncisionM *= 0.55;
            }
            combinedM += riegelStepM - channelIncisionM;
            double excavation = (1.0 - V6DeterministicHash.smoothRamp(0.30, 2.10, normD))
                    * V6DeterministicHash.smoothRamp(170.0, 350.0, d1)
                    * (1.0 - maxChordEnvelope)
                    * (1.0 - V6DeterministicHash.smoothRamp(
                            diverseAlpineGeometry ? 0.46 : 0.0,
                            diverseAlpineGeometry ? 0.78 : 0.38,
                            cirqueBowlAffinity));
            double troughBedM = valleyFloorBaseM + wallRiseM + hangingDropM + riegelStepM - channelIncisionM;
            double maximumExcavationM = region == null
                    ? 90.0 + 410.0 * V6DeterministicHash.smoothRamp(310.0, 510.0, d1)
                    : 55.0 + 275.0 * V6DeterministicHash.smoothRamp(290, 540, d1);
            combinedM = V6DeterministicHash.lerp(
                    combinedM, Math.max(combinedM - maximumExcavationM, Math.min(combinedM, troughBedM)), excavation);
        }

        // Composite overdeepening follows each nucleus' own cirque planform and tapers into the
        // lower outlet sector; older formats retain their archived fixed sill calculation.
        if (diverseAlpineGeometry) {
            boolean continuousCut=basins || region!=null && region.relief()!=null;
            double excavationSum = 0.0;
            double excavationWeight = 0.0;
            for (int i = 0; i < 9; i++) {
                double influence = scratch.cirqueInfluences[i];
                double affinity = scratch.cirqueAffinities[i];
                // In legacy worlds an approaching second opening suddenly doubled the denominator
                // as soon as its affinity became positive, making metre-scale rock steps up to 72 m.
                if (influence <= 0.0 || (!continuousCut && affinity <= 0.0)) continue;
                double demand = scratch.cirqueDepths[i] * affinity * (0.66 + 0.34 * affinity);
                if (region != null) demand *= 0.80;
                double available = Math.max(0.0, combinedM - valleyFloorBaseM);
                double cut = continuousCut
                        ? CirqueErosion.limitedCut(demand, 0.78 * available * V6DeterministicHash.smoothRamp(0, 40, available))
                        : Math.min(Math.max(0.0, combinedM - valleyFloorBaseM - 18.0), demand);
                excavationSum += influence * cut;
                excavationWeight += influence;
            }
            if (excavationWeight > 1.0e-9) {
                combinedM -= continuousCut
                        ? CirqueErosion.limitedCut(excavationSum / CirqueErosion.supportWeight(excavationWeight), 72.0)
                        : Math.min(72.0, excavationSum / excavationWeight);
            }
        } else if (cirqueBowlAffinity > (revisedGeometry ? 0.0 : 0.01)) {
            double targetBowlM = n1.tarnSillM() - 14.0 * cirqueBowlAffinity + 3.0;
            // The revised bowl reaches its spill head while retaining the compactly supported headwall.
            double maximumExcavationM = revisedGeometry
                    ? (n1.tarnSillM() < n1.localElaM() - 45.0 ? 140.0 : 110.0) : 95.0;
            double boundedTargetM = Math.max(targetBowlM, combinedM - maximumExcavationM);
            if (boundedTargetM < combinedM) {
                double bowlBlend = revisedGeometry
                        ? cirqueBowlAffinity * (2.0 - cirqueBowlAffinity)
                        : 0.88 * V6DeterministicHash.quinticSmoothstep(cirqueBowlAffinity);
                combinedM = revisedGeometry
                        ? V6DeterministicHash.lerp(combinedM, boundedTargetM, bowlBlend)
                        : ContactTransitionOperators.blendElevationsC2(combinedM, boundedTargetM, bowlBlend);
            }
        }

        // Fine-scale joint-controlled rock micro-relief (+/- 3.0m, zero inside tarn bowls)
        double microAtten = 1.0 - V6DeterministicHash.quinticSmoothstep(cirqueBowlAffinity);
        double microRock = 3.0 * microAtten * V6DeterministicHash.fbm2D(
                seed ^ 0x7E77_3311L, worldX / 30.0, worldZ / 30.0, 2, 2.05, 0.45);
        if (valley != null && valley.control() > 0) {
            // Use the same head as PG on established receiving reaches. Bedrock
            // thresholds, overdeepening and local water checks remain independent.
            double reach = valley.control() * V6DeterministicHash.smoothRamp(85, 265, d1);
            double residual = combinedM - valley.floorReferenceM();
            // Leave room for the independently surveyed cirque headwall. Stacking
            // two full cuts on the same flank can exceed the bedrock grade budget.
            double limit = (90.0 + 68.0 * valley.strength()) * (1.0 - 0.6 * cirqueBowlAffinity);
            if (region.relief()!=null) {
                double flank=V6DeterministicHash.smoothRamp(105,365,d1);
                reach*=flank*(1-0.54*maxChordEnvelope);
            }
            combinedM -= reach * Math.clamp(residual, -limit, limit);
        }
        double continuousBedrockM = combinedM + microRock;
        if ((geometry == Geometry.VALLEY || diverseAlpineGeometry)
                && d1 > 160.0 && normD > 0.26 && normD < 3.6) {
            // Window in trough coordinates, never the ID of the nearest summit. A change of
            // catchment must not change the phase of a rib or cut a seam across a hanging valley.
            double exposure = V6DeterministicHash.smoothRamp(18.0, 110.0, combinedM - valleyFloorBaseM)
                    * V6DeterministicHash.smoothRamp(160.0, 235.0, d1)
                    * V6DeterministicHash.smoothRamp(0.48, 1.10, normD)
                    * (1.0 - V6DeterministicHash.smoothRamp(2.7, 3.6, normD))
                    * (1.0 - maxChordEnvelope);
            double bend = V6DeterministicHash.gradientNoise2D(seed ^ 0x5C0A2L, worldX / 49.0, worldZ / 49.0);
            double band = V6DeterministicHash.gradientNoise2D(seed ^ 0xB34D1L,
                    worldX / 13.0 + bend, worldZ / 17.0 - bend);
            double rib = V6DeterministicHash.gradientNoise2D(seed ^ 0x5C0A3L,
                    (worldX + 0.4 * worldZ) / 5.2, (worldZ - 0.4 * worldX) / 18.0 + band);
            double bedding = V6DeterministicHash.gradientNoise2D(seed ^ 0x5C0A4L,
                    (continuousBedrockM + 0.25 * worldX) / 15.0, worldZ / 36.0 + bend);
            double joint = V6DeterministicHash.smoothRamp(45.0, 78.0, jointDipDeg);
            double gully = 1.0 - V6DeterministicHash.smoothRamp(0.02, 0.36, Math.abs(band + 0.2 * rib));
            double erosion = (7.0 + 5.0 * hardRock) * bend + 6.0 * band + (2.0 + joint) * rib
                    + 2.6 * hardRock * bedding - (3.0 + 3.0 * (1.0 - hardRock)) * gully;
            if (region!=null && region.relief()!=null) {
                // A single fracture face may not also take the full gully cut.
                erosion*=0.52+0.28*hardRock*(1-gully);
            }
            // Glacial scouring cuts the rising flank, not a level bench or a moraine platform.
            double rise = V6DeterministicHash.smoothRamp(14.0, 65.0, wallRiseM);
            continuousBedrockM += exposure * rise * erosion;
        }
        if (region!=null && region.relief()!=null) {
            var profile=region.relief().at(worldX,worldZ);
            if (profile!=null) continuousBedrockM=profile.bed(continuousBedrockM);
        } else if (region != null && region.ranges() != null) {
            var profile=region.ranges().at(worldX,worldZ);
            if (profile!=null) continuousBedrockM=profile.bed(continuousBedrockM);
        }
        if (basins && includeShoulder && d1 >= CirqueErosion.MIN_DISTANCE_M - CirqueErosion.MAX_RADIUS_M - 1.0
                && d1 <= CirqueErosion.MAX_DISTANCE_M + CirqueErosion.MAX_RADIUS_M + 1.0) {
            for (var site : scratch.sitesAt(bus, n1)) {
                if (!site.contains(worldX, worldZ)) continue;
                boolean compound = bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler fields
                        && fields.identity().usesAlpineWatersheds();
                scratch.cirqueCutM = site.cutM(worldX, worldZ, continuousBedrockM, compound,
                        region!=null && region.structural());
                continuousBedrockM -= scratch.cirqueCutM;
                scratch.currentSite = site;
                break;
            }
        }
        if (!full) return continuousBedrockM;

        var approxFloorLitho = bus.lithologyAt(worldX, (int) Math.round(valleyFloorBaseM + 120.0), worldZ);
        rawProvWeights[approxFloorLitho.rockType().ordinal()] += 0.12 * Math.max(0.05, weightSum);
        RegionalEvidence evidence = region == null ? null : new RegionalEvidence(n1.history(),
                d1 <= 58 ? scratch.headwalls(n1, seed) : 0,
                d1 > 58 && ridgeCrestAffinity >= 0.48 && inheritedScour >= 0.40
                        && scratch.opposedHeadwalls(n1, seed, aspectRad), inheritedScour, valley);
        LithologyProvenanceVector provenance = LithologyProvenanceVector.fromRawWeights(rawProvWeights);
        scratch.summitStyle = n1.summitStyle();
        scratch.skeleton = new SkeletonSample(
                n1.peakElevationM(),
                valleyFloorBaseM,
                d1,
                ridgeCrestAffinity,
                colSaddleAffinity,
                cirqueBowlAffinity,
                cirqueSpillSillM,
                cirqueTarnEligible,
                cirqueOpeningCount,
                cirqueOpeningAzimuthRad,
                cirqueOuterReachM,
                cirqueElongation,
                cirqueOverdeepeningM,
                troughCrossDistM,
                troughHalfWidthM,
                longitudinalProgress01,
                longitudinalSlope,
                supraElaSupply,
                hangingAffinity,
                hangingDropM,
                aspectRad,
                n1.facetCount(),
                n1.x(),
                n1.z(),
                provenance, evidence
        );
        return continuousBedrockM;
    }

    // Joint-parallel ribs are exposed on competent rock; concave sectors concentrate frost chutes.
    private static double fractureRelief(Nucleus n, long seed, double dx, double dz, double spokeCos) {
        double along = dx * n.jointX() + dz * n.jointZ();
        double across = dz * n.jointX() - dx * n.jointZ();
        long local = seed ^ ((long) n.cellX() << 32) ^ (n.cellZ() & 0xFFFF_FFFFL);
        double bend = V6DeterministicHash.gradientNoise2D(local ^ 0x6E92A1L, along / 52.0, across / 32.0);
        double joint = V6DeterministicHash.gradientNoise2D(local ^ 0x494345L,
                along / 31.0, across / 10.0 + bend * 0.6);
        double crossJoint = V6DeterministicHash.gradientNoise2D(local ^ 0x9F33A7L,
                (across - 0.42 * along) / 5.0, along / 14.0);
        double strength = V6DeterministicHash.smoothRamp(75.0, 225.0, n.wallUcsMpa());
        double relief = (8.0 + 8.0 * strength) * bend + (4.0 + 4.0 * strength) * joint;
        double chute = (1.0 - spokeCos) * V6DeterministicHash.smoothRamp(0.10, 0.80, -joint);
        return relief + 2.4 * crossJoint - (4.0 + 1.5 * crossJoint) * chute;
    }

    // Joint-parallel ribs and cross-joint hollows break the repeated radial crown terraces.
    private static double crownFractureRelief(Nucleus n, long seed, double dx, double dz, double spokeCos) {
        double along = dx * n.jointX() + dz * n.jointZ();
        double across = dz * n.jointX() - dx * n.jointZ();
        long local = seed ^ ((long) n.cellX() << 32) ^ (n.cellZ() & 0xFFFF_FFFFL);
        double bedding = V6DeterministicHash.gradientNoise2D(local ^ 0x73B1_4D21L,
                along / 57.0, across / 16.0);
        double crossJoint = V6DeterministicHash.gradientNoise2D(local ^ 0x73B1_4D22L,
                (across - 0.34 * along) / 11.0, (along + 0.18 * across) / 43.0);
        double frostRelease = V6DeterministicHash.smoothRamp(0.12, 0.72,
                -bedding + 0.30 * crossJoint + 0.24 * n.cirqueSnowErosion() * (1.0 - spokeCos));
        double competence = V6DeterministicHash.smoothRamp(70.0, 220.0, n.wallUcsMpa());
        return 3.8 * ((7.5 + 4.0 * competence) * (0.68 * bedding + 0.32 * crossJoint)
                - (2.0 + 5.0 * n.cirqueSnowErosion()) * frostRelease);
    }

    private static double pow6(double v) {
        double v2 = v * v;
        return v2 * v2 * v2;
    }

    private static boolean sharedDivide(Nucleus a,Nucleus b) {
        double dx=b.x-a.x,dz=b.z-a.z;
        double transverse=Math.abs(dx*(a.massif.acrossX()+b.massif.acrossX())
                +dz*(a.massif.acrossZ()+b.massif.acrossZ()))/(2*Math.hypot(dx,dz));
        double support=Math.min(a.effectiveReliefM,b.effectiveReliefM);
        double fracture=Math.max(a.thrustProximity,b.thrustProximity);
        return support>Math.hypot(dx,dz)*(0.32+0.69*transverse+0.18*fracture);
    }

    private static boolean isStructuralDividePair(long seed, int cx1, int cz1, int cx2, int cz2) {
        long k1 = ((long) cx1 << 32) ^ (cz1 & 0xFFFF_FFFFL);
        long k2 = ((long) cx2 << 32) ^ (cz2 & 0xFFFF_FFFFL);
        long lo = Math.min(k1, k2);
        long hi = Math.max(k1, k2);
        long h = V6DeterministicHash.hashCoords(seed ^ 0xA2E7_E001L, lo, hi);
        return V6DeterministicHash.unitDouble(h) < 0.44;
    }

    private static Nucleus resolveNucleus(
            FoundationFieldBus bus, long seed, int cellX, int cellZ, boolean revisedGeometry,
            boolean sculptedCrowns, boolean diverseAlpineGeometry
    ) {
        long h = V6DeterministicHash.hashCoords(seed ^ 0x9E37_A191L, cellX, cellZ);
        long h2 = V6DeterministicHash.mix64(h ^ 0x55AA_CC33L);
        // Keep jitter within [0.26, 0.74] so adjacent nuclei are always >= 312m apart (Voronoi half-dist >= 156m)
        double jx = 0.26 + 0.48 * V6DeterministicHash.unitDouble(h);
        double jz = 0.26 + 0.48 * V6DeterministicHash.unitDouble(h2);
        var region = RegionalLandscape.from(bus);
        var massif = region == null ? null : region.massif(cellX, cellZ);
        double nx = massif == null ? (cellX + jx) * NUCLEUS_GRID_M : massif.x();
        double nz = massif == null ? (cellZ + jz) * NUCLEUS_GRID_M : massif.z();
        int ix = (int) Math.round(nx);
        int iz = (int) Math.round(nz);

        var crust = bus.crustAt(ix, iz);
        var stress = bus.stressAt(ix, iz);
        double ela = bus.localElaElevationM(ix, iz);

        double peakVar = V6DeterministicHash.unitDouble(V6DeterministicHash.mix64(h2 ^ 0x7711_2299L));
        double rawReliefM = 720.0 + 560.0 * peakVar + 170.0 * stress.thrustProximity();

        double valleyBaseM = crust.isostaticBaseElevationM() - 100.0;
        // Hard physical ceiling inside 8192 tall-world natural envelope (H <= 4930m -> Y <= 3906, zero tanh flattening!)
        double peakElevationM = massif == null ? Math.min(4930.0, crust.isostaticBaseElevationM() + rawReliefM)
                : massif.summitM();
        var history = region == null ? null : region.history(ix, iz, peakElevationM);

        int summitElevInt = (int) Math.round(peakElevationM);
        var summitLitho = bus.lithologyAt(ix, summitElevInt, iz);

        int facetCount = 3 + (int) (V6DeterministicHash.unitDouble(V6DeterministicHash.mix64(h ^ 0x3344L)) * 3.0);
        int cirqueCount = facetCount;
        double cirquePhaseRad = 0.0;
        double cirqueAxisRad = 0.0;
        double cirqueOuterReachM = 154.0;
        double cirqueElongation = 1.0;
        double cirqueDepthM = 14.0;
        double cirqueSnowErosion = 0.0;
        double cirqueHardness = 0.0;
        double cirqueWindAzimuthRad = 0.0;
        double cirqueWindStrength = 0.0;
        double crownAngularWarp = 0.0;
        double crownToeFactor = 0.7;
        boolean lowDipCap = summitLitho.beddingDipDeg() < 18.0 && peakVar < 0.36;
        SummitStyle summitStyle = lowDipCap ? SummitStyle.BROAD_CAP : SummitStyle.SYMMETRIC;
        double crownRadiusM = lowDipCap ? 380.0 : 330.0;
        double crownShare = 0.44;
        double capShoulderM = 42.0;
        double apexGrade = 0.0;
        double gradeExcess = 0.0;
        double erosionAzimuthRad = 0.0;
        double erosionAsymmetry = 0.0;

        double spokePhaseRad = V6DeterministicHash.unitDouble(
                V6DeterministicHash.hashCoords(seed ^ 0x590C_E111L, cellX, cellZ)) * Math.PI * 2.0;

        if (revisedGeometry) {
            var climate = bus.climateAt(ix, iz);
            double hardness = V6DeterministicHash.smoothRamp(105.0, 240.0, summitLitho.ucsMpa());
            double steepJoints = V6DeterministicHash.smoothRamp(62.0, 78.0, stress.jointDipDeg());
            double friction = V6DeterministicHash.smoothRamp(27.0, 40.0, summitLitho.frictionAngleDeg());
            double wetSnow = V6DeterministicHash.smoothRamp(-33.0, 34.0, climate.moistureIndexIm());
            double icing = V6DeterministicHash.smoothRamp(-320.0, 300.0, peakElevationM - ela);
            double snowErosion = icing * wetSnow;
            if (history != null) snowErosion = history.scour();
            double exposure = Math.hypot(climate.windU(), climate.windV());
            cirqueSnowErosion = snowErosion;
            cirqueHardness = hardness;
            cirqueWindAzimuthRad = Math.atan2(climate.windV(), climate.windU());
            cirqueWindStrength = V6DeterministicHash.smoothRamp(0.0, 18.0, exposure);
            double leeContrast = V6DeterministicHash.smoothRamp(0.0, 18.0, exposure) * snowErosion;
            double asymmetricIncision = 0.56 * stress.thrustProximity() + 0.44 * leeContrast;
            boolean resistantCap = summitLitho.beddingDipDeg() < 18.0
                    && summitLitho.ucsMpa() >= 145.0 && snowErosion < 0.44;
            boolean weakGlaciation = snowErosion < 0.16 && summitLitho.beddingDipDeg() < 22.0;

            if (resistantCap || weakGlaciation) {
                summitStyle = SummitStyle.BROAD_CAP;
                crownRadiusM = 320.0 + 60.0 * hardness;
                crownShare = 0.40 + 0.08 * hardness;
                capShoulderM = 46.0 + 48.0 * (1.0 - snowErosion) * hardness;
            } else if (summitLitho.ucsMpa() >= 187.0 && steepJoints >= 0.32 && friction >= 0.28) {
                summitStyle = SummitStyle.NARROW_MONOLITH;
                crownRadiusM = 272.0 - 44.0 * steepJoints * hardness;
                crownShare = 0.51 + 0.06 * friction;
                peakElevationM = Math.min(4930.0, peakElevationM + 65.0 * hardness * steepJoints);
            } else if (summitLitho.ucsMpa() < 118.0 || friction < 0.22) {
                summitStyle = SummitStyle.STOCKY_POLYHEDRAL;
                crownRadiusM = 334.0 + 27.0 * (1.0 - hardness);
                crownShare = 0.38 + 0.04 * friction;
                peakElevationM -= 110.0 * (1.0 - hardness);
            } else if (asymmetricIncision >= 0.27) {
                summitStyle = SummitStyle.ASYMMETRIC;
                crownRadiusM = 303.0;
                crownShare = 0.43 + 0.06 * hardness;
                erosionAzimuthRad = exposure >= 1.0
                        ? Math.atan2(climate.windV(), climate.windU()) + Math.PI : stress.jointStrikeRad();
                erosionAsymmetry = 0.12 + 0.16 * asymmetricIncision;
            } else {
                summitStyle = SummitStyle.SYMMETRIC;
                crownRadiusM = 299.0 + 26.0 * (1.0 - hardness);
                crownShare = 0.45 + 0.05 * friction;
            }
            if (sculptedCrowns) {
                apexGrade = switch (summitStyle) {
                    case NARROW_MONOLITH -> 0.78 + 0.42 * steepJoints * hardness;
                    case SYMMETRIC -> 0.70 + 0.26 * friction;
                    case ASYMMETRIC -> 0.66 + 0.34 * asymmetricIncision;
                    case STOCKY_POLYHEDRAL -> 0.54 + 0.20 * friction;
                    case BROAD_CAP -> 0.0;
                };
                if (summitStyle != SummitStyle.BROAD_CAP) {
                    // Only redistribute the relief of oversteepened crowns. Preserve the width
                    // and toe of both supports so the valley floor is not filled by a wider kernel.
                    double gradient = (peakElevationM - valleyBaseM) * crownShare / crownRadiusM;
                    gradeExcess = V6DeterministicHash.smoothRamp(1.33, 2.45, gradient);
                    double share = 0.26 + 0.06 * steepJoints * hardness;
                    crownShare = V6DeterministicHash.lerp(crownShare, share, gradeExcess);
                }
            }
            spokePhaseRad = V6DeterministicHash.lerp(spokePhaseRad, stress.jointStrikeRad(), 0.42);
            if (diverseAlpineGeometry) {
                double structuralNoise = V6DeterministicHash.unitDouble(
                        V6DeterministicHash.hashCoords(seed ^ 0xC1A0_0A11L, cellX, cellZ));
                double facetComplexity = V6DeterministicHash.clamp(
                        0.18 + 0.38 * snowErosion + 0.18 * hardness + 0.16 * steepJoints
                                + 0.20 * structuralNoise,
                        0.0, 1.0);
                facetCount = Math.clamp(3 + (int) Math.floor(4.0 * facetComplexity), 3, 7);
                double cirqueComplexity = V6DeterministicHash.clamp(
                        0.10 + 0.48 * snowErosion + 0.18 * hardness + 0.12 * steepJoints
                                + 0.12 * structuralNoise,
                        0.0, 1.0);
                cirqueCount = snowErosion < 0.10 ? 0 : 1 + (int) Math.floor(4.0 * cirqueComplexity);
                int cirqueSupportedFaces = Math.max(2, cirqueCount);
                int structuralFaceSet = structuralNoise > 0.70 ? 2 : structuralNoise > 0.28 ? 1 : 0;
                int jointFaceSet = (int) Math.round(1.6 * hardness + 0.4 * steepJoints);
                facetCount = Math.clamp(cirqueSupportedFaces + structuralFaceSet + jointFaceSet, 3, 7);

                double axisNoise = V6DeterministicHash.unitDouble(
                        V6DeterministicHash.hashCoords(seed ^ 0xC1A0_0A12L, cellX, cellZ)) - 0.5;
                double eastBase = bus.crustAt(ix + 96, iz).isostaticBaseElevationM();
                double westBase = bus.crustAt(ix - 96, iz).isostaticBaseElevationM();
                double southBase = bus.crustAt(ix, iz + 96).isostaticBaseElevationM();
                double northBase = bus.crustAt(ix, iz - 96).isostaticBaseElevationM();
                double gradX = eastBase - westBase;
                double gradZ = southBase - northBase;
                double downSlopeAzimuth = Math.hypot(gradX, gradZ) > 0.5
                        ? Math.atan2(-gradZ, -gradX) : stress.jointStrikeRad() + Math.PI * 0.5;
                double structureAzimuth = stress.jointStrikeRad() + Math.PI * 0.5
                        + (structuralNoise - 0.5) * 0.85;
                double slopeWeight = V6DeterministicHash.clamp(Math.hypot(gradX, gradZ) / 44.0, 0.28, 0.82);
                double axisX = slopeWeight * Math.cos(downSlopeAzimuth)
                        + (1.0 - slopeWeight) * Math.cos(structureAzimuth);
                double axisZ = slopeWeight * Math.sin(downSlopeAzimuth)
                        + (1.0 - slopeWeight) * Math.sin(structureAzimuth);
                double windAzimuth = Math.atan2(climate.windV(), climate.windU());
                axisX += 0.10 * Math.cos(windAzimuth + Math.PI) + 0.34 * axisNoise * Math.cos(spokePhaseRad);
                axisZ += 0.10 * Math.sin(windAzimuth + Math.PI) + 0.34 * axisNoise * Math.sin(spokePhaseRad);
                cirqueAxisRad = Math.atan2(axisZ, axisX);
                cirquePhaseRad = spokePhaseRad + 0.13 * Math.sin(stress.jointStrikeRad() - spokePhaseRad)
                        + 0.06 * axisNoise;
                cirqueOuterReachM = 215.0 + 125.0 * snowErosion + 38.0 * hardness + 42.0 * axisNoise;
                cirqueElongation = 1.0 + 0.60 * snowErosion + 0.30 * (1.0 - hardness)
                        + 0.45 * structuralNoise;
                cirqueDepthM = 18.0 + 74.0 * snowErosion * (0.48 + 0.52 * hardness)
                        + 12.0 * stress.thrustProximity() + 24.0 * structuralNoise + 12.0 * axisNoise;
                crownAngularWarp = 0.12 * (2.0 * structuralNoise - 1.0)
                        + 0.07 * Math.sin(stress.jointStrikeRad() - spokePhaseRad);
                crownToeFactor = 0.24 + 0.88 * V6DeterministicHash.unitDouble(
                        V6DeterministicHash.hashCoords(seed ^ 0xC1A0_0A13L, cellX, cellZ))
                        + 0.12 * hardness;
            }
        }

        if (summitStyle == SummitStyle.BROAD_CAP) facetCount = 2;

        double effectiveReliefM = Math.max(300.0, peakElevationM - valleyBaseM);
        int wallElevInt = (int) Math.round(valleyBaseM + 0.69 * effectiveReliefM);
        var wallLitho = bus.lithologyAt(ix, wallElevInt, iz);

        // Constant spill-sill elevation matched to the natural cirque-lip bedrock threshold at r ~ 132m
        double tarnSillM = Math.floor(valleyBaseM + 0.69 * effectiveReliefM);
        boolean impermeableSill = wallLitho.rockType() != ScientificRockType.LIMESTONE
                && wallLitho.permeabilityLog10() < -13.2;

        return new Nucleus(
                cellX, cellZ, nx, nz,
                peakElevationM, valleyBaseM, effectiveReliefM, ela,
                history, massif,
                facetCount, cirqueCount, spokePhaseRad, cirquePhaseRad, cirqueAxisRad,
                cirqueOuterReachM, cirqueElongation, cirqueDepthM, cirqueSnowErosion, cirqueHardness,
                cirqueWindAzimuthRad, cirqueWindStrength, crownAngularWarp, crownToeFactor,
                tarnSillM, impermeableSill,
                stress.thrustProximity(),
                summitLitho.rockType(), wallLitho.rockType(), wallLitho.ucsMpa(), wallLitho.beddingDipDeg(),
                stress.jointDipDeg(), summitStyle,
                crownRadiusM, crownShare, capShoulderM, apexGrade, gradeExcess,
                Math.cos(stress.jointStrikeRad()), Math.sin(stress.jointStrikeRad()), erosionAzimuthRad, erosionAsymmetry
        );
    }

    private static double cirqueInfluence(Nucleus n, double distanceM, double localReachM) {
        if (n.cirqueCount() <= 0 || localReachM <= 0.0) return 0.0;
        double supportM = localReachM * 1.24;
        double influence = 1.0 - V6DeterministicHash.smoothRamp(supportM * 0.62, supportM, distanceM);
        return influence * influence;
    }

    private static double cirqueAffinity(Nucleus n, long seed, double dx, double dz, SampleScratch scratch) {
        scratch.currentCirqueReachM = 0.0;
        scratch.currentCirqueElongation = 1.0;
        scratch.currentCirqueDepthM = 0.0;
        scratch.currentCirqueAzimuthRad = n.cirqueAxisRad();
        if (n.cirqueCount() <= 0) return 0.0;
        double distanceM = Math.hypot(dx, dz);
        double azimuth = Math.atan2(dz, dx);
        double relative = azimuth - n.cirquePhaseRad();
        double sectorPeriod = 2.0 * Math.PI / n.cirqueCount();
        double sectorPosition = relative / sectorPeriod - 0.5;
        int lowerSector = (int) Math.floor(sectorPosition);
        double sectorBlend = V6DeterministicHash.quinticSmoothstep(sectorPosition - lowerSector);
        int lowerIndex = Math.floorMod(lowerSector, n.cirqueCount());
        int upperIndex = Math.floorMod(lowerSector + 1, n.cirqueCount());
        double lowerNoise = cirqueSectorNoise(n, seed, lowerIndex);
        double upperNoise = cirqueSectorNoise(n, seed, upperIndex);
        double lowerBearing = n.cirquePhaseRad() + (lowerSector + 0.5) * sectorPeriod;
        double upperBearing = n.cirquePhaseRad() + (lowerSector + 1.5) * sectorPeriod;
        double lowerOffset = 0.28 * sectorPeriod * (lowerNoise - 0.5)
                + 0.10 * Math.sin(lowerBearing - n.cirqueAxisRad());
        double upperOffset = 0.28 * sectorPeriod * (upperNoise - 0.5)
                + 0.10 * Math.sin(upperBearing - n.cirqueAxisRad());
        double offset = V6DeterministicHash.lerp(lowerOffset, upperOffset, sectorBlend);
        double localBearing = n.cirquePhaseRad() + (lowerSector + 0.5 + sectorBlend) * sectorPeriod + offset;
        double downValley = Math.cos(azimuth - n.cirqueAxisRad());
        double lowerLee = Math.max(0.0, Math.cos(lowerBearing - n.cirqueWindAzimuthRad() - Math.PI));
        double upperLee = Math.max(0.0, Math.cos(upperBearing - n.cirqueWindAzimuthRad() - Math.PI));
        double lee = V6DeterministicHash.lerp(lowerLee, upperLee, sectorBlend);
        double sectorNoise = V6DeterministicHash.lerp(lowerNoise, upperNoise, sectorBlend);
        double reachFactor = V6DeterministicHash.clamp(
                0.82 + 0.24 * sectorNoise + 0.12 * n.cirqueSnowErosion()
                        + 0.08 * n.cirqueWindStrength() * lee,
                0.72, 1.28);
        double depthFactor = V6DeterministicHash.clamp(
                0.74 + 0.42 * sectorNoise + 0.18 * n.cirqueSnowErosion()
                        + 0.14 * n.cirqueHardness() + 0.12 * lee,
                0.65, 1.45);
        double elongationFactor = V6DeterministicHash.clamp(
                0.82 + 0.42 * sectorNoise + 0.25 * n.cirqueSnowErosion()
                        + 0.14 * (1.0 - n.cirqueHardness()) + 0.10 * lee,
                0.70, 1.42);
        double localReach = n.cirqueOuterReachM() * reachFactor;
        double localElongation = n.cirqueElongation() * elongationFactor;
        scratch.currentCirqueReachM = localReach;
        scratch.currentCirqueElongation = localElongation;
        scratch.currentCirqueDepthM = n.cirqueDepthM() * depthFactor;
        scratch.currentCirqueAzimuthRad = localBearing;
        double openingRelative = azimuth - (n.cirquePhaseRad() + offset);
        double warped = openingRelative + 0.15 * Math.sin(2.0 * openingRelative + n.crownAngularWarp());
        double sector = Math.cos(n.cirqueCount() * warped);
        double angularBasin = V6DeterministicHash.smoothRamp(-0.24, 0.62, -sector);
        double outerRadiusM = localReach
                * Math.clamp(1.0 + 0.19 * (localElongation - 1.0) * downValley, 0.70, 1.24);
        double radialBasin = V6DeterministicHash.smoothRamp(100.0, 172.0, distanceM)
                * (1.0 - V6DeterministicHash.smoothRamp(outerRadiusM - 72.0, outerRadiusM, distanceM));
        double outletOpen = 1.0 - 0.28 * V6DeterministicHash.smoothRamp(0.28, 0.92, downValley)
                * V6DeterministicHash.smoothRamp(outerRadiusM - 168.0, outerRadiusM, distanceM);
        return V6DeterministicHash.clamp(angularBasin * radialBasin * outletOpen, 0.0, 1.0);
    }

    private static double cirqueSectorNoise(Nucleus n, long seed, int sector) {
        long nucleus = ((long) n.cellX() << 32) ^ (n.cellZ() & 0xFFFF_FFFFL);
        long hash = V6DeterministicHash.hashCoords(seed ^ 0xC1A0_0A14L, nucleus, sector);
        return V6DeterministicHash.unitDouble(hash);
    }

}
