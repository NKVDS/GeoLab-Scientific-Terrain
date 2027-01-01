package com.geolab.worldgen.v6.prebatch;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;

/**
 * Single-pass covariance-constrained Pre-Batch geophysical field sampler implementing {@link FoundationFieldBus}.
 *
 * <p>Samples in strict geological causal order:</p>
 * <ol>
 *   <li>Crustal thickness &amp; Airy isostatic base elevation ({@code D_crust -> H_iso})</li>
 *   <li>Tectonic compressive stress, thrust fronts, shear zones &amp; conjugate rock joints ({@code F_fault})</li>
 *   <li>Magma batholiths/plutons &amp; fault-intersection hydrothermal stocks ({@code M_magma})</li>
 *   <li>Geothermal heat flux strictly coupled to magma stocks &amp; deep shear conduits ({@code Q_geo})</li>
 *   <li>3D dipping bedrock strata + igneous cores + automatic contact metamorphic aureoles ({@code L_litho})</li>
 * </ol>
 */
public final class V6GeophysicalFieldSampler implements FoundationFieldBus {
    private final V6WorldIdentity identity;
    private final CausalDomainEnvelope envelope;
    private final V6PlanetaryClimateSampler climateSampler;
    private final long seed;
    private final double reliefRelaxation;
    private final RegionalLandscape landscape;
    private final Object samplerKey = new Object();
    private final java.util.concurrent.atomic.AtomicReferenceArray<CrustCell> crustCells;
    private record CrustCell(int x,int z,CrustSample data) {}
    private static final ThreadLocal<ColumnMemo> LAST = ThreadLocal.withInitial(ColumnMemo::new);

    // One column per worker. The opaque key distinguishes attempts without retaining a world or tile.
    private static final class ColumnMemo {
        Object key;
        int x, z;
        CrustSample crust;
        TectonicStressSample stress;
        MagmaIntrusionSample magma;
        PlanetaryClimateSample climate;
        StrataColumn strata;
    }

    private ColumnMemo at(int x, int z) {
        ColumnMemo m = LAST.get();
        if (m.key != samplerKey || m.x != x || m.z != z) {
            m.key = samplerKey;
            m.x = x;
            m.z = z;
            m.crust = null;
            m.stress = null;
            m.magma = null;
            m.climate = null;
            m.strata = null;
        }
        return m;
    }

    public V6GeophysicalFieldSampler(V6WorldIdentity identity,
                                     CausalDomainEnvelope envelope,
                                     int preBatchAttempt) {
        this.identity = identity;
        this.envelope = envelope;
        this.climateSampler = new V6PlanetaryClimateSampler(identity);
        this.seed = identity.worldSeed();
        crustCells=identity.usesRangeNetwork() ? new java.util.concurrent.atomic.AtomicReferenceArray<>(512) : null;
        // Bounded PreChecker adjustment factor: tightens extreme tails on attempt 1..2 if needed
        this.reliefRelaxation = Math.max(0.76, 1.0 - preBatchAttempt * 0.10);
        this.landscape = identity.usesRegionalLandforms() ? new RegionalLandscape(this, climateSampler.sampleAt(0, 0)) : null;
    }

    public RegionalLandscape landscape() { return landscape; }
    public V6WorldIdentity identity() { return identity; }
    public CausalDomainEnvelope envelope() { return envelope; }

    @Override
    public long worldSeed() {
        return seed;
    }

    private double rawCrustThicknessKm(double wx, double wz) {
        // Macro orogenic belt wave (~3600m) + structural massif domes (~1400m)
        double belt = V6DeterministicHash.ridgedFbm2D(seed ^ 0x1010_C205L, wx / 3400.0, wz / 3400.0, 3);
        double dome = 0.5 + 0.5 * V6DeterministicHash.fbm2D(seed ^ 0x2020_D03EL, wx / 1550.0, wz / 1550.0, 3, 2.05, 0.5);
        double combined = V6DeterministicHash.clamp(0.62 * belt + 0.38 * dome, 0.0, 1.0);
        if (landscape != null) combined = landscape.crustFraction(wx, wz, combined);
        // Center-weighted toward rich alpine crustal heterogeneity
        double shaped = 0.5 + (combined - 0.5) * reliefRelaxation;
        return V6DeterministicHash.lerp(envelope.minCrustThicknessKm(), envelope.maxCrustThicknessKm(),
                V6DeterministicHash.clamp(shaped, 0.02, 0.98));
    }

