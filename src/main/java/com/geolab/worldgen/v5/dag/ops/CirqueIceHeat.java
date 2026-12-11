package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** A local, fractional-depth ice column with implicit conduction and geothermal basal flux. */
final class CirqueIceHeat {
    static final int LAYERS = 8;
    private static final double RHO = 917, CP = 2009, LATENT = 334_000, K = 2.1;
    private static final double GEOTHERMAL = .065;
    private static final double PRESSURE_MELT_PER_METRE = 7.9e-8 * RHO * 9.8;
    private static final double DIFFUSIVITY_PER_YEAR = K / (RHO * CP) * 365 * 86_400.0;
    private static final double[] SHEAR_HEAT_WEIGHTS = shearHeatWeights();
    private static final double REFERENCE_SOFTNESS = 3.5e-25;
    private static final double REFERENCE_KELVIN = 263.15, GAS_CONSTANT = 8.314;
    private static final double SOFTNESS_SAMPLE_PER_DEGREE = 4;
    private static final double[] SOFTNESS_TABLE = softnessTable();

    private final double[] bands, basal, phaseStart;
    private final boolean strainHeating;
    private final boolean temperatureDependentFlow;
    private final double[] prefix = new double[LAYERS + 1];
    private final double[] diagonal = new double[LAYERS], rhs = new double[LAYERS];

    CirqueIceHeat(int columns) {
        this(columns, false);
    }

    CirqueIceHeat(int columns, boolean strainHeating) {
        this(columns, strainHeating, false);
    }

    CirqueIceHeat(int columns, boolean strainHeating, boolean temperatureDependentFlow) {
        this.strainHeating = strainHeating;
        this.temperatureDependentFlow = temperatureDependentFlow;
        bands = new double[Math.multiplyExact(columns, LAYERS)];
        basal = new double[columns];
        phaseStart = new double[columns];
        Arrays.fill(basal, Double.NaN);
    }

    static double pressureMelting(double thickness) { return -PRESSURE_MELT_PER_METRE * thickness; }

    static double refrozenWater(double snowRemaining, double meltWater, double coldSurfaceC) {
        return Math.min(meltWater, snowRemaining * CP / LATENT * Math.max(0, -coldSurfaceC));
    }

    static double newFirnTemperature(double snowRemaining, double refrozen, double coldSurfaceC) {
        double mass = snowRemaining + refrozen;
        return mass == 0 ? coldSurfaceC
                : Math.min(0, (snowRemaining * coldSurfaceC + refrozen * LATENT / CP) / mass);
    }

    void initialize(int node, double temperature) {
        Arrays.fill(bands, node * LAYERS, (node + 1) * LAYERS, temperature);
        basal[node] = temperature;
    }

    double basalMargin(int node, double thickness) {
        return basal[node] - pressureMelting(thickness);
    }

    double meanIceTemperature(int node) {
        double sum = 0;
        for (int k = 0; k < LAYERS; k++) sum += bands[node * LAYERS + k];
        return sum / LAYERS;
    }

    double deformationSoftness(int node, double thickness, double archivedSoftness) {
        if (!temperatureDependentFlow) return archivedSoftness;
        double softness = 0;
        for (int k = 0; k < LAYERS; k++) {
            double depth = thickness * (1 - (k + .5) / LAYERS);
            double relative = bands[node * LAYERS + k] - pressureMelting(depth);
            // The shallow-shear flux integral weights the rate factor by depth^4:
            // stress cubed times the ice above the deforming layer.
            softness += SHEAR_HEAT_WEIGHTS[k] * softnessAt(relative);
        }
        return softness / LAYERS;
    }

    static double softnessAt(double relativeC) {
        double sample = -Math.min(0, relativeC) * SOFTNESS_SAMPLE_PER_DEGREE;
        if (sample >= SOFTNESS_TABLE.length - 1) return arrhenius(relativeC);
        int index = (int) sample;
        return SOFTNESS_TABLE[index] + (sample - index) * (SOFTNESS_TABLE[index + 1] - SOFTNESS_TABLE[index]);
    }

    private static double arrhenius(double relativeC) {
        // Cuffey-Paterson n=3 parameterization: https://doi.org/10.1017/jog.2025.10100
        double kelvin = 273.15 + Math.min(0, relativeC);
        if (kelvin <= 0) return 0;
        double energy = relativeC < -10 ? 60_000 : 115_000;
        return REFERENCE_SOFTNESS * Math.exp(energy / GAS_CONSTANT * (1 / REFERENCE_KELVIN - 1 / kelvin));
    }

    private static double[] softnessTable() {
        // Quarter-degree lookup makes the column integral practical on every ice edge.
        double[] table = new double[321];
        for (int i = 0; i < table.length; i++) table[i] = arrhenius(-i / SOFTNESS_SAMPLE_PER_DEGREE);
        return table;
    }

    void beginPhase() { System.arraycopy(basal, 0, phaseStart, 0, basal.length); }

    boolean stable(int node) { return Math.abs(basal[node] - phaseStart[node]) <= .1; }

