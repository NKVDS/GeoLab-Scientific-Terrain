package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Interpolates the same world-aligned process history on both sides of a chunk boundary. */
public final class CirquePatchOperator implements GeoOperator {
    private static final int CORE = 48, M = CirqueWallHistory.SPACING;
    private static final int FACE_REACH = WallFaceProjection.REACH;
    private static final int FACE_DONOR_MARGIN = CirquePeakAnchors.NEIGHBOUR_RINGS + 1;
    private static final int FACE_WINDOW_MARGIN = FACE_DONOR_MARGIN + 1;
    private static final int FACE_DONOR_SIDE = CORE + 1 + 2 * FACE_DONOR_MARGIN;
    private static final int FACE_SIDE = (CORE + 2 * FACE_WINDOW_MARGIN) * FACE_REACH + 1;
    private final int historyHalo;
    private final CirqueSummitSources.SourceMode sourceMode;
    private final boolean finePeakObservation;
    private final WallFaceProjection.Mode faceMode;
    private final boolean screenWallContact;
    private final boolean layerLocalTalus;
    public static final int TILE_METRES = CORE*M;
    private final S2InheritedRelief relief;
    private final S2WorldNbt.Identity identity;
    private final S2BedrockLithologyField rock;
    private final AntecedentValleyOperator valleys;
    private final LinkedHashMap<Long,Tile> tiles = new LinkedHashMap<>(16,.75f,true);
    private final LinkedHashMap<FaceTile,FaceStencil> faceAdjustments = new LinkedHashMap<>(16,.75f,true);
    private final LinkedHashMap<Long,List<CirquePeakAnchors.Anchor>> peakAnchors = new LinkedHashMap<>(16,.75f,true);
    private final LinkedHashMap<Long,Optional<CirqueSummitSources.Candidate>> observedPeaks = new LinkedHashMap<>(16,.75f,true);

    private record Tile(
            double[] cut,
            double[] towardToeX, double[] towardToeZ,
            double[] solid,
            double[] talusSolid,
            double[] remainingAlluvial,
            double[] floor,
            double[] threshold,
            double[] wallAsymmetry,
            double[] openingDrop,
            double[] eccentricity,
            double[] depositMouth,
            List<CirqueSummitSources.Candidate> candidates,
            CirqueObservationGrid observation) {}
    private record FaceTile(int x, int z, WallFaceProjection.Mode mode) {}
    private record FaceStencil(double[] delta, double[] towardX, double[] towardZ) {}
    public List<CirqueSummitSources.Candidate> candidatesAt(int wx, int wz, Runnable checkpoint) {
        return candidatesAt(wx,wz,Integer.MIN_VALUE,Integer.MIN_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE,checkpoint);
    }

    int candidateOwnershipMargin() { return finePeakObservation ? M / 2 : 0; }

