package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.natural.CoverLimitedWeathering;
import com.geolab.worldgen.natural.SedimentDiffusionFlux;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Objects;
import java.util.Set;

/**
 * Finite-time cover-limited bedrock weathering (with frost-shattering thermal modulation)
 * coupled to inventory-limited 4-neighbor nonlinear hillslope regolith creep.
 */
public final class HillslopeWeatheringCreepOperator implements GeoOperator {

    private static final int STEPS = 16;
    private static final double DURATION = 1000.0;
    private static final double DT = DURATION / STEPS;
    private static final double DIFFUSIVITY = 0.015;
    private static final double POROSITY = 0.35;
    private static final double DECAY_DEPTH = 0.5;
    private static final double BASE_RATE = 0.00005;
    private static final double AREA = GeoStateWindow.CELL_AREA_M2;
    private static final double SOLID_AREA = GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE;
    private static final int[] DX = {-1, 1, 0, 0};
    private static final int[] DZ = {0, 0, -1, 1};

    private static final Set<FieldKey> READS = Set.of(
            FieldKey.Z_BEDROCK,
            FieldKey.ERODIBILITY,
            FieldKey.H_REGOLITH,
            FieldKey.H_TALUS,
            FieldKey.H_GLACIAL_TILL,
            FieldKey.H_ALLUVIAL_GRAVEL,
            FieldKey.H_ALLUVIAL_SILT
    );
    private static final Set<FieldKey> WRITES = Set.of(
            FieldKey.Z_BEDROCK,
            FieldKey.H_REGOLITH
    );

    private final boolean compactWeathering;
    private final double convexWeatheringDiffusivity;
    public HillslopeWeatheringCreepOperator() { this(false); }
    public HillslopeWeatheringCreepOperator(boolean compactWeathering) { this(compactWeathering,0); }

    // Experimental effective curvature coefficient; not calibrated to field erosion rates.
    HillslopeWeatheringCreepOperator(boolean compactWeathering,double convexWeatheringDiffusivity) {
        if(!Double.isFinite(convexWeatheringDiffusivity) || convexWeatheringDiffusivity<0
                || convexWeatheringDiffusivity*DT>4)
            throw new IllegalArgumentException("unstable convex weathering coefficient");
        this.compactWeathering=compactWeathering;
        this.convexWeatheringDiffusivity=convexWeatheringDiffusivity;
    }

    // Here rate*DT/solidDepth < .019; the degree-7 log1p remainder is smaller
    // than 3e-15 in thickness. Keep the general log-domain solver for old identities.
    static double boundedLoss(double precomputed, double cover) {
        double u = precomputed * Math.exp(-cover / DECAY_DEPTH);
        return (1-POROSITY)*DECAY_DEPTH*u*(1-u*(.5-u*(1./3-u*(.25-u*(.2-u*(1./6-u/7))))));
    }

    @Override
    public String id() {
        return "v5.hillslope.weathering_creep";
    }

    @Override
    public int causalHaloRings4m() {
        return STEPS * (convexWeatheringDiffusivity>0?3:2);
    }

    @Override
    public Set<FieldKey> reads() {
        if(convexWeatheringDiffusivity>0) return Set.of(FieldKey.Z_BEDROCK,FieldKey.Z_ROCK_FLOOR,FieldKey.ERODIBILITY,
                FieldKey.H_REGOLITH,FieldKey.H_TALUS,FieldKey.H_GLACIAL_TILL,FieldKey.H_ALLUVIAL_GRAVEL,FieldKey.H_ALLUVIAL_SILT);
        return READS;
    }

    @Override
    public Set<FieldKey> writes() {
        return WRITES;
    }

