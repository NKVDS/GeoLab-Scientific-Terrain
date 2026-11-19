package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.CoverLimitedWeathering;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Objects;

/** Bounded reconstruction of a fully retreated S2 experiment, in the original half-open domain. */
public final class S2DeglaciatedGround {
    public static final String VERSION = "s2-deglaciated-ground-v1";

    public record Column(double inheritedBedY, double rockCutMetres, double tillBulkMetres,
                         double remainingRockMetres) {
        public double bedrockY() { return inheritedBedY - rockCutMetres; }
        public double groundY() { return bedrockY() + tillBulkMetres; }
    }

    /** In-place regolith forms below the surviving till; both bulk layers rest on the evolved bed. */
    public record WeatheredColumn(Column deglaciated, double weatheredRockMetres) {
        public WeatheredColumn {
            Objects.requireNonNull(deglaciated);
            if (!Double.isFinite(weatheredRockMetres) || weatheredRockMetres < 0
                    || weatheredRockMetres > deglaciated.remainingRockMetres())
                throw new IllegalArgumentException("Weathering exceeds remaining rock stock");
        }
        public double bedrockY() { return deglaciated.bedrockY() - weatheredRockMetres; }
        public double regolithThickness() { return weatheredRockMetres / (1 - S2WeatheringHistory.POROSITY); }
        public double regolithTopY() { return bedrockY() + regolithThickness(); }
        public double groundY() { return regolithTopY() + deglaciated.tillBulkMetres(); }
        public double remainingRockMetres() { return deglaciated.remainingRockMetres() - weatheredRockMetres; }
    }

    private final S2InheritedGlacierEvolution.Domain domain;
    private final String historyFingerprint;
    private final S2InheritedRelief inherited;
    private final Cell[] cells;

    /**
     * Shared corners take the minimum of incident cell means. The bilinear base is therefore
     * non-negative and no larger than the cell mean. A centre tent restores the missing volume:
     * its product basis is zero on all faces and has mean 1/4. Each quadrant is bilinear,
     * so 1 m square midpoint quadrature integrates these thicknesses exactly (cell size % 4 == 0).
     */
    private record Layer(double nw, double ne, double sw, double se, double correction) {
        double at(double x, double z) {
            double north = (1 - x) * nw + x * ne;
            double south = (1 - x) * sw + x * se;
            double tent = 4 * Math.min(x, 1 - x) * Math.min(z, 1 - z);
            return (1 - z) * north + z * south + correction * tent;
        }
    }

    private record Cell(Layer cut, Layer till, double erodibleThickness) {}

    S2DeglaciatedGround(S2InheritedGlacierEvolution.Completed completed) {
        Objects.requireNonNull(completed);
        var history = completed.history();
        if (history.iceBalance().finalIceCubicMetres() != 0
                || history.solidBalance().debrisStorageCubicMetres() != 0) {
            throw new IllegalStateException("Ground reconstruction requires complete retreat and debris release");
        }
        domain = completed.domain();
        historyFingerprint = completed.fingerprint();
        inherited = new S2InheritedRelief(domain.seed());
        int count = domain.width() * domain.depth();
        double[] cut = new double[count];
        double[] till = new double[count];
        double[] erodible = new double[count];
        for (var start : history.initialNodes()) {
            PlanningCancellation.checkpoint();
            int x = (int) Math.floor(start.xMetres() / domain.cellSizeMetres()) - domain.minGridX();
            int z = (int) Math.floor(start.zMetres() / domain.cellSizeMetres()) - domain.minGridZ();
            int i = z * domain.width() + x;
            var end = history.node(start.id());
            double area = start.areaSquareMetres();
            erodible[i] = start.remainingErodibleRockCubicMetres() / area;
            cut[i] = (start.remainingErodibleRockCubicMetres() - end.remainingErodibleRockCubicMetres()) / area;
            till[i] = end.sedimentBulkThicknessMetres();
        }
        cells = new Cell[count];
        for (int z = 0; z < domain.depth(); z++) {
            PlanningCancellation.checkpoint();
            for (int x = 0; x < domain.width(); x++) {
                int i = z * domain.width() + x;
                Layer rock = layer(cut, x, z);
                // The maximum is at a quadrant corner; all boundary values are <= the cell mean.
                if (rock.at(.5, .5) > erodible[i])
                    throw new IllegalStateException("Subcell reconstruction would exceed finite rock stock");
                cells[i] = new Cell(rock, layer(till, x, z), erodible[i]);
            }
        }
    }