    @Override
    public CrustSample crustAt(int worldX, int worldZ) {
        var memo = at(worldX, worldZ);
        if (memo.crust != null) return memo.crust;
        int slot=(worldX&31)+32*(worldZ&15);
        if (crustCells!=null) {
            var cached=crustCells.get(slot);
            if (cached!=null && cached.x==worldX && cached.z==worldZ) return memo.crust=cached.data;
        }
        double dKm = rawCrustThicknessKm(worldX, worldZ);
        double step = 64.0;
        double gx = (rawCrustThicknessKm(worldX + step, worldZ) - rawCrustThicknessKm(worldX - step, worldZ)) / (2.0 * step);
        double gz = (rawCrustThicknessKm(worldX, worldZ + step) - rawCrustThicknessKm(worldX, worldZ - step)) / (2.0 * step);

        double spanKm = Math.max(0.5, envelope.maxCrustThicknessKm() - envelope.minCrustThicknessKm());
        double frac = V6DeterministicHash.clamp((dKm - envelope.minCrustThicknessKm()) / spanKm, 0.0, 1.0);
        // Airy isostatic base elevation H_iso coupled monotonically to crustal root thickness
        double hIso = V6DeterministicHash.lerp(envelope.minIsostaticBaseM(), envelope.maxIsostaticBaseM(), frac);
        memo.crust = new CrustSample(dKm, hIso, gx, gz);
        if (crustCells!=null) crustCells.set(slot,new CrustCell(worldX,worldZ,memo.crust));
        return memo.crust;
    }

    @Override
    public TectonicStressSample stressAt(int worldX, int worldZ) {
        var memo = at(worldX, worldZ);
        if (memo.stress == null) memo.stress = stressAt(worldX, worldZ, crustAt(worldX, worldZ));
        return memo.stress;
    }

    private TectonicStressSample stressAt(int worldX, int worldZ, CrustSample crust) {
        double regionalStrike = V6DeterministicHash.gradientNoise2D(seed ^ 0x3030_F401L, worldX / 6000.0, worldZ / 6000.0) * Math.PI;
        double gradAngle = Math.atan2(crust.gradientZ(), crust.gradientX());
        double gradMag = Math.hypot(crust.gradientX(), crust.gradientZ());
        // Principal compressive stress aligns across orogenic crustal thickness gradient
        double blend = V6DeterministicHash.clamp(gradMag * 320.0, 0.15, 0.85);
        double principalAzimuth = V6DeterministicHash.lerp(regionalStrike, gradAngle, blend);

        double thrustField = V6DeterministicHash.ridgedFbm2D(seed ^ 0x4040_7788L, worldX / 1900.0, worldZ / 1900.0, 3);
        double shearField = V6DeterministicHash.ridgedFbm2D(seed ^ 0x5050_99AAL, (worldX + 700.0) / 1450.0, (worldZ - 500.0) / 1450.0, 3);
        double thrustProx = V6DeterministicHash.smoothRamp(0.58, 0.92, thrustField);
        double shearProx = V6DeterministicHash.smoothRamp(0.62, 0.94, shearField);
        if (landscape != null && landscape.faultBlocks()) {
            double fault = landscape.damageZone(worldX, worldZ);
            shearProx = Math.max(shearProx, fault);
            thrustProx = Math.max(thrustProx, 0.82 * fault);
        }

        double compIntensity = V6DeterministicHash.clamp(0.35 + 0.45 * thrustProx + 0.25 * shearProx, 0.0, 1.0);
        // Conjugate joint set at ~30 deg to principal compressive stress
        double jointStrike = principalAzimuth + Math.toRadians(32.0)
                + 0.22 * V6DeterministicHash.gradientNoise2D(seed ^ 0x6060_BBC1L, worldX / 800.0, worldZ / 800.0);
        double jointDipDeg = 52.0 + 30.0 * (0.5 + 0.5 * V6DeterministicHash.gradientNoise2D(
                seed ^ 0x7070_CCD2L, worldX / 950.0, worldZ / 950.0));
        return new TectonicStressSample(principalAzimuth, compIntensity, thrustProx, shearProx, jointStrike, jointDipDeg);
    }

