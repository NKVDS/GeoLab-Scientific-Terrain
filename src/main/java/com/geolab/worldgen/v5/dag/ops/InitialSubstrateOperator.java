package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2BedrockLithologyField;
import java.util.Objects;
import java.util.Set;

/**
 * Seeds the 4m-grid state window with un-eroded inherited Poisson relief and
 * 3D petrophysical bedrock lithology attributes (weak-zone floor, cohesion, erodibility).
 */
public final class InitialSubstrateOperator implements GeoOperator {

    private static final Set<FieldKey> READS = Set.of();
    private static final Set<FieldKey> WRITES = Set.of(
            FieldKey.Z_INITIAL,
            FieldKey.Z_BEDROCK,
            FieldKey.Z_ROCK_FLOOR,
            FieldKey.COHESION_PA,
            FieldKey.ERODIBILITY
    );

    private final S2InheritedRelief relief;
    private final S2BedrockLithologyField lithology;
    private final boolean fractured;

    public InitialSubstrateOperator(S2InheritedRelief relief, S2BedrockLithologyField lithology) {
        this(relief, lithology, false);
    }

    public InitialSubstrateOperator(S2InheritedRelief relief, S2BedrockLithologyField lithology, boolean fractured) {
        this.relief = Objects.requireNonNull(relief, "relief");
        this.lithology = Objects.requireNonNull(lithology, "lithology");
        this.fractured = fractured;
    }

    @Override
    public String id() {
        return "v5.substrate.initial_poisson_lithology";
    }

    @Override
    public int causalHaloRings4m() {
        return 0;
    }

    @Override
    public Set<FieldKey> reads() {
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
        double[] zInitial = window.channel(FieldKey.Z_INITIAL);
        double[] zBedrock = window.channel(FieldKey.Z_BEDROCK);
        double[] zRockFloor = window.channel(FieldKey.Z_ROCK_FLOOR);
        double[] cohesion = window.channel(FieldKey.COHESION_PA);
        double[] erodibility = window.channel(FieldKey.ERODIBILITY);

        relief.fillWindow4m(window.windowMinGridX(), window.windowMinGridZ(), side, zInitial);

        for (int lz = 0; lz < side; lz++) {
            context.checkCancelled();
            int gz = window.worldGridZ(lz);
            int row = lz * side;
            for (int lx = 0; lx < side; lx++) {
                int i = row + lx;
                double y0 = zInitial[i];
                zBedrock[i] = y0;
                var sample = fractured ? lithology.fracturedColumn(window.worldMetreX(lx), window.worldMetreZ(lz), y0)
                        : lithology.sample4m(window.worldGridX(lx), gz, y0);
                zRockFloor[i] = y0 - sample.weakZoneThicknessMetres();
                cohesion[i] = sample.cohesionPa();
                erodibility[i] = sample.erodibilityMultiplier();
            }
        }

        window.consumeHaloRings(causalHaloRings4m());
    }
}
