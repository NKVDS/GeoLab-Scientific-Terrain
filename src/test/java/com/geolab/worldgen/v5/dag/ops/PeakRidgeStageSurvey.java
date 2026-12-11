package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.FrozenMacroPatch;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/** Follow a fixed pair of transverse flanks through the actual metre projection of each stage. */
final class PeakRidgeStageSurvey {
    private static final int RINGS = 22;
    private static final int SPACING = 2;

    static void verifyLayeredSurface(S2MacroPatchEngine engine, int x, int z) throws IOException {
        var path = Path.of("build", "layered-talus-ridge-" + engine.worldIdentity().seed() + "-" + x + "-" + z + ".csv");
        int columns = 0;
        try (var in = Files.newBufferedReader(path)) {
            if (!"x,z,bedrock_y,control_bedrock_y,published_bedrock_y".equals(in.readLine()))
                throw new IllegalArgumentException("Expected a layered talus trial export: " + path);
            for (int dz=-104; dz<=104; dz+=SPACING) for (int dx=-104; dx<=104; dx+=SPACING) {
                String line = in.readLine();
                String[] row = line == null ? new String[0] : line.split(",", -1);
                int wx = x+dx, wz = z+dz;
                if (row.length!=5 || Integer.parseInt(row[0])!=wx || Integer.parseInt(row[1])!=wz)
                    throw new IllegalArgumentException("Incomplete reference surface at " + wx + "," + wz);
                int expected = Integer.parseInt(row[2]);
                int actual = engine.projectColumn(wx,wz).bedrockTop();
                if (expected!=actual)
                    throw new AssertionError("Layered model differs from the original trial at " + wx + "," + wz
                            + ": " + expected + " vs " + actual);
                columns++;
            }
            if (in.readLine()!=null) throw new IllegalArgumentException("Unexpected extra reference cells in " + path);
        }
        System.out.printf("LAYERED_TALUS_SURFACE_OK seed=%d x=%d z=%d columns=%d%n",engine.worldIdentity().seed(),x,z,columns);
    }

    static void reportGrid(S2MacroPatchEngine engine, int x, int z, boolean layeredTalus) throws IOException {
        var columns = new LinkedHashMap<Column, Integer>();
        for (int dz = -104; dz <= 104; dz += SPACING) for (int dx = -104; dx <= 104; dx += SPACING)
            columns.put(new Column(x+dx,z+dz),columns.size());
        var active = replay(engine,columns,null,false,false).lastEntry().getValue();
        var old = replay(engine.withoutCirqueOccupation(),columns,null,false,false).lastEntry().getValue();
        var projection = layeredTalus ? null : WallFaceProjection.Mode.TOE_CONNECTED;
        var trial = replay(engine,columns,projection,false,false,layeredTalus).lastEntry().getValue();
        String prefix = layeredTalus ? "layered-talus-ridge-" : "toe-connected-ridge-";
        var path = Path.of("build", prefix + engine.worldIdentity().seed() + "-" + x + "-" + z + ".csv");
        try (var out = Files.newBufferedWriter(path)) {
            out.write("x,z,bedrock_y,control_bedrock_y,published_bedrock_y\n");
            for (var entry : columns.entrySet()) {
                var p = entry.getKey();
                int i = entry.getValue();
                out.write(p.x + "," + p.z + "," + trial[i] + "," + old[i] + "," + active[i] + "\n");
            }
        }
        System.out.printf("RIDGE_GRID x=%d z=%d columns=%d spacing_m=%d file=%s%n", x,z,columns.size(),SPACING,path);
    }

    static void report(S2MacroPatchEngine active, int x, int z, int[] bearings, WallFaceProjection.Mode projection) {
        report(active,x,z,bearings,projection,false);
    }