    @Override
    public void apply(GeoStateWindow window, Context context) {
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(context, "context");
        context.checkCancelled();

        int side = window.side();
        int area = window.area();
        int baseInset = window.activeInset4m();

        double[] zBedrock = window.channel(FieldKey.Z_BEDROCK);
        double[] erodibility = window.channel(FieldKey.ERODIBILITY);
        double[] hRegolith = window.channel(FieldKey.H_REGOLITH);

        double[] solid = new double[area];
        double[] surface = new double[area];
        double[] scale = new double[area];
        double[] next = new double[area];
        double[][] request = new double[4][area];
        double[] nodeRate = new double[area];
        double[] staticCover = new double[area];
        boolean convex=convexWeatheringDiffusivity>0;
        double[] extraRate=convex?new double[area]:null, frostWeight=convex?new double[area]:null;
        double[] floor=convex?window.channel(FieldKey.Z_ROCK_FLOOR):null;

        var identity = context.worldIdentity();
        double airOffset = GlacialClimateForcing.airTemperatureOffset(identity);
        boolean inheritedDeposits = identity != null
                && S2MacroPatchEngine.hasConservativeHeadwaters(identity.model());
        int activeEnd = side - baseInset;
        for (int lz = baseInset; lz < activeEnd; lz++) {
            context.checkCancelled();
            double wz = window.worldMetreZ(lz);
            int row = lz * side;
            for (int lx = baseInset; lx < activeEnd; lx++) {
                int i = row + lx;
                solid[i] = Math.max(0.0, hRegolith[i]) * SOLID_AREA;
                if (inheritedDeposits) staticCover[i] = window.totalCoverMetres(i) - hRegolith[i];
                double rate = BASE_RATE * erodibility[i];
                if (identity != null) {
                    double trueH = zBedrock[i] + staticCover[i] + 1024.0;
                    double wx = window.worldMetreX(lx);
                    double effLat = PlanetaryCoordinateSystem.effectiveLatitude(
                            wx, wz, identity.equatorZ(), identity.planetWaveSeed());
                    double tSea = L7ClimateFields.calculateSeaLevelTemp(effLat, identity.climateThermalCode()) + airOffset;
                    double aSeason = L7ClimateFields.calculateSeasonalAmplitude(effLat, identity.climateThermalCode());
                    double tMean = tSea - L7ClimateFields.LAPSE_RATE * trueH;
                    double frostBoost = 0.75 + 0.55 * StrictMath.exp(-StrictMath.pow((tMean + 2.0) / 8.0, 2.0))
                            * Math.min(1.3, aSeason / 12.0);
                    rate *= frostBoost;
                    if(convex) frostWeight[i]=Math.clamp((frostBoost-.75)/.715,0,1);
                }
                nodeRate[i] = Math.clamp(rate, 0.000005, 0.000095);
                if (compactWeathering) nodeRate[i] *= DT / ((1-POROSITY)*DECAY_DEPTH);
            }
        }

        for (int step = 0; step < STEPS; step++) {
            context.checkCancelled();
            int previousInset=baseInset+(convex?3:2)*step;
            int wInset=previousInset+(convex?1:0);
            int rInset = wInset + 1;
            int uInset = wInset + 2;

            int wEnd = side - wInset;
            if(convex) {
                // Read a synchronous bed snapshot before any node loses rock in this step.
                for(int lz=wInset;lz<wEnd;lz++) for(int lx=wInset;lx<wEnd;lx++) {
                    int i=lz*side+lx;
                    double curvature=((zBedrock[i]-zBedrock[i-1])+(zBedrock[i]-zBedrock[i+1])
                            +(zBedrock[i]-zBedrock[i-side])+(zBedrock[i]-zBedrock[i+side]))/AREA;
                    extraRate[i]=convexWeatheringDiffusivity*frostWeight[i]*Math.max(0,curvature);
                }
            }
            for (int lz = wInset; lz < wEnd; lz++) {
                int row = lz * side;
                for (int lx = wInset; lx < wEnd; lx++) {
                    int i = row + lx;
                    double cover = solid[i] / SOLID_AREA + staticCover[i];
                    double loss = compactWeathering ? boundedLoss(nodeRate[i], cover)
                            : CoverLimitedWeathering.bedrockLoss(nodeRate[i], DECAY_DEPTH, cover, POROSITY, DT);
                    if(convex && extraRate[i]>0) {
                        double baseRate=compactWeathering?nodeRate[i]*((1-POROSITY)*DECAY_DEPTH)/DT:nodeRate[i];
                        double combined=CoverLimitedWeathering.bedrockLoss(baseRate+extraRate[i],DECAY_DEPTH,cover,POROSITY,DT);
                        loss=Math.max(loss,Math.min(zBedrock[i]-floor[i],combined));
                    }
                    zBedrock[i] -= loss;
                    solid[i] += loss * AREA;
                    surface[i] = zBedrock[i] + solid[i] / SOLID_AREA + staticCover[i];
                }
            }

            int rEnd = side - rInset;
            for (int lz = rInset; lz < rEnd; lz++) {
                int row = lz * side;
                for (int lx = rInset; lx < rEnd; lx++) {
                    int i = row + lx;
                    double outgoing = 0.0;
                    double cover = solid[i] / SOLID_AREA;
                    double mobility = cover / (cover + 0.5);
                    if (compactWeathering) {
                        double factor = DIFFUSIVITY * DT * (1 - POROSITY) * mobility;
                        double h = surface[i];
                        double west = Math.max(0, h - surface[i-1]) * factor;
                        double east = Math.max(0, h - surface[i+1]) * factor;
                        double north = Math.max(0, h - surface[i-side]) * factor;
                        double south = Math.max(0, h - surface[i+side]) * factor;
                        double sum = west + east + north + south;
                        double limit = sum > solid[i] ? solid[i] / sum : 1;
                        request[0][i] = west * limit;
                        request[1][i] = east * limit;
                        request[2][i] = north * limit;
                        request[3][i] = south * limit;
                        scale[i] = request[0][i]+request[1][i]+request[2][i]+request[3][i];
                        continue;
                    }
                    for (int d = 0; d < 4; d++) {
                        int j = (lz + DZ[d]) * side + (lx + DX[d]);
                        double q = SedimentDiffusionFlux.requestedSolid(
                                DIFFUSIVITY, 4.0, surface[i] - surface[j], 4.0, DT, POROSITY);
                        double req = Math.max(0.0, q) * mobility;
                        request[d][i] = req;
                        outgoing += req;
                    }
                    scale[i] = outgoing > 0.0 ? Math.min(1.0, solid[i] / outgoing) : 1.0;
                }
            }

            int uEnd = side - uInset;
            for (int lz = uInset; lz < uEnd; lz++) {
                int row = lz * side;
                for (int lx = uInset; lx < uEnd; lx++) {
                    int i = row + lx;
                    if (compactWeathering) {
                        double in = request[1][i-1] + request[0][i+1] + request[3][i-side] + request[2][i+side];
                        next[i] = Math.max(0, solid[i] - scale[i]) + in;
                        continue;
                    }
                    double out = 0.0;
                    double in = 0.0;
                    for (int d = 0; d < 4; d++) {
                        int j = (lz + DZ[d]) * side + (lx + DX[d]);
                        out += request[d][i] * scale[i];
                        in += request[d ^ 1][j] * scale[j];
                    }
                    next[i] = Math.max(0.0, solid[i] - out) + in;
                }
            }

            double[] tmp = solid;
            solid = next;
            next = tmp;
        }

        int finalInset = baseInset + causalHaloRings4m();
        int finalEnd = side - finalInset;
        for (int lz = finalInset; lz < finalEnd; lz++) {
            int row = lz * side;
            for (int lx = finalInset; lx < finalEnd; lx++) {
                int i = row + lx;
                hRegolith[i] = solid[i] / SOLID_AREA;
            }
        }

        window.consumeHaloRings(causalHaloRings4m());
    }
}
