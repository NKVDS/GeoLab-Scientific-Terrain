package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import com.geolab.worldgen.natural.GlobalNaturalHistory.Source;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeData;
import java.util.Objects;

/** Proposed inherited initial geology, not tectonic evolution or marine water.
 * Long-wavelength subsidence potential continuously mixes the unchanged
 * mountain host with candidate lowland and shallow-marine ground provinces.
 * These are correlated C2 fields, not coast-option or observation masks.
 * A below-sea sample has no reservoir/connectivity/occupancy authority. */
public final class NaturalInitialEnvironment implements MetreRegionalEnvironment.ContinuousFields {
    public static final String VERSION = "natural-inherited-provinces-c2-initial-v1";
    public static final double SEA_LEVEL_Y_METRES = -1024;
    public static final double METRES_PER_BLOCK = 1;
    public static final String LIMITATION = "Uncalibrated inherited initial geology only; no tectonic history, marine reservoir/connectivity/water occupancy, lake storage, ocean process, or native publication authority";
    private static final double MAXIMUM_ABSOLUTE_COORDINATE_METRES = 0x1.0p52;
    private static final long SUBSIDENCE_STREAM = 0x46d7d0c7ddf3aef1L;
    private static final long DETAIL_STREAM = 0x258b1070d7f42347L;
    private static final long LOWLAND_STREAM = 0x327803b276eae8bdL;
    private static final long MARINE_STREAM = 0x69d4fcf91630b585L;

    /** Frozen illustrative priors. No value here is a universal geological
     * threshold or evidence of continental/coastal model calibration. */
    public record Parameters(int provinceSpacingMetres, int detailSpacingMetres, double detailWeight,
                             int reliefSpacingMetres, double lowlandStart, double lowlandFull,
                             double marineStart, double marineFull, double minimumMarineRelativeMetres,
                             double maximumMarineRelativeMetres, double minimumLowlandRelativeMetres,
                             double maximumLowlandRelativeMetres) {
        public Parameters {
            finite(detailWeight, lowlandStart, lowlandFull, marineStart, marineFull,
                    minimumMarineRelativeMetres, maximumMarineRelativeMetres,
                    minimumLowlandRelativeMetres, maximumLowlandRelativeMetres);
            if (!spacing(provinceSpacingMetres) || !spacing(detailSpacingMetres) || !spacing(reliefSpacingMetres)
                    || detailSpacingMetres > provinceSpacingMetres || detailWeight < 0 || detailWeight > .5
                    || lowlandStart < 0 || lowlandStart >= lowlandFull || lowlandFull > marineStart
                    || marineStart >= marineFull || marineFull > 1
                    || minimumMarineRelativeMetres > maximumMarineRelativeMetres || maximumMarineRelativeMetres >= 0
                    || minimumLowlandRelativeMetres > maximumLowlandRelativeMetres
                    || SEA_LEVEL_Y_METRES + minimumMarineRelativeMetres < TallWorldSpec.NATURAL_MIN_Y
                    || SEA_LEVEL_Y_METRES + minimumLowlandRelativeMetres < TallWorldSpec.NATURAL_MIN_Y
                    || SEA_LEVEL_Y_METRES + maximumLowlandRelativeMetres > TallWorldSpec.NATURAL_MAX_Y)
                throw new IllegalArgumentException("Invalid inherited initial geological proposal");
        }
        public static Parameters proposal() {
            return new Parameters(65_536, 16_384, .15, 16_384, .30, .46, .60, .78, -400, -50, -10, 300);
        }
        public String fingerprint() { return NaturalDigests.digest(VERSION, toString(), "uncalibrated-geological-priors"); }
        private static boolean spacing(int value) { return value >= 1024 && value <= 1_048_576; }
    }

    /** Province fractions describe inherited ground only. Even a full
     * shallow-marine fraction does not assert present marine connectivity. */
    public record Sample(double subsidencePotential, double mountainFraction, double lowlandFraction,
                         double shallowMarineFraction, double inheritedRelativeAltitudeMetres,
                         double lowlandRelativeAltitudeMetres, double marineRelativeAltitudeMetres,
                         double groundYMetres) {
        public boolean belowSeaDatum() { return groundYMetres < SEA_LEVEL_Y_METRES; }
    }
    public record Gradient(double x, double z) {}
    private record Scalar(double value, double dx, double dz) {}
    private record Evaluation(Sample sample, Gradient gradient) {}
    private final long seed;
    private final Parameters parameters;
    private final NaturalTerrainField inherited;
    private final String fingerprint;

