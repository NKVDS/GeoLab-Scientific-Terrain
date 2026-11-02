package com.geolab.worldgen.natural;

/** Shared finite-volume downhill sediment request; donor inventory must fund this request. */
public final class SedimentDiffusionFlux {
    private SedimentDiffusionFlux() {}
    public static double requestedSolid(double diffusivity, double faceWidth, double drop,
                                        double distance, double years, double porosity) {
        return diffusivity * faceWidth * drop / distance * years * (1 - porosity);
    }
}