    List<CirqueSummitSources.Candidate> candidatesAt(int wx, int wz, int minX, int minZ, int maxX, int maxZ,
                                                    Runnable checkpoint) {
        checkpoint.run();
        int tx = Math.floorDiv(wx,TILE_METRES), tz = Math.floorDiv(wz,TILE_METRES);
        if (!finePeakObservation) return tile(tx,tz,checkpoint).candidates();
        long key = tileKey(tx,tz);
        List<CirquePeakAnchors.Anchor> anchors;
        synchronized (peakAnchors) { anchors = peakAnchors.get(key); }
        CirqueObservationGrid local = null;
        if (anchors == null) {
            var process = tile(tx,tz,checkpoint);
            local = process.observation();
            int margin = CirqueSummitSources.supportRadius(sourceMode);
            CirquePeakAnchors.Surface correction = faceMode == null ? null : faceCorrection(tx, tz, process, checkpoint, faceMode);
            anchors = CirqueSummitSources.findFineAnchors(local.window(), margin, margin, CORE, CORE,
                    relief, correction, checkpoint);
            checkpoint.run();
            synchronized (peakAnchors) {
                peakAnchors.putIfAbsent(key,anchors);
                if (peakAnchors.size() > 48) peakAnchors.pollFirstEntry();
            }
        }
        var found = new java.util.ArrayList<CirqueSummitSources.Candidate>();
        for (var anchor : anchors) {
            if (anchor.worldX() < minX || anchor.worldX() > maxX || anchor.worldZ() < minZ || anchor.worldZ() > maxZ)
                continue;
            checkpoint.run();
            long anchorKey = tileKey(anchor.nodeX(),anchor.nodeZ());
            Optional<CirqueSummitSources.Candidate> candidate;
            synchronized (observedPeaks) { candidate = observedPeaks.get(anchorKey); }
            if (candidate == null) {
                if (local == null) local = tile(tx,tz,checkpoint).observation();
                var grid = local;
                candidate = CirqueSummitSources.observeCandidate(grid.window(), anchor,
                        () -> observationAround(grid, anchor, checkpoint),S2MacroPatchEngine.hasSharedFaceExposure(identity.model()));
                checkpoint.run();
                synchronized (observedPeaks) {
                    observedPeaks.putIfAbsent(anchorKey,candidate);
                    if (observedPeaks.size() > 512) observedPeaks.pollFirstEntry();
                }
            }
            candidate.ifPresent(found::add);
        }
        return List.copyOf(found);
    }

    private SeededCirqueHistory.Window observationAround(CirqueObservationGrid local, CirquePeakAnchors.Anchor anchor,
                                                          Runnable checkpoint) {
        return local.complete(anchor.nodeX(), anchor.nodeZ(), CirqueSummitSources.WIDE_BASIN_RADIUS,
                (x,z) -> tile(Math.floorDiv(x,CORE),Math.floorDiv(z,CORE),checkpoint).observation(), checkpoint).window();
    }

    SeededCirqueHistory.Window observeAroundPeak(CirquePeakAnchors.Anchor anchor, Runnable checkpoint) {
        if (!finePeakObservation) throw new IllegalArgumentException("requires fine peak observations");
        var local = tile(Math.floorDiv(anchor.nodeX(),CORE),Math.floorDiv(anchor.nodeZ(),CORE),checkpoint).observation();
        return observationAround(local,anchor,checkpoint);
    }
    public CirquePatchOperator(S2InheritedRelief relief, S2WorldNbt.Identity identity, S2BedrockLithologyField rock) {
        this(relief,identity,rock,null);
    }
    public CirquePatchOperator(S2InheritedRelief relief, S2WorldNbt.Identity identity, S2BedrockLithologyField rock,
                               AntecedentValleyOperator valleys) {
        this(relief,identity,rock,valleys,false,false);
    }

    private CirquePatchOperator(S2InheritedRelief relief, S2WorldNbt.Identity identity, S2BedrockLithologyField rock,
                               AntecedentValleyOperator valleys, boolean screenWallContact, boolean layerLocalTalus) {
        this.relief = relief; this.identity = identity; this.rock = rock;
        this.valleys=valleys;
        this.screenWallContact = screenWallContact;
        this.layerLocalTalus = layerLocalTalus;
        sourceMode = CirqueSummitSources.modeFor(identity.model());
        finePeakObservation = S2MacroPatchEngine.hasFineInheritedRidges(identity.model());
        faceMode = S2MacroPatchEngine.hasFaceAlignedWalls(identity.model())
                ? WallFaceProjection.Mode.GRADED : null;
        if (faceMode != null && valleys == null) throw new IllegalArgumentException("Face projection needs preglacial valleys");
        historyHalo = SeededCirqueHistory.historyHalo(identity.model()) + CirqueSummitSources.supportRadius(sourceMode);
    }

    CirquePatchOperator contactTrial() {
        return wallTrial(true,false);
    }