    static void report(S2MacroPatchEngine active, int x, int z, int[] bearings,
                       WallFaceProjection.Mode projection, boolean contactTrial) {
        if (bearings.length != RINGS || Arrays.stream(bearings).anyMatch(a -> a < 0 || a >= 360))
            throw new IllegalArgumentException("Expected bearings in [0,360) for radii 16..100 m, step 4");
        var columns = new LinkedHashMap<Column, Integer>();
        var sections = new ArrayList<Section>();
        for (int i = 0; i < RINGS; i++) {
            int radius = 16 + 4 * i, bearing = bearings[i];
            sections.add(new Section(onRing(columns, x, z, radius, bearing),
                    onRing(columns, x, z, radius, bearing - 20), onRing(columns, x, z, radius, bearing + 20)));
        }
        var evolved = replay(active, columns, null, true, false);
        var control = replay(active.withoutCirqueOccupation(), columns, null, true, false);
        if (projection != null || contactTrial) {
            var trial = replay(active, columns, projection, true, contactTrial);
            String published = S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(active.worldIdentity().model()) ? "V76" : "V75";
            String label = contactTrial ? "FACE_CONTACT" : "FACE_" + projection;
            compare(trial, evolved, sections, columns.size(), label + "_VS_" + published);
            compare(trial, control, sections, columns.size(), label + "_VS_NO_ICE");
            if (contactTrial) {
                int[] initial = evolved.get("v5.palaeo.antecedent_valleys");
                int[] oldWall = evolved.get("v5.palaeo.cirque_headwalls"), newWall = trial.get("v5.palaeo.cirque_headwalls");
                System.out.printf("FACE_CONTACT_SAMPLE columns=%d changed=%d published_voxel_loss=%d trial_voxel_loss=%d%n",
                        columns.size(), IntStream.range(0,oldWall.length).filter(j->oldWall[j]!=newWall[j]).count(),
                        IntStream.range(0,oldWall.length).map(j->initial[j]-oldWall[j]).sum(),
                        IntStream.range(0,oldWall.length).map(j->initial[j]-newWall[j]).sum());
            }
            reportContinuity(trial.lastEntry().getValue(), evolved.lastEntry().getValue(), sections, "VS_" + published);
            reportContinuity(trial.lastEntry().getValue(), control.lastEntry().getValue(), sections, "VS_NO_ICE");
            return;
        }
        compare(evolved, control, sections, columns.size(), "RIDGE_STAGE");
        if (S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(active.worldIdentity().model())) {
            var op = active.solver().operators().stream().filter(CirquePatchOperator.class::isInstance)
                    .map(CirquePatchOperator.class::cast).findFirst().orElseThrow();
            int spacing = CirqueWallHistory.SPACING;
            var history = op.observeAroundPeak(new CirquePeakAnchors.Anchor(
                    Math.floorDiv(x, spacing), Math.floorDiv(z, spacing), x, z, 0), () -> {});
            reportCut(history, columns, sections, evolved.get("v5.palaeo.antecedent_valleys"), evolved.get(op.id()));
        }
    }

    static void verifyContact() {
        double inf = Double.POSITIVE_INFINITY;
        if (CirqueWallContact.openHeight(0,0,4,8,12,24) != inf
                || CirqueWallContact.openHeight(0,0,10,18,14,24) != 6
                || CirqueWallContact.openHeight(0,0,12,26,23,24) != 0
                || CirqueWallContact.openHeight(0,19,10,18,14,24) != inf)
            throw new AssertionError("Contact screen confused an active barrier with a smooth or buried transect");
        int side = 5, toe = 12, wall = toe + 1, face = 8 * toe, n = side * side;
        double[] rock = new double[n], ground = new double[n], start = new double[n], end = new double[n], frost = new double[n];
        boolean[] flowing = new boolean[n];
        flowing[toe] = true;
        rock[wall] = 24;
        start[toe] = 6;
        end[toe] = 18;
        frost[wall] = .0625;
        double[] exposure = new double[8*n], weighted = new double[8*n], departure = new double[2*n];
        CirqueWallHistory.WallVisibility limit = (i,j,d,bed,toeGround) -> i == toe && j == wall ? 8 : inf;
        CirqueWallHistory.accumulateFaceExposure(side,rock,ground,start,end,flowing,5,exposure,null,frost,weighted,limit);
        if (Math.abs(exposure[face] - 5 * 94.0 / 12) > 1e-12 || weighted[face] != exposure[face] * .25)
            throw new AssertionError("Limited direct exposure must integrate the ice crossing, not clip the mean");
        Arrays.fill(exposure,0);
        Arrays.fill(weighted,0);
        departure[2*toe] = -2;
        CirqueWallHistory.accumulateFaceExposure(side,rock,ground,start,end,flowing,5,exposure,departure,frost,weighted,limit);
        if (exposure[face] != 40 || weighted[face] != 10)
            throw new AssertionError("A gap cannot add exposure above the visible rock stock");
        Arrays.fill(exposure,0);
        Arrays.fill(weighted,0);
        CirqueWallHistory.accumulateFaceExposure(side,rock,ground,start,end,flowing,5,exposure,departure,frost,weighted,
                (i,j,d,bed,toeGround)->0);
        if (Arrays.stream(exposure).sum()!=0 || Arrays.stream(weighted).sum()!=0)
            throw new AssertionError("A fully screened face cannot supply direct or marginal erosion");
        System.out.println("WALL_CONTACT_OK smooth=true partial=true fully_screened=true buried_barrier=true time_integrated=true gap_budget=true");
    }