    @Override
    public MagmaIntrusionSample magmaAt(int worldX, int worldZ) {
        var memo = at(worldX, worldZ);
        if (memo.magma == null) memo.magma = magmaAt(worldX, worldZ, crustAt(worldX, worldZ), stressAt(worldX, worldZ));
        return memo.magma;
    }

    private MagmaIntrusionSample magmaAt(int worldX, int worldZ, CrustSample crust, TectonicStressSample stress) {
        double spanKm = Math.max(0.5, envelope.maxCrustThicknessKm() - envelope.minCrustThicknessKm());
        double thickFrac = V6DeterministicHash.clamp((crust.thicknessKm() - envelope.minCrustThicknessKm()) / spanKm, 0.0, 1.0);

        // Deep granitic batholith/pluton positively correlated with thickened orogenic core
        double plutonNoise = 0.5 + 0.5 * V6DeterministicHash.fbm2D(seed ^ 0x8080_1122L, worldX / 1700.0, worldZ / 1700.0, 3, 2.0, 0.5);
        double plutonIntensity = V6DeterministicHash.clamp(plutonNoise * (0.35 + 0.85 * thickFrac), 0.0, 1.0);

        // Shallow hydrothermal stock strictly localized at fault intersections (thrust x shear) + local stock dome
        double stockDome = 0.5 + 0.5 * V6DeterministicHash.gradientNoise2D(seed ^ 0x9090_3344L, worldX / 720.0, worldZ / 720.0);
        double faultIntersection = Math.max(stress.thrustProximity() * stress.shearProximity(),
                0.55 * Math.max(stress.thrustProximity(), stress.shearProximity()) * stockDome);
        double stockIntensity = V6DeterministicHash.smoothRamp(0.32, 0.72, faultIntersection * (0.55 + 0.65 * stockDome));

        double conduitNoise = 0.5 + 0.5 * V6DeterministicHash.gradientNoise2D(seed ^ 0xA0A0_5566L, worldX / 580.0, worldZ / 580.0);
        double volcanicConduit = V6DeterministicHash.smoothRamp(0.76, 0.96, stockIntensity * conduitNoise);

        double maxIntrusion = Math.max(plutonIntensity, Math.max(stockIntensity, volcanicConduit));
        // Contact distance in metres: < 200m inside contact aureole when maxIntrusion > 0.68
        double contactDistM = Math.max(12.0, (0.86 - maxIntrusion) * 950.0 + 90.0);
        return new MagmaIntrusionSample(plutonIntensity, stockIntensity, volcanicConduit, contactDistM);
    }

    @Override
    public GeothermalSample geothermalAt(int worldX, int worldZ) {
        TectonicStressSample stress = stressAt(worldX, worldZ);
        MagmaIntrusionSample magma = magmaAt(worldX, worldZ);
        // Background continental/orogenic heat flux: 46..68 mW/m^2
        double bg = 55.0 + 11.0 * V6DeterministicHash.fbm2D(seed ^ 0xB0B0_7788L, worldX / 2400.0, worldZ / 2400.0, 2, 2.0, 0.5);
        // Coupled hydrothermal/magmatic anomaly: up to +145 mW/m^2 ONLY where shallow magma stock, conduit, or active shear exists
        double structuralCoupling = magma.hydrothermalStockIntensity() * 98.0
                + magma.volcanicConduitIntensity() * 56.0
                + (stress.shearProximity() * stress.thrustProximity()) * 42.0;
        double heatFlux = V6DeterministicHash.clamp(bg + structuralCoupling, 42.0, 220.0);
        return new GeothermalSample(heatFlux, heatFlux >= 105.0);
    }

    @Override
    public Lithology3DSample lithologyAt(int worldX, int elevationM, int worldZ) {
        var column = prepareStrataColumn(worldX, worldZ);
        ScientificRockType rock = column.rockAt(elevationM);
        double fracture = landscape == null ? 0.0 : column.stress().shearProximity();
        return new Lithology3DSample(rock, ucsFor(rock) * (1.0 - 0.32 * fracture),
                reposeFrictionAngleFor(rock) - 3.0 * fracture,
                permeabilityLog10For(rock, column.stress()), column.beddingDipDeg(),
                column.beddingStrikeRad(), column.inAureole());
    }

