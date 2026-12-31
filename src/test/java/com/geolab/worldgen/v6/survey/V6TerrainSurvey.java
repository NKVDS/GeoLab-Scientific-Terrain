// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.carrier.V6IcePortal;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Headless field sheet and machine-readable measurements of production columns. */
public final class V6TerrainSurvey {
    private static final String RANGE = "DEEPLY_INCISED_RANGE";
    private static final String SCOPE = "DESIGNATED_SYSTEM";
    private static final V6ClimateDraftSpec CLIMATE = new V6ClimateDraftSpec(SCOPE,
            GlaciatedAlpineModule.ID, "Dc", 42.5, "Im-B", "w", RANGE);
    private static final int SPAN = 176;

    record Cell(V6ColumnProfile column, double inheritedM, double incisionM, double logK, String drainage) {
        int top() { return column.topY(); }
        int rock() { return column.bedrockTopY(); }
        int floor() { return column.solidOrIceTopY(); }
        int depth() { return column.hasSurfaceWater() ? column.waterSurfaceY() - floor() : 0; }
        int x() { return column.worldX(); }
        int z() { return column.worldZ(); }

        String csv() {
            return x() + "," + z() + "," + inheritedM + "," + incisionM + "," + rock() + "," + floor()
                    + "," + top() + "," + elevation(top()) + "," + depth() + "," + column.surfaceWaterKind()
                    + "," + column.surfaceBedrock() + "," + logK + ","
                    + (column.depositType() == null ? "NONE" : column.depositType()) + ","
                    + column.depositThicknessBlocks() + "," + column.iceThicknessBlocks() + "," + column.situationId() + "," + drainage;
        }
    }

    record Section(double dx, double dz, int first, int last, int sill) {
        double step() { return Math.hypot(dx, dz); }
    }

    private static final String HEADER = "x,z,pre_local_cut_m,local_cut_m,rock_y,solid_or_ice_y,top_y,top_m,"
            + "water_depth_m,water_kind,rock,log10_k,deposit,deposit_m,ice_m,situation,local_drainage";

    final int x, z, side, minX, minZ;
    final V6WorldIdentity id;
    final AlpineCirqueBasin basin;
    final Section section;
    private final Cell[] cells;
    private final V6PipelineEngine engine;
    int minTop = Integer.MAX_VALUE, maxTop = Integer.MIN_VALUE;
    int chunks;