    private static void reportContinuity(int[] after, int[] before, List<Section> sections, String label) {
        int run = 0, longest = 0, previousRun = 0, previousLongest = 0, gainRun = 0, longestGain = 0;
        for (var section : sections) {
            double relief = section.relief(after), previous = section.relief(before);
            run = relief >= 2 ? run + 1 : 0;
            previousRun = previous >= 2 ? previousRun + 1 : 0;
            gainRun = relief >= 2 && relief - previous >= 1 ? gainRun + 1 : 0;
            longest = Math.max(longest, run);
            previousLongest = Math.max(previousLongest, previousRun);
            longestGain = Math.max(longestGain, gainRun);
        }
        System.out.printf("RIDGE_FIXED_PATH comparison=%s rings=%d longest_2m_relief=%d->%d longest_1m_gain=%d%n",
                label, sections.size(), previousLongest, longest, longestGain);
    }

    private static void compare(Map<String, int[]> evolved, Map<String, int[]> control,
                                List<Section> sections, int columns, String label) {
        int[] before = null;
        for (var row : evolved.entrySet()) {
            if (control.containsKey(row.getKey())) before = control.get(row.getKey());
            else if (!row.getKey().equals("v5.palaeo.cirque_headwalls") || before == null)
                throw new AssertionError("Unexpected stage missing from control: " + row.getKey());
            int[] after = row.getValue(), old = before;
            double[] delta = sections.stream().mapToDouble(s -> s.relief(after) - s.relief(old)).sorted().toArray();
            System.out.printf(Locale.ROOT,
                    "%s id=%s rings=%d columns=%d median_delta_m=%.3f stronger=%d weaker=%d%n",
                    label, row.getKey(), RINGS, columns, (delta[RINGS / 2 - 1] + delta[RINGS / 2]) / 2,
                    Arrays.stream(delta).filter(d -> d >= 1).count(), Arrays.stream(delta).filter(d -> d <= -1).count());
        }
    }

