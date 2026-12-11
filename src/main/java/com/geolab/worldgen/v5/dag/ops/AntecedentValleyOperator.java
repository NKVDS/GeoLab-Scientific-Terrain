package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2BedrockLithologyField;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.LinkedHashMap;
import java.util.Set;

/** World-aligned valley history shared by the fine substrate and the coarse glacial solver. */
public final class AntecedentValleyOperator implements GeoOperator {
    private static final int CORE=48, STEP=CirqueWallHistory.SPACING;
    // Keep the forcing footprint of one maximum glacial window and its upstream
    // valley halos resident. A smaller cache thrashes between neighbouring rows.
    private static final int VALLEY_TILES_SIDE = Math.ceilDiv(CirqueWallHistory.MAX_SIDE, CORE) + 1;
    private static final int VALLEY_TILE_CAPACITY = VALLEY_TILES_SIDE * VALLEY_TILES_SIDE;
    private final S2InheritedRelief relief;
    private final S2BedrockLithologyField lithology;
    private final S2WorldNbt.Identity identity;
    private final int forcingTileCapacity;
    private record Tile(double[] channel, double[] flank, double[] sediment) {}
    private final LinkedHashMap<Long,Tile> tiles = new LinkedHashMap<>(32,.75f,true);
    private record Forcing(double[] bed, double[] runoff) {}
    private final LinkedHashMap<Long,Forcing> forcingTiles = new LinkedHashMap<>(128,.75f,true);

    public AntecedentValleyOperator(S2InheritedRelief relief,S2BedrockLithologyField lithology,S2WorldNbt.Identity identity) {
        this.relief=relief; this.lithology=lithology; this.identity=identity;
        int forcingTilesSide = Math.ceilDiv(CirqueWallHistory.MAX_SIDE + 2 * historyHalo(identity.model()), CORE) + 1;
        forcingTileCapacity = forcingTilesSide * forcingTilesSide;
    }

    // Adjacent history windows overlap by several kilometres. Cache only their
    // immutable forcing on disjoint 48x48-node tiles.
    private Forcing forcing(int tx, int tz, Runnable check) {
        long key = (long)tx<<32 | Integer.toUnsignedLong(tz);
        var found = forcingTiles.get(key);
        if (found != null) return found;
        double[] bed = new double[CORE*CORE], runoff = new double[bed.length];
        relief.fillProcessWindow(tx * CORE * STEP, tz * CORE * STEP, STEP, CORE, bed, check);
        for (int z = 0; z < CORE; z++) {
            check.run();
            int wz = (tz*CORE+z)*STEP;
            for (int x = 0; x < CORE; x++) {
                int wx = (tx*CORE+x)*STEP, i = z*CORE+x;
                double lat = PlanetaryCoordinateSystem.effectiveLatitude(wx,wz,identity.equatorZ(),identity.planetWaveSeed());
                runoff[i] = L7ClimateFields.calculateMoisturePotential(lat,identity.moistureClass());
            }
        }
        var result = new Forcing(bed,runoff);
        if (forcingTiles.size() >= forcingTileCapacity) forcingTiles.pollFirstEntry();
        forcingTiles.put(key,result);
        return result;
    }

    private synchronized Tile tile(int tx,int tz,Runnable check) {
        long key=tileKey(tx,tz);
        var found=tiles.get(key);
        if(found!=null) return found;
        fillTiles(tx,tz,tx,tz,check);
        return tiles.get(key);
    }

    synchronized void prepareTiles(int minNodeX, int minNodeZ, int side, Runnable check) {
        int tx = Math.floorDiv(minNodeX, CORE), tz = Math.floorDiv(minNodeZ, CORE);
        int lastX = Math.floorDiv(minNodeX + side - 1, CORE), lastZ = Math.floorDiv(minNodeZ + side - 1, CORE);
        int missing = 0;
        for (int z = tz; z <= lastZ; z++) for (int x = tx; x <= lastX; x++)
            if (tiles.get(tileKey(x,z)) == null) missing++;
        if (missing == 0) return;

        // A glacial solve needs every interior valley tile. When most already
        // exist, keep the same per-tile work bounds for the remaining misses.
        int tileSide = 1 + Math.max(lastX - tx, lastZ - tz);
        int halo = historyHalo(identity.model());
        long batchSide = (long) CORE * tileSide + 1 + 2L * halo;
        long individualSide = CORE + 1 + 2L * halo;
        if (batchSide * batchSide < missing * individualSide * individualSide)
            fillTiles(tx,tz,lastX,lastZ,check);
        else for (int z = tz; z <= lastZ; z++) for (int x = tx; x <= lastX; x++)
            tile(x,z,check);
    }

