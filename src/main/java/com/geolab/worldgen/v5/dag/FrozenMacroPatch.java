package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v5.S2AlpineSnowHistory;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.Direction;

/**
 * Immutable frozen {@code 128m x 128m} ({@code 33 x 33} 4m-lattice nodes = {@code 8 x 8 = 64} chunks)
 * publication unit retained in {@code ByteBudgetSingleFlightCache}.
 *
 * <p>Retains compact {@code float[]} provenance channels (19 float channels per 64 chunks)
 * plus deterministic planned microform anchors (boulders/erratics/shore-ice) and spillway keep-out
 * flags so {@code G2a} ({@code fillFromNoise}) and {@code G2b} ({@code S2PlannedMicroformFeature})
 * execute with zero neighbor-chunk reads/writes and zero cross-thread locks.</p>
 */
public final class FrozenMacroPatch {
    public static final int CORE_SIDE = GeoStateWindow.CORE_NODES_SIDE; // 33
    public static final int CORE_AREA = CORE_SIDE * CORE_SIDE;          // 1089
    public static final int PATCH_METRES = 128;

    /** Deterministic Type-II sub-grid clast/cryosphere microform planned in G1 and clipped in G2b. */
    public record PlannedMicroform(
            Kind kind,
            int anchorBlockX,
            int anchorBlockZ,
            int baseGroundY,
            int radiusX,
            int radiusY,
            int radiusZ,
            ScientificRockType clastRock
    ) {
        public enum Kind {
            /** F09: Isolated angular rockfall boulder of local cliff bedrock provenance. */
            ROCKFALL_BOULDER,
            /** F10: Sub-rounded glacial erratic preserving up-valley provenance lithology. */
            GLACIAL_ERRATIC,
            /** F32: Lee-foot avalanche snow cone. */
            AVALANCHE_SNOW_CONE
        }
    }

    private final int patchX;
    private final int patchZ;
    private final int minGridX;
    private final int minGridZ;
    private final float[] zInitial;
    private final float[] zBedrock;
    private final float[] hRegolith;
    private final float[] hTalus;
    private final float[] hGlacialTill;
    private final float[] hAlluvialGravel;
    private final float[] hAlluvialSilt;
    private final float[] cutMassWasting;
    private final float[] cutFluvial;
    private final float[] cutGlacial;
    private final float[] qDischarge;
    private final float[] wSnow;
    private final float[] netSnowDrift;
    private final float[] cirqueFloorElevation;
    private final float[] cirqueThresholdElevation;
    private final float[] cirqueWallAsymmetry;
    private final float[] cirqueOpeningDrop;
    private final float[] cirqueEccentricity;
    private final float[] cirqueDepositMouth;
    private final byte[] spillwayKeepout;
    private final List<PlannedMicroform> microforms;
    /** Accepted slide and its first talus receiver, before later talus and runoff transport. */
    public record SlabTransfer(int sourceX, int sourceZ, int receiverX, int receiverZ,
                               double rockSolidM3, double coverSolidM3, double sourceBedrockY) {}
    private final List<SlabTransfer> slabTransfers;
    private final long estimatedBytes;

    public FrozenMacroPatch(
            int patchX,
            int patchZ,
            float[] zInitial,
            float[] zBedrock,
            float[] hRegolith,
            float[] hTalus,
            float[] hGlacialTill,
            float[] hAlluvialGravel,
            float[] hAlluvialSilt,
            float[] cutMassWasting,
            float[] cutFluvial,
            float[] qDischarge,
            float[] wSnow,
            byte[] spillwayKeepout,
            List<PlannedMicroform> microforms) {
        this(patchX, patchZ, zInitial, zBedrock, hRegolith, hTalus, hGlacialTill, hAlluvialGravel,
                hAlluvialSilt, cutMassWasting, cutFluvial, qDischarge, wSnow, new float[CORE_AREA], new float[CORE_AREA],
                spillwayKeepout, microforms,
                new float[CORE_AREA], new float[CORE_AREA], new float[CORE_AREA],
                new float[CORE_AREA], new float[CORE_AREA], new float[CORE_AREA], List.of());
    }