    public NaturalInitialEnvironment(long seed) { this(seed, Parameters.proposal()); }
    public NaturalInitialEnvironment(long seed, Parameters parameters) {
        this.seed = seed; this.parameters = Objects.requireNonNull(parameters);
        inherited = new NaturalTerrainField(seed, true);
        fingerprint = NaturalDigests.digest(VERSION, Long.toString(seed), parameters.fingerprint(), inherited.fingerprint(),
                Double.toHexString(SEA_LEVEL_Y_METRES), Double.toHexString(METRES_PER_BLOCK),
                "independent-namespaced-stateless-streams; tensor-quintic-C2-value-fields; convex-ground-mixture; no-water-authority");
    }
    public long seed() { return seed; }
    public Parameters parameters() { return parameters; }
    public String fingerprint() { return fingerprint; }
    public String inheritedHostFingerprint() { return inherited.fingerprint(); }
    public String limitation() { return LIMITATION; }
    public double height(double x, double z) { return sample(x, z).groundYMetres(); }
    public Sample sample(double x, double z) { return evaluate(x, z, false).sample(); }
    public Gradient gradient(double x, double z) { return evaluate(x, z, true).gradient(); }

    /** Rock structure and rain retain their original independent host streams;
     * only the shared initial ground altitude changes to the province field. */
    @Override public MetreRegionalEnvironment.Control at(double x, double z) {
        coordinate(x, z);
        var old = inherited.at(x, z);
        double altitude = height(x, z) - SEA_LEVEL_Y_METRES;
        return new MetreRegionalEnvironment.Control(altitude, old.rockResistance(), old.jointDensity(), old.jointStrike(),
                old.permeability(), old.lateralContrast(), old.ancientIce(), old.temperatureAtSeaLevelC(),
                old.lapseCPerMetre(), old.precipitationMetresPerSecond(), old.snowSupply(), old.windAxis());
    }

    private Evaluation evaluate(double x, double z, boolean requireGradient) {
        coordinate(x, z);
        var p = parameters;
        var broad = noise(x, z, p.provinceSpacingMetres(), SUBSIDENCE_STREAM);
        var detail = noise(x, z, p.detailSpacingMetres(), DETAIL_STREAM);
        var potential = mix(broad, detail, p.detailWeight());
        var lowlandOn = ramp(potential, p.lowlandStart(), p.lowlandFull());
        var marineOn = ramp(potential, p.marineStart(), p.marineFull());
        var lowland = range(noise(x, z, p.reliefSpacingMetres(), LOWLAND_STREAM),
                p.minimumLowlandRelativeMetres(), p.maximumLowlandRelativeMetres());
        var marine = range(noise(x, z, p.reliefSpacingMetres(), MARINE_STREAM),
                p.minimumMarineRelativeMetres(), p.maximumMarineRelativeMetres());
        double mountainWeight = 1 - lowlandOn.value(), lowlandWeight = lowlandOn.value() - marineOn.value();
        double marineWeight = marineOn.value(), upland = inherited.height(x, z) - SEA_LEVEL_Y_METRES;
        double relative = mountainWeight * upland + lowlandWeight * lowland.value() + marineWeight * marine.value();
        double y = SEA_LEVEL_Y_METRES + relative;
        if (!Double.isFinite(y) || y < TallWorldSpec.NATURAL_MIN_Y || y > TallWorldSpec.NATURAL_MAX_Y)
            throw new IllegalStateException("Inherited geological proposal outside the natural vertical envelope");
        var sample = new Sample(potential.value(), mountainWeight, lowlandWeight, marineWeight, upland, lowland.value(), marine.value(), y);
        if (!requireGradient) return new Evaluation(sample, null);
        var uplandGradient = inherited.gradient(x, z);
        double dx = mountainWeight * uplandGradient.x() + lowlandWeight * lowland.dx() + marineWeight * marine.dx()
                + lowlandOn.dx() * (lowland.value() - upland) + marineOn.dx() * (marine.value() - lowland.value());
        double dz = mountainWeight * uplandGradient.z() + lowlandWeight * lowland.dz() + marineWeight * marine.dz()
                + lowlandOn.dz() * (lowland.value() - upland) + marineOn.dz() * (marine.value() - lowland.value());
        return new Evaluation(sample, new Gradient(dx, dz));
    }

