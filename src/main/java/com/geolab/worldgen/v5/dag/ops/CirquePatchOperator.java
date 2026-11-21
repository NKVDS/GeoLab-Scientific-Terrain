package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** Interpolates the same world-aligned process history on both sides of a chunk boundary. */
public final class CirquePatchOperator implements GeoOperator {
    private static final int CORE = 48, M = CirqueWallHistory.SPACING,
            H = CirqueWallHistory.CATCHMENT_HALO + CirqueSummitSources.RADIUS;
    public static final int TILE_METRES = CORE*M;
    private final S2InheritedRelief relief;
    private final S2WorldNbt.Identity identity;
    private final S2BedrockLithologyField rock;
    private final LinkedHashMap<Long,Tile> tiles = new LinkedHashMap<>(16,.75f,true);

    private record Tile(
            double[] cut,
            double[] solid,
            double[] floor,
            double[] threshold,
            double[] wallAsymmetry,
            double[] openingDrop,
            double[] eccentricity,
            double[] depositMouth,
            List<CirqueSummitSources.Candidate> candidates) {}
    public List<CirqueSummitSources.Candidate> candidatesAt(int wx, int wz, Runnable checkpoint) {
        return tile(Math.floorDiv(wx,CORE*M),Math.floorDiv(wz,CORE*M),checkpoint).candidates();
    }
    public CirquePatchOperator(S2InheritedRelief relief, S2WorldNbt.Identity identity, S2BedrockLithologyField rock) {
        this.relief = relief; this.identity = identity; this.rock = rock;
    }
    private synchronized Tile tile(int tx, int tz, Runnable checkpoint) {
        long key = ((long)tx<<32) | Integer.toUnsignedLong(tz);
        var found = tiles.get(key);
        if (found != null) return found;
        int side = CORE+1+2*H;
        var in = SeededCirqueHistory.sample(relief,identity,rock,tx*CORE-H,tz*CORE-H,side,checkpoint);
        in = SeededCirqueHistory.occupationStock(in,identity);
        var r = CirqueWallHistory.evolveOccupation(in,checkpoint);
        int tileArea = (CORE+1)*(CORE+1);
        double[] cut = new double[tileArea], solid = new double[tileArea];
        double[] floor = new double[tileArea], threshold = new double[tileArea],
                wallAsymmetry = new double[tileArea], openingDrop = new double[tileArea],
                eccentricity = new double[tileArea], depositMouth = new double[tileArea];
        for (int z = 0; z <= CORE; z++) for (int x = 0; x <= CORE; x++) {
            int i = (z+H)*side+x+H, j = z*(CORE+1)+x;
            cut[j] = r.wallCut()[i]+r.bedCut()[i];
            solid[j] = r.depositedSolid()[i];
            double finalFloor = in.bed()[i] - cut[j];
            boolean occupied = r.peakIce()[i] > 0.0 || r.transportedIce()[i] > 0.0
                    || cut[j] > 0.0 || solid[j] > 0.0;
            if (occupied) {
                floor[j] = finalFloor;
                double lowestOutlet = Double.POSITIVE_INFINITY;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int nx = x + dx, nz = z + dz;
                    if (nx < 0 || nz < 0 || nx >= CORE + 1 || nz >= CORE + 1) continue;
                    int ni = (z + H + dz) * side + x + H + dx;
                    lowestOutlet = Math.min(lowestOutlet, in.bed()[ni] - r.wallCut()[ni] - r.bedCut()[ni]);
                }
                threshold[j] = Double.isFinite(lowestOutlet) ? lowestOutlet : finalFloor;
                openingDrop[j] = Math.max(0.0, threshold[j] - floor[j]);

                double maxDirection = 0.0, minDirection = Double.POSITIVE_INFINITY, totalDirection = 0.0;
                int directionBase = i * 8;
                for (int d = 0; d < 8; d++) {
                    double directionCut = Math.max(0.0, r.wallByToeDirection()[directionBase + d]);
                    if (directionCut > 0.0) minDirection = Math.min(minDirection, directionCut);
                    maxDirection = Math.max(maxDirection, directionCut);
                    totalDirection += directionCut;
                }
                wallAsymmetry[j] = maxDirection > 0.0
                        ? Math.clamp((maxDirection - (Double.isFinite(minDirection) ? minDirection : 0.0)) / maxDirection, 0.0, 1.0)
                        : 0.0;
                eccentricity[j] = totalDirection > 0.0
                        ? Math.clamp(Math.hypot(r.retreatX()[i], r.retreatZ()[i]) / totalDirection, 0.0, 1.0)
                        : 0.0;
                depositMouth[j] = Math.max(0.0, solid[j] / CirqueWallHistory.SOLID_FRACTION);
            }
        }
        var window = new SeededCirqueHistory.Window(tx*CORE-H,tz*CORE-H,in,r);
        var generated = new Tile(cut, solid, floor, threshold, wallAsymmetry, openingDrop,
                eccentricity, depositMouth, CirqueSummitSources.find(window,H,H,CORE,CORE));
        if (tiles.size() >= 48) tiles.pollFirstEntry();
        tiles.put(key,generated);
        return generated;
    }

    private static double interpolated(double[] v, int j, double fx, double fz) {
        return (1-fz)*((1-fx)*v[j]+fx*v[j+1]) + fz*((1-fx)*v[j+CORE+1]+fx*v[j+CORE+2]);
    }

    @Override public String id() { return "v5.palaeo.cirque_headwalls"; }
    @Override public int causalHaloRings4m() { return 0; } // Separate world-aligned 24m-grid halo.
    @Override public Set<FieldKey> reads() { return Set.of(FieldKey.Z_INITIAL, FieldKey.Z_ROCK_FLOOR); }
    @Override public Set<FieldKey> writes() {
        return Set.of(
                FieldKey.Z_BEDROCK, FieldKey.Z_ROCK_FLOOR, FieldKey.CUT_GLACIAL, FieldKey.H_GLACIAL_TILL,
                FieldKey.CIRQUE_FLOOR_ELEVATION, FieldKey.CIRQUE_THRESHOLD_ELEVATION,
                FieldKey.CIRQUE_WALL_ASYMMETRY, FieldKey.CIRQUE_OPENING_DROP,
                FieldKey.CIRQUE_ECCENTRICITY, FieldKey.CIRQUE_DEPOSIT_MOUTH);
    }
    @Override public void apply(GeoStateWindow w, Context ctx) {
        double[] bed = w.channel(FieldKey.Z_BEDROCK), floor = w.channel(FieldKey.Z_ROCK_FLOOR),
                cut = w.channel(FieldKey.CUT_GLACIAL), till = w.channel(FieldKey.H_GLACIAL_TILL);
        var check = (Runnable)ctx::checkCancelled;
        for (int z = 0; z < w.side(); z++) {
            ctx.checkCancelled();
            int wz = w.worldMetreZ(z), gz = Math.floorDiv(wz,M), tz = Math.floorDiv(gz,CORE);
            double fz = Math.floorMod(wz,M)/(double)M;
            int row = Math.floorMod(gz,CORE)*(CORE+1), previous = Integer.MIN_VALUE;
            Tile t = null;
            for (int x = 0; x < w.side(); x++) {
                int wx = w.worldMetreX(x), gx = Math.floorDiv(wx,M), tx = Math.floorDiv(gx,CORE);
                if (tx != previous) { t = tile(tx,tz,check); previous = tx; }
                double fx = Math.floorMod(wx,M)/(double)M;
                int j = row+Math.floorMod(gx,CORE), i = z*w.side()+x;
                double loss = interpolated(t.cut,j,fx,fz);
                bed[i] -= loss;
                // Coarse epoch precedes the local weak-skin history. Only still-existing
                // local rock may be detached in subsequent v18 processes.
                floor[i] = Math.min(floor[i],bed[i]);
                cut[i] += loss;
                till[i] += interpolated(t.solid,j,fx,fz)/CirqueWallHistory.SOLID_FRACTION;
                w.channel(FieldKey.CIRQUE_FLOOR_ELEVATION)[i] = interpolated(t.floor,j,fx,fz);
                w.channel(FieldKey.CIRQUE_THRESHOLD_ELEVATION)[i] = interpolated(t.threshold,j,fx,fz);
                w.channel(FieldKey.CIRQUE_WALL_ASYMMETRY)[i] = interpolated(t.wallAsymmetry,j,fx,fz);
                w.channel(FieldKey.CIRQUE_OPENING_DROP)[i] = interpolated(t.openingDrop,j,fx,fz);
                w.channel(FieldKey.CIRQUE_ECCENTRICITY)[i] = interpolated(t.eccentricity,j,fx,fz);
                w.channel(FieldKey.CIRQUE_DEPOSIT_MOUTH)[i] = interpolated(t.depositMouth,j,fx,fz);
            }
        }
    }
}
