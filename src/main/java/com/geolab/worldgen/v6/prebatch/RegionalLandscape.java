package com.geolab.worldgen.v6.prebatch;

import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.AdjustmentDirective;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.Violation;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;
import java.util.List;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;
import static com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.*;

/** Format 12. World-coordinate structural loads, climate normals and inherited erosion.
 * Model scenarios have a relative chronology, not dated palaeoclimate reconstructions. */
public final class RegionalLandscape {
    static final long CACHE_BYTES = 640L * 1024;
    public static final int MASSIF_SPACING = 600;
    private final java.util.concurrent.atomic.AtomicReferenceArray<Massif> massifs =
            new java.util.concurrent.atomic.AtomicReferenceArray<>(256);

    /** Shared structural support. Both macro routing and metre-scale crowns use the same nuclei. */
    public record Massif(int i, int j, double x, double z, double summitM, double acrossX, double acrossZ,
                         double warpX, double warpZ) {
        public double radius(double dx, double dz, double east, double south) {
            double fade = 1 - smoothRamp(400, 640, Math.hypot(dx, dz));
            dx += (east - warpX) * fade;
            dz += (south - warpZ) * fade;
            double across = dx * acrossX + dz * acrossZ;
            return Math.sqrt(0.74 * (dx * dx + dz * dz) + 0.69 * across * across);
        }
    }
    public enum Regime { NON_GLACIAL, INHERITED, MODERN_SUPPLY }
    public record History(double formerElaM, double scour, double supply, double retreat, Regime regime) {}
    public record ClimateNormal(int month, double meanC, double freezingNightC, double daytimeC,
                                double snowFraction, double precipitationMm) {}

    private final V6GeophysicalFieldSampler fields;
    private final long seed;
    private final boolean faultBlocks, plateau;
    private final double normalX, normalZ, offset;
    private final ValleyNetwork network;
    private final RangeNetwork ranges;
    private final CatchmentRelief relief;

    RegionalLandscape(V6GeophysicalFieldSampler fields, PlanetaryClimateSample reference) {
        this.fields = fields;
        seed = fields.worldSeed();
        String style = fields.identity().mountainSkeleton();
        faultBlocks = "FAULT_BLOCK_ESCARPMENT".equals(style);
        plateau = "ELEVATED_ALPINE_PLATEAU".equals(style) || "BROAD_OROGENIC_BELT".equals(style);
        double direction = Math.atan2(reference.windV(), reference.windU())
                + 0.50 * (unitDouble(mix64(seed ^ 0xB00C1L)) - 0.5);
        relief = fields.identity().usesCatchmentJudgment() ? new CatchmentRelief(fields,plateau,faultBlocks) : null;
        ranges = relief==null && fields.identity().usesRangeNetwork() ? new RangeNetwork(fields,plateau,faultBlocks) : null;
        normalX = relief!=null ? relief.normalX() : ranges == null ? Math.cos(direction) : ranges.normalX();
        normalZ = relief!=null ? relief.normalZ() : ranges == null ? Math.sin(direction) : ranges.normalZ();
        offset = 560 * (unitDouble(mix64(seed ^ 0xB00C2L)) - 0.5);
        network = new ValleyNetwork(this);
    }

    public static RegionalLandscape from(FoundationFieldBus bus) {
        return bus instanceof V6GeophysicalFieldSampler sampler ? sampler.landscape() : null;
    }

    public boolean faultBlocks() { return faultBlocks; }
    public boolean plateau() { return plateau; }
    public ValleyNetwork network() { return network; }
    public RangeNetwork ranges() { return ranges; }
    public CatchmentRelief relief() { return relief; }
    public boolean structural() { return ranges!=null || relief!=null; }

    // A warped family of upthrown blocks. The steep front faces the reference wind.
    public double faultDistanceM(double x, double z) {
        if (relief!=null) return relief.faultDistance(x,z);
        double station = x * normalX + z * normalZ + offset
                + 390 * gradientNoise2D(seed ^ 0xB00C3L, x / 2900, z / 2900)
                + 720 * gradientNoise2D(seed ^ 0xB00C4L, x / 6900, z / 6900);
        return station - 3720 * Math.floor((station + 370) / 3720);
    }

    public double damageZone(double x, double z) {
        return faultBlocks ? 1 - smoothRamp(25, 205, Math.abs(faultDistanceM(x, z))) : 0;
    }