    private void fillTiles(int tx, int tz, int lastX, int lastZ, Runnable check) {
        int halo=historyHalo(identity.model());
        int side=CORE*(1+Math.max(lastX-tx,lastZ-tz))+1+2*halo;
        double[] bed=new double[side*side], water=new double[bed.length];
        for(int z=0;z<side;z++) {
            check.run();
            int gz=tz*CORE+z-halo;
            for(int x=0;x<side;) {
                int gx=tx*CORE+x-halo;
                var sample=forcing(Math.floorDiv(gx,CORE),Math.floorDiv(gz,CORE),check);
                int offset=Math.floorMod(gz,CORE)*CORE+Math.floorMod(gx,CORE);
                int count=Math.min(side-x,CORE-Math.floorMod(gx,CORE));
                System.arraycopy(sample.bed,offset,bed,z*side+x,count);
                System.arraycopy(sample.runoff,offset,water,z*side+x,count);
                x+=count;
            }
        }
        var rock=evolveHistory(identity,lithology,tx*CORE-halo,tz*CORE-halo,side,bed,water,check);
        for (int tileZ = tz; tileZ <= lastZ; tileZ++) for (int tileX = tx; tileX <= lastX; tileX++) {
            long key = tileKey(tileX,tileZ);
            if (tiles.get(key) != null) continue;
            int length = (CORE+1)*(CORE+1);
            var result = new Tile(new double[length],new double[length],new double[length]);
            int start = ((tileZ-tz)*CORE+halo)*side+(tileX-tx)*CORE+halo;
            for (int z = 0; z <= CORE; z++) {
                int source = start + z*side, destination = z*(CORE+1);
                System.arraycopy(rock.channelCut(),source,result.channel,destination,CORE+1);
                System.arraycopy(rock.flankCut(),source,result.flank,destination,CORE+1);
                System.arraycopy(rock.depositedSolid(),source,result.sediment,destination,CORE+1);
            }
            if (tiles.size() >= VALLEY_TILE_CAPACITY) tiles.pollFirstEntry();
            tiles.put(key,result);
        }
    }

    private static long tileKey(int tx, int tz) { return (long) tx << 32 | Integer.toUnsignedLong(tz); }

    static int historyHalo(String model) {
        if (S2MacroPatchEngine.hasEvolvingFluvialCover(model)) return HeadwaterExnerHistory.COVER_COUPLED_HALO;
        if (S2MacroPatchEngine.hasCoupledFluvialSteps(model)) return HeadwaterExnerHistory.COUPLED_HALO;
        if (S2MacroPatchEngine.hasConservativeHeadwaters(model)) return HeadwaterExnerHistory.HALO;
        return AntecedentValleys.HALO;
    }

