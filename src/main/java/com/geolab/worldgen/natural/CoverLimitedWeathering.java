package com.geolab.worldgen.natural;

/** Analytic solid-conserving integration of P=P0 exp(-H/H*). No transport or solute loss. */
public final class CoverLimitedWeathering {
    private CoverLimitedWeathering() {}
    public static double bedrockLoss(double rate, double decayDepth, double cover, double porosity, double years) {
        if (!Double.isFinite(rate) || rate < 0 || !Double.isFinite(decayDepth) || decayDepth <= 0
                || !Double.isFinite(cover) || cover < 0 || !Double.isFinite(porosity) || porosity < 0 || porosity >= 1
                || !Double.isFinite(years) || years < 0) throw new IllegalArgumentException("Invalid weathering state");
        if (rate == 0 || years == 0) return 0;
        double solidDecay = (1 - porosity) * decayDepth;
        if (solidDecay == 0) throw new IllegalArgumentException("Unrepresentable solid decay depth");
        double x = Math.log(rate) + Math.log(years) - Math.log(solidDecay) - cover / decayDepth;
        return solidDecay * (Math.max(x, 0) + Math.log1p(Math.exp(-Math.abs(x))));
    }
}