    private FrozenMacroPatch(
            int patchX,
            int patchZ,
            float[] zInitial,
            float[] zBedrock,
            float[] hRegolith,
            float[] hTalus,
            float[] hGlacialTill,
            float[] hAlluvialGravel,
            float[] hAlluvialSilt,
            float[] cutMassWasting,
            float[] cutFluvial,
            float[] qDischarge,
            float[] wSnow,
            float[] netSnowDrift,
            float[] cutGlacial,
            byte[] spillwayKeepout,
            List<PlannedMicroform> microforms,
            float[] cirqueFloorElevation,
            float[] cirqueThresholdElevation,
            float[] cirqueWallAsymmetry,
            float[] cirqueOpeningDrop,
            float[] cirqueEccentricity,
            float[] cirqueDepositMouth, List<SlabTransfer> slabTransfers) {
        this.patchX = patchX;
        this.patchZ = patchZ;
        this.minGridX = Math.multiplyExact(patchX, CORE_SIDE - 1);
        this.minGridZ = Math.multiplyExact(patchZ, CORE_SIDE - 1);
        this.zInitial = requireLength(zInitial, "zInitial");
        this.zBedrock = requireLength(zBedrock, "zBedrock");
        this.hRegolith = requireLength(hRegolith, "hRegolith");
        this.hTalus = requireLength(hTalus, "hTalus");
        this.hGlacialTill = requireLength(hGlacialTill, "hGlacialTill");
        this.hAlluvialGravel = requireLength(hAlluvialGravel, "hAlluvialGravel");
        this.hAlluvialSilt = requireLength(hAlluvialSilt, "hAlluvialSilt");
        this.cutMassWasting = requireLength(cutMassWasting, "cutMassWasting");
        this.cutFluvial = requireLength(cutFluvial, "cutFluvial");
        this.cutGlacial = requireLength(cutGlacial, "cutGlacial");
        this.qDischarge = requireLength(qDischarge, "qDischarge");
        this.netSnowDrift = requireLength(netSnowDrift, "netSnowDrift");
        this.wSnow = requireLength(wSnow, "wSnow");
        this.cirqueFloorElevation = requireLength(cirqueFloorElevation, "cirqueFloorElevation");
        this.cirqueThresholdElevation = requireLength(cirqueThresholdElevation, "cirqueThresholdElevation");
        this.cirqueWallAsymmetry = requireLength(cirqueWallAsymmetry, "cirqueWallAsymmetry");
        this.cirqueOpeningDrop = requireLength(cirqueOpeningDrop, "cirqueOpeningDrop");
        this.cirqueEccentricity = requireLength(cirqueEccentricity, "cirqueEccentricity");
        this.cirqueDepositMouth = requireLength(cirqueDepositMouth, "cirqueDepositMouth");
        if (spillwayKeepout == null || spillwayKeepout.length != CORE_AREA)
            throw new IllegalArgumentException("Invalid spillwayKeepout length");
        this.spillwayKeepout = spillwayKeepout;
        this.microforms = List.copyOf(Objects.requireNonNull(microforms, "microforms"));
        this.slabTransfers = List.copyOf(slabTransfers);
        this.estimatedBytes = 256L + (19L * CORE_AREA * Float.BYTES) + CORE_AREA + (microforms.size() * 48L)
                + this.slabTransfers.size() * 64L;
    }

    private static float[] requireLength(float[] arr, String name) {
        if (arr == null || arr.length != CORE_AREA)
            throw new IllegalArgumentException("Invalid channel length for " + name);
        return arr;
    }

