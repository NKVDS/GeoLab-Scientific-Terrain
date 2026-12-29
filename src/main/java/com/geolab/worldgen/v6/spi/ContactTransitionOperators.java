package com.geolab.worldgen.v6.spi;

import com.geolab.worldgen.v6.core.V6DeterministicHash;

/**
 * Universal physical contact-zone blending operators shared across situations and modules:
 * angle-of-repose talus wedges (31..37 deg), moraine buttress contacts, cryo-hydro phase tapers,
 * and C2 quintic Hermite elevation blending.
 */
public final class ContactTransitionOperators {
    private ContactTransitionOperators() {}

    /**
     * Computes dry cohesionless talus apron elevation descending from {@code cliffToeReleaseM}
     * at the rock's physical angle of repose {@code reposeAngleDeg} (typically 31..37 deg).
     */
    public static double talusReposeElevationM(double valleyFloorM, double cliffToeReleaseM,
                                               double distanceFromWallM, double reposeAngleDeg) {
        if (distanceFromWallM < 0.0 || cliffToeReleaseM <= valleyFloorM) return valleyFloorM;
        double clampedDeg = V6DeterministicHash.clamp(reposeAngleDeg, 29.0, 38.5);
        double tanPhi = Math.tan(Math.toRadians(clampedDeg));
        double talusSurface = cliffToeReleaseM - distanceFromWallM * tanPhi;
        if (talusSurface <= valleyFloorM) return valleyFloorM;
        // Smooth basal toe flare over the final 3.5 m above valley floor
        double excess = talusSurface - valleyFloorM;
        if (excess < 3.5) {
            double t = V6DeterministicHash.quinticSmoothstep(excess / 3.5);
            return valleyFloorM + excess * t;
        }
        return talusSurface;
    }

    /**
     * C2 quintic blend between two parametric elevation surfaces over normalized transition progress u in [0, 1].
     */
    public static double blendElevationsC2(double elevA, double elevB, double u) {
        double s = V6DeterministicHash.quinticSmoothstep(u);
        return elevA + (elevB - elevA) * s;
    }

    /**
     * Smoothly tapers glacier ice thickness to zero across the terminal ablation front -> proglacial outwash zone.
     * Uses Sneddon/Nye snout parabola h(s) ~ sqrt(max(0, L - s)) smoothed by C2 ramp.
     */
    public static double ablationSnoutIceThicknessM(double upstreamIceThicknessM, double normalizedTerminusProgress) {
        if (upstreamIceThicknessM <= 0.0 || normalizedTerminusProgress >= 1.0) return 0.0;
        if (normalizedTerminusProgress <= 0.0) return upstreamIceThicknessM;
        double remaining = 1.0 - normalizedTerminusProgress;
        double parabolicProfile = Math.sqrt(remaining) * V6DeterministicHash.smoothRamp(0.0, 0.18, remaining);
        return upstreamIceThicknessM * parabolicProfile;
    }
}
