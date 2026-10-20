package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.natural.GlobalPrimalNaturalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import java.util.function.LongConsumer;

/** Geological constitutive input for the global primal history. The same
 * declared history drives initial geometry and every subsequently removed rock
 * segment. Loose receiver packing is distinct from the source rock's pores.
 * Control-volume prisms are the explicit discretization; this is not an exact
 * integral over each original triangle's continuously varying 3D geology. */
public final class CausalPrimalGeologicalSource implements GlobalPrimalNaturalHistory.Source {
    public static final String CONSTITUTIVE = "global-primal-continuous-geological-prism-withdrawal-v1";
    private final CausalWorldManifest manifest;
    private final CausalDryProgram geology;
    private final String fingerprint;

    private CausalPrimalGeologicalSource(CausalWorldManifest manifest, CausalDryProgram geology) {
        this.manifest = manifest; this.geology = geology;
        fingerprint = GeologicalHistory.digest(CONSTITUTIVE, manifest.fingerprint(), geology.fingerprint(),
                "initial-sediment=0", "initial-stored-water=0");
    }
    public static CausalPrimalGeologicalSource compile(CausalWorldManifest manifest) {
        Objects.requireNonNull(manifest); PlanningCancellation.checkpoint();
        return new CausalPrimalGeologicalSource(manifest, CausalDryCompiler.compile(manifest.inputs().geology()));
    }
    @Override public String fingerprint() { return fingerprint; }
    @Override public String hostFingerprint() { return geology.fingerprint(); }
    @Override public String rockConstitutiveIdentity() { return CONSTITUTIVE; }
    @Override public int spacingMetres() { return manifest.clock().spacingMetres(); }
    @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
        return node(key, ignored -> { });
    }
    @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key, LongConsumer work) {
        Objects.requireNonNull(key); Objects.requireNonNull(work); PlanningCancellation.checkpoint();
        double x = key.xMetres(spacingMetres()), z = key.zMetres(spacingMetres());
        work.accept(1L + geology.declaration().history().frame().changes().size());
        double bed = geology.surfaceY(x, z);
        var forcing = manifest.inputs().forcing();
        return new NaturalSparseParentPlan.NodeData(bed, 0, forcing.sedimentPorosity(),
                forcing.rainfallMetresPerYear(), forcing.runoffFraction(), forcing.parameters());
    }

    @Override public GlobalPrimalNaturalHistory.RockWithdrawal rockWithdrawal(
            NaturalSparseParentPlan.NodeKey key, double oldBed, double newBed, double area, LongConsumer work) {
        Objects.requireNonNull(key); Objects.requireNonNull(work); PlanningCancellation.checkpoint();
        if (!Double.isFinite(oldBed) || !Double.isFinite(newBed) || newBed >= oldBed
                || !Double.isFinite(area) || area <= 0 || newBed < manifest.inputs().minimumSourcedY())
            throw new IllegalArgumentException("Primal incision exceeds its declared rock source");
        double x = key.xMetres(spacingMetres()), z = key.zMetres(spacingMetres());
        work.accept(1L + geology.declaration().history().frame().changes().size());
        if (oldBed > geology.surfaceY(x, z))
            throw new IllegalArgumentException("Rock withdrawal is above its original geological bed");
        var profile = GeologicalContinuousProfile.compile(geology.declaration().history(), x, z,
                newBed, oldBed, manifest.inputs().maximumSegments(), work);
        var packets = new ArrayList<GlobalPrimalNaturalHistory.SourcePacket>(profile.intervals().size());
        for (var interval : profile.intervals()) {
            PlanningCancellation.checkpoint(); work.accept(1);
            GeologicalMaterial rock = interval.rock();
            double bulk = (interval.highY() - interval.lowY()) * area;
            double solid = bulk * (1 - rock.properties().porosity());
            double mass = solid * rock.properties().grainDensityKgM3();
            String material = GeologicalHistory.digest(CONSTITUTIVE, rock.toString());
            // The receipt separately binds the exact node/stage/cut, so repeat
            // observations share one physical debit; material IDs are not quotas.
            String source = GeologicalHistory.digest(CONSTITUTIVE, geology.declaration().history().fingerprint(),
                    key.id(), material);
            packets.add(new GlobalPrimalNaturalHistory.SourcePacket(source, material, bulk, solid, OptionalDouble.of(mass)));
        }
        work.accept(1L + packets.size()); PlanningCancellation.checkpoint();
        return new GlobalPrimalNaturalHistory.RockWithdrawal(packets);
    }

    /** Stable material lookup for provenance consumers. No clast, grain size
     * or sediment fabric is inferred from this geological source identity. */
    public GeologicalMaterial material(String identity, double x, double y, double z) {
        Objects.requireNonNull(identity); PlanningCancellation.checkpoint();
        var material = geology.material(x, y, z).orElseThrow(() ->
                new IllegalArgumentException("Source lookup is outside original geological rock"));
        if (!identity.equals(GeologicalHistory.digest(CONSTITUTIVE, material.toString())))
            throw new IllegalArgumentException("Material lookup differs from withdrawal source");
        return material;
    }
}