    static void verifyProjection() {
        int side = 13, centre = 6 * side + 6;
        var east = new double[side * side];
        var west = new double[side * side];
        var planar = new double[side * side];
        var scratch = WallFaceProjection.scratch();
        IntToDoubleFunction ridge = i -> 2500 - 4 * Math.abs(i % side - 6);
        var graded = WallFaceProjection.Mode.GRADED;
        WallFaceProjection.adjust(centre, side, 1, 0, 2, ridge, scratch, east, graded);
        WallFaceProjection.adjust(centre, side, -1, 0, 2, ridge, scratch, west, graded);
        WallFaceProjection.adjust(centre, side, 1, 0, 2, i -> 2500 - 4 * (i % side), scratch, planar, graded);
        if (!(east[centre] < 0 && east[centre + 1] > 0 && west[centre] < 0 && west[centre - 1] > 0))
            throw new AssertionError("Both faces must receive their own downhill loss reweighting");
        for (var values : List.of(east, west, planar))
            if (Math.abs(Arrays.stream(values).sum()) > 1e-12)
                throw new AssertionError("Face projection changed the donor's total loss");
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            if (planar[i] != 0 || Math.abs(east[i] - west[z * side + side - 1 - x]) > 1e-12)
                throw new AssertionError("Planar or mirrored face control failed");
        }
        IntToDoubleFunction rugged = i -> 2500 + 12 * Math.sin(i % side * .85) * Math.cos(i / side * .76);
        int reach = WallFaceProjection.REACH;
        for (var mode : WallFaceProjection.Mode.values()) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            int norm = Math.abs(dx) + Math.abs(dz);
            if (norm == 0) continue;
            var adjustment = new double[side * side];
            WallFaceProjection.adjust(centre, side, dx, dz, 3, rugged, scratch, adjustment, mode);
            if (Math.abs(Arrays.stream(adjustment).sum()) > 1e-12)
                throw new AssertionError("Nonconservative donor orientation: " + dx + "," + dz);
            for (int z = -reach; z <= reach; z++) for (int x = -reach; x <= reach; x++) {
                double base = 3 * (reach - Math.abs(x)) * (reach - Math.abs(z)) / (reach * (double) reach)
                        * (1 + (x*dx + z*dz) / (reach * (double) norm));
                double projected = base + adjustment[centre + z * side + x];
                if (projected < -1e-12 || projected > 2 * base + 1e-12)
                    throw new AssertionError("Wall loss exceeds its bounded support: " + x + "," + z);
            }
        }
        Arrays.fill(east, 0);
        Arrays.fill(west, 0);
        var connected = WallFaceProjection.Mode.TOE_CONNECTED;
        WallFaceProjection.adjust(centre, side, 1, 0, 2, ridge, scratch, east, connected);
        WallFaceProjection.adjust(centre, side, -1, 0, 2, ridge, scratch, west, connected);
        var flat = new double[east.length];
        WallFaceProjection.adjust(centre, side, 1, 0, 2, i -> 2500, scratch, flat, connected);
        if (!(east[centre] < 0 && east[centre + 1] > 0 && east[centre - 1] < 0 && east[centre + 4 * side + 1] < 0))
            throw new AssertionError("Nonconnected slope or divide received additional wall debit");
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            if (flat[i] != 0 || Math.abs(east[i] - west[z * side + side - 1 - x]) > 1e-12)
                throw new AssertionError("Flat or mirrored drainage control failed");
        }
        System.out.println("WALL_FACE_PROJECTION_OK mirrored=true planar_unchanged=true conservative=true directions=8 bounded=true connected_face=true");
    }

    private static void reportCut(SeededCirqueHistory.Window history, Map<Column, Integer> columns,
                                  List<Section> sections, int[] before, int[] after) {
        double[][] cut = new double[3][columns.size()];
        for (var c : columns.entrySet()) {
            int col = c.getValue(), x = c.getKey().x, z = c.getKey().z;
            double fx = Math.floorMod(x, 4) * .25, fz = Math.floorMod(z, 4) * .25;
            for (int dz = 0; dz <= 1; dz++) for (int dx = 0; dx <= 1; dx++) {
                double weight = (dx == 0 ? 1 - fx : fx) * (dz == 0 ? 1 - fz : fz);
                if (weight == 0) continue;
                interpolateCut(history, (Math.floorDiv(x, 4) + dx) * 4, (Math.floorDiv(z, 4) + dz) * 4,
                        weight, cut, col);
            }
            double continuous = cut[0][col] + cut[1][col] + cut[2][col];
            if (Math.abs(before[col] - after[col] - continuous) > 1.0005)
                throw new AssertionError("Cut components do not reproduce metre-rounded lowering at " + c.getKey());
        }
        String[] names = {"basal", "wall_symmetric", "wall_directional_adjustment"};
        for (int k = 0; k < names.length; k++) {
            double[] field = cut[k];
            double[] excess = sections.stream().mapToDouble(s -> s.crest.at(i -> field[i])
                    - s.upperFlank(before).at(i -> field[i])).sorted().toArray();
            System.out.printf(Locale.ROOT,"RIDGE_ICE_CUT component=%s crest_minus_old_upper_flank_median_m=%.4f%n",
                    names[k], (excess[RINGS / 2 - 1] + excess[RINGS / 2]) / 2);
        }
    }

    private static void interpolateCut(SeededCirqueHistory.Window history, int x, int z, double weight,
                                       double[][] cut, int column) {
        int m = CirqueWallHistory.SPACING, side = history.input().side();
        int gx = Math.floorDiv(x, m) - history.minNodeX(), gz = Math.floorDiv(z, m) - history.minNodeZ();
        if (gx < 1 || gz < 1 || gx + 2 >= side || gz + 2 >= side)
            throw new AssertionError("Process history does not cover the projection stencil");
        double fx = Math.floorMod(x, m) / (double) m, fz = Math.floorMod(z, m) / (double) m;
        var r = history.result();
        for (int dz = 0; dz <= 1; dz++) for (int dx = 0; dx <= 1; dx++) {
            int i = (gz + dz) * side + gx + dx;
            double w = weight * (dx == 0 ? 1 - fx : fx) * (dz == 0 ? 1 - fz : fz);
            cut[0][column] += w * r.bedCut()[i];
            cut[1][column] += w * r.wallCut()[i];
            for (int vz = -1; vz <= 1; vz++) for (int vx = -1; vx <= 1; vx++) {
                int norm = Math.abs(vx) + Math.abs(vz);
                if (norm > 0) cut[2][column] += w * r.wallFromToe(i + vz * side + vx, -vx, -vz)
                        * ((fx - dx) * vx + (fz - dz) * vz) / norm;
            }
        }
    }

    private static Reading onRing(Map<Column, Integer> columns, int x, int z, int radius, int degrees) {
        double a = Math.toRadians(degrees), dx = radius * Math.sin(a) / SPACING,
                dz = -radius * Math.cos(a) / SPACING;
        int ix = (int) Math.floor(dx), iz = (int) Math.floor(dz);
        int[] ids = IntStream.range(0, 4).map(i -> columns.computeIfAbsent(
                new Column(x + (ix + (i & 1)) * SPACING, z + (iz + (i >> 1)) * SPACING),
                ignored -> columns.size())).toArray();
        return new Reading(ids, dx - ix, dz - iz);
    }

    private static LinkedHashMap<String, int[]> replay(S2MacroPatchEngine engine, Map<Column, Integer> columns,
                                                       WallFaceProjection.Mode projection, boolean allStages, boolean contactTrial) {
        return replay(engine,columns,projection,allStages,contactTrial,false);
    }

    private static LinkedHashMap<String, int[]> replay(S2MacroPatchEngine engine, Map<Column, Integer> columns,
            WallFaceProjection.Mode projection, boolean allStages, boolean contactTrial, boolean layeredTalus) {
        var buckets = new LinkedHashMap<Column, List<Column>>();
        for (Column c : columns.keySet()) buckets.computeIfAbsent(new Column(c.x >> 7, c.z >> 7),
                ignored -> new ArrayList<>()).add(c);
        var solver = engine.solver();
        boolean wallTrial = contactTrial || layeredTalus;
        var stages = wallTrial ? solver.operators().stream().map(op->op instanceof CirquePatchOperator cirques
                ? cirques.wallTrial(contactTrial,layeredTalus) : op).toList() : solver.operators();
        var ctx = new GeoOperator.Context(engine.worldIdentity().seed(), engine.worldIdentity(), () -> false);
        var output = new LinkedHashMap<String, int[]>();
        for (var bucket : buckets.entrySet()) {
            Column key = bucket.getKey();
            var w = new GeoStateWindow(key.x, key.z, solver.totalHalo4m());
            for (var op : stages) {
                int inset = w.activeInset4m();
                if (projection != null && op instanceof CirquePatchOperator cirques) cirques.applyFaceAlignedTrial(w, ctx, projection);
                else op.apply(w, ctx);
                if (w.activeInset4m() != inset + op.causalHaloRings4m())
                    throw new AssertionError("Invalid support for stage " + op.id());
                if (!allStages && op != stages.getLast()) continue;
                var patch = FrozenMacroPatch.captureFromWindow(w, new byte[FrozenMacroPatch.CORE_AREA], List.of());
                int[] row = output.computeIfAbsent(op.id(), ignored -> new int[columns.size()]);
                for (Column c : bucket.getValue()) {
                    double initial = engine.inheritedRelief().spectralSplitElevation1m(c.x, c.z);
                    var rock = engine.lithologyField().sampleColumn(c.x, c.z, initial);
                    row[columns.get(c)] = patch.projectColumn(c.x, c.z, initial, rock.rock(), rock.axis()).bedrockTop();
                }
            }
            if (projection == null && !wallTrial) for (Column c : bucket.getValue()) {
                if (output.lastEntry().getValue()[columns.get(c)] != engine.projectColumn(c.x, c.z).bedrockTop())
                    throw new AssertionError("Ridge replay differs from published rock at " + c);
            }
        }
        return output;
    }

    private record Column(int x, int z) {}

    private record Reading(int[] ids, double fx, double fz) {
        double at(IntToDoubleFunction heights) {
            return (1 - fz) * ((1 - fx) * heights.applyAsDouble(ids[0]) + fx * heights.applyAsDouble(ids[1]))
                    + fz * ((1 - fx) * heights.applyAsDouble(ids[2]) + fx * heights.applyAsDouble(ids[3]));
        }
    }

    private record Section(Reading crest, Reading left, Reading right) {
        Reading upperFlank(int[] heights) {
            return left.at(i -> heights[i]) >= right.at(i -> heights[i]) ? left : right;
        }

        double relief(int[] heights) {
            IntToDoubleFunction values = i -> heights[i];
            return crest.at(values) - Math.max(left.at(values), right.at(values));
        }
    }

    private PeakRidgeStageSurvey() {}
}
