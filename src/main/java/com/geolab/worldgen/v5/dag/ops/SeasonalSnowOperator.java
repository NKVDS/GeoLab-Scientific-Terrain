package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2AlpineSnowHistory;
import com.geolab.worldgen.v5.S2Checks;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Set;

/**
 * Phase-aligned {@code 16m}-cell seasonal snow accumulation, wind-orographic precipitation,
 * slope-capacity drift redistribution, and melt operator projected onto the {@code 33 x 33}
 * {@code 4m} core of a {@link GeoStateWindow}.
 */
public final class SeasonalSnowOperator implements GeoOperator {

    private static final int HALO_RINGS = 22;
    private static final int CELL_SIZE = S2AlpineSnowHistory.CELL_SIZE; // 16
    private static final int EPOCHS = S2AlpineSnowHistory.EPOCHS; // 4
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};

    private final boolean enableRidgeDrift;

    public SeasonalSnowOperator() {
        this(false);
    }

    public SeasonalSnowOperator(boolean enableRidgeDrift) {
        this.enableRidgeDrift = enableRidgeDrift;
    }

    @Override
    public String id() {
        return "v5.cryosphere.seasonal_snow";
    }

    @Override
    public int causalHaloRings4m() {
        return HALO_RINGS;
    }

    @Override
    public Set<FieldKey> reads() {
        return Set.of(
                FieldKey.Z_BEDROCK,
                FieldKey.H_REGOLITH,
                FieldKey.H_TALUS,
                FieldKey.H_GLACIAL_TILL,
                FieldKey.H_ALLUVIAL_GRAVEL,
                FieldKey.H_ALLUVIAL_SILT
        );
    }

    @Override
    public Set<FieldKey> writes() {
        return enableRidgeDrift ? Set.of(FieldKey.W_SNOW, FieldKey.NET_SNOW_DRIFT) : Set.of(FieldKey.W_SNOW);
    }

    @Override
    public void apply(GeoStateWindow window, Context context) {
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(context, "context");
        context.checkCancelled();

        int halo = window.totalHalo4m();
        int active = window.activeInset4m();
        if (halo - active < HALO_RINGS) {
            throw new IllegalStateException("Insufficient halo for SeasonalSnowOperator");
        }

        int patchX = window.patchX();
        int patchZ = window.patchZ();
        int minCellX16 = patchX * 8 - 1;
        int minCellZ16 = patchZ * 8 - 1;
        int width16 = 10;
        int depth16 = 10;

        int w = width16 + 2 * EPOCHS; // 18
        int h = depth16 + 2 * EPOCHS; // 18
        int originX16 = minCellX16 - EPOCHS; // patchX * 8 - 5
        int originZ16 = minCellZ16 - EPOCHS; // patchZ * 8 - 5

        double[] elevation = new double[(w + 2) * (h + 2)];
        for (int z = -1; z <= h; z++) {
            context.checkCancelled();
            int cz16 = originZ16 + z;
            int gz4 = 4 * cz16 + 2;
            int lz = gz4 - window.windowMinGridZ();
            int elevRow = (z + 1) * (w + 2);
            for (int x = -1; x <= w; x++) {
                int cx16 = originX16 + x;
                int gx4 = 4 * cx16 + 2;
                int lx = gx4 - window.windowMinGridX();
                int winIdx = window.index(lx, lz);
                double y = window.groundSurfaceY(winIdx);
                if (!Double.isFinite(y)) {
                    throw new IllegalArgumentException("Invalid snow support surface: " + y);
                }
                elevation[elevRow + x + 1] = y;
            }
        }

        var id = context.worldIdentity();
        double airOffset = GlacialClimateForcing.airTemperatureOffset(id);
        boolean consistentClimate = id != null
                && com.geolab.worldgen.v5.dag.S2MacroPatchEngine.hasConsistentGlacialClimate(id.model());
        double snowfallContrast = consistentClimate ? GlacialSnowSeason.contrast(id) : 0;
        boolean ridgeDrift = id != null && enableRidgeDrift;
        var fieldsAt = new L7ClimateFields.PhysicalFields[w * h];
        var driftAt = ridgeDrift ? new RidgeSnowDrift[w * h] : null;
        double[] netDrift = ridgeDrift ? new double[w * h] : null;
        double[] capacity = new double[w * h];
        double[] weights = new double[w * h * 8];
        for (int z = 0; z < h; z++) {
            context.checkCancelled();
            for (int x = 0; x < w; x++) {
                int i = z * w + x;
                int centre = (z + 1) * (w + 2) + x + 1;
                if (id != null) {
                    fieldsAt[i] = GlacialClimateForcing.withAirTemperatureOffset(L7ClimateFields.sampleFields(
                            (originX16 + x) * CELL_SIZE + CELL_SIZE / 2,
                            (originZ16 + z) * CELL_SIZE + CELL_SIZE / 2,
                            id.equatorZ(), id.planetWaveSeed(), id.climateThermalCode(),
                            id.moistureClass(), id.seasonCode()), airOffset);
                    if (ridgeDrift) {
                        driftAt[i] = RidgeSnowDrift.over(fieldsAt[i].windVector(),
                                elevation[centre - 1], elevation[centre + 1],
                                elevation[centre - (w + 2)], elevation[centre + (w + 2)],
                                elevation[centre], CELL_SIZE);
                    }
                }
                double total = 0.0;
                double steepest = 0.0;
                int wBase = i * 8;
                for (int d = 0; d < 8; d++) {
                    double drop = elevation[centre] - elevation[centre + DZ[d] * (w + 2) + DX[d]];
                    double slope = Math.max(0.0, drop) / (CELL_SIZE * StrictMath.hypot(DX[d], DZ[d]));
                    weights[wBase + d] = slope;
                    total += slope;
                    steepest = Math.max(steepest, StrictMath.toDegrees(StrictMath.atan(slope)));
                }
                if (total > 0.0) {
                    for (int d = 0; d < 8; d++) {
                        weights[wBase + d] /= total;
                    }
                }
                double slopeCap = steepest <= 20.0
                        ? Double.POSITIVE_INFINITY
                        : 0.03 + 0.12 * StrictMath.exp(-0.08 * Math.max(0.0, steepest - 20.0));
                double maxWaterAtCell = Math.max(0.0,
                        (TallWorldSpec.NATURAL_MAX_Y - 1.0 - elevation[centre])
                                * S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY
                                / S2AlpineSnowHistory.WATER_DENSITY);
                // A closed hollow has no gravity receiver. In v17 its height-budget excess
                // enters the existing terminal melt ledger instead of a phantom export.
                capacity[i] = ridgeDrift && total == 0 ? slopeCap : Math.min(slopeCap, maxWaterAtCell);
            }
        }

        double[] snow = new double[w * h];
        var histories = new ArrayList<ArrayList<S2AlpineSnowHistory.Step>>(width16 * depth16);
        for (int i = 0; i < width16 * depth16; i++) {
            histories.add(new ArrayList<>(EPOCHS));
        }

        double offset = consistentClimate ? 0 : S2AlpineSnowHistory.temperatureOffset(context.seed());

        for (int epoch = 0; epoch < EPOCHS; epoch++) {
            context.checkCancelled();
            int ring = epoch;
            double[] available = new double[w * h];
            double[] rain = new double[w * h];
            double[] snowfall = new double[w * h];
            double[] meltDemand = new double[w * h];
            double[] outgoing = new double[w * h];
            double[] incoming = new double[w * h];

            for (int z = ring; z < h - ring; z++) {
                for (int x = ring; x < w - ring; x++) {
                    int i = z * w + x;
                    double y = elevation[(z + 1) * (w + 2) + x + 1];
                    boolean cold = (epoch % 2) == 0;
                    double temperature;
                    double precipitation;
                    double integratedSnow = 0;
                    double integratedMelt = 0;

                    if (id != null) {
                        double trueElevation = y + 1024.0;
                        L7ClimateFields.PhysicalFields fields = fieldsAt[i];
                        double seasonalTemp = cold
                                ? fields.seaLevelTempC() - fields.seasonalAmplitudeC()
                                : fields.seaLevelTempC() + fields.seasonalAmplitudeC();
                        temperature = seasonalTemp + offset - fields.lapseRate() * trueElevation;

                        double basePrecip = fields.moisturePotential() * (cold ? 0.6 : 0.3) * 0.5;
                        double dzSlope = (elevation[(z + 2) * (w + 2) + x + 1] - elevation[z * (w + 2) + x + 1])
                                / (2.0 * CELL_SIZE);
                        double dxSlope = (elevation[(z + 1) * (w + 2) + x + 2] - elevation[(z + 1) * (w + 2) + x])
                                / (2.0 * CELL_SIZE);
                        double orographicSlope = fields.windVector().mcDx() * dxSlope
                                + fields.windVector().mcDz() * dzSlope;
                        double orographicFactor = Math.clamp(1.0 + 0.05 * orographicSlope, 0.5, 1.5);
                        precipitation = basePrecip * orographicFactor;
                        if (consistentClimate) {
                            double mean = fields.seaLevelTempC() - fields.lapseRate() * trueElevation;
                            double amplitude = fields.seasonalAmplitudeC();
                            precipitation = GlacialSnowSeason.halfYearPrecipitation(
                                    fields.moisturePotential(), snowfallContrast, cold) * orographicFactor;
                            integratedSnow = GlacialSnowSeason.halfYearSnowWater(mean, amplitude,
                                    fields.moisturePotential(), snowfallContrast, cold) * orographicFactor;
                            integratedMelt = RetreatGroundOperator.halfYearSnowMeltFromPositiveDegreeDays(mean, amplitude, cold);
                        }
                    } else {
                        temperature = (cold ? -8.0 : 1.3) + offset - 0.0065 * (y - 128.0);
                        precipitation = (cold ? 0.6 : 0.3) * 0.5;
                    }

                    double fraction = Math.clamp((2.0 - temperature) / 2.0, 0.0, 1.0);
                    snowfall[i] = consistentClimate ? integratedSnow : precipitation * fraction;
                    rain[i] = precipitation - snowfall[i];
                    available[i] = snow[i] + snowfall[i];
                    meltDemand[i] = consistentClimate ? integratedMelt : 0.5 * Math.max(0.0, temperature) * 0.5;
                    outgoing[i] = Math.max(0.0, available[i] - capacity[i]);
                }
            }

            // Frozen inventories: arrivals cannot move again until the next epoch.
            for (int z = ring; z < h - ring; z++) {
                for (int x = ring; x < w - ring; x++) {
                    int i = z * w + x;
                    double gravityExport = outgoing[i];
                    double remaining = gravityExport;
                    if (ridgeDrift) {
                        // Gravity has first claim. Only fresh snow left at the donor is wind-mobile.
                        double loose = Math.max(0.0, snowfall[i] - remaining);
                        outgoing[i] += driftAt[i].redistribute(loose, x, z, w, h, incoming, netDrift);
                    }
                    int wBase = i * 8;
                    int last = -1;
                    for (int d = 0; d < 8; d++) {
                        if (weights[wBase + d] > 0.0) {
                            last = d;
                        }
                    }
                    for (int d = 0; d <= last; d++) {
                        if (weights[wBase + d] > 0.0) {
                            double amount = (d == last) ? remaining : Math.min(remaining, gravityExport * weights[wBase + d]);
                            remaining -= amount;
                            int nx = x + DX[d];
                            int nz = z + DZ[d];
                            if (nx >= 0 && nz >= 0 && nx < w && nz < h) {
                                incoming[nz * w + nx] += amount;
                            }
                        }
                    }
                }
            }

            double[] next = new double[w * h];
            for (int z = ring + 1; z < h - ring - 1; z++) {
                for (int x = ring + 1; x < w - ring - 1; x++) {
                    int i = z * w + x;
                    double y = elevation[(z + 1) * (w + 2) + x + 1];
                    double retained = ridgeDrift ? available[i] - outgoing[i] : Math.min(available[i], capacity[i]);
                    double beforeMelt = retained + incoming[i];
                    double maxWaterAtCell = Math.max(0.0,
                            (TallWorldSpec.NATURAL_MAX_Y - 1.0 - y)
                                    * S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY
                                    / S2AlpineSnowHistory.WATER_DENSITY);
                    double melted = Math.min(beforeMelt, Math.max(meltDemand[i], beforeMelt - maxWaterAtCell));
                    next[i] = beforeMelt - melted;

                    double residual = snow[i] + snowfall[i] + incoming[i] - outgoing[i] - melted - next[i];
                    double scale = Math.max(1.0, snow[i] + snowfall[i] + incoming[i]);
                    if (!Double.isFinite(next[i]) || next[i] < 0.0 || Math.abs(residual) > 32.0 * Math.ulp(scale)) {
                        throw new IllegalStateException("Snow water closure failed");
                    }

                    int ox = x - EPOCHS;
                    int oz = z - EPOCHS;
                    if (ox >= 0 && oz >= 0 && ox < width16 && oz < depth16) {
                        histories.get(oz * width16 + ox).add(new S2AlpineSnowHistory.Step(
                                epoch, snow[i], snowfall[i], rain[i],
                                outgoing[i], incoming[i], melted, next[i], residual));
                    }
                }
            }
            snow = next;
        }

        var result = new ArrayList<S2AlpineSnowHistory.Cell>(width16 * depth16);
        for (int z = 0; z < depth16; z++) {
            for (int x = 0; x < width16; x++) {
                double y = elevation[(z + EPOCHS + 1) * (w + 2) + x + EPOCHS + 1];
                result.add(new S2AlpineSnowHistory.Cell(
                        minCellX16 + x, minCellZ16 + z, y, histories.get(z * width16 + x)));
            }
        }
        var snowPatch = new S2AlpineSnowHistory.Patch(minCellX16, minCellZ16, width16, depth16, result);
        S2Checks.requireC1SnowPatch(snowPatch);

        double[] nodeDrift = window.channel(FieldKey.NET_SNOW_DRIFT);
        double[] wSnow = window.channel(FieldKey.W_SNOW);
        int side = window.side();
        for (int cz4 = 0; cz4 < GeoStateWindow.CORE_NODES_SIDE; cz4++) {
            context.checkCancelled();
            int wz = (window.coreMinGridZ() + cz4) * GeoStateWindow.GRID_SPACING_METRES;
            int sz = Math.floorDiv(wz - 8, 16);
            double tz = Math.floorMod(wz - 8, 16) / 16.0;
            int winRow = (halo + cz4) * side + halo;
            for (int cx4 = 0; cx4 < GeoStateWindow.CORE_NODES_SIDE; cx4++) {
                int wx = (window.coreMinGridX() + cx4) * GeoStateWindow.GRID_SPACING_METRES;
                int sx = Math.floorDiv(wx - 8, 16);
                double tx = Math.floorMod(wx - 8, 16) / 16.0;
                double water = 0.0;
                double drift = 0.0;
                for (int iz = 0; iz < 2; iz++) {
                    double wzWeight = (iz == 0) ? (1.0 - tz) : tz;
                    for (int ix = 0; ix < 2; ix++) {
                        double wxWeight = (ix == 0) ? (1.0 - tx) : tx;
                        double weight = wxWeight * wzWeight;
                        if (weight != 0.0) {
                            water += weight * snowPatch.cell(sx + ix, sz + iz).snowWaterDepth();
                            if (ridgeDrift) drift += weight * netDrift[(sz + iz - originZ16) * w + sx + ix - originX16];
                        }
                    }
                }
                int winIdx = winRow + cx4;
                double groundY = window.groundSurfaceY(winIdx);
                double maxWaterAtNode = Math.max(0.0,
                        (TallWorldSpec.NATURAL_MAX_Y - 1.0 - groundY)
                                * S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY
                                / S2AlpineSnowHistory.WATER_DENSITY);
                if (ridgeDrift) nodeDrift[winIdx] = drift;
                wSnow[winIdx] = Math.clamp(water, 0.0, maxWaterAtNode);
            }
        }

        window.consumeHaloRings(HALO_RINGS);
    }
}
