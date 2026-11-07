package com.geolab.worldgen.v5;

import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One frozen-routing, closed-headwater incision interval after dry slope relaxation.
 * A detachment/transport limited stream-power approximation, not a hydraulic solver,
 * a full watershed history or an origin model for primary alpine/glacial valleys. */
public final class S2BedrockRunoffHistory {
    public static final String VERSION = "s2-finite-headwater-incision-v12";
    public static final double START_YEAR = 1100, END_YEAR = 2100;
    // Reference discharge is 1 m3/year; coefficient is metres/year at Qref and unit slope.
    // Explicit uncalibrated hypothesis, not fitted observations or a time-converged solution.
    public static final double INCISION_METRES_PER_YEAR = .001, SHIELDING_METRES = .5;
    public record Frozen(S2RockfallHistory.Column terrain, double rockFloorY, double erodibilityMultiplier) {
        public Frozen(S2RockfallHistory.Column terrain,double rockFloorY) {
            this(terrain,rockFloorY,1.0);
        }
        public Frozen {
            Objects.requireNonNull(terrain);
            if (!Double.isFinite(rockFloorY)) throw new IllegalArgumentException("Invalid rock floor");
            if (!Double.isFinite(erodibilityMultiplier) || erodibilityMultiplier<0)
                throw new IllegalArgumentException("Invalid erodibility multiplier");
        }
    }
    @FunctionalInterface public interface Source { Frozen sample(int gridX, int gridZ); }
    private record Key(int x,int z) {}
    private record Surface(double[] cut,double[] cover) {
        Surface(S2DistributedRunoff.Patch p) {
            this(p.nodes().stream().mapToDouble(S2DistributedRunoff.Node::cutMetres).toArray(),
                    p.nodes().stream().mapToDouble(S2DistributedRunoff.Node::finalCoverMetres).toArray());
        }
        Surface(S2RunoffHistory.Patch p) {
            this(p.nodes().stream().mapToDouble(n->n.detachedRock()/16).toArray(),
                    p.nodes().stream().mapToDouble(S2RunoffHistory.Node::finalCoverMetres).toArray());
        }
    }
    private final boolean distributed;
    private final boolean postRunoffTalus;
    private final boolean materialErodibility;
    private final S2TalusRedistribution source;
    private final S2InheritedRelief inherited;
    private final S2InheritedRockMass materials;
    private final S2BoundedPatchCache<Key,Surface> patches = new S2BoundedPatchCache<>(256);
    public S2BedrockRunoffHistory(S2TalusRedistribution source,S2InheritedRelief inherited,
                                  S2InheritedRockMass materials) {
        this(source,inherited,materials,false,false);
    }
    public S2BedrockRunoffHistory(S2TalusRedistribution source,S2InheritedRelief inherited,
                                  S2InheritedRockMass materials,boolean distributed) {
        this(source,inherited,materials,distributed,false);
    }
    public S2BedrockRunoffHistory(S2TalusRedistribution source,S2InheritedRelief inherited,
                                  S2InheritedRockMass materials,boolean distributed,boolean postRunoffTalus) {
        this(source,inherited,materials,distributed,postRunoffTalus,false);
    }
    public S2BedrockRunoffHistory(S2TalusRedistribution source,S2InheritedRelief inherited,
                                  S2InheritedRockMass materials,boolean distributed,boolean postRunoffTalus,
                                  boolean materialErodibility) {
        if(postRunoffTalus&&!distributed)
            throw new IllegalArgumentException("Post-runoff talus requires distributed runoff");
        this.distributed=distributed;
        this.postRunoffTalus=postRunoffTalus;
        this.materialErodibility=materialErodibility;
        this.source=Objects.requireNonNull(source);this.inherited=Objects.requireNonNull(inherited);
        this.materials=Objects.requireNonNull(materials);
    }
    public S2RockfallHistory.Column sample(int x,int z) {
        return sample(x,z,()->Thread.currentThread().isInterrupted());
    }
    public S2RockfallHistory.Column sample(int x,int z,BooleanSupplier cancelled) {
        poll(cancelled);return column(x,z,source.sample(x,z,cancelled),cancelled);
    }
    S2RockfallHistory.Column sampleSupport(int x,int z,BooleanSupplier cancelled) {
        poll(cancelled);return column(x,z,source.sampleSupport(x,z,cancelled),cancelled);
    }
    private S2RockfallHistory.Column column(int x,int z,S2RockfallHistory.Column base,BooleanSupplier cancelled) {
        int gx=Math.floorDiv(x,4),gz=Math.floorDiv(z,4);
        var key=new Key(Math.floorDiv(gx,16),Math.floorDiv(gz,16));
        var patch=patches.get(key,cancelled,()-> {
            Source input=(ix,iz)-> {
                int wx=Math.multiplyExact(ix,4),wz=Math.multiplyExact(iz,4);
                var material=materials.sampleSupport(wx,wz);
                var terrain=source.sampleSupport(wx,wz,cancelled);
                double floor=inherited.supportElevation(wx,wz)-material.verticalThicknessMetres();
                return materialErodibility ? new Frozen(terrain,floor,
                        S2MaterialAwareRunoffHistory.erodibilityMultiplier(material.cohesionPa()))
                        : new Frozen(terrain,floor);
            };
            if(postRunoffTalus) {
                var reworked=S2RunoffTalusRedistribution.evolve(input,key.x()*16,key.z()*16,17,17,cancelled);
                return new Surface(reworked.nodes().stream().mapToDouble(n->n.runoff().cutMetres()).toArray(),
                        reworked.nodes().stream().mapToDouble(S2RunoffTalusRedistribution.Node::finalCoverMetres).toArray());
            }
            return distributed ? new Surface(S2DistributedRunoff.evolve(input,key.x()*16,key.z()*16,17,17,cancelled))
                    : new Surface(evolve(input,key.x()*16,key.z()*16,17,17,cancelled));
        });
        int lx=Math.floorMod(gx,16),lz=Math.floorMod(gz,16);
        double tx=Math.floorMod(x,4)/4.,tz=Math.floorMod(z,4)/4.,cut=0,cover=0;
        for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++) {
            double weight=(dx==0?1-tx:tx)*(dz==0?1-tz:tz);
            int i=(lz+dz)*17+lx+dx;
            cut+=weight*patch.cut()[i];cover+=weight*patch.cover()[i];
        }
        poll(cancelled);return new S2RockfallHistory.Column(base.bedrockY()-cut,cover);
    }
    public static S2RunoffHistory.Patch evolve(Source source,int gx,int gz,int width,int depth,
                                              BooleanSupplier cancelled) {
        Objects.requireNonNull(source);poll(cancelled);
        // Materialized once by the routing engine; a second source call below only reads
        // floor metadata. Source must be a deterministic frozen field, as in other histories.
        return S2RunoffHistory.evolve((x,z)->source.sample(x,z).terrain(),gx,gz,width,depth,
                S2RunoffHistory.RUNOFF_METRES_PER_YEAR,START_YEAR,END_YEAR,
                (x,z,c,q,s)-> {
                    var frozen=source.sample(x,z);
                    return detachmentDepth(c,frozen.rockFloorY(),q,s,frozen.erodibilityMultiplier());
                },cancelled);
    }
    static double detachmentDepth(S2RockfallHistory.Column c,double floor,double runoff,double slope) {
        return detachmentDepth(c,floor,runoff,slope,1.0);
    }
    static double detachmentDepth(S2RockfallHistory.Column c,double floor,double runoff,double slope,
                                  double erodibilityMultiplier) {
        if (!Double.isFinite(floor) || !Double.isFinite(runoff) || runoff<0
                || !Double.isFinite(slope) || slope<0) throw new IllegalArgumentException("Invalid incision input");
        if (!Double.isFinite(erodibilityMultiplier) || erodibilityMultiplier<0)
            throw new IllegalArgumentException("Invalid erodibility multiplier");
        double remaining=Math.max(0,c.bedrockY()-floor);
        double capacity=INCISION_METRES_PER_YEAR*StrictMath.sqrt(runoff)*slope*(END_YEAR-START_YEAR)
                *StrictMath.exp(-c.coverMetres()/SHIELDING_METRES)*erodibilityMultiplier;
        return Math.min(remaining,capacity);
    }
    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new CancellationException("Headwater incision cancelled");
    }
}