    static AntecedentValleys.History evolveHistory(S2WorldNbt.Identity identity, S2BedrockLithologyField lithology,
            int minNodeX, int minNodeZ, int side, double[] bed, double[] runoff, Runnable check) {
        String model = identity.model();
        int baseLevel = identity.regionalMinY();
        if (S2MacroPatchEngine.hasLithologicHeadwaters(model)) {
            var columns = new S2BedrockLithologyField.Column[bed.length];
            HeadwaterExnerHistory.Erodibility erodibility = (x,z,y) -> {
                int index = z * side + x;
                var column = columns[index];
                if (column == null) {
                    column = lithology.prepareColumn((minNodeX+x)*STEP,(minNodeZ+z)*STEP);
                    columns[index] = column;
                }
                return column.sampleAt(y).erodibilityMultiplier();
            };
            return S2MacroPatchEngine.hasConvergentHeadwaters(model)
                    ? HeadwaterExnerHistory.evolveConvergentHeadwaters(side,bed,baseLevel,runoff,check,erodibility)
                    : HeadwaterExnerHistory.evolveCoverCoupled(side,bed,baseLevel,runoff,check,erodibility);
        }
        if (S2MacroPatchEngine.hasEvolvingFluvialCover(model))
            return HeadwaterExnerHistory.evolveCoverCoupled(side,bed,baseLevel,runoff,check);
        if (S2MacroPatchEngine.hasCoupledFluvialSteps(model))
            return HeadwaterExnerHistory.evolveCoupled(side,bed,baseLevel,runoff,check);
        if (S2MacroPatchEngine.hasConservativeHeadwaters(model))
            return HeadwaterExnerHistory.evolve(side,bed,baseLevel,runoff,check);
        if (S2MacroPatchEngine.hasCoupledHeadwalls(model))
            return AntecedentValleys.evolveSlopeArea(side,bed,baseLevel,runoff,check);
        return AntecedentValleys.evolve(side,bed,baseLevel,runoff,check);
    }
    synchronized double coarseBed(int gx, int gz, Runnable check) {
        var sample = forcing(Math.floorDiv(gx, CORE), Math.floorDiv(gz, CORE), check);
        return sample.bed[Math.floorMod(gz, CORE) * CORE + Math.floorMod(gx, CORE)];
    }
    double coarseCut(int gx,int gz,Runnable check) {
        var tile=tile(Math.floorDiv(gx,CORE),Math.floorDiv(gz,CORE),check);
        int i=Math.floorMod(gz,CORE)*(CORE+1)+Math.floorMod(gx,CORE);
        return tile.channel[i]+tile.flank[i];
    }
    double coarseSediment(int gx,int gz,Runnable check) {
        var tile=tile(Math.floorDiv(gx,CORE),Math.floorDiv(gz,CORE),check);
        int i=Math.floorMod(gz,CORE)*(CORE+1)+Math.floorMod(gx,CORE);
        return tile.sediment[i];
    }
    @Override public String id() { return "v5.palaeo.antecedent_valleys"; }
    @Override public int causalHaloRings4m() { return 0; }
    @Override public Set<FieldKey> reads() { return Set.of(FieldKey.Z_BEDROCK,FieldKey.CUT_FLUVIAL,
            FieldKey.CUT_MASS_WASTING,FieldKey.H_ALLUVIAL_GRAVEL); }
    @Override public Set<FieldKey> writes() { return Set.of(FieldKey.Z_BEDROCK,FieldKey.Z_ROCK_FLOOR,FieldKey.COHESION_PA,
            FieldKey.ERODIBILITY,FieldKey.CUT_FLUVIAL,FieldKey.CUT_MASS_WASTING,FieldKey.H_ALLUVIAL_GRAVEL); }
    @Override public void apply(GeoStateWindow w,Context ctx) {
        Runnable check=ctx::checkCancelled;
        for(int z=0;z<w.side();z++) {
            check.run();
            int wz=w.worldMetreZ(z),gz=Math.floorDiv(wz,STEP);
            double fz=Math.floorMod(wz,STEP)/(double)STEP;
            Tile tile=null;
            int previous=Integer.MIN_VALUE;
            for(int x=0;x<w.side();x++) {
                int wx=w.worldMetreX(x),gx=Math.floorDiv(wx,STEP),tx=Math.floorDiv(gx,CORE);
                if(tx!=previous) { tile=tile(tx,Math.floorDiv(gz,CORE),check); previous=tx; }
                int j=Math.floorMod(gz,CORE)*(CORE+1)+Math.floorMod(gx,CORE), i=z*w.side()+x;
                double fx=Math.floorMod(wx,STEP)/(double)STEP;
                double river=interp(tile.channel,j,fx,fz),flank=interp(tile.flank,j,fx,fz);
                w.channel(FieldKey.H_ALLUVIAL_GRAVEL)[i]+=interp(tile.sediment,j,fx,fz)/CirqueWallHistory.SOLID_FRACTION;
                if (river+flank<=0) continue;
                double initial=w.channel(FieldKey.Z_BEDROCK)[i];
                double available=Math.max(0,initial-identity.regionalMinY());
                double fraction=Math.min(1,available/(river+flank));
                double bed=initial-fraction*(river+flank);
                var rock=lithology.fracturedColumn(wx,wz,bed);
                w.channel(FieldKey.Z_BEDROCK)[i]=bed;
                w.channel(FieldKey.Z_ROCK_FLOOR)[i]=bed-rock.weakZoneThicknessMetres();
                w.channel(FieldKey.COHESION_PA)[i]=rock.cohesionPa();
                w.channel(FieldKey.ERODIBILITY)[i]=rock.erodibilityMultiplier();
                w.channel(FieldKey.CUT_FLUVIAL)[i]+=river*fraction;
                w.channel(FieldKey.CUT_MASS_WASTING)[i]+=flank*fraction;
            }
        }
    }
    private static double interp(double[] data,int i,double x,double z) {
        return (1-z)*((1-x)*data[i]+x*data[i+1])+z*((1-x)*data[i+CORE+1]+x*data[i+CORE+2]);
    }
}
