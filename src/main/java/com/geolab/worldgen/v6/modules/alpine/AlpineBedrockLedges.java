package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;

/** Differential erosion of real, dipping lithological contacts on exposed rock faces. */
public final class AlpineBedrockLedges {
    public static final double MAX_DISPLACEMENT_M = 3.0;
    private static final int HORIZON_RADIUS_M = 16;

    private AlpineBedrockLedges() {}

    public record Adjustment(double elevationM, ScientificRockType exposedRock, double displacementM) {}

    public static Adjustment apply(FoundationFieldBus bus, int x, int z, double elevationM,
                                   double slopeX, double slopeZ) {
        if (!Double.isFinite(elevationM) || !Double.isFinite(slopeX) || !Double.isFinite(slopeZ)) {
            throw new IllegalArgumentException("Non-finite rock-face geometry");
        }
        var surface = bus.lithologyAt(x, (int) Math.round(elevationM), z);
        double slope = Math.hypot(slopeX, slopeZ);
        double cliff = V6DeterministicHash.smoothRamp(0.40, 1.05, slope);
        if (cliff == 0.0) return new Adjustment(elevationM, surface.rockType(), 0.0);

        double dip = Math.toRadians(surface.beddingDipDeg());
        double horizontalNormalX = Math.sin(surface.beddingStrikeRad()) * Math.sin(dip);
        double horizontalNormalZ = -Math.cos(surface.beddingStrikeRad()) * Math.sin(dip);
        double verticalNormal = Math.cos(dip);
        double stratigraphicGradient = Math.hypot(horizontalNormalX + slopeX * verticalNormal,
                horizontalNormalZ + slopeZ * verticalNormal) / Math.sqrt(1.0 + slope * slope);
        double exposure = V6DeterministicHash.smoothRamp(0.05, 0.35, stratigraphicGradient);
        if (exposure == 0.0) return new Adjustment(elevationM, surface.rockType(), 0.0);

        var column = bus.lithologyColumnAt(x, z);
        int minimum = (int) Math.floor(elevationM) - HORIZON_RADIUS_M;
        int maximum = (int) Math.ceil(elevationM) + HORIZON_RADIUS_M;
        double narrowSum = 0.0;
        double narrowWeight = 0.0;
        double broadSum = 0.0;
        double broadWeight = 0.0;
        for (int y = minimum; y <= maximum; y++) {
            double distance = Math.abs(y - elevationM);
            double narrow = 1.0 - V6DeterministicHash.smoothRamp(0.0, 3.0, distance);
            double broad = 1.0 - V6DeterministicHash.smoothRamp(0.0, HORIZON_RADIUS_M, distance);
            double strength = V6GeophysicalFieldSampler.ucsFor(column.rockAt(y));
            narrowSum += narrow * strength;
            narrowWeight += narrow;
            broadSum += broad * strength;
            broadWeight += broad;
        }
        // Hard beds remain proud of adjacent weak beds. Both filters sample the same actual strata.
        double contrastMpa = narrowSum / narrowWeight - broadSum / broadWeight;
        double displacement = MAX_DISPLACEMENT_M * cliff * exposure
                * V6DeterministicHash.clamp(contrastMpa / 60.0, -1.0, 1.0);
        double adjusted = elevationM + displacement;
        return new Adjustment(adjusted, column.rockAt((int) Math.round(adjusted)), displacement);
    }
}