    V6TerrainSurvey(V6PipelineEngine engine, int x, int z, int side) {
        this.x = x;
        this.z = z;
        this.engine = engine;
        this.id = engine.identity();
        this.side = side;
        minX = x - side / 2;
        minZ = z - side / 2;
        cells = new Cell[side * side];
        basin = GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(x, z), x, z).orElse(null);
        var geometry = TectonicSkeletonExtractor.Geometry.forWorld(id);
        for (int cz = minZ >> 4; cz <= (minZ + side - 1) >> 4; cz++) {
            for (int cx = minX >> 4; cx <= (minX + side - 1) >> 4; cx++) {
                var fields = engine.fieldBusForBlock(cx * 16, cz * 16);
                var columns = engine.projectChunkColumns(cx, cz);
                chunks++;
                for (var c : columns) {
                    int wx = c.worldX(), wz = c.worldZ();
                    if (!contains(wx, wz)) continue;
                    var point = TectonicSkeletonExtractor.evaluatePoint(fields, wx, wz, geometry);
                    var lithology = fields.lithologyAt(wx, elevation(c.bedrockTopY()), wz);
                    int i = (wz - minZ) * side + wx - minX;
                    cells[i] = new Cell(c, point.continuousBedrockElevationM() + point.cirqueCutM(),
                            point.cirqueCutM(), lithology.permeabilityLog10(), drainage(wx, wz));
                    minTop = Math.min(minTop, c.topY());
                    maxTop = Math.max(maxTop, c.topY());
                }
            }
        }
        section = makeSection();
    }

    private String drainage(int x, int z) {
        if (basin == null) return "NONE";
        if (basin.footprintAt(x, z)) return "BASIN";
        if (basin.drainsToBasin(x, z)) {
            return basin.footprintAt(x - 1, z) || basin.footprintAt(x + 1, z)
                    || basin.footprintAt(x, z - 1) || basin.footprintAt(x, z + 1) ? "BANK" : "UPLAND";
        }
        return basin.spillwayAt(x, z) ? "SPILLWAY" : "NONE";
    }

    com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample climateAt(int x, int z) {
        return engine.fieldBusForBlock(x, z).climateAt(x, z);
    }

    static int elevation(int y) {
        return V6WorldIdentity.toTrueElevationMetres(y);
    }

    boolean contains(int wx, int wz) {
        return wx >= minX && wx < minX + side && wz >= minZ && wz < minZ + side;
    }

    Cell at(int wx, int wz) {
        if (!contains(wx, wz)) throw new IllegalArgumentException("Point outside survey");
        return cells[(wz - minZ) * side + wx - minX];
    }

    private Section makeSection() {
        if (basin != null && !basin.report().outlet().isEmpty()) {
            var s = basin.report().outlet().getFirst();
            int n = (int) Math.round(Math.hypot(s.x() - x, s.z() - z));
            if (basin.report().site().x() == x && basin.report().site().z() == z && n >= 4 && n < side / 2 - 10) {
                double dx = (s.x() - x) / (double) n, dz = (s.z() - z) / (double) n;
                int a = -1, b = n + 1;
                int sill = s.bedrockY();
                // Keep the section local to the rock basin. Show both margins and the
                // downstream step without clipping the headwall against the plot frame.
                while (a > -28 && along(a, dx, dz).top() < sill + 5) a--;
                while (b < n + 8 && along(b, dx, dz).top() > sill - 5) b++;
                return new Section(dx, dz, a, b, n);
            }
        }
        return new Section(1, 0, -32, 32, -1);
    }

    Cell sectionAt(int step) {
        return along(step, section.dx(), section.dz());
    }

    private Cell along(int step, double dx, double dz) {
        return at(x + (int) Math.round(step * dx), z + (int) Math.round(step * dz));
    }

    private void write(Path out) throws IOException {
        Files.createDirectories(out);
        try (var f = writer(out, "columns.csv")) {
            f.write(HEADER + "\n");
            for (var cell : cells) f.write(cell.csv() + "\n");
        }
        try (var f = writer(out, "strata.csv")) {
            f.write("x,z,from_y,to_y,material\n");
            for (var c : cells) writeLayers(f, c.column());
        }
        try (var f = writer(out, "section.csv")) {
            f.write("signed_distance_m," + HEADER + "\n");
            for (int i = section.first(); i <= section.last(); i++) {
                f.write((i * section.step()) + "," + sectionAt(i).csv() + "\n");
            }
        }
        try (var f = writer(out, "spillway.csv")) {
            f.write("step,x,z,rock_y,rock_m,observed_top_y\n");
            if (basin != null) {
                int i = 0;
                for (var step : basin.report().outlet()) {
                    String top = contains(step.x(), step.z()) ? Integer.toString(at(step.x(), step.z()).top()) : "";
                    f.write(i++ + "," + step.x() + "," + step.z() + "," + step.bedrockY() + ","
                            + elevation(step.bedrockY()) + "," + top + "\n");
                }
            }
        }
        try (var f = writer(out, "survey.properties")) {
            f.write("format=" + id.formatVersion() + "\nseed=" + id.worldSeed() + "\nx=" + x + "\nz=" + z
                    + "\nthermal=" + id.climateThermalCode() + "\nlatitude=" + id.spawnLatitudeDeg()
                    + "\nmoisture=" + id.moistureClass() + "\nseason=" + id.seasonCode()
                    + "\nskeleton=" + id.mountainSkeleton() + "\nside_m=" + side + "\nchunks=" + chunks
                    + "\nmin_elevation_m=" + elevation(minTop) + "\nmax_elevation_m=" + elevation(maxTop) + "\n");
            if (at(x, z).column().subglacialCavityBlocks() > 0) {
                var trace = V6IcePortal.trace(engine, x, z);
                f.write("cavity_air=" + trace.state() + "\n");
                if (!trace.route().isEmpty()) {
                    try (var path = writer(out, "portal.csv")) {
                        path.write("step,x,y,z\n");
                        int i = 0;
                        for (var p : trace.route()) {
                            path.write(i++ + "," + p.x() + "," + p.y() + "," + p.z() + "\n");
                        }
                    }
                }
            }
            if (basin != null) {
                var r = basin.report();
                var b = r.budget();
                f.write("site_x=" + r.site().x() + "\nsite_z=" + r.site().z() + "\nstate=" + r.state()
                        + "\nsamples=" + r.samples() + "\nwater_m3=" + r.waterM3() + "\nsilt_m3=" + r.retainedSiltM3()
                        + "\nmax_depth_m=" + r.maxDepthM() + "\n");
                if (!r.outlet().isEmpty()) {
                    f.write("site_radius_m=" + r.site().lengthM() + "\n");
                    f.write("sill_y=" + r.spillY() + "\nfootprint_m2=" + r.footprintM2() + "\ncapacity_m3=" + r.capacityM3()
                            + "\nremoved_m3=" + r.excavatedM3() + "\nfine_supply_m3=" + r.fineSupplyM3()
                            + "\nmax_log10_k=" + r.maxPermeabilityLog10() + "\nannual_precipitation_m3=" + b.precipitation()
                            + "\nannual_runoff_m3=" + b.runoff() + "\ncontributing_bank_m2=" + b.contributingBankM2()
                            + "\ncontributing_upland_m2=" + b.contributingUplandM2() + "\nannual_bank_m3=" + b.bankRunoff()
                            + "\nannual_upland_m3=" + b.uplandRunoff()
                            + "\nannual_evaporation_m3=" + b.evaporation() + "\nannual_seepage_m3=" + b.seepage()
                            + "\nannual_potential_net_m3=" + b.net() + "\nannual_overflow_m3=" + r.annualOverflowM3() + "\n");
                }
            }
        }
        try (var stream = Files.newOutputStream(out.resolve("sheet.png"), StandardOpenOption.CREATE_NEW)) {
            ImageIO.write(new SurveyPlate(this).render(), "png", stream);
        }
        System.out.printf(Locale.ROOT, "V6_SURVEY_OK seed=%d x=%d z=%d chunks=%d cells=%d state=%s directory=%s%n",
                id.worldSeed(), x, z, chunks, cells.length, basin == null ? "NO_SITE" : basin.report().state(), out);
    }

    /** Inclusive run lengths through the whole occupied height range, including cavity air.
     * The engine repeats basal rock below the exposed strata band. Skip the constant run. */
    private void writeLayers(BufferedWriter f, V6ColumnProfile c) throws IOException {
        int x = c.worldX(), z = c.worldZ();
        var strata = engine.fieldBusForBlock(x, z).lithologyColumnAt(x, z);
        int start = id.minY();
        String material = c.materialWithStrata(start, strata, SurveyPalette.NAMES);
        String prefix = x + "," + z + ",";
        for (int y = Math.max(start + 1, c.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M); y <= c.topY(); y++) {
            String next = c.materialWithStrata(y, strata, SurveyPalette.NAMES);
            if (material.equals(next)) continue;
            f.write(prefix + start + "," + (y - 1) + "," + material + "\n");
            start = y;
            material = next;
        }
        f.write(prefix + start + "," + c.topY() + "," + material + "\n");
    }

    private static BufferedWriter writer(Path path, String filename) throws IOException {
        return Files.newBufferedWriter(path.resolve(filename), StandardOpenOption.CREATE_NEW);
    }

    static int coordinate(String text) {
        int value = Integer.parseInt(text);
        if (Math.abs((long) value) > 29_999_000) throw new IllegalArgumentException("Survey centre outside world");
        return value;
    }

    static V6PipelineEngine engine(long seed, String[] args, int first) {
        return engine(seed, args, first, V6WorldIdentity.FORMAT_VERSION);
    }

    /** Offline format selection for comparisons, never applied to a loaded world. */
    public static V6PipelineEngine engine(long seed, String[] args, int first, int format) {
        if (format < V6WorldIdentity.CIRQUE_BASINS_VERSION || format > V6WorldIdentity.FORMAT_VERSION) {
            throw new IllegalArgumentException("The basin survey supports formats 8 through 11");
        }
        var spec = args.length == first + 5 ? new V6ClimateDraftSpec(SCOPE, GlaciatedAlpineModule.ID,
                args[first], Double.parseDouble(args[first + 1]), args[first + 2], args[first + 3], args[first + 4])
                : CLIMATE;
        var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var id = spec.resolveIdentity(seed, registry);
        if (format != id.formatVersion()) {
            id = new V6WorldIdentity(format, id.architectureMajor(), id.scopeMode(), id.designatedSystemId(),
                    id.worldSeed(), id.minY(), id.height(), id.seaLevelY(), id.poleDistanceMetres(),
                    id.spawnLatitudeDeg(), id.equatorZ(), id.planetWaveSeed(), id.climateThermalCode(),
                    id.moistureClass(), id.seasonCode(), id.mountainSkeleton(), id.regionalMinY(),
                    id.regionalMaxY(), id.moduleManifestHash());
        }
        return new V6PipelineEngine(id, registry);
    }

    private static Path defaultOutput() {
        Path out = Path.of("build/v6-survey");
        for (int n = 2; Files.exists(out); n++) out = Path.of("build/v6-survey-" + n);
        return out;
    }

    public static void main(String[] args) throws IOException {
        survey(args, V6WorldIdentity.FORMAT_VERSION);
    }

    static void survey(String[] args, int format) throws IOException {
        if (args.length != 0 && args.length != 1 && args.length != 4 && args.length != 9) {
            throw new IllegalArgumentException("survey [outputDirectory [seed x z [thermal latitude moisture season skeleton]]]");
        }
        Path out = args.length == 0 ? defaultOutput() : Path.of(args[0]);
        long seed = args.length >= 4 ? Long.parseLong(args[1]) : 73L;
        var engine = engine(seed, args, 4, format);
        if (Files.exists(out)) {
            try (var contents = Files.list(out)) {
                if (contents.findAny().isPresent()) {
                    throw new IllegalArgumentException("Choose a new or empty survey directory: " + out);
                }
            }
        }
        if (args.length >= 4) {
            int x = coordinate(args[2]), z = coordinate(args[3]);
            new V6TerrainSurvey(engine, x, z, SPAN).write(out);
        } else {
            for (int[] p : List.of(new int[]{-421, -358}, new int[]{-473, -885},
                    new int[]{-509, 1571}, new int[]{-658, 2061}, new int[]{1238, 310}, new int[]{-1089, 2120})) {
                new V6TerrainSurvey(engine, p[0], p[1], SPAN).write(out.resolve("x" + p[0] + "_z" + p[1]));
            }
        }
    }
}