    /** Tensor quintic interpolation has zero first/second derivatives at every
     * lattice join. The broad field makes provinces correlated over kilometres;
     * control addresses are interpolation support, not prescribed landforms. */
    private Scalar noise(double x, double z, int spacing, long stream) {
        long ix = (long) Math.floor(x / spacing), iz = (long) Math.floor(z / spacing);
        double u = x / spacing - ix, v = z / spacing - iz;
        double a = unit(ix, iz, stream), b = unit(ix + 1, iz, stream);
        double c = unit(ix, iz + 1, stream), d = unit(ix + 1, iz + 1, stream);
        double tx = smooth(u), tz = smooth(v), dx = smoothDerivative(u) / spacing, dz = smoothDerivative(v) / spacing;
        double row0 = a + tx * (b - a), row1 = c + tx * (d - c);
        return new Scalar(row0 + tz * (row1 - row0), dx * ((1 - tz) * (b - a) + tz * (d - c)), dz * (row1 - row0));
    }
    private double unit(long x, long z, long stream) {
        long key = mix64(seed ^ stream ^ mix64(x + 0x9e3779b97f4a7c15L)
                ^ Long.rotateLeft(mix64(z + 0x632be59bd9b4e019L), 29));
        return (key >>> 11) * 0x1.0p-53;
    }
    private static long mix64(long value) {
        value = (value ^ value >>> 30) * 0xbf58476d1ce4e5b9L;
        value = (value ^ value >>> 27) * 0x94d049bb133111ebL;
        return value ^ value >>> 31;
    }
    private static Scalar mix(Scalar a, Scalar b, double weight) {
        return new Scalar((1 - weight) * a.value() + weight * b.value(),
                (1 - weight) * a.dx() + weight * b.dx(), (1 - weight) * a.dz() + weight * b.dz());
    }
    private static Scalar range(Scalar value, double minimum, double maximum) {
        double scale = maximum - minimum;
        return new Scalar(minimum + scale * value.value(), scale * value.dx(), scale * value.dz());
    }
    private static Scalar ramp(Scalar value, double minimum, double maximum) {
        if (value.value() <= minimum) return new Scalar(0, 0, 0);
        if (value.value() >= maximum) return new Scalar(1, 0, 0);
        double t = (value.value() - minimum) / (maximum - minimum), derivative = smoothDerivative(t) / (maximum - minimum);
        return new Scalar(smooth(t), derivative * value.dx(), derivative * value.dz());
    }
    private static double smooth(double value) {
        if (value > .5) return 1 - smooth(1 - value);
        return value * value * value * (value * (value * 6 - 15) + 10);
    }
    private static double smoothDerivative(double value) { double q = value * (1 - value); return 30 * q * q; }
    private static void finite(double... values) {
        for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite inherited geological input");
    }
    private static void coordinate(double x, double z) {
        finite(x, z);
        if (Math.abs(x) > MAXIMUM_ABSOLUTE_COORDINATE_METRES || Math.abs(z) > MAXIMUM_ABSOLUTE_COORDINATE_METRES)
            throw new IllegalArgumentException("Inherited geological coordinates exceed one-metre address resolution");
    }

    /** Executable initial physical-fact adapter. Bare rock, no sediment and a
     * dry initial water inventory are explicit proposal inputs, not missing
     * facts replaced by zero. This does not authorize fluvial erosion beneath
     * a claimed marine water surface; reservoir/connectivity remains absent. */
    public Source source(int spacingMetres, SparseLandscapeEvolution.Parameters physicalParameters, double runoffFraction) {
        Objects.requireNonNull(physicalParameters);
        finite(runoffFraction);
        if (spacingMetres < 2 || spacingMetres > 65_536 || runoffFraction < 0 || runoffFraction > 1)
            throw new IllegalArgumentException("Invalid inherited geological source recipe");
        return new Source() {
            private final String signature = NaturalDigests.digest(VERSION, fingerprint, Integer.toString(spacingMetres),
                    physicalParameters.toString(), Double.toHexString(runoffFraction), "explicit-bare-rock; dry-initial-water; no-marine-connectivity");
            @Override public String fingerprint() { return signature; }
            @Override public String hostFingerprint() { return fingerprint; }
            @Override public int spacingMetres() { return spacingMetres; }
            @Override public NodeData node(NodeKey key) {
                Objects.requireNonNull(key);
                double x = key.xMetres(spacingMetres), z = key.zMetres(spacingMetres);
                coordinate(x, z);
                var climate = inherited.at(x, z);
                return new NodeData(height(x, z), 0, 0,
                        climate.precipitationMetresPerSecond() * SparseLandscapeEvolution.SECONDS_PER_YEAR, runoffFraction, physicalParameters);
            }
            @Override public double initialStoredWaterCubicMetres(NodeKey key) {
                Objects.requireNonNull(key); coordinate(key.xMetres(spacingMetres), key.zMetres(spacingMetres)); return 0;
            }
        };
    }
}
