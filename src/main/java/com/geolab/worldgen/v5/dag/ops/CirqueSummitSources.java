package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntToDoubleFunction;

/** Spatial evidence only: no summit may be classified from these receipts alone. */
public final class CirqueSummitSources {
    public static final int RADIUS = 8;
    // The maximum centered square within the existing S2 history memory bound.
    private static final int BASIN_RADIUS = 21;
    static final int WIDE_BASIN_RADIUS = 42;
    private static final int DIAM = 2 * RADIUS + 1;
    private static final Comparator<Wall> WALL_ORDER = Comparator.comparingDouble(Wall::loss).reversed()
            .thenComparingInt(Wall::toeZ).thenComparingInt(Wall::toeX)
            .thenComparingInt(Wall::wallZ).thenComparingInt(Wall::wallX);
    public record Wall(int toeX, int toeZ, int wallX, int wallZ, double loss, double angle) {}
    public record Candidate(int x, int z, List<Wall> walls) {
        public Candidate { walls = List.copyOf(walls); }
    }
    private record MeasuredWall(Wall wall, CirqueSourceProfile.Profile profile) {}
    private record BasinWall(Wall wall, CirqueDrainageBasins.Basin basin) {}
    record BasinReceipt(int group, Wall wall, CirqueDrainageBasins.Basin basin, int phases) {}
    enum SourceMode { CONNECTED_ICE, LOCAL_OUTLETS, CIRQUE_PROFILES, DRAINAGE_BASINS, PHASE_FLOW_BASINS }

    static SourceMode modeFor(String model) {
        if (S2MacroPatchEngine.hasCirqueFlowEvidence(model)) return SourceMode.PHASE_FLOW_BASINS;
        if (S2MacroPatchEngine.hasCirqueDrainageBasins(model)) return SourceMode.DRAINAGE_BASINS;
        if (S2MacroPatchEngine.hasTransientMargins(model)) return SourceMode.CIRQUE_PROFILES;
        return S2MacroPatchEngine.hasSustainedCirques(model) ? SourceMode.LOCAL_OUTLETS : SourceMode.CONNECTED_ICE;
    }

    static int supportRadius(SourceMode mode) {
        return switch (mode) {
            case DRAINAGE_BASINS, PHASE_FLOW_BASINS -> BASIN_RADIUS;
            case CIRQUE_PROFILES -> RADIUS + CirqueSourceProfile.OUTLET_REACH;
            default -> RADIUS;
        };
    }

    public static List<Candidate> find(SeededCirqueHistory.Window w, int left, int top, int width, int height) {
        return find(w, left, top, width, height, SourceMode.CONNECTED_ICE);
    }

    static List<Candidate> find(SeededCirqueHistory.Window w, int left, int top, int width, int height,
                                SourceMode mode) {
        int s = w.input().side();
        int history = mode == SourceMode.DRAINAGE_BASINS || mode == SourceMode.PHASE_FLOW_BASINS
                ? SeededCirqueHistory.historyHalo(S2MacroPatchEngine.CIRQUE_DRAINAGE_BASIN_VERSION)
                : CirqueWallHistory.CATCHMENT_HALO;
        int margin = history + supportRadius(mode);
        if (left < margin || top < margin || left+width > s-margin || top+height > s-margin)
            throw new IllegalArgumentException("incomplete cirque history around summit");
        var candidates = new ArrayList<Candidate>();
        var bed = w.input().bed();
        for (int z = top; z < top+height; z++) for (int x = left; x < left+width; x++) {
            int center = z*s+x;
            boolean summit = true;
            for (int dz = -2; dz <= 2 && summit; dz++) for (int dx = -2; dx <= 2; dx++)
                if ((dx != 0 || dz != 0) && bed[center+dz*s+dx] >= bed[center]) summit = false;
            if (!summit) continue;
            List<Wall> faces = faces(w, x, z, mode);
            if (faces.size() < 3) continue;
            var enclosing = enclosingFaces(faces);
            if (!enclosing.isEmpty())
                candidates.add(new Candidate(world(w.minNodeX(),x),world(w.minNodeZ(),z),enclosing));
        }
        return List.copyOf(candidates);
    }

