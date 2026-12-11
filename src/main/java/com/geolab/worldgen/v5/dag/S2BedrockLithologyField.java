package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import net.minecraft.core.Direction;

/**
 * Deterministic 3D tectonic & petrophysical bedrock domain field mapping spatial coordinates
 * and structural depth to all 16 {@link ScientificRockType}s, foliation/bedding {@link Direction.Axis},
 * rock-mass cohesion (Pa), stream-power erodibility multiplier, and detachable weak-zone thickness.
 *
 * <p>Pure analytical lock-free evaluation (zero mutable state, thread-safe across all worker threads).
 * Organizes mountain belts into realistic geological provinces:
 * <ul>
 *   <li><b>Crystalline Plutonic Cores</b>: {@code GRANITE}, {@code INTERMEDIATE_INTRUSIVE},
 *       {@code MAFIC_INTRUSIVE} (high cohesion, low erodibility, horn/arête builders).</li>
 *   <li><b>Contact Metamorphic Aureoles</b>: {@code HORNFELS}, {@code QUARTZITE}, {@code MARBLE}
 *       fringing intrusive plutons.</li>
 *   <li><b>Regional Metamorphic Thrust Belts</b>: {@code GNEISS}, {@code SCHIST}, {@code SLATE}
 *       with structural strike/dip {@code Axis} orientation.</li>
 *   <li><b>Volcanic & Volcaniclastic Arcs</b>: {@code BASALT}, {@code ANDESITE},
 *       {@code PYROCLASTIC_TUFF} (weak welded/unwelded tuff horizons).</li>
 *   <li><b>Folded Sedimentary Sequences</b>: {@code CONGLOMERATE}, {@code SANDSTONE},
 *       {@code LIMESTONE}, {@code MUDSTONE} stratified along folded structural surfaces,
 *       producing differential cliff-bench morphology and mudstone-hosted slab failures.</li>
 * </ul>
 */
public final class S2BedrockLithologyField {
    private static final double WEAK_BAND_LIMIT = .18;

    public record Sample(
            ScientificRockType rock,
            Direction.Axis axis,
            double cohesionPa,
            double erodibilityMultiplier,
            double weakZoneThicknessMetres
    ) {}

    private final long seed;
    private final boolean fractureDamage;
    private final double strikeCos;
    private final double strikeSin;
    private final Direction.Axis dominantStrikeAxis;

    public S2BedrockLithologyField(long seed) {
        this(seed,true);
    }

    S2BedrockLithologyField(long seed,boolean fractureDamage) {
        this.seed = seed;
        this.fractureDamage = fractureDamage;
        double angle = structuralStrikeRadians(seed);
        this.strikeCos = StrictMath.cos(angle);
        this.strikeSin = StrictMath.sin(angle);
        this.dominantStrikeAxis = Math.abs(strikeCos) >= Math.abs(strikeSin)
                ? Direction.Axis.X : Direction.Axis.Z;
    }

    public static double structuralStrikeRadians(long seed) {
        return unit(mix(seed ^ 0x4c4954484f56354cL)) * StrictMath.PI;
    }

    public Sample sample4m(int gx, int gz, double surfaceOrInitialY) {
        return evaluate(gx * 4.0, gz * 4.0, surfaceOrInitialY);
    }

    public Sample sampleColumn(int wx, int wz, double bedrockTopY) {
        return evaluate(wx, wz, bedrockTopY);
    }

    /** Scenario-scale fractured rock corridors, inherited independently of surface relief.
     * Two intersecting sets have different continuity along and across the belt.
     * Their correlation lengths describe the teaching scenario, not measured joint spacings. */
    public Sample fracturedColumn(int x, int z, double y) {
        Sample host = sampleColumn(x, z, y);
        if (!fractureDamage) return host;
        double across = x * strikeCos + z * strikeSin;
        double along = -x * strikeSin + z * strikeCos;
        double damage = Math.max(0, 1 - Math.min(longitudinalBand(across,along,y), transverseBand(across,along,y))
                / WEAK_BAND_LIMIT);
        return new Sample(host.rock(), host.axis(), host.cohesionPa() / (1 + 2 * damage),
                host.erodibilityMultiplier(), host.weakZoneThicknessMetres() * (1 + 2 * damage));
    }

    /** Reports which of the two modeled weakness zones intersect a given rock horizon. */
    public int weaknessBandMask(int x, int z, double y) {
        double across = x * strikeCos + z * strikeSin;
        double along = -x * strikeSin + z * strikeCos;
        return (longitudinalBand(across,along,y) < WEAK_BAND_LIMIT ? 1 : 0)
                | (transverseBand(across,along,y) < WEAK_BAND_LIMIT ? 2 : 0);
    }