    public double stratalOffsetM(double x, double z) {
        if (!faultBlocks) return 0;
        double d = faultDistanceM(x, z);
        double throwM = 240 + 105 * gradientNoise2D(seed ^ 0xB00C5L, x / 1550, z / 1550);
        if (relief!=null) {
            double support=relief.support(x,z);
            return throwM*smoothRamp(-125,125,d)*smoothRamp(0.29,0.76,support);
        }
        return throwM * (smoothRamp(-125, 125, d) - smoothRamp(175, 3160, d));
    }

    double crustFraction(double x, double z, double inherited) {
        double range = gradientNoise2D(seed ^ 0xBC0A12L,
                (x * normalX + z * normalZ) / 1750, (z * normalX - x * normalZ) / 6250);
        if (structural()) {
            double load = relief!=null ? relief.support(x,z) : ranges.support(x,z);
            double span = fields.envelope().maxIsostaticBaseM() - fields.envelope().minIsostaticBaseM();
            double fault = faultBlocks ? stratalOffsetM(x,z)/span : 0;
            return (plateau ? 0.40 : 0.24) + (plateau ? 0.24 : 0.42)*load + fault
                    + (plateau ? 0.31 : 0.53)*(inherited-0.5) + 0.085*range;
        }
        if (plateau) return 0.54 + 0.40 * (inherited - 0.5) + 0.08 * range;
        if (faultBlocks) {
            double span = fields.envelope().maxIsostaticBaseM() - fields.envelope().minIsostaticBaseM();
            return 0.36 + 0.64 * (inherited - 0.5) + stratalOffsetM(x, z) / span + 0.10 * range;
        }
        return inherited + 0.16 * range;
    }

    public Massif massif(int i, int j) {
        int slot = (i & 15) + 16 * (j & 15);
        Massif m = massifs.get(slot);
        if (m != null && m.i == i && m.j == j) return m;
        long h = hashCoords(seed ^ 0x9E37_A191L, i, j);
        long h2 = mix64(h ^ 0x55AA_CC33L);
        double x = (i + 0.26 + 0.48 * unitDouble(h)) * MASSIF_SPACING;
        double z = (j + 0.26 + 0.48 * unitDouble(h2)) * MASSIF_SPACING;
        int ix = (int) Math.round(x), iz = (int) Math.round(z);
        var stress = fields.stressAt(ix, iz);
        double hierarchy = smoothRamp(-0.6, 0.56, gradientNoise2D(seed ^ 0x623C1L,
                (x * normalX + z * normalZ) / 910, (z * normalX - x * normalZ) / 2470));
        double variance = unitDouble(mix64(h2 ^ 0x7711_2299L));
        // Suppress secondary centres in intermontane lowlands. A seed cell need not
        // grow an independent high summit when the orogenic support is weak.
        double relief = 235 + 385 * variance + 490 * hierarchy + 80 * stress.thrustProximity();
        if (this.relief!=null) {
            double spine=this.relief.support(x,z);
            double compression=stress.compressiveIntensity();
            double cohesion=smoothRamp(0.12,0.69,spine+0.28*hierarchy+0.22*compression);
            // A sample nucleus in a structural low need not develop a summit.
            double rockSupport=smoothRamp(74,238,fields.lithologyAt(ix,
                    (int)Math.round(fields.crustAt(ix,iz).isostaticBaseElevationM()),iz).ucsMpa());
            relief*=0.44+cohesion*(0.48+0.14*compression+0.12*rockSupport);
        }
        if (plateau) relief *= 0.61;
        if (faultBlocks) relief = relief * 0.54 + 0.38 * stratalOffsetM(x, z);
        if (ranges != null) {
            double spine=ranges.support(x,z);
            // Secondary summits still develop on the flanks outside the axial trough.
            relief *= 0.77 + 0.50*smoothRamp(0.01,0.56,spine) + 0.08*spine;
        }
        double angle = Math.atan2(normalZ, normalX) + 0.36 * Math.sin(stress.jointStrikeRad());
        m = new Massif(i, j, x, z, Math.min(4930, fields.crustAt(ix, iz).isostaticBaseElevationM() + relief),
                Math.cos(angle), Math.sin(angle), warpX(x, z), warpZ(x, z));
        massifs.set(slot, m);
        return m;
    }