    @Override
    public LithologyColumn lithologyColumnAt(int worldX, int worldZ) {
        return prepareStrataColumn(worldX, worldZ);
    }

    private StrataColumn prepareStrataColumn(int worldX, int worldZ) {
        var memo = at(worldX, worldZ);
        if (memo.strata != null) return memo.strata;
        CrustSample crust = crustAt(worldX, worldZ);
        TectonicStressSample stress = stressAt(worldX, worldZ);
        MagmaIntrusionSample magma = magmaAt(worldX, worldZ);

        // Regional litho-tectonic province field
        double provA = V6DeterministicHash.fbm2D(seed ^ 0xC0C0_9900L, worldX / 2600.0, worldZ / 2600.0, 3, 2.0, 0.5);
        double provB = V6DeterministicHash.fbm2D(seed ^ 0xD0D0_AA11L, worldX / 1850.0, worldZ / 1850.0, 3, 2.0, 0.5);

        // Bedding dip angle controlled by folding/compressive stress: low-dip caprock provinces (< 18 deg) vs steep folded belts
        double dipControl = 0.5 + 0.5 * V6DeterministicHash.gradientNoise2D(seed ^ 0xE0E0_BB22L, worldX / 1600.0, worldZ / 1600.0);
        double beddingDipDeg = V6DeterministicHash.clamp(6.0 + dipControl * 38.0 * (0.45 + 0.75 * stress.compressiveIntensity()), 4.0, 62.0);
        if ("ELEVATED_ALPINE_PLATEAU".equalsIgnoreCase(identity.mountainSkeleton())
                || "BROAD_OROGENIC_BELT".equalsIgnoreCase(identity.mountainSkeleton())) {
            beddingDipDeg *= 0.58;
        }
        double beddingStrikeRad = stress.principalAzimuthRad() + Math.PI * 0.5;

        // 3D inclined stratigraphic coordinate
        double nx = Math.cos(stress.principalAzimuthRad()) * Math.sin(Math.toRadians(beddingDipDeg));
        double nz = Math.sin(stress.principalAzimuthRad()) * Math.sin(Math.toRadians(beddingDipDeg));
        double ny = Math.cos(Math.toRadians(beddingDipDeg));
        double offset = landscape == null ? 0.0 : landscape.stratalOffsetM(worldX, worldZ);
        memo.strata = new StrataColumn(seed, worldX, worldZ, worldX * nx - offset * ny, worldZ * nz, ny,
                provA, provB, magma.plutonIntensity() > 0.74, crust.isostaticBaseElevationM() + 850.0,
                magma.volcanicConduitIntensity() > 0.55, magma.nearestContactDistanceM() < 215.0,
                beddingDipDeg, beddingStrikeRad, stress);
        return memo.strata;
    }

    private record StrataColumn(long seed, int worldX, int worldZ, double stratX, double stratZ,
                                double stratYScale, double provA, double provB, boolean pluton,
                                double plutonTopM, boolean conduit, boolean inAureole,
                                double beddingDipDeg, double beddingStrikeRad,
                                TectonicStressSample stress) implements LithologyColumn {
        @Override
        public ScientificRockType rockAt(int elevationM) {
            if (pluton && elevationM < plutonTopM) {
                return provB > 0.25 ? ScientificRockType.GRANITE : ScientificRockType.GNEISS;
            }
            double stratCoord = stratX + elevationM * stratYScale + stratZ
                    + 48.0 * V6DeterministicHash.gradientNoise3D(
                            seed ^ 0xF0F0_CC33L, worldX / 380.0, elevationM / 180.0, worldZ / 380.0);
            return rockForBand(Math.floorMod((int) Math.floor(stratCoord / 42.0), 6), provA, conduit, inAureole);
        }
    }