    private Layer layer(double[] means, int x, int z) {
        double nw = corner(means, x, z);
        double ne = corner(means, x + 1, z);
        double sw = corner(means, x, z + 1);
        double se = corner(means, x + 1, z + 1);
        double mean = means[z * domain.width() + x];
        // Subtract before summing so a uniform layer is exactly constant.
        return new Layer(nw, ne, sw, se, (mean - nw) + (mean - ne) + (mean - sw) + (mean - se));
    }

    private double corner(double[] means, int vx, int vz) {
        double value = Double.POSITIVE_INFINITY;
        // One-sided support on the perimeter. Exterior exports cannot fund an interior column.
        for (int z = Math.max(0, vz - 1); z <= Math.min(vz, domain.depth() - 1); z++)
            for (int x = Math.max(0, vx - 1); x <= Math.min(vx, domain.width() - 1); x++)
                value = Math.min(value, means[z * domain.width() + x]);
        return value;
    }

    public S2InheritedGlacierEvolution.Domain domain() { return domain; }
    public String historyFingerprint() { return historyFingerprint; }

    public Column sample(double worldX, double worldZ) {
        int size = domain.cellSizeMetres();
        double localX = (worldX - domain.minGridX() * size) / size;
        double localZ = (worldZ - domain.minGridZ() * size) / size;
        if (!(localX >= 0 && localZ >= 0 && localX < domain.width() && localZ < domain.depth()))
            throw new IllegalArgumentException("Column outside completed glacier domain");
        int x = (int) localX;
        int z = (int) localZ;
        Cell cell = cells[z * domain.width() + x];
        double cut = cell.cut.at(localX - x, localZ - z);
        double till = cell.till.at(localX - x, localZ - z);
        var column = new Column(inherited.elevation(worldX, worldZ), cut, till, cell.erodibleThickness - cut);
        if (column.bedrockY() < TallWorldSpec.NATURAL_MIN_Y || column.groundY() > TallWorldSpec.NATURAL_MAX_Y)
            throw new IllegalStateException("Reconstructed ground outside the natural height envelope");
        return column;
    }

    public Column metreColumn(int blockX, int blockZ) {
        return sample(blockX + .5, blockZ + .5);
    }

    /**
     * Local post-retreat interval on the same square metre. Treat the residual detachable stratum
     * as the only available rock. Existing till attenuates production and keeps its own provenance.
     * No lateral transport, new weathering front at depth or dissolution is assumed.
     */
    public WeatheredColumn weatheredMetreColumn(int blockX, int blockZ, double years) {
        if (!Double.isFinite(years) || years < 0 || years > 2000)
            throw new IllegalArgumentException("Post-retreat weathering interval outside S2 bounds");
        Column start = metreColumn(blockX, blockZ);
        double potential = CoverLimitedWeathering.bedrockLoss(S2WeatheringHistory.RATE,
                S2WeatheringHistory.DECAY, start.tillBulkMetres(), S2WeatheringHistory.POROSITY, years);
        var end = new WeatheredColumn(start, Math.min(potential, start.remainingRockMetres()));
        if (end.bedrockY() < TallWorldSpec.NATURAL_MIN_Y || end.groundY() > TallWorldSpec.NATURAL_MAX_Y)
            throw new IllegalStateException("Weathered ground outside the natural height envelope");
        return end;
    }
}