    // A former cooler interval and moisture supply govern erosional inheritance.
    // Today's equilibrium line independently governs the retained ice supply.
    public History history(int x, int z, double summitM) {
        var climate = fields.climateAt(x, z);
        double exposure = gradientNoise2D(seed ^ 0xABC12L, x / 2700.0, z / 2700.0);
        // A modern moisture/season selection changes ice supply, never the inherited stage.
        double palaeoIm = switch (climate.thermalCode()) {
            case "B" -> -40;
            case "Do" -> 65;
            case "F", "Dc" -> 5;
            default -> 24;
        } + 37 * exposure;
        double latitudeShift = Math.abs(climate.latitudeDeg()) - Math.abs(fields.identity().spawnLatitudeDeg());
        double formerEla = Math.max(320, V6PlanetaryClimateSampler.climateBeltElaM(climate.thermalCode())
                - 48 * latitudeShift - (440 + 215 * exposure));
        double scour = smoothRamp(-38, 25, palaeoIm) * smoothRamp(-160, 390, summitM - formerEla);
        double supply = smoothRamp(-25, 20, climate.moistureIndexIm())
                * smoothRamp(0, 265, summitM - fields.localElaElevationM(x, z));
        double retreat = clamp((fields.localElaElevationM(x, z) - formerEla) / 720, 0, 1);
        Regime phase = supply >= 0.10 ? Regime.MODERN_SUPPLY
                : scour >= 0.10 ? Regime.INHERITED : Regime.NON_GLACIAL;
        return new History(formerEla, scour, supply, retreat, phase);
    }

    public enum Exposure { NO_EVIDENCE, OUTER_LIMIT, INNER_LIMIT, MODERN_ICE, UNRESOLVED }
    public record FormerIce(double surfaceM, int nextX, int nextZ, boolean routed,
                            boolean crossesDivide, double excessM) {}

    // Two nested extents for a relative chronology. No calendar age or rate is inferred.
    public Exposure exposure(History h, double elevationM, int netIceM) {
        if (netIceM > 0) return Exposure.MODERN_ICE;
        if (h.scour() < 0.10) return Exposure.NO_EVIDENCE;
        double lowerLimit = h.formerElaM() - 560 * h.scour();
        if (elevationM < lowerLimit || h.retreat() <= 0) return Exposure.UNRESOLVED;
        return elevationM < lowerLimit + 360 * h.retreat() ? Exposure.OUTER_LIMIT : Exposure.INNER_LIMIT;
    }