    static List<Wall> faces(SeededCirqueHistory.Window w, int x, int z, SourceMode mode) {
        return switch (mode) {
            case CONNECTED_ICE -> attachedWalls(w, x, z);
            case LOCAL_OUTLETS -> drainedWalls(w, x, z);
            case CIRQUE_PROFILES -> profiledWalls(w, x, z);
            case DRAINAGE_BASINS -> basinWalls(w, x, z);
            case PHASE_FLOW_BASINS -> basinWalls(w, x, z, BASIN_RADIUS, null, true);
        };
    }

    static List<CirquePeakAnchors.Anchor> findFineAnchors(SeededCirqueHistory.Window w, int left, int top,
            int width, int height, S2InheritedRelief relief, Runnable checkpoint) {
        return findFineAnchors(w, left, top, width, height, relief, null, checkpoint);
    }

    static List<CirquePeakAnchors.Anchor> findFineAnchors(SeededCirqueHistory.Window w, int left, int top,
            int width, int height, S2InheritedRelief relief, CirquePeakAnchors.Surface wallCorrection, Runnable checkpoint) {
        if (left < BASIN_RADIUS || top < BASIN_RADIUS || left + width > w.input().side() - BASIN_RADIUS
                || top + height > w.input().side() - BASIN_RADIUS)
            throw new IllegalArgumentException("incomplete cirque history around fine summit");
        if (!hasResolvedWallLoss(w, left, top, width, height, checkpoint)) return List.of();
        return CirquePeakAnchors.find(w, left, top, width, height, relief, wallCorrection, checkpoint);
    }

    static java.util.Optional<Candidate> observeCandidate(SeededCirqueHistory.Window local,
            CirquePeakAnchors.Anchor anchor, java.util.function.Supplier<SeededCirqueHistory.Window> wide) {
        return observeCandidate(local,anchor,wide,false);
    }

    static java.util.Optional<Candidate> observeCandidate(SeededCirqueHistory.Window local,
            CirquePeakAnchors.Anchor anchor, java.util.function.Supplier<SeededCirqueHistory.Window> wide,
            boolean retainAlternatives) {
        // A wider catchment cannot add steep retreat receipts near the summit.
        if (!canSurroundPeak(finePeakFaces(local, anchor, null, BASIN_RADIUS, RADIUS, true)))
            return java.util.Optional.empty();
        var independent = finePeakFaces(wide.get(), anchor, null, WIDE_BASIN_RADIUS, RADIUS);
        var enclosing = enclosingFaces(independent);
        return enclosing.isEmpty() ? java.util.Optional.empty()
                : java.util.Optional.of(new Candidate(anchor.worldX(), anchor.worldZ(), retainAlternatives ? independent : enclosing));
    }

    private static boolean hasResolvedWallLoss(SeededCirqueHistory.Window w, int left, int top, int width,
                                               int height, Runnable checkpoint) {
        var cuts = w.result().wallByToeDirection();
        int side = w.input().side();
        for (int z = top - RADIUS; z < top + height + RADIUS; z++) {
            checkpoint.run();
            for (int i = 8 * (z * side + left - RADIUS); i < 8 * (z * side + left + width + RADIUS); i++)
                if (cuts[i] >= 1) return true;
        }
        return false;
    }

    static List<Wall> finePeakFaces(SeededCirqueHistory.Window w, CirquePeakAnchors.Anchor anchor, BasinProbe probe) {
        return finePeakFaces(w, anchor, probe, BASIN_RADIUS, RADIUS);
    }

    static List<Wall> finePeakFaces(SeededCirqueHistory.Window w, CirquePeakAnchors.Anchor anchor, BasinProbe probe,
                                    int basinRadius, int toeRadius) {
        return finePeakFaces(w, anchor, probe, basinRadius, toeRadius, false);
    }

    static List<Wall> finePeakFaces(SeededCirqueHistory.Window w, CirquePeakAnchors.Anchor anchor, BasinProbe probe,
                                            int basinRadius, int toeRadius, boolean receiptsOnly) {
        return basinWalls(w, anchor.nodeX() - w.minNodeX(), anchor.nodeZ() - w.minNodeZ(), basinRadius,
                probe, true, toeRadius, anchor, receiptsOnly);
    }