    private static ScientificRockType rockForBand(int band, double provA, boolean conduit, boolean inAureole) {
        ScientificRockType rock;
        if (conduit) {
            rock = (band % 2 == 0) ? ScientificRockType.ANDESITE : ScientificRockType.BASALT;
        } else if (provA > 0.28) {
            // High-grade crystalline / metamorphic core complex
            rock = switch (band) {
                case 0, 3 -> ScientificRockType.GNEISS;
                case 1, 4 -> ScientificRockType.QUARTZITE;
                case 2 -> ScientificRockType.GRANITE;
                default -> ScientificRockType.SCHIST;
            };
        } else if (provA < -0.24) {
            // Carbonate-clastic Tethyan / folded sedimentary cover
            rock = switch (band) {
                case 0, 2 -> ScientificRockType.LIMESTONE;
                case 1 -> ScientificRockType.SANDSTONE;
                case 3 -> ScientificRockType.MUDSTONE;
                case 4 -> ScientificRockType.QUARTZITE;
                default -> ScientificRockType.CONGLOMERATE;
            };
        } else {
            // Metasedimentary slate-schist-sandstone fold belt
            rock = switch (band) {
                case 0 -> ScientificRockType.QUARTZITE;
                case 1, 4 -> ScientificRockType.SCHIST;
                case 2 -> ScientificRockType.SLATE;
                case 3 -> ScientificRockType.SANDSTONE;
                default -> ScientificRockType.MUDSTONE;
            };
        }

        // Contact metamorphic aureole transformation adjacent to magma intrusions!
        if (inAureole) {
            rock = switch (rock) {
                case LIMESTONE -> ScientificRockType.MARBLE;
                case MUDSTONE, SLATE, SCHIST -> ScientificRockType.HORNFELS;
                case SANDSTONE, CONGLOMERATE -> ScientificRockType.QUARTZITE;
                default -> rock;
            };
        }

        return rock;
    }

    @Override
    public PlanetaryClimateSample climateAt(int worldX, int worldZ) {
        var memo = at(worldX, worldZ);
        if (memo.climate == null) memo.climate = climateSampler.sampleAt(worldX, worldZ);
        return memo.climate;
    }

    @Override
    public double localElaElevationM(int worldX, int worldZ) {
        PlanetaryClimateSample climate = climateAt(worldX, worldZ);
        CrustSample crust = crustAt(worldX, worldZ);
        // Orographic windward depression / leeward rise of ELA (-160m .. +180m)
        double windDotGrad = climate.windU() * crust.gradientX() + climate.windV() * crust.gradientZ();
        double orographicShiftM = V6DeterministicHash.clamp(-windDotGrad * 95000.0, -165.0, 185.0);
        return V6DeterministicHash.clamp(climate.baselineElaElevationM() + orographicShiftM, 700.0,
                landscape == null ? 4920.0 : 6500.0);
    }

    public static double ucsFor(ScientificRockType rock) {
        return switch (rock) {
            case QUARTZITE -> 245.0;
            case HORNFELS -> 220.0;
            case GRANITE, MAFIC_INTRUSIVE -> 205.0;
            case GNEISS, INTERMEDIATE_INTRUSIVE -> 190.0;
            case BASALT, ANDESITE -> 175.0;
            case MARBLE, CONGLOMERATE -> 130.0;
            case LIMESTONE -> 115.0;
            case SANDSTONE -> 98.0;
            case SLATE -> 88.0;
            case SCHIST -> 78.0;
            case PYROCLASTIC_TUFF -> 58.0;
            case MUDSTONE -> 48.0;
        };
    }

    public static double reposeFrictionAngleFor(ScientificRockType rock) {
        return switch (rock) {
            case QUARTZITE, GRANITE, GNEISS, HORNFELS, MAFIC_INTRUSIVE -> 36.5;
            case BASALT, ANDESITE, INTERMEDIATE_INTRUSIVE, CONGLOMERATE -> 35.2;
            case LIMESTONE, MARBLE, SANDSTONE -> 34.0;
            case SLATE, SCHIST -> 32.4;
            case PYROCLASTIC_TUFF, MUDSTONE -> 31.0;
        };
    }

    private static double permeabilityLog10For(ScientificRockType rock, TectonicStressSample stress) {
        double base = switch (rock) {
            case LIMESTONE -> -11.2; // Karstic/fissured carbonate permeability
            case SANDSTONE, CONGLOMERATE, PYROCLASTIC_TUFF -> -12.6;
            case MARBLE, SLATE, SCHIST -> -15.4;
            case MUDSTONE -> -17.2;
            case GRANITE, GNEISS, QUARTZITE, HORNFELS, INTERMEDIATE_INTRUSIVE, MAFIC_INTRUSIVE, ANDESITE, BASALT -> -16.8;
        };
        // Active fault shear zones increase fracture permeability
        return base + stress.shearProximity() * 2.4;
    }
}