    public static FrozenMacroPatch captureFromWindow(
            GeoStateWindow window,
            byte[] spillwayKeepout,
            List<PlannedMicroform> microforms) {
        int halo = window.totalHalo4m();
        int side = window.side();
        double[] cInit = window.channel(FieldKey.Z_INITIAL);
        double[] cBed = window.channel(FieldKey.Z_BEDROCK);
        double[] cReg = window.channel(FieldKey.H_REGOLITH);
        double[] cTal = window.channel(FieldKey.H_TALUS);
        double[] cTil = window.channel(FieldKey.H_GLACIAL_TILL);
        double[] cGrv = window.channel(FieldKey.H_ALLUVIAL_GRAVEL);
        double[] cSlt = window.channel(FieldKey.H_ALLUVIAL_SILT);
        double[] cCutM = window.channel(FieldKey.CUT_MASS_WASTING);
        double[] cCutF = window.channel(FieldKey.CUT_FLUVIAL);
        double[] cDis = window.channel(FieldKey.Q_DISCHARGE);
        double[] cDrift = window.channel(FieldKey.NET_SNOW_DRIFT);
        double[] cSnw = window.channel(FieldKey.W_SNOW);
        double[] cCirqueFloor = window.channel(FieldKey.CIRQUE_FLOOR_ELEVATION);
        double[] cCirqueThreshold = window.channel(FieldKey.CIRQUE_THRESHOLD_ELEVATION);
        double[] cCirqueAsym = window.channel(FieldKey.CIRQUE_WALL_ASYMMETRY);
        double[] cCirqueOpening = window.channel(FieldKey.CIRQUE_OPENING_DROP);
        double[] cCirqueEcc = window.channel(FieldKey.CIRQUE_ECCENTRICITY);
        double[] cCirqueMouth = window.channel(FieldKey.CIRQUE_DEPOSIT_MOUTH);

        float[] fInit = new float[CORE_AREA];
        float[] fBed = new float[CORE_AREA];
        float[] fReg = new float[CORE_AREA];
        float[] fTal = new float[CORE_AREA];
        float[] fTil = new float[CORE_AREA];
        float[] fGrv = new float[CORE_AREA];
        float[] fSlt = new float[CORE_AREA];
        float[] fCutM = new float[CORE_AREA];
        float[] fCutF = new float[CORE_AREA];
        float[] fCutG = new float[CORE_AREA];
        double[] cCutG = window.channel(FieldKey.CUT_GLACIAL);
        float[] fDis = new float[CORE_AREA];
        float[] fDrift = new float[CORE_AREA];
        float[] fSnw = new float[CORE_AREA];
        float[] fCirqueFloor = new float[CORE_AREA];
        float[] fCirqueThreshold = new float[CORE_AREA];
        float[] fCirqueAsym = new float[CORE_AREA];
        float[] fCirqueOpening = new float[CORE_AREA];
        float[] fCirqueEcc = new float[CORE_AREA];
        float[] fCirqueMouth = new float[CORE_AREA];

        for (int cz = 0; cz < CORE_SIDE; cz++) {
            int winRow = (halo + cz) * side + halo;
            int coreRow = cz * CORE_SIDE;
            for (int cx = 0; cx < CORE_SIDE; cx++) {
                int wi = winRow + cx;
                int ci = coreRow + cx;
                fInit[ci] = (float) cInit[wi];
                fBed[ci] = (float) cBed[wi];
                fReg[ci] = (float) Math.max(0.0, cReg[wi]);
                fTal[ci] = (float) Math.max(0.0, cTal[wi]);
                fTil[ci] = (float) Math.max(0.0, cTil[wi]);
                fGrv[ci] = (float) Math.max(0.0, cGrv[wi]);
                fSlt[ci] = (float) Math.max(0.0, cSlt[wi]);
                fCutM[ci] = (float) Math.max(0.0, cCutM[wi]);
                fCutF[ci] = (float) Math.max(0.0, cCutF[wi]);
                fCutG[ci] = (float) cCutG[wi];
                fDis[ci] = (float) Math.max(0.0, cDis[wi]);
                fDrift[ci] = (float) cDrift[wi];
                fSnw[ci] = (float) Math.max(0.0, cSnw[wi]);
                fCirqueFloor[ci] = (float) cCirqueFloor[wi];
                fCirqueThreshold[ci] = (float) cCirqueThreshold[wi];
                fCirqueAsym[ci] = (float) Math.max(0.0, cCirqueAsym[wi]);
                fCirqueOpening[ci] = (float) Math.max(0.0, cCirqueOpening[wi]);
                fCirqueEcc[ci] = (float) Math.max(0.0, cCirqueEcc[wi]);
                fCirqueMouth[ci] = (float) Math.max(0.0, cCirqueMouth[wi]);
            }
        }
        return new FrozenMacroPatch(window.patchX(), window.patchZ(),
                fInit, fBed, fReg, fTal, fTil, fGrv, fSlt, fCutM, fCutF, fDis, fSnw, fDrift, fCutG,
                spillwayKeepout, microforms,
                fCirqueFloor, fCirqueThreshold, fCirqueAsym, fCirqueOpening, fCirqueEcc, fCirqueMouth,
                window.slabTransfers());
    }