    static List<Wall> drainedWalls(SeededCirqueHistory.Window w, int x, int z) {
        int side = w.input().side(), centre = z * side + x;
        var bed = w.input().bed();
        var result = w.result();
        var strongest = new HashMap<Integer, Wall>();
        IntToDoubleFunction evolvedBed = i -> bed[i] - result.wallCut()[i] - result.bedCut()[i];
        for (int v = -RADIUS; v <= RADIUS; v++) for (int u = -RADIUS; u <= RADIUS; u++) {
            if (u * u + v * v > RADIUS * RADIUS) continue;
            int toe = centre + u + v * side;
            if (result.transportedIce()[toe] <= 0 || bed[toe] >= bed[centre]) continue;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (u * dx + v * dz >= 0) continue;
                int wall = toe + dx + dz * side;
                if (bed[wall] >= bed[centre]) continue;
                double loss = result.wallFromToe(toe, dx, dz);
                if (loss < 1) continue;
                int across = dx * side - dz;
                double floor = evolvedBed.applyAsDouble(toe);
                if (evolvedBed.applyAsDouble(toe - across) < floor + 1
                        || evolvedBed.applyAsDouble(toe + across) < floor + 1) continue;
                int outlet = localOutlet(side, evolvedBed, x + u, z + v, x, z);
                Wall previous = strongest.get(outlet);
                if (previous == null || loss > previous.loss)
                    strongest.put(outlet, new Wall(world(w.minNodeX(), x + u), world(w.minNodeZ(), z + v),
                            world(w.minNodeX(), x + u + dx), world(w.minNodeZ(), z + v + dz), loss, Math.atan2(v, u)));
            }
        }
        return strongest.values().stream().sorted(WALL_ORDER).toList();
    }

    private static int localOutlet(int side, IntToDoubleFunction bed, int x, int z, int centreX, int centreZ) {
        while (true) {
            int node = z * side + x;
            double here = bed.applyAsDouble(node), bestGrade = 0;
            int nextX = x, nextZ = z;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                double grade = (here - bed.applyAsDouble(node + dz * side + dx)) / Math.hypot(dx, dz);
                if (grade > bestGrade) {
                    bestGrade = grade;
                    nextX = x + dx;
                    nextZ = z + dz;
                }
            }
            if (bestGrade == 0) return node;
            x = nextX;
            z = nextZ;
            int u = x - centreX, v = z - centreZ;
            if (u * u + v * v > RADIUS * RADIUS) return z * side + x;
        }
    }

    static List<Wall> profiledWalls(SeededCirqueHistory.Window w, int x, int z) {
        int side = w.input().side(), centre = z * side + x;
        var bed = w.input().bed();
        var result = w.result();
        var measured = new ArrayList<MeasuredWall>();
        IntToDoubleFunction surface = i -> bed[i] - result.wallCut()[i] - result.bedCut()[i]
                + (result.depositedSolid()[i] + result.remainingAlluvialSolid()[i]) / CirqueWallHistory.SOLID_FRACTION;
        for (int v = -RADIUS; v <= RADIUS; v++) for (int u = -RADIUS; u <= RADIUS; u++) {
            if (u * u + v * v > RADIUS * RADIUS) continue;
            int toe = centre + u + v * side;
            if (result.transportedIce()[toe] <= 0 || bed[toe] >= bed[centre]) continue;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (u * dx + v * dz >= 0) continue;
                int wall = toe + dx + dz * side;
                if (bed[wall] >= bed[centre]) continue;
                double loss = result.wallFromToe(toe, dx, dz);
                if (loss < 1) continue;
                var profile = CirqueSourceProfile.measure(side, centre, toe, dx, dz, surface, result.transportedIce());
                if (profile == null) continue;
                measured.add(new MeasuredWall(new Wall(world(w.minNodeX(), x + u), world(w.minNodeZ(), z + v),
                        world(w.minNodeX(), x + u + dx), world(w.minNodeZ(), z + v + dz), loss, Math.atan2(v, u)),
                        profile));
            }
        }
        int[] groups = new int[measured.size()];
        for (int a = 0; a < groups.length; a++) {
            groups[a] = a;
            for (int b = 0; b < a; b++) {
                if (measured.get(a).profile().sharesHollow(measured.get(b).profile(), side, surface))
                    groups[root(groups, b)] = root(groups, a);
            }
        }
        var strongest = new HashMap<Integer, Wall>();
        for (int i = 0; i < groups.length; i++)
            strongest.merge(root(groups, i), measured.get(i).wall(), (a,b) -> WALL_ORDER.compare(a,b) <= 0 ? a : b);
        return strongest.values().stream().sorted(WALL_ORDER).toList();
    }

    private static int root(int[] groups, int i) {
        while (groups[i] != i) {
            groups[i] = groups[groups[i]];
            i = groups[i];
        }
        return i;
    }

    static List<Wall> basinWalls(SeededCirqueHistory.Window w, int x, int z) {
        return basinWalls(w, x, z, BASIN_RADIUS, null);
    }

    static final class BasinProbe {
        Consumer<BasinReceipt> receipt;
        final EnumMap<CirqueDrainageBasins.Rejection, Integer> rejected = new EnumMap<>(CirqueDrainageBasins.Rejection.class);
        int steepCreditedFaces, geometryOutlets, disconnectedFaceOutletPairs, supportedFaces;
        final int[] steepBySector = new int[8], supportedBySector = new int[8];
        static int sector(Wall wall) {
            return Math.floorMod((int)Math.round(wall.angle() / (Math.PI / 4)), 8);
        }
        void reject(CirqueDrainageBasins.Rejection reason) { rejected.merge(reason, 1, Integer::sum); }
    }

    static List<Wall> basinWalls(SeededCirqueHistory.Window w, int x, int z, int basinRadius, BasinProbe probe) {
        return basinWalls(w, x, z, basinRadius, probe, false);
    }

    static List<Wall> basinWalls(SeededCirqueHistory.Window w, int x, int z, int basinRadius, BasinProbe probe,
                                boolean phaseFlow) {
        return basinWalls(w, x, z, basinRadius, probe, phaseFlow, RADIUS);
    }

    static List<Wall> basinWalls(SeededCirqueHistory.Window w, int x, int z, int basinRadius, BasinProbe probe,
                                boolean phaseFlow, int toeRadius) {
        return basinWalls(w, x, z, basinRadius, probe, phaseFlow, toeRadius, null, false);
    }

    private static List<Wall> basinWalls(SeededCirqueHistory.Window w, int x, int z, int basinRadius, BasinProbe probe,
                                         boolean phaseFlow, int toeRadius, CirquePeakAnchors.Anchor peak,
                                         boolean receiptsOnly) {
        int side = w.input().side(), centre = z * side + x;
        if (toeRadius < 1 || basinRadius <= toeRadius || x < basinRadius || z < basinRadius
                || x + basinRadius >= side || z + basinRadius >= side)
            throw new IllegalArgumentException("Incomplete cirque basin study window");
        var bed = w.input().bed();
        var result = w.result();
        var evidence = phaseFlow ? java.util.Objects.requireNonNull(result.flowEvidence(), "Missing phase flow") : null;
        var possible = new ArrayList<Wall>();
        int baseX = world(w.minNodeX(), x), baseZ = world(w.minNodeZ(), z), spacing = CirqueWallHistory.SPACING;
        double peakY = peak == null ? bed[centre] : peak.rockY();
        int offsetX = peak == null ? 0 : peak.worldX() - baseX, offsetZ = peak == null ? 0 : peak.worldZ() - baseZ;
        for (int v = -toeRadius; v <= toeRadius; v++) for (int u = -toeRadius; u <= toeRadius; u++) {
            if (u * u + v * v > toeRadius * toeRadius) continue;
            int toe = centre + u + v * side;
            int east = u * spacing - offsetX, south = v * spacing - offsetZ;
            double toeY = peak == null ? bed[toe] : bed[toe] - result.wallCut()[toe] - result.bedCut()[toe];
            if (result.transportedIce()[toe] <= 0 || toeY >= peakY) continue;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (east * dx + south * dz >= 0) continue;
                int wall = toe + dx + dz * side;
                double loss = result.wallFromToe(toe, dx, dz);
                double wallY = peak == null ? bed[wall] : bed[wall] - result.wallCut()[wall] - result.bedCut()[wall];
                if (loss < 1 || wallY >= peakY || !CirqueDrainageBasins.steepWall(
                        evolvedSurface(bed, result, wall) - evolvedSurface(bed, result, toe), spacing * Math.hypot(dx, dz)))
                    continue;
                possible.add(new Wall(baseX + u * spacing, baseZ + v * spacing, baseX + (u + dx) * spacing,
                        baseZ + (v + dz) * spacing, loss, peak == null ? Math.atan2(v, u) : Math.atan2(south, east)));
            }
        }
        if (probe != null) {
            probe.steepCreditedFaces = possible.size();
            for (var wall : possible) probe.steepBySector[BasinProbe.sector(wall)]++;
        }
        if (receiptsOnly) return List.copyOf(possible);
        if (possible.isEmpty()) return List.of();

        int size = 2 * basinRadius + 1;
        double[] surface = new double[size * size];
        var ice = phaseFlow ? null : new BitSet(surface.length);
        var directed = phaseFlow ? new int[surface.length] : null;
        for (int j = 0; j < surface.length; j++) {
            int i = centre + (j % size - basinRadius) + (j / size - basinRadius) * side;
            surface[j] = evolvedSurface(bed, result, i);
            if (phaseFlow) directed[j] = evidence.flow()[i];
            else if (result.transportedIce()[i] > 0) ice.set(j);
        }
        var drainage = new CirqueDrainageBasins(size, spacing, surface);
        var checked = new BitSet(surface.length);
        var basins = new CirqueDrainageBasins.Basin[surface.length];
        var measured = new ArrayList<BasinWall>();
        Consumer<CirqueDrainageBasins.Rejection> rejected = probe == null ? null : probe::reject;
        for (var wall : possible) {
            int u = (wall.toeX() - baseX) / spacing, v = (wall.toeZ() - baseZ) / spacing;
            int toe = (basinRadius + v) * size + basinRadius + u;
            int wallStages = phaseFlow ? evidence.wallStages(centre + v * side + u,
                    (wall.wallX() - wall.toeX()) / spacing, (wall.wallZ() - wall.toeZ()) / spacing) : 0;
            for (int mouth = drainage.downstream(toe); mouth >= 0; mouth = drainage.downstream(mouth)) {
                if ((u * spacing - offsetX) * (mouth % size - toe % size)
                        + (v * spacing - offsetZ) * (mouth / size - toe / size) <= 0) continue;
                if (!checked.get(mouth)) {
                    basins[mouth] = drainage.measure(mouth, null, rejected);
                    if (probe != null && basins[mouth] != null) probe.geometryOutlets++;
                    checked.set(mouth);
                }
                var basin = basins[mouth];
                if (basin == null) continue;
                if (phaseFlow ? drainage.reachedByIce(toe, basin, wallStages, directed)
                        : drainage.occupiedFloorBelow(toe, basin, ice)) {
                    measured.add(new BasinWall(wall, basin));
                    break;
                }
                if (probe != null) probe.disconnectedFaceOutletPairs++;
            }
        }
        if (probe != null) {
            probe.supportedFaces = measured.size();
            for (var face : measured) probe.supportedBySector[BasinProbe.sector(face.wall())]++;
        }
        int[] groups = new int[measured.size()];
        for (int a = 0; a < groups.length; a++) {
            groups[a] = a;
            for (int b = 0; b < a; b++) {
                var aa = measured.get(a).basin();
                var bb = measured.get(b).basin();
                if (aa.outlet() == bb.outlet() || aa.floor().intersects(bb.floor()))
                    groups[root(groups, b)] = root(groups, a);
            }
        }
        var strongest = new HashMap<Integer, Wall>();
        for (int i = 0; i < groups.length; i++) {
            int group = root(groups, i);
            var source = measured.get(i);
            var wall = source.wall();
            strongest.merge(group, wall, (a,b) -> WALL_ORDER.compare(a,b) <= 0 ? a : b);
            if (probe == null || probe.receipt == null) continue;
            int phases = 0;
            if (phaseFlow) {
                int u = (wall.toeX() - baseX) / spacing, v = (wall.toeZ() - baseZ) / spacing;
                int toe = (basinRadius + v) * size + basinRadius + u;
                int mask = evidence.wallStages(centre + v * side + u,
                        (wall.wallX() - wall.toeX()) / spacing, (wall.wallZ() - wall.toeZ()) / spacing);
                for (int bits = mask; bits != 0; bits &= bits - 1) {
                    int phase = Integer.lowestOneBit(bits);
                    if (drainage.reachedByIce(toe, source.basin(), phase, directed)) phases |= phase;
                }
            }
            probe.receipt.accept(new BasinReceipt(group, wall, source.basin(), phases));
        }
        return strongest.values().stream().sorted(WALL_ORDER).toList();
    }

    private static double evolvedSurface(double[] bed, CirqueWallHistory.Result result, int i) {
        return bed[i] - result.wallCut()[i] - result.bedCut()[i]
                + (result.depositedSolid()[i] + result.remainingAlluvialSolid()[i]) / CirqueWallHistory.SOLID_FRACTION;
    }

    static List<Wall> attachedWalls(SeededCirqueHistory.Window w, int x, int z) {
        int s = w.input().side(), center = z*s+x;
        var bed = w.input().bed();
        boolean[] seen = new boolean[DIAM*DIAM];
        int[] queue = new int[seen.length];
        var faces = new ArrayList<Wall>();
        for (int a = 0; a < seen.length; a++) {
            int u = a%DIAM-RADIUS, v = a/DIAM-RADIUS;
            if (seen[a] || u*u+v*v > RADIUS*RADIUS || w.result().transportedIce()[center+u+v*s] <= 0) continue;
            seen[a] = true; queue[0] = a;
            Wall best = null;
            for (int k = 0, count = 1; k < count; k++) {
                int p = queue[k], du = p%DIAM-RADIUS, dv = p/DIAM-RADIUS, toe = center+du+dv*s;
                for (int vz = -1; vz <= 1; vz++) for (int ux = -1; ux <= 1; ux++) {
                    if (ux == 0 && vz == 0) continue;
                    int uu = du+ux, vv = dv+vz;
                    if (uu*uu+vv*vv > RADIUS*RADIUS) continue;
                    int target = RADIUS+uu+(RADIUS+vv)*DIAM, wall = center+uu+vv*s;
                    if (!seen[target] && w.result().transportedIce()[wall] > 0) {
                        seen[target] = true; queue[count++] = target;
                    }
                    if (du*ux+dv*vz >= 0 || bed[toe] >= bed[center] || bed[wall] >= bed[center]) continue;
                    double loss = w.result().wallFromToe(toe,ux,vz);
                    if (loss < 1 || (best != null && loss <= best.loss)) continue;
                    best = new Wall(world(w.minNodeX(),x+du),world(w.minNodeZ(),z+dv),
                            world(w.minNodeX(),x+uu),world(w.minNodeZ(),z+vv),loss,Math.atan2(dv,du));
                }
            }
            if (best != null) faces.add(best);
        }
        faces.sort(Comparator.comparingDouble(Wall::loss).reversed());
        return faces;
    }

    static List<Wall> enclosingFaces(List<Wall> faces) {
        if (faces.size() >= 4) {
            List<Wall> best = List.of();
            double bestLoss = -1.0;
            for (int a = 0; a < faces.size(); a++) for (int b = a + 1; b < faces.size(); b++)
                for (int c = b + 1; c < faces.size(); c++) for (int d = c + 1; d < faces.size(); d++) {
                    var selected = List.of(faces.get(a), faces.get(b), faces.get(c), faces.get(d));
                    if (!encloses(selected, Math.PI / 12.0)) continue;
                    double loss = selected.stream().mapToDouble(Wall::loss).sum();
                    if (loss > bestLoss) {
                        bestLoss = loss;
                        best = selected;
                    }
                }
            if (!best.isEmpty()) return best;
        }
        return enclosingTriplet(faces);
    }

    // A qualifying subset cannot enclose the peak if the full set fits in a
    // closed half-plane. This scan does not assert independent cirque basins.
    static boolean canSurroundPeak(List<Wall> faces) {
        return faces.size() >= 3 && encloses(faces, 0);
    }

    private static List<Wall> enclosingTriplet(List<Wall> faces) {
        for (int a=0; a<faces.size(); a++) for (int b=a+1; b<faces.size(); b++)
            for (int c=b+1; c<faces.size(); c++) {
                var selected = List.of(faces.get(a), faces.get(b), faces.get(c));
                if (encloses(selected, Math.PI / 6.0)) return selected;
            }
        return List.of();
    }

    private static boolean encloses(List<Wall> selected, double minimumGap) {
        double[] ang = selected.stream().mapToDouble(Wall::angle).sorted().toArray();
        double smallest = Double.POSITIVE_INFINITY, largest = 0.0;
        for (int i = 0; i < ang.length; i++) {
            double gap = i + 1 < ang.length ? ang[i + 1] - ang[i] : 2 * Math.PI - ang[i] + ang[0];
            smallest = Math.min(smallest, gap);
            largest = Math.max(largest, gap);
        }
        return smallest >= minimumGap && largest < Math.PI;
    }

    private static int world(int min, int index) { return (min+index)*CirqueWallHistory.SPACING; }
    private CirqueSummitSources() {}
}
