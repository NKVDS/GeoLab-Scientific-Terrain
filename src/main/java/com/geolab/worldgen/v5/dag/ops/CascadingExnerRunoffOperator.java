package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.FrozenMacroPatch;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import java.util.Objects;
import java.util.Set;

/**
 * Pure causal 16-ring fluvial incision, cover entrainment, and Exner two-phase sediment cascade
 * operator on a {@link GeoStateWindow}.
 *
 * <p>Ring budget breakdown ({@code 16} 4m rings):
 * <ul>
 *   <li>Ring {@code b -> b + 1}: D8 proportional downhill slope weights.</li>
 *   <li>Rings {@code b + 1 -> b + 9}: 8 causal water routing hops.</li>
 *   <li>At ring {@code b + 9}: stream-power bedrock incision, loose cover entrainment, and Exner transport capacity.</li>
 *   <li>Rings {@code b + 9 -> b + 16}: 7 causal Exner two-phase (gravel/silt) sediment cascade hops + terminal settling.</li>
 * </ul>
 * </p>
 */
public final class CascadingExnerRunoffOperator implements GeoOperator {

    public static final double SPILLWAY_DISCHARGE_THRESHOLD = 220.0;

    private static final double AREA = GeoStateWindow.CELL_AREA_M2; // 16.0 m2
    private static final double SOLID_AREA = GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE; // 10.4 m3/m
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};

    private static final double INCISION_K = 0.0012;
    private static final double DURATION_YEARS = 1000.0;
    private static final double SHIELDING_M = 0.5;
    private static final double CAPACITY_KT = 0.045;
    private static final double PULSE_SECONDS = 6 * 3600;
    static double tillPulseShearPa(double annualVolume,double slope) {
        double unitQ=.10*annualVolume/(PULSE_SECONDS*GeoStateWindow.GRID_SPACING_METRES);
        double depth=slope==0?0:StrictMath.pow(.04*unitQ/StrictMath.sqrt(slope),.6);
        return 1000*9.81*depth*slope;
    }

    private static final int WATER_HOPS = 8;
    private static final int SEDIMENT_HOPS = 7;
    private static final int HALO_RINGS = 1 + WATER_HOPS + SEDIMENT_HOPS; // 16

    public CascadingExnerRunoffOperator() {}

    @Override
    public String id() {
        return "v5.fluvial.cascading_exner_runoff";
    }

    @Override
    public int causalHaloRings4m() {
        return HALO_RINGS;
    }

    @Override
    public Set<FieldKey> reads() {
        return Set.of(
                FieldKey.Z_BEDROCK,
                FieldKey.Z_ROCK_FLOOR,
                FieldKey.ERODIBILITY,
                FieldKey.H_GLACIAL_TILL,
                FieldKey.H_REGOLITH,
                FieldKey.H_TALUS,
                FieldKey.H_ALLUVIAL_GRAVEL,
                FieldKey.H_ALLUVIAL_SILT,
                FieldKey.CUT_FLUVIAL,
                FieldKey.Q_DISCHARGE
        );
    }

    @Override
    public Set<FieldKey> writes() {
        return Set.of(
                FieldKey.H_GLACIAL_TILL,
                FieldKey.Z_BEDROCK,
                FieldKey.H_REGOLITH,
                FieldKey.H_TALUS,
                FieldKey.H_ALLUVIAL_GRAVEL,
                FieldKey.H_ALLUVIAL_SILT,
                FieldKey.CUT_FLUVIAL,
                FieldKey.Q_DISCHARGE
        );
    }

    @Override
    public void apply(GeoStateWindow window, Context context) {
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(context, "context");
        context.checkCancelled();

        int b = window.activeInset4m();
        int halo = window.totalHalo4m();
        if (halo - b < HALO_RINGS) {
            throw new IllegalStateException("Insufficient halo for CascadingExnerRunoffOperator: remaining="
                    + (halo - b) + ", required=" + HALO_RINGS);
        }

        int side = window.side();
        int area = window.area();

        double[] zBedrock = window.channel(FieldKey.Z_BEDROCK);
        double[] zRockFloor = window.channel(FieldKey.Z_ROCK_FLOOR);
        double[] erodibility = window.channel(FieldKey.ERODIBILITY);
        double[] hRegolith = window.channel(FieldKey.H_REGOLITH);
        double[] hTill = window.channel(FieldKey.H_GLACIAL_TILL);
        double[] hTalus = window.channel(FieldKey.H_TALUS);
        double[] hAlluvialGravel = window.channel(FieldKey.H_ALLUVIAL_GRAVEL);
        double[] hAlluvialSilt = window.channel(FieldKey.H_ALLUVIAL_SILT);
        double[] cutFluvial = window.channel(FieldKey.CUT_FLUVIAL);
        double[] qDischarge = window.channel(FieldKey.Q_DISCHARGE);

        // Stage 0: Initialize surface elevation and local annual runoff source on [b .. side - b)
        double[] surface = new double[area];
        double[] qLocal = new double[area];
        S2WorldNbt.Identity id = context.worldIdentity();
        int end0 = side - b;
        for (int lz = b; lz < end0; lz++) {
            context.checkCancelled();
            int wz = window.worldMetreZ(lz);
            int row = lz * side;
            for (int lx = b; lx < end0; lx++) {
                int i = row + lx;
                surface[i] = window.groundSurfaceY(i);
                double pEff;
                if (id != null) {
                    int wx = window.worldMetreX(lx);
                    double lat = PlanetaryCoordinateSystem.effectiveLatitude(wx, wz, id.equatorZ(), id.planetWaveSeed());
                    pEff = 0.25 + 1.35 * L7ClimateFields.calculateMoisturePotential(lat, id.moistureClass());
                } else {
                    pEff = 1.0;
                }
                qLocal[i] = pEff * AREA;
            }
        }

        // Stage 1 (Ring b -> b + 1): D8 proportional downhill slope weights
        double[] weights = new double[area * 8];
        double[] steepestSlope = new double[area];
        boolean[] hasOutflow = new boolean[area];
        int start1 = b + 1;
        int end1 = side - start1;
        for (int lz = start1; lz < end1; lz++) {
            context.checkCancelled();
            int row = lz * side;
            for (int lx = start1; lx < end1; lx++) {
                int i = row + lx;
                double sumW = 0.0;
                double maxSlope = 0.0;
                int wBase = i * 8;
                for (int d = 0; d < 8; d++) {
                    int j = (lz + DZ[d]) * side + (lx + DX[d]);
                    double drop = surface[i] - surface[j];
                    double slope = Math.max(0.0, drop) / (4.0 * StrictMath.hypot(DX[d], DZ[d]));
                    weights[wBase + d] = slope;
                    sumW += slope;
                    maxSlope = Math.max(maxSlope, slope);
                }
                if (sumW > 0.0) {
                    for (int d = 0; d < 8; d++) {
                        weights[wBase + d] /= sumW;
                    }
                    hasOutflow[i] = true;
                }
                steepestSlope[i] = maxSlope;
            }
        }

        // Stage 2 (Rings b + 1 -> b + 9): 8 causal water routing hops
        double[] waterWave = new double[area];
        double[] nextWave = new double[area];
        double[] qAccum = new double[area];
        for (int lz = start1; lz < end1; lz++) {
            int row = lz * side;
            for (int lx = start1; lx < end1; lx++) {
                int i = row + lx;
                waterWave[i] = qLocal[i];
                qAccum[i] = qLocal[i];
            }
        }

        for (int hop = 0; hop < WATER_HOPS; hop++) {
            context.checkCancelled();
            int donorInset = b + 1 + hop;
            int donorEnd = side - donorInset;
            int clearStart = Math.max(0, donorInset - 1);
            int clearEnd = Math.min(side, donorEnd + 1);
            for (int lz = clearStart; lz < clearEnd; lz++) {
                int row = lz * side;
                for (int lx = clearStart; lx < clearEnd; lx++) {
                    nextWave[row + lx] = 0.0;
                }
            }

            for (int lz = donorInset; lz < donorEnd; lz++) {
                int row = lz * side;
                for (int lx = donorInset; lx < donorEnd; lx++) {
                    int i = row + lx;
                    double wOut = waterWave[i];
                    if (wOut <= 0.0 || !hasOutflow[i]) {
                        continue;
                    }
                    int wBase = i * 8;
                    int last = -1;
                    for (int d = 0; d < 8; d++) {
                        if (weights[wBase + d] > 0.0) {
                            last = d;
                        }
                    }
                    if (last >= 0) {
                        double rem = wOut;
                        for (int d = 0; d <= last; d++) {
                            double w = weights[wBase + d];
                            if (w <= 0.0) {
                                continue;
                            }
                            double amount = (d == last) ? rem : Math.min(rem, wOut * w);
                            rem -= amount;
                            int nx = lx + DX[d];
                            int nz = lz + DZ[d];
                            if (nx >= 0 && nx < side && nz >= 0 && nz < side) {
                                nextWave[nz * side + nx] += amount;
                            }
                        }
                    }
                }
            }

            int recvInset = donorInset + 1;
            int recvEnd = side - recvInset;
            for (int lz = recvInset; lz < recvEnd; lz++) {
                int row = lz * side;
                for (int lx = recvInset; lx < recvEnd; lx++) {
                    int i = row + lx;
                    qAccum[i] += nextWave[i];
                }
            }

            double[] tmp = waterWave;
            waterWave = nextWave;
            nextWave = tmp;
        }

        int inset9 = b + 9;
        int end9 = side - inset9;
        for (int lz = inset9; lz < end9; lz++) {
            int row = lz * side;
            for (int lx = inset9; lx < end9; lx++) {
                int i = row + lx;
                qDischarge[i] = qAccum[i];
            }
        }

        // Stage 3 (At Ring b + 9): Stream-power bedrock incision + loose cover entrainment + Exner transport capacity
        double[] capacitySolid = new double[area];
        double[] sedMobile = new double[area];
        for (int lz = inset9; lz < end9; lz++) {
            context.checkCancelled();
            int row = lz * side;
            for (int lx = inset9; lx < end9; lx++) {
                int i = row + lx;
                double tillCover = hTill[i];
                double cover = hRegolith[i] + hTalus[i] + hAlluvialGravel[i] + hAlluvialSilt[i];
                double remainingRock = Math.max(0.0, zBedrock[i] - zRockFloor[i]);
                double dCut = Math.max(0.0, Math.min(
                        remainingRock,
                        INCISION_K * StrictMath.sqrt(qAccum[i]) * steepestSlope[i]
                                * DURATION_YEARS * StrictMath.exp(-cover / SHIELDING_M) * erodibility[i]));
                capacitySolid[i] = hasOutflow[i]
                        ? CAPACITY_KT * StrictMath.pow(qAccum[i], 1.12) * StrictMath.pow(steepestSlope[i], 1.25)
                        : 0.0;
                double tillLoad = 0;
                if (tillCover > 0) {
                    // An annual volume (m3/year) is not an instantaneous discharge. Resolve
                    // one six-hour representative pulse over a 4 m face before testing shear.
                    double stock = tillCover * SOLID_AREA;
                    double slope = steepestSlope[i];
                    double shearPa = tillPulseShearPa(qAccum[i],slope);
                    double attack = Math.min(capacitySolid[i], AREA * PULSE_SECONDS * 1e-8 * Math.max(0, shearPa - 12));
                    tillLoad = Math.min(stock, attack);
                    hTill[i] = (stock - tillLoad) / SOLID_AREA;
                    dCut *= attack > stock ? 1 - stock / attack : 0;
                }
                zBedrock[i] -= dCut;
                cutFluvial[i] += dCut;
                double detachedRockSolid = dCut * AREA + tillLoad;

                if (capacitySolid[i] > detachedRockSolid && steepestSlope[i] > 0.08) {
                    double spare = hTill[i] > 0 ? 0 : capacitySolid[i] - detachedRockSolid;
                    double regSolid = Math.max(0.0, hRegolith[i]) * SOLID_AREA;
                    double talSolid = Math.max(0.0, hTalus[i]) * SOLID_AREA;
                    double entrainReg = Math.min(regSolid * 0.40, spare);
                    double entrainTal = Math.min(talSolid * 0.30, Math.max(0.0, spare - entrainReg));
                    hRegolith[i] = Math.max(0.0, regSolid - entrainReg) / SOLID_AREA;
                    hTalus[i] = Math.max(0.0, talSolid - entrainTal) / SOLID_AREA;
                    sedMobile[i] = detachedRockSolid + entrainReg + entrainTal;
                } else {
                    sedMobile[i] = detachedRockSolid;
                }
            }
        }

        // Stage 4 (Rings b + 9 -> b + 16): 7 causal Exner two-phase sediment cascade hops
        double[] nextSed = new double[area];
        for (int hop = 0; hop < SEDIMENT_HOPS; hop++) {
            context.checkCancelled();
            int donorInset = b + 9 + hop;
            int donorEnd = side - donorInset;
            int clearStart = Math.max(0, donorInset - 1);
            int clearEnd = Math.min(side, donorEnd + 1);
            for (int lz = clearStart; lz < clearEnd; lz++) {
                int row = lz * side;
                for (int lx = clearStart; lx < clearEnd; lx++) {
                    nextSed[row + lx] = 0.0;
                }
            }

            for (int lz = donorInset; lz < donorEnd; lz++) {
                int row = lz * side;
                for (int lx = donorInset; lx < donorEnd; lx++) {
                    int i = row + lx;
                    double mobile = sedMobile[i];
                    if (mobile <= 0.0) {
                        continue;
                    }
                    double bypass = hasOutflow[i] ? Math.min(mobile, capacitySolid[i]) : 0.0;
                    double deposit = mobile - bypass;
                    if (deposit > 0.0) {
                        depositAlluvium(i, deposit, steepestSlope[i], hAlluvialGravel, hAlluvialSilt);
                    }
                    if (bypass > 0.0) {
                        int wBase = i * 8;
                        int last = -1;
                        for (int d = 0; d < 8; d++) {
                            if (weights[wBase + d] > 0.0) {
                                last = d;
                            }
                        }
                        if (last >= 0) {
                            double rem = bypass;
                            for (int d = 0; d <= last; d++) {
                                double w = weights[wBase + d];
                                if (w <= 0.0) {
                                    continue;
                                }
                                double amount = (d == last) ? rem : Math.min(rem, bypass * w);
                                rem -= amount;
                                int nx = lx + DX[d];
                                int nz = lz + DZ[d];
                                if (nx >= 0 && nx < side && nz >= 0 && nz < side) {
                                    nextSed[nz * side + nx] += amount;
                                }
                            }
                        }
                    }
                }
            }

            double[] tmp = sedMobile;
            sedMobile = nextSed;
            nextSed = tmp;
        }

        // Terminal settling on [b + 16 .. side - b - 16) for 100% solid mass closure
        int inset16 = b + HALO_RINGS;
        int end16 = side - inset16;
        for (int lz = inset16; lz < end16; lz++) {
            int row = lz * side;
            for (int lx = inset16; lx < end16; lx++) {
                int i = row + lx;
                double mobile = sedMobile[i];
                if (mobile > 0.0) {
                    depositAlluvium(i, mobile, steepestSlope[i], hAlluvialGravel, hAlluvialSilt);
                }
            }
        }

        window.consumeHaloRings(HALO_RINGS);
    }

    private static void depositAlluvium(
            int idx,
            double depositSolid,
            double slope,
            double[] hAlluvialGravel,
            double[] hAlluvialSilt) {
        double fGravel = (slope >= 0.045) ? 0.75 : (slope >= 0.018 ? 0.45 : 0.18);
        hAlluvialGravel[idx] += (depositSolid * fGravel) / SOLID_AREA;
        hAlluvialSilt[idx] += (depositSolid * (1.0 - fGravel)) / SOLID_AREA;
    }

    public static byte[] computeSpillwayKeepout(GeoStateWindow window) {
        int halo = window.totalHalo4m();
        int side = window.side();
        double[] q = window.channel(FieldKey.Q_DISCHARGE);
        byte[] keepout = new byte[FrozenMacroPatch.CORE_AREA];
        for (int cz = 0; cz < FrozenMacroPatch.CORE_SIDE; cz++) {
            int winRow = (halo + cz) * side + halo;
            int coreRow = cz * FrozenMacroPatch.CORE_SIDE;
            for (int cx = 0; cx < FrozenMacroPatch.CORE_SIDE; cx++) {
                if (q[winRow + cx] >= SPILLWAY_DISCHARGE_THRESHOLD) {
                    keepout[coreRow + cx] = 1;
                }
            }
        }
        return keepout;
    }
}
