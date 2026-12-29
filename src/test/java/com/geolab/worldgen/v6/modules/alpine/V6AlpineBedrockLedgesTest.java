package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;

public final class V6AlpineBedrockLedgesTest {
    private static int checks;

    private V6AlpineBedrockLedgesTest() {}

    public static void main(String[] args) {
        verifyMaterialControlledGeometry();
        verifyOrientationAndParallelBedding();
        verifyContinuityAndSamplingBound();
        verifyNaturalPublishedLedges();
        System.out.println("V6_ALPINE_BEDROCK_LEDGES_OK checks=" + checks);
    }

    private static void verifyNaturalPublishedLedges() {
        var module = new GlaciatedAlpineModule();
        var registry = new com.geolab.worldgen.v6.spi.V6ModuleRegistry().register(module);
        var identity = com.geolab.worldgen.v6.core.V6ClimateDraftSpec.DEFAULT.resolveIdentity(73L, registry);
        var fields = new com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler(identity,
                module.designatedEnvelopeFor(identity.climateThermalCode(), identity.moistureClass(), identity.mountainSkeleton()), 0);
        var synthesizer = module.createSynthesizer(identity);
        int actualLedges = 0;
        for (int z = -768; z <= 768 && actualLedges < 24; z += 16) {
            for (int x = -768; x <= 768 && actualLedges < 24; x += 16) {
                var column = synthesizer.synthesizeColumn(fields, x, z, 0);
                var point = TectonicSkeletonExtractor.evaluatePoint(fields, x, z, TectonicSkeletonExtractor.Geometry.forWorld(identity));
                if (point.skeleton().cirqueBowlAffinity() > 0.0 || column.iceThicknessBlocks() > 0
                        || column.depositThicknessBlocks() > 0 || column.erraticClastBlocks() > 0
                        || column.hasSurfaceWater()) continue;
                int rawY = com.geolab.worldgen.v6.core.V6WorldIdentity.toWorldY(point.continuousBedrockElevationM());
                int delta = column.bedrockTopY() - rawY;
                if (Math.abs(delta) < 1) continue;
                check(Math.abs(delta) <= 3, "Published rock ledges remain within three metres");
                var rock = fields.lithologyAt(x,
                        com.geolab.worldgen.v6.core.V6WorldIdentity.toTrueElevationMetres(column.bedrockTopY()), z);
                check(column.surfaceBedrock() == rock.rockType(), "Published ledge exposes the correct stratum");
                actualLedges++;
            }
        }
        check(actualLedges >= 8, "Natural production columns must contain actual bedding-controlled ledges");
        System.out.println("[V6-LEDGES] natural_published_columns=" + actualLedges);
    }

    private static void verifyMaterialControlledGeometry() {
        var beds = new BeddedFields(0.0, Math.PI * 0.5, false);
        double max = 0.0;
        double min = 0.0;
        for (double height = 4.0; height < 92.0; height += 0.25) {
            var result = AlpineBedrockLedges.apply(beds, 0, 0, height, 1.1, 0.0);
            double delta = result.displacementM();
            max = Math.max(max, delta);
            min = Math.min(min, delta);
            check(Math.abs(delta) <= AlpineBedrockLedges.MAX_DISPLACEMENT_M,
                    "Differential erosion must remain within its three-metre envelope");
            check(result.exposedRock() == beds.lithologyColumnAt(0, 0).rockAt((int) Math.round(result.elevationM())),
                    "The adjusted face must expose its actual stratum");
            check(Math.abs(result.elevationM() - height - delta) < 1.0e-12,
                    "Rock ledges must change actual geometry");
        }
        check(max >= 1.0 && min <= -1.0, "Hard strata form ledges while weak strata form recesses");
        var uniform = new BeddedFields(0.0, 0.0, true);
        check(Math.abs(AlpineBedrockLedges.apply(uniform, 100, -512, 31.2, 1.2, 0.1).displacementM()) < 1.0e-10,
                "Uniform lithology must not acquire decorative rock stripes");
        check(AlpineBedrockLedges.apply(beds, 0, 0, 25.0, 0.1, 0.1).displacementM() == 0.0,
                "Gentle terrain cannot acquire cliff ledges");
    }