    public int patchX() { return patchX; }
    public int patchZ() { return patchZ; }
    public int minGridX() { return minGridX; }
    public int minGridZ() { return minGridZ; }
    public long estimatedBytes() { return estimatedBytes; }
    public List<PlannedMicroform> microforms() { return microforms; }
    public List<SlabTransfer> slabTransfers() { return slabTransfers; }

    public int nodeIndex(int worldGridX, int worldGridZ) {
        int lx = worldGridX - minGridX;
        int lz = worldGridZ - minGridZ;
        if (lx < 0 || lz < 0 || lx >= CORE_SIDE || lz >= CORE_SIDE)
            throw new IllegalArgumentException("Grid coordinate (" + worldGridX + "," + worldGridZ
                    + ") outside MacroPatch (" + patchX + "," + patchZ + ")");
        return lz * CORE_SIDE + lx;
    }

    public boolean isSpillwayKeepout(int worldGridX, int worldGridZ) {
        return spillwayKeepout[nodeIndex(worldGridX, worldGridZ)] != 0;
    }

    public float zInitial(int idx) { return zInitial[idx]; }
    public float zBedrock(int idx) { return zBedrock[idx]; }
    public float hRegolith(int idx) { return hRegolith[idx]; }
    public float hTalus(int idx) { return hTalus[idx]; }
    public float hGlacialTill(int idx) { return hGlacialTill[idx]; }
    public float hAlluvialGravel(int idx) { return hAlluvialGravel[idx]; }
    public float hAlluvialSilt(int idx) { return hAlluvialSilt[idx]; }
    public float cutMassWasting(int idx) { return cutMassWasting[idx]; }
    public float cutFluvial(int idx) { return cutFluvial[idx]; }
    public float cutGlacial(int idx) { return cutGlacial[idx]; }
    public float qDischarge(int idx) { return qDischarge[idx]; }
    public float wSnow(int idx) { return wSnow[idx]; }
    public float cirqueFloorElevation(int idx) { return cirqueFloorElevation[idx]; }
    public float cirqueThresholdElevation(int idx) { return cirqueThresholdElevation[idx]; }
    public float cirqueWallAsymmetry(int idx) { return cirqueWallAsymmetry[idx]; }
    public float cirqueOpeningDrop(int idx) { return cirqueOpeningDrop[idx]; }
    public float cirqueEccentricity(int idx) { return cirqueEccentricity[idx]; }
    public float cirqueDepositMouth(int idx) { return cirqueDepositMouth[idx]; }

    /** Wind-only ledger at the requested 1 m column on the same lattice as the SWE projection. */
    public double netSnowDrift(int wx, int wz) {
        int i = nodeIndex(Math.floorDiv(wx, 4), Math.floorDiv(wz, 4));
        if (i % CORE_SIDE == CORE_SIDE - 1 || i / CORE_SIDE == CORE_SIDE - 1)
            throw new IllegalArgumentException("Column belongs to the adjacent MacroPatch");
        double x = Math.floorMod(wx, 4) * .25;
        double z = Math.floorMod(wz, 4) * .25;
        return (1 - z) * ((1 - x) * netSnowDrift[i] + x * netSnowDrift[i + 1])
                + z * ((1 - x) * netSnowDrift[i + CORE_SIDE] + x * netSnowDrift[i + CORE_SIDE + 1]);
    }