    CirquePatchOperator wallTrial(boolean screenContact, boolean layeredTalus) {
        if (!S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(identity.model()))
            throw new IllegalStateException("Wall trial requires v76");
        return new CirquePatchOperator(relief,identity,rock,valleys,screenContact,layeredTalus);
    }

    private static long tileKey(int tx, int tz) { return ((long)tx << 32) | Integer.toUnsignedLong(tz); }

    private synchronized Tile tile(int tx, int tz, Runnable checkpoint) {
        long key = tileKey(tx,tz);
        var found = tiles.get(key);
        if (found != null) return found;
        int H = historyHalo, side = CORE+1+2*H;
        int minNodeX = tx*CORE-H, minNodeZ = tz*CORE-H;
        var in = SeededCirqueHistory.sample(relief,identity,rock,minNodeX,minNodeZ,side,checkpoint,valleys);
        in = SeededCirqueHistory.occupationStock(in,identity);
        boolean trial = screenWallContact || layerLocalTalus;
        var visibility = screenWallContact
                ? new CirqueWallContact(in,minNodeX,minNodeZ,relief,valleys,identity.regionalMinY(),checkpoint) : null;
        var r = trial
                ? SeededCirqueHistory.evolveWallTrial(in,identity,rock,minNodeX,minNodeZ,checkpoint,
                        visibility,null,layerLocalTalus)
                : SeededCirqueHistory.evolve(in,identity,rock,minNodeX,minNodeZ,checkpoint);
        if (trial) CirqueWallContact.checkSolidBudget(in,r);
        boolean useHaloNeighbours = S2MacroPatchEngine.hasBasalThermalGate(identity.model());
        int tileArea = (CORE+1)*(CORE+1);
        double[] cut = new double[tileArea], solid = new double[tileArea];
        boolean directed = S2MacroPatchEngine.hasDirectedWallProjection(identity.model());
        double[] towardX = directed ? new double[tileArea] : null, towardZ = directed ? new double[tileArea] : null;
        double[] talusSolid = r.retreatTalusSolid() == null ? null : new double[tileArea];
        double[] remainingAlluvial = valleys != null && in.initialAlluvialSolid() != null ? new double[tileArea] : null;
        double[] floor = new double[tileArea], threshold = new double[tileArea],
                wallAsymmetry = new double[tileArea], openingDrop = new double[tileArea],
                eccentricity = new double[tileArea], depositMouth = new double[tileArea];
        for (int z = 0; z <= CORE; z++) for (int x = 0; x <= CORE; x++) {
            int i = (z+H)*side+x+H, j = z*(CORE+1)+x;
            cut[j] = r.wallCut()[i]+r.bedCut()[i];
            if (directed) {
                for (int dz=-1;dz<=1;dz++) for (int dx=-1;dx<=1;dx++) {
                    int norm=Math.abs(dx)+Math.abs(dz);
                    if (norm==0) continue;
                    double share=r.wallFromToe(i+dz*side+dx,-dx,-dz)/norm;
                    towardX[j]+=dx*share;
                    towardZ[j]+=dz*share;
                }
            }
            solid[j] = r.depositedSolid()[i];
            if (talusSolid != null) talusSolid[j] = r.retreatTalusSolid()[i];
            if (remainingAlluvial != null)
                remainingAlluvial[j] = r.remainingAlluvialSolid()[i];
            double finalFloor = in.bed()[i] - cut[j];
            boolean occupied = r.peakIce()[i] > 0.0 || r.transportedIce()[i] > 0.0
                    || cut[j] > 0.0 || solid[j] > 0.0;
            if (occupied) {
                floor[j] = finalFloor;
                double lowestOutlet = Double.POSITIVE_INFINITY;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int nx = x + dx, nz = z + dz;
                    if (!useHaloNeighbours && (nx < 0 || nz < 0 || nx > CORE || nz > CORE)) continue;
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
        int margin = CirqueSummitSources.supportRadius(sourceMode);
        var observation = finePeakObservation ? CirqueObservationGrid.crop(window,tx*CORE-margin,tz*CORE-margin,
                CORE+1+2*margin) : null;
        var candidates = finePeakObservation ? List.<CirqueSummitSources.Candidate>of()
                : CirqueSummitSources.find(window,H,H,CORE,CORE,sourceMode);
        var generated = new Tile(cut, towardX, towardZ, solid, talusSolid, remainingAlluvial, floor, threshold, wallAsymmetry, openingDrop,
                eccentricity, depositMouth, candidates, observation);
        if (tiles.size() >= (finePeakObservation ? 16 : 48)) tiles.pollFirstEntry();
        tiles.put(key,generated);
        return generated;
    }

    private static double interpolated(double[] v, int j, double fx, double fz) {
        return (1-fz)*((1-fx)*v[j]+fx*v[j+1]) + fz*((1-fx)*v[j+CORE+1]+fx*v[j+CORE+2]);
    }

    // An odd correction to each donor's symmetric hat integrates to zero on
    // the world-aligned fine grid. L1-normalised directions bound it by wall loss.
    static double directedCorrection(double[] vx,double[] vz,int j,int stride,double fx,double fz) {
        double sum=0;
        for(int dz=0;dz<=1;dz++) for(int dx=0;dx<=1;dx++) {
            int k=j+dx+stride*dz;
            sum+=(dx==0?1-fx:fx)*(dz==0?1-fz:fz)*(vx[k]*(fx-dx)+vz[k]*(fz-dz));
        }
        return sum;
    }

    private static double wallCorrection(FaceStencil stencil, int x4, int z4) {
        int gx = Math.floorDiv(x4, FACE_REACH) + FACE_DONOR_MARGIN;
        int gz = Math.floorDiv(z4, FACE_REACH) + FACE_DONOR_MARGIN;
        int i = gz * FACE_DONOR_SIDE + gx;
        return directedCorrection(stencil.towardX(), stencil.towardZ(), i, FACE_DONOR_SIDE,
                Math.floorMod(x4, FACE_REACH) / (double) FACE_REACH, Math.floorMod(z4, FACE_REACH) / (double) FACE_REACH)
                + stencil.delta()[faceIndex(x4, z4)];
    }

    private CirquePeakAnchors.Surface faceCorrection(int tx, int tz, Tile process, Runnable check, WallFaceProjection.Mode mode) {
        return new CirquePeakAnchors.Surface() {
            private FaceStencil stencil;

            @Override public double rock(int x, int z) {
                if (stencil == null) stencil = faceAdjustment(tx, tz, process, check, mode);
                return wallCorrection(stencil, x - tx * CORE * FACE_REACH, z - tz * CORE * FACE_REACH);
            }
        };
    }

    CirquePeakAnchors.Surface faceCorrectionAtTile(int tx, int tz, Runnable check, WallFaceProjection.Mode mode) {
        return faceCorrection(tx, tz, tile(tx, tz, check), check, mode);
    }

    private static int faceIndex(int x4, int z4) {
        int u = FACE_WINDOW_MARGIN * FACE_REACH + x4;
        int v = FACE_WINDOW_MARGIN * FACE_REACH + z4;
        return v * FACE_SIDE + u;
    }

    private synchronized FaceStencil faceAdjustment(int tx, int tz, Tile tile, Runnable check, WallFaceProjection.Mode mode) {
        var key = new FaceTile(tx, tz, mode);
        var cached = faceAdjustments.get(key);
        if (cached != null) return cached;
        int reach = FACE_REACH, side = FACE_SIDE;
        int coarseSide = FACE_DONOR_SIDE + 2;
        int minX = tx * CORE - FACE_WINDOW_MARGIN, minZ = tz * CORE - FACE_WINDOW_MARGIN;
        double[] fineBed = new double[side * side], adjustment = new double[side * side];
        double[] oldCut = new double[coarseSide * coarseSide];
        relief.fillWindow4m(minX * reach, minZ * reach, side, fineBed);
        for (int z = 0; z < coarseSide; z++) for (int x = 0; x < coarseSide; x++)
            oldCut[z * coarseSide + x] = valleys.coarseCut(minX + x, minZ + z, check);
        for (int z = 0; z < side; z++) {
            check.run();
            int gz = Math.min(z / reach, coarseSide - 2);
            double fz = (z - gz * reach) / (double) reach;
            for (int x = 0; x < side; x++) {
                int gx = Math.min(x / reach, coarseSide - 2), i = gz * coarseSide + gx;
                double fx = (x - gx * reach) / (double) reach;
                double top = fineBed[z * side + x];
                double cut = (1-fz)*((1-fx)*oldCut[i]+fx*oldCut[i+1])
                        + fz*((1-fx)*oldCut[i+coarseSide]+fx*oldCut[i+coarseSide+1]);
                fineBed[z * side + x] = top - Math.min(cut, Math.max(0, top - identity.regionalMinY()));
            }
        }
        var history = tile.observation().window();
        var result = history.result();
        int n = history.input().side();
        int first = (minZ + 1 - history.minNodeZ()) * n + minX + 1 - history.minNodeX();
        double[] towardX = new double[FACE_DONOR_SIDE * FACE_DONOR_SIDE];
        double[] towardZ = new double[towardX.length];
        var exposure = WallFaceProjection.scratch();
        for (int z = 0; z < FACE_DONOR_SIDE; z++) {
            check.run();
            for (int x = 0; x < FACE_DONOR_SIDE; x++) {
                int donor = first + z * n + x;
                if (result.wallCut()[donor] == 0) continue;
                int centre = (z + 1) * reach * side + (x + 1) * reach;
                int j = z * FACE_DONOR_SIDE + x;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    int norm = Math.abs(dx) + Math.abs(dz);
                    if (norm == 0) continue;
                    double loss = result.wallFromToe(donor + dz * n + dx, -dx, -dz);
                    if (loss > 0) {
                        towardX[j] += dx * (loss / norm);
                        towardZ[j] += dz * (loss / norm);
                        WallFaceProjection.adjust(centre, side, dx, dz, loss, i -> fineBed[i], exposure, adjustment, mode);
                    }
                }
            }
        }
        var built = new FaceStencil(adjustment, towardX, towardZ);
        faceAdjustments.put(key, built);
        if (faceAdjustments.size() > 16) faceAdjustments.pollFirstEntry();
        return built;
    }

    @Override public String id() { return "v5.palaeo.cirque_headwalls"; }
    @Override public int causalHaloRings4m() { return 0; } // Separate world-aligned 24m-grid halo.
    @Override public Set<FieldKey> reads() {
        return Set.of(FieldKey.Z_BEDROCK, FieldKey.Z_ROCK_FLOOR, FieldKey.H_ALLUVIAL_GRAVEL,
                FieldKey.CUT_GLACIAL, FieldKey.H_GLACIAL_TILL, FieldKey.H_TALUS);
    }
    @Override public Set<FieldKey> writes() {
        return Set.of(
                FieldKey.Z_BEDROCK, FieldKey.Z_ROCK_FLOOR, FieldKey.COHESION_PA, FieldKey.ERODIBILITY,
                FieldKey.CUT_GLACIAL, FieldKey.H_GLACIAL_TILL, FieldKey.H_TALUS, FieldKey.H_ALLUVIAL_GRAVEL,
                FieldKey.CIRQUE_FLOOR_ELEVATION, FieldKey.CIRQUE_THRESHOLD_ELEVATION,
                FieldKey.CIRQUE_WALL_ASYMMETRY, FieldKey.CIRQUE_OPENING_DROP,
                FieldKey.CIRQUE_ECCENTRICITY, FieldKey.CIRQUE_DEPOSIT_MOUTH);
    }
    @Override public void apply(GeoStateWindow w, Context ctx) {
        apply(w, ctx, faceMode);
    }

    void applyFaceAlignedTrial(GeoStateWindow w, Context ctx, WallFaceProjection.Mode mode) {
        if (!S2MacroPatchEngine.hasSharedFaceExposure(identity.model()) || valleys == null)
            throw new IllegalStateException("Face alignment trial requires shared erosion and its preglacial bed");
        apply(w, ctx, java.util.Objects.requireNonNull(mode));
    }

    private void apply(GeoStateWindow w, Context ctx, WallFaceProjection.Mode mode) {
        double[] bed = w.channel(FieldKey.Z_BEDROCK), floor = w.channel(FieldKey.Z_ROCK_FLOOR),
                cut = w.channel(FieldKey.CUT_GLACIAL), till = w.channel(FieldKey.H_GLACIAL_TILL);
        double[] talus = S2MacroPatchEngine.hasRetreatTalus(identity.model()) ? w.channel(FieldKey.H_TALUS) : null;
        var check = (Runnable)ctx::checkCancelled;
        for (int z = 0; z < w.side(); z++) {
            ctx.checkCancelled();
            int wz = w.worldMetreZ(z), gz = Math.floorDiv(wz,M), tz = Math.floorDiv(gz,CORE);
            double fz = Math.floorMod(wz,M)/(double)M;
            int row = Math.floorMod(gz,CORE)*(CORE+1), previous = Integer.MIN_VALUE;
            Tile t = null;
            double[] adjustment = null;
            for (int x = 0; x < w.side(); x++) {
                int wx = w.worldMetreX(x), gx = Math.floorDiv(wx,M), tx = Math.floorDiv(gx,CORE);
                if (tx != previous) {
                    t = tile(tx,tz,check);
                    adjustment = mode == null ? null : faceAdjustment(tx, tz, t, check, mode).delta();
                    previous = tx;
                }
                double fx = Math.floorMod(wx,M)/(double)M;
                int j = row+Math.floorMod(gx,CORE), i = z*w.side()+x;
                double loss = interpolated(t.cut,j,fx,fz);
                if(t.towardToeX!=null) loss=Math.max(0,loss+directedCorrection(t.towardToeX,t.towardToeZ,j,CORE+1,fx,fz));
                if (adjustment != null) {
                    double projected = loss + adjustment[faceIndex(Math.floorMod(wx, TILE_METRES) / WallFaceProjection.FINE,
                            Math.floorMod(wz, TILE_METRES) / WallFaceProjection.FINE)];
                    if (projected < -1e-10) throw new IllegalStateException("Negative face projection at " + wx + "," + wz);
                    loss = Math.max(0, projected);
                }
                bed[i] -= loss;
                if (loss > 0 && S2MacroPatchEngine.hasConservativeHeadwaters(identity.model())) {
                    // The later surface history starts on newly exposed rock. Read its
                    // finite weak layer and strength at the actual postglacial elevation.
                    var exposed = rock.fracturedColumn(wx,wz,bed[i]);
                    floor[i] = bed[i]-exposed.weakZoneThicknessMetres();
                    w.channel(FieldKey.COHESION_PA)[i] = exposed.cohesionPa();
                    w.channel(FieldKey.ERODIBILITY)[i] = exposed.erodibilityMultiplier();
                } else floor[i] = Math.min(floor[i],bed[i]);
                cut[i] += loss;
                double solid = interpolated(t.solid,j,fx,fz);
                if (talus != null) {
                    double localTalus = interpolated(t.talusSolid,j,fx,fz);
                    talus[i] += localTalus / CirqueWallHistory.SOLID_FRACTION;
                    solid -= localTalus;
                }
                till[i] += solid/CirqueWallHistory.SOLID_FRACTION;
                // This stock supersedes the identical coarse stock projected by the valley stage.
                if (t.remainingAlluvial != null)
                    w.channel(FieldKey.H_ALLUVIAL_GRAVEL)[i] =
                            interpolated(t.remainingAlluvial,j,fx,fz)/CirqueWallHistory.SOLID_FRACTION;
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