    private double formerThickness(ValleyNetwork.Node n) {
        int x = n.worldX(), z = n.worldZ();
        double height = n.elevationM();
        int i = Math.floorDiv(x, MASSIF_SPACING), j = Math.floorDiv(z, MASSIF_SPACING);
        double support = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Massif m = massif(i + dx, j + dz);
            double distance = Math.hypot(m.x - x, m.z - z);
            if (distance > 680) continue;
            History h = history((int) Math.round(m.x), (int) Math.round(m.z), m.summitM);
            if (h.scour < 0.10) continue;
            double margin = smoothRamp(-560 * h.scour, 0, height - h.formerElaM);
            double extent = 1 - smoothRamp(250, 680, distance);
            support = Math.max(support, h.scour * margin * extent);
        }
        return support * (64 + 142 * smoothRamp(0, 18, network.reach(n.x(), n.z()).localAreaCells()));
    }

    /** A possible former direction, sampled on demand. Check the interposed
     * saddle as well as the two heads before admitting a transfluence. */
    public FormerIce formerFlow(ValleyNetwork.Node n) {
        double thickness = formerThickness(n);
        double surface = n.elevationM() + thickness;
        int nx = n.x(), nz = n.z();
        double best = 0, excess = 0;
        boolean divide = false;
        if (thickness >= 8) {
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                var other = network.node(n.x() + dx, n.z() + dz);
                double neighbour = formerThickness(other);
                if (neighbour < 8) continue;
                double drop = surface - other.elevationM() - neighbour;
                double grade = drop / Math.hypot(dx, dz);
                if (grade <= best) continue;
                double saddle = potential((n.worldX() + other.worldX()) / 2, (n.worldZ() + other.worldZ()) / 2);
                if (surface <= saddle) continue;
                nx = other.x();
                nz = other.z();
                best = grade;
                excess = surface - saddle;
                var a = network.trace(n, 64);
                var b = network.trace(other, 64);
                divide = a.reachedSink() && b.reachedSink() && a.end().id() != b.end().id();
            }
        }
        return new FormerIce(surface, nx, nz, best > 0, divide, excess);
    }

    public static int referenceMonth(PlanetaryClimateSample c) {
        return c.latitudeDeg() < 0 ? 2 : 8;
    }

    /** Representative late summer for mapping; any calendar month for transect diagnostics.
     * The rain/snow fraction samples an analytical daily temperature cycle. */
    public static ClimateNormal normal(PlanetaryClimateSample c, double elevationM, int month) {
        if (month < 1 || month > 12) throw new IllegalArgumentException("month must be 1..12");
        double season = Math.cos((month - (c.latitudeDeg() < 0 ? 1 : 7)) * Math.PI / 6);
        double mean = c.meanSeaLevelTempC() - c.lapseRateCPerM() * elevationM + c.seasonalAmpC() * season;
        double range = 3.0 + 4.5 * (1 - smoothRamp(-45, 90, c.moistureIndexIm()));
        double solid = Math.acos(clamp((mean - 1) / range, -1, 1)) / Math.PI;
        double moisture = switch (c.seasonCode()) {
            case "w" -> 1 + 0.55 * season;
            case "s" -> 1 - 0.55 * season;
            default -> 1;
        };
        return new ClimateNormal(month, mean, mean - range, mean + range, solid, c.annualPrecipMm() * moisture / 12);
    }

    public double warpX(double x, double z) {
        return 78 * gradientNoise2D(seed ^ 0xA3AE1L, x / 660, z / 590)
                + 14 * gradientNoise2D(seed ^ 0xA3AE2L, x / 212, z / 279);
    }

    public double warpZ(double x, double z) {
        return 81 * gradientNoise2D(seed ^ 0xB3AE1L, x / 700, z / 612)
                + 14 * gradientNoise2D(seed ^ 0xB3AE2L, x / 257, z / 196);
    }

    public double potential(int x, int z) {
        double east = warpX(x, z), south = warpZ(x, z);
        double base = fields.crustAt(x, z).isostaticBaseElevationM();
        int i = Math.floorDiv(x, MASSIF_SPACING), j = Math.floorDiv(z, MASSIF_SPACING);
        double support = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Massif m = massif(i + dx, j + dz);
            double r = m.radius(x - m.x, z - m.z, east, south);
            if (r >= 540) continue;
            double profile = 0.52 * (1 - smoothRamp(24, 540, r)) + 0.48 * (1 - smoothRamp(0, 322, r));
            support = Math.max(support, (m.summitM - base) * profile);
        }
        double tie = 0.05 * unitDouble(hashCoords(seed ^ 0xDA60_71E3L, x, z));
        double potential = base + support + tie;
        if (relief!=null) {
            var p=relief.at(x,z);
            return p==null ? potential : p.bed(potential);
        }
        var valley = ranges == null ? null : ranges.at(x,z);
        return valley == null ? potential : valley.bed(potential);
    }

    static void verifyTile(FrozenPreBatchTile tile, List<Violation> sink) {
        RegionalLandscape frame = from(tile.fieldBus());
        for (int gz = HALO_CELLS; gz < HALO_CELLS + CORE_CELLS; gz++) {
            for (int gx = HALO_CELLS; gx < HALO_CELLS + CORE_CELLS; gx++) {
                int i = gz * GRID_DIM + gx;
                int x = tile.cellCenterX(gx), z = tile.cellCenterZ(gz);
                var node = frame.network.node(Math.floorDiv(x, CELL_STEP_M), Math.floorDiv(z, CELL_STEP_M));
                int expected = node.sink() ? -1 : tile.cellIndexForWorld(node.nextX() * CELL_STEP_M + CELL_STEP_M / 2,
                        node.nextZ() * CELL_STEP_M + CELL_STEP_M / 2);
                if (expected != tile.downstreamIndexAtCell(i) || node.elevationM() != tile.potentialElevationAtCell(i)
                        || !Double.isFinite(tile.fieldBus().localElaElevationM(x, z))) {
                    sink.add(new Violation("PC-02-REGIONAL-ROUTE", tile.moduleIdAtCell(i), x, z,
                            "Macro receiver or climate disagrees with world field",
                            AdjustmentDirective.CLAMP_ENVELOPE_AND_RECHECK));
                    return;
                }
            }
        }
    }
}