    private double longitudinalBand(double across, double along, double y) {
        return Math.abs(longitudinalSigned(across,along,y));
    }

    private double transverseBand(double across, double along, double y) {
        return Math.abs(transverseSigned(across,along,y));
    }

    private double longitudinalSigned(double across,double along,double y) {
        return valueNoise2D(seed ^ 0x1E8746CDA8925B31L,(across+.18*y)/32,along/112);
    }
    private double transverseSigned(double across,double along,double y) {
        return valueNoise2D(seed ^ 0x6AF92D387E1450BCL,across/80,(along-.25*y)/24);
    }

    /** Side of each corridor centre surface; a sign change is not an open joint. */
    public int structuralSides(int x,int z,double y) {
        double across=x*strikeCos+z*strikeSin,along=-x*strikeSin+z*strikeCos;
        return (longitudinalSigned(across,along,y)>=0?1:0) | (transverseSigned(across,along,y)>=0?2:0);
    }

    public Sample evaluate(double x, double z, double elevationY) {
        return prepareColumn(x, z).sampleAt(elevationY);
    }

    /** Immutable horizontal geology reused while erosion crosses successive rock horizons. */
    public Column prepareColumn(double x, double z) {
        // Rotate into tectonic belt coordinates (u = across-strike, v = along-strike)
        double acrossStrike = x * strikeCos + z * strikeSin;
        double alongStrike = -x * strikeSin + z * strikeCos;

        // Macro tectonic province field (~3600m across-strike, ~7200m along-strike)
        double provinceField = valueNoise2D(seed ^ 0x1011_2233_4455_6677L,
                acrossStrike / 3600.0, alongStrike / 7200.0);
        // Pluton intrusion domes (~1800m isotropic)
        double plutonField = valueNoise2D(seed ^ 0x7766_5544_3322_1101L,
                x / 1800.0, z / 1800.0);
        // Volcanic arc centers (~2200m)
        double volcanicField = valueNoise2D(seed ^ 0x3141_5926_5358_9793L,
                (acrossStrike + 900.0) / 2200.0, alongStrike / 3200.0);
        // Meso lithological sub-variation (~480m)
        double mesoVar = valueNoise2D(seed ^ 0x2718_2818_2845_9045L,
                x / 480.0, z / 480.0);

        // Structural folding elevation for bedded/foliated units
        double foldWave = 140.0 * StrictMath.sin(acrossStrike / 520.0 + 1.4 * mesoVar)
                + 55.0 * StrictMath.cos(alongStrike / 1100.0);
        return new Column(acrossStrike, provinceField, plutonField, volcanicField, mesoVar,
                foldWave, dominantStrikeAxis);
    }