    private static void verifyOrientationAndParallelBedding() {
        double dip = 30.0;
        var eastDipping = new BeddedFields(dip, Math.PI * 0.5, false);
        var southDipping = new BeddedFields(dip, Math.PI, false);
        for (int x = -30; x <= 30; x++) {
            var east = AlpineBedrockLedges.apply(eastDipping, x, 0, 24.6, 1.1, 0.0);
            var south = AlpineBedrockLedges.apply(southDipping, 0, x, 24.6, 0.0, 1.1);
            check(Math.abs(east.elevationM() - south.elevationM()) < 1.0e-10,
                    "Rotating real bedding and slope together must rotate the same ledge geometry");
        }
        var parallel = AlpineBedrockLedges.apply(eastDipping, 0, 0, 28.0,
                -Math.tan(Math.toRadians(dip)), 0.0);
        check(parallel.displacementM() == 0.0,
                "A surface parallel to bedding has no cross-cutting stratigraphic ledges");
    }

    private static void verifyContinuityAndSamplingBound() {
        var beds = new BeddedFields(20.0, Math.PI * 0.5, false);
        double previous = Double.NaN;
        double maximumStep = 0.0;
        for (int x = -2100; x <= 2100; x++) {
            double height = 120.0 + 0.75 * x;
            beds.queries = 0;
            var result = AlpineBedrockLedges.apply(beds, x, -512, height, 0.75, 0.0);
            check(beds.queries <= 36, "Each face column uses a fixed small number of prepared strata samples");
            if (Double.isFinite(previous)) {
                maximumStep = Math.max(maximumStep, Math.abs(result.elevationM() - previous));
                check(Math.abs(result.elevationM() - previous - 0.75) <= AlpineBedrockLedges.MAX_DISPLACEMENT_M,
                        "A bedding contact must not add more than three metres to the underlying face step at "
                                + x + ", step=" + (result.elevationM() - previous));
            }
            var repeated = AlpineBedrockLedges.apply(beds, x, -512, height, 0.75, 0.0);
            check(result.equals(repeated), "Ledge sampling must be bitwise deterministic");
            previous = result.elevationM();
        }
        System.out.println("[V6-LEDGES] maximum one-metre face step=" + maximumStep);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class BeddedFields implements FoundationFieldBus {
        private final double dip;
        private final double strike;
        private final boolean uniform;
        private int queries;

        BeddedFields(double dip, double strike, boolean uniform) {
            this.dip = dip;
            this.strike = strike;
            this.uniform = uniform;
        }

        private ScientificRockType rockAt(int x, int height, int z) {
            queries++;
            if (uniform) return ScientificRockType.QUARTZITE;
            double radians = Math.toRadians(dip);
            double coordinate = Math.cos(radians) * height
                    + Math.sin(radians) * (Math.sin(strike) * x - Math.cos(strike) * z);
            return Math.floorMod((int) Math.floor(coordinate / 24.0), 2) == 0
                    ? ScientificRockType.QUARTZITE : ScientificRockType.MUDSTONE;
        }

        @Override public long worldSeed() { return 73L; }
        @Override public CrustSample crustAt(int x, int z) { throw new UnsupportedOperationException(); }
        @Override public TectonicStressSample stressAt(int x, int z) { throw new UnsupportedOperationException(); }
        @Override public MagmaIntrusionSample magmaAt(int x, int z) { throw new UnsupportedOperationException(); }
        @Override public GeothermalSample geothermalAt(int x, int z) { throw new UnsupportedOperationException(); }
        @Override public Lithology3DSample lithologyAt(int x, int height, int z) {
            return new Lithology3DSample(rockAt(x, height, z), 150.0, 35.0, -15.0, dip, strike, false);
        }
        @Override public LithologyColumn lithologyColumnAt(int x, int z) { return height -> rockAt(x, height, z); }
        @Override public PlanetaryClimateSample climateAt(int x, int z) { throw new UnsupportedOperationException(); }
        @Override public double localElaElevationM(int x, int z) { throw new UnsupportedOperationException(); }
    }
}
