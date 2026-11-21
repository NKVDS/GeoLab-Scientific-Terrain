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

    private record Tile(double[] cut, double[] solid, List<CirqueSummitSources.Candidate> candidates) {}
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
        double[] cut = new double[(CORE+1)*(CORE+1)], solid = new double[cut.length];
        for (int z = 0; z <= CORE; z++) for (int x = 0; x <= CORE; x++) {
            int i = (z+H)*side+x+H, j = z*(CORE+1)+x;
            cut[j] = r.wallCut()[i]+r.bedCut()[i];
            solid[j] = r.depositedSolid()[i];
        }
        var window = new SeededCirqueHistory.Window(tx*CORE-H,tz*CORE-H,in,r);
        var generated = new Tile(cut,solid,CirqueSummitSources.find(window,H,H,CORE,CORE));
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
        return Set.of(FieldKey.Z_BEDROCK,FieldKey.Z_ROCK_FLOOR,FieldKey.CUT_GLACIAL,FieldKey.H_GLACIAL_TILL);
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
            }
        }
    }
}