    public record Column(double acrossStrike, double provinceField, double plutonField,
                         double volcanicField, double mesoVar, double foldWave,
                         Direction.Axis dominantStrikeAxis) {
        public Sample sampleAt(double elevationY) {
            double structuralZ = elevationY + foldWave;

            // 1. Crystalline Plutonic Core & Contact Metamorphic Aureole
            if (plutonField > 0.36) {
                if (plutonField > 0.48) {
                    // Inner batholith core
                    ScientificRockType rock;
                    double cohesion;
                    double erodibility;
                    double weakDepth;
                    if (mesoVar > 0.32) {
                        rock = ScientificRockType.MAFIC_INTRUSIVE;
                        cohesion = 21_500.0;
                        erodibility = 0.68;
                        weakDepth = 1.1;
                    } else if (mesoVar < -0.25) {
                        rock = ScientificRockType.INTERMEDIATE_INTRUSIVE;
                        cohesion = 19_000.0;
                        erodibility = 0.74;
                        weakDepth = 1.3;
                    } else {
                        rock = ScientificRockType.GRANITE;
                        cohesion = 18_000.0;
                        erodibility = 0.76;
                        weakDepth = 1.35;
                    }
                    return new Sample(rock, Direction.Axis.Y, cohesion, erodibility, weakDepth);
                }
                // Contact metamorphic aureole fringing the pluton (0.36 < plutonField <= 0.48)
                if (mesoVar > 0.25) {
                    return new Sample(ScientificRockType.QUARTZITE, Direction.Axis.Y, 23_500.0, 0.62, 1.0);
                } else if (mesoVar < -0.28) {
                    return new Sample(ScientificRockType.MARBLE, Direction.Axis.Y, 13_500.0, 0.94, 1.7);
                } else {
                    return new Sample(ScientificRockType.HORNFELS, Direction.Axis.Y, 20_500.0, 0.70, 1.15);
                }
            }

            // 2. Volcanic & Volcaniclastic Belt
            if (volcanicField > 0.34 && provinceField > -0.15) {
                int layerBand = Math.floorMod((int) StrictMath.floor(structuralZ / 42.0), 6);
                if (layerBand == 2) {
                    // Weak pyroclastic tuff horizon enabling differential erosion and slab detachment
                    return new Sample(ScientificRockType.PYROCLASTIC_TUFF, Direction.Axis.Y, 4_600.0, 1.32, 2.8);
                } else if (layerBand <= 1 || mesoVar > 0.15) {
                    return new Sample(ScientificRockType.ANDESITE, Direction.Axis.Y, 15_500.0, 0.84, 1.5);
                } else {
                    // Columnar/massive basalt flows
                    Direction.Axis basaltAxis = (layerBand == 4) ? Direction.Axis.Y : dominantStrikeAxis;
                    return new Sample(ScientificRockType.BASALT, basaltAxis, 16_500.0, 0.80, 1.45);
                }
            }

            // 3. Regional Metamorphic Thrust Belt
            if (provinceField > 0.08) {
                int metBand = Math.floorMod((int) StrictMath.floor(structuralZ / 56.0), 7);
                Direction.Axis foliationAxis = (Math.abs(StrictMath.cos(acrossStrike / 520.0)) > 0.55)
                        ? dominantStrikeAxis
                        : Direction.Axis.Y;
                if (metBand <= 2) {
                    return new Sample(ScientificRockType.GNEISS, foliationAxis, 16_000.0, 0.82, 1.5);
                } else if (metBand <= 4) {
                    return new Sample(ScientificRockType.SCHIST, foliationAxis, 7_800.0, 1.14, 2.35);
                } else if (metBand == 5 && mesoVar > 0.1) {
                    return new Sample(ScientificRockType.QUARTZITE, Direction.Axis.Y, 22_500.0, 0.64, 1.05);
                } else {
                    return new Sample(ScientificRockType.SLATE, foliationAxis, 6_800.0, 1.20, 2.5);
                }
            }

            // 4. Folded Sedimentary Stratigraphic Sequence (cliff-bench & mudstone weak-bed province)
            int stratBand = Math.floorMod((int) StrictMath.floor(structuralZ / 36.0), 8);
            Direction.Axis beddingAxis = (Math.abs(StrictMath.cos(acrossStrike / 520.0)) > 0.72)
                    ? dominantStrikeAxis
                    : Direction.Axis.Y;
            return switch (stratBand) {
                case 0, 4 -> new Sample(ScientificRockType.SANDSTONE, beddingAxis, 11_500.0, 0.98, 1.85);
                case 1, 5 -> new Sample(ScientificRockType.LIMESTONE, beddingAxis, 13_000.0, 0.92, 1.70);
                case 2 -> new Sample(ScientificRockType.CONGLOMERATE, Direction.Axis.Y, 12_500.0, 0.94, 1.75);
                case 6 -> (mesoVar > 0.25)
                        ? new Sample(ScientificRockType.MARBLE, Direction.Axis.Y, 13_200.0, 0.93, 1.70)
                        : new Sample(ScientificRockType.LIMESTONE, beddingAxis, 12_800.0, 0.94, 1.75);
                // Bands 3 & 7: Weak mudstone/shale detachment beds driving bench recession & shallow slides
                default -> new Sample(ScientificRockType.MUDSTONE, beddingAxis, 4_200.0, 1.35, 3.00);
            };
        }
    }

    /** Smooth C1 quintic-interpolated 2D value noise in [-1, 1], zero allocations. */
    private static double valueNoise2D(long salt, double u, double v) {
        long ix = (long) StrictMath.floor(u);
        long iz = (long) StrictMath.floor(v);
        double fx = u - ix;
        double fz = v - iz;
        double sx = fx * fx * fx * (fx * (fx * 6.0 - 15.0) + 10.0);
        double sz = fz * fz * fz * (fz * (fz * 6.0 - 15.0) + 10.0);

        double n00 = signedLattice(salt, ix, iz);
        double n10 = signedLattice(salt, ix + 1, iz);
        double n01 = signedLattice(salt, ix, iz + 1);
        double n11 = signedLattice(salt, ix + 1, iz + 1);

        double nx0 = n00 + sx * (n10 - n00);
        double nx1 = n01 + sx * (n11 - n01);
        return nx0 + sz * (nx1 - nx0);
    }

    private static double signedLattice(long salt, long x, long z) {
        long h = mix(salt ^ mix(x) ^ Long.rotateLeft(mix(z), 29));
        return 2.0 * unit(h) - 1.0;
    }

    private static double unit(long bits) {
        return (bits >>> 11) * 0x1.0p-53;
    }

    private static long mix(long h) {
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