    /**
     * Positive-weight convex bilinear delta reconstruction from 4m grid to 1m voxel column.
     * Guarantees zero negative horizon thicknesses and zero Catmull-Rom overshoot trenches.
     */
    public ColumnHorizons projectColumn(
            int wx,
            int wz,
            double exactInitialElevation1m,
            ScientificRockType bedrockRock,
            Direction.Axis bedrockAxis) {
        int gx = Math.floorDiv(wx, 4);
        int gz = Math.floorDiv(wz, 4);
        int lx = gx - minGridX;
        int lz = gz - minGridZ;
        if (lx < 0 || lz < 0 || lx + 1 >= CORE_SIDE || lz + 1 >= CORE_SIDE) {
            throw new IllegalArgumentException("World column (" + wx + "," + wz + ") outside MacroPatch");
        }
        double tx = Math.floorMod(wx, 4) * 0.25;
        double tz = Math.floorMod(wz, 4) * 0.25;
        double w00 = (1.0 - tx) * (1.0 - tz);
        double w10 = tx * (1.0 - tz);
        double w01 = (1.0 - tx) * tz;
        double w11 = tx * tz;

        int i00 = lz * CORE_SIDE + lx;
        int i10 = i00 + 1;
        int i01 = i00 + CORE_SIDE;
        int i11 = i01 + 1;

        double totalCut = interpolatedRockCut(i00, w00, w10, w01, w11);

        double reg = w00 * hRegolith[i00] + w10 * hRegolith[i10] + w01 * hRegolith[i01] + w11 * hRegolith[i11];
        double tal = w00 * hTalus[i00] + w10 * hTalus[i10] + w01 * hTalus[i01] + w11 * hTalus[i11];
        double til = w00 * hGlacialTill[i00] + w10 * hGlacialTill[i10] + w01 * hGlacialTill[i01] + w11 * hGlacialTill[i11];
        double grv = w00 * hAlluvialGravel[i00] + w10 * hAlluvialGravel[i10] + w01 * hAlluvialGravel[i01] + w11 * hAlluvialGravel[i11];
        double slt = w00 * hAlluvialSilt[i00] + w10 * hAlluvialSilt[i10] + w01 * hAlluvialSilt[i01] + w11 * hAlluvialSilt[i11];
        double snwWater = w00 * wSnow[i00] + w10 * wSnow[i10] + w01 * wSnow[i01] + w11 * wSnow[i11];

        double bCont = exactInitialElevation1m - totalCut;
        int bedrockTop = (int) StrictMath.round(bCont);
        int regolithTop = Math.max(bedrockTop, (int) StrictMath.round(bCont + reg));
        int talusTop = Math.max(regolithTop, (int) StrictMath.round(bCont + reg + tal));
        int tillTop = Math.max(talusTop, (int) StrictMath.round(bCont + reg + tal + til));
        int gravelTop = Math.max(tillTop, (int) StrictMath.round(bCont + reg + tal + til + grv));
        int siltTop = Math.max(gravelTop, (int) StrictMath.round(bCont + reg + tal + til + grv + slt));
        int waterTop = siltTop; // Wave-1 free-draining channels; Wave-3 basin spillway head slots here cleanly.

        double snowDepthMetres = Math.max(0.0, snwWater)
                * S2AlpineSnowHistory.WATER_DENSITY / S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY;
        int eighths = (int) Math.min(4096.0, StrictMath.floor(snowDepthMetres * 8.0));
        int snowBlocks = eighths / 8;
        int snowLayers = eighths % 8;

        return new ColumnHorizons(
                bedrockTop, regolithTop, talusTop, tillTop, gravelTop, siltTop, waterTop,
                snowBlocks, snowLayers, bedrockRock, bedrockAxis);
    }

    /** The exact bedrock surface used before the voxel projection rounds its height. */
    double continuousBedrock(int x, int z, double inherited) {
        int i = nodeIndex(x >> 2, z >> 2);
        if (i % CORE_SIDE == CORE_SIDE - 1 || i / CORE_SIDE == CORE_SIDE - 1)
            throw new IllegalArgumentException("Column belongs to the adjacent MacroPatch");
        double fx = (x & 3) * .25, fz = (z & 3) * .25;
        return inherited - interpolatedRockCut(i, (1 - fx) * (1 - fz), fx * (1 - fz), (1 - fx) * fz, fx * fz);
    }

    private double interpolatedRockCut(int i, double w00, double w10, double w01, double w11) {
        return w00 * Math.max(0.0, zInitial[i] - zBedrock[i])
                + w10 * Math.max(0.0, zInitial[i + 1] - zBedrock[i + 1])
                + w01 * Math.max(0.0, zInitial[i + CORE_SIDE] - zBedrock[i + CORE_SIDE])
                + w11 * Math.max(0.0, zInitial[i + CORE_SIDE + 1] - zBedrock[i + CORE_SIDE + 1]);
    }
}