    void dissipateDeformation(int node, double thickness, double head, double moved, double slidingIce) {
        if (!strainHeating || moved <= slidingIce) return;
        // Potential-energy loss per unit area of the equal-area edge exchange
        // is rho*g*moved*(head-moved). Only the deformation share heats the ice.
        double meanRise = 9.8 * ((moved - slidingIce) / thickness) * (head - moved) / CP;
        for (int k = 0; k < LAYERS; k++) {
            int i = node * LAYERS + k;
            double depth = thickness * (1 - (k + .5) / LAYERS);
            bands[i] = Math.min(pressureMelting(depth), bands[i] + meanRise * SHEAR_HEAT_WEIGHTS[k]);
        }
        // The basal boundary is not an extra heat-storage layer. Use the same
        // profile at full depth; latent storage above the melt point is unresolved.
        basal[node] = Math.min(pressureMelting(thickness), basal[node] + meanRise * 5);
    }

    private static double[] shearHeatWeights() {
        // With Glen n=3 and stress proportional to depth, dissipated power is
        // proportional to depth^4. Integrate each band rather than sample its centre.
        double[] weights = new double[LAYERS];
        for (int k = 0; k < LAYERS; k++)
            weights[k] = LAYERS * (Math.pow(1.0 - (double) k / LAYERS, 5)
                    - Math.pow(1.0 - (double) (k + 1) / LAYERS, 5));
        return weights;
    }

    void mixIncoming(int donor, int receiver, double receiverIce, double moved) {
        int from = donor * LAYERS, to = receiver * LAYERS;
        // Transport paired fractional-depth bands. This preserves the transferred
        // sensible heat at each band, but does not resolve shear within a band.
        if (receiverIce == 0) {
            System.arraycopy(bands, from, bands, to, LAYERS);
            basal[receiver] = basal[donor];
            return;
        }
        double fraction = moved / (receiverIce + moved);
        for (int k = 0; k < LAYERS; k++)
            bands[to + k] += fraction * (bands[from + k] - bands[to + k]);
        basal[receiver] += fraction * (basal[donor] - basal[receiver]);
    }

    double advance(int node, double oldIce, double ice, double surfaceC, double freshIceC, double years) {
        if (ice == 0) {
            basal[node] = Double.NaN;
            return Double.NaN;
        }
        double spacing = ice / LAYERS, melt = pressureMelting(ice);
        double halfGradient = .5 * spacing * GEOTHERMAL / K;
        // An arbitrarily thin mass trace behaves as a column at equilibrium and
        // must not put an infinite diffusion coefficient into the linear solve.
        if (spacing < .001) {
            initialize(node, Math.min(melt, surfaceC + 2 * halfGradient * LAYERS));
            return basalMargin(node, ice);
        }
        if (oldIce == 0) initialize(node, freshIceC);
        int start = node * LAYERS;
        if (oldIce != 0 && oldIce != ice) remap(start, oldIce, ice, freshIceC);
        double coefficient = DIFFUSIVITY_PER_YEAR * years / (spacing * spacing);
        solve(start, coefficient, surfaceC, 2 * halfGradient, false);
        double estimated = rhs[0] + halfGradient;
        if (estimated >= melt) solve(start, coefficient, surfaceC, melt, true);
        basal[node] = Math.min(estimated, melt);
        for (int k = 0; k < LAYERS; k++)
            bands[start + k] = Math.min(rhs[k], pressureMelting(ice - (k + .5) * spacing));
        return basalMargin(node, ice);
    }

    private void remap(int start, double oldIce, double ice, double freshIceC) {
        double oldSpacing = oldIce / LAYERS, spacing = ice / LAYERS;
        for (int k = 0; k < LAYERS; k++) prefix[k + 1] = prefix[k] + bands[start + k] * oldSpacing;
        double below = 0;
        for (int k = 0; k < LAYERS; k++) {
            double elevation = (k + 1) * spacing;
            double heat;
            if (elevation >= oldIce) heat = prefix[LAYERS] + (elevation - oldIce) * freshIceC;
            else {
                int oldBand = (int) (elevation / oldSpacing);
                if (oldBand >= LAYERS) heat = prefix[LAYERS];
                else heat = prefix[oldBand] + (elevation - oldBand * oldSpacing) * bands[start + oldBand];
            }
            rhs[k] = (heat - below) / spacing;
            below = heat;
        }
        System.arraycopy(rhs, 0, bands, start, LAYERS);
    }

    private void solve(int start, double r, double surfaceC, double basalValue, boolean melting) {
        // Cell centres, prescribed upper temperature, and either prescribed
        // geothermal flux or a pressure-melting lower boundary.
        diagonal[0] = 1 + (melting ? 3 : 1) * r;
        rhs[0] = bands[start] + (melting ? 2 : 1) * r * basalValue;
        for (int k = 1; k < LAYERS; k++) {
            double scale = r / diagonal[k - 1];
            boolean top = k == LAYERS - 1;
            diagonal[k] = 1 + (top ? 3 : 2) * r - scale * r;
            rhs[k] = bands[start + k] + scale * rhs[k - 1] + (top ? 2 * r * surfaceC : 0);
        }
        rhs[LAYERS - 1] /= diagonal[LAYERS - 1];
        for (int k = LAYERS - 2; k >= 0; k--)
            rhs[k] = (rhs[k] + r * rhs[k + 1]) / diagonal[k];
    }
}
