package com.geolab.worldgen;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalTerrainField;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Random;
import java.util.function.Supplier;

/** Independent legacy arithmetic and identities, runnable without a game classpath. */
public final class SeededV4KernelBoundaryTest {
    private static int checks;
    private static final int[] EDGES = {Integer.MIN_VALUE, Integer.MIN_VALUE + 1, -4097, -3072,
            -3071, -1537, -1536, -1535, -1025, -1024, -1023, -513, -512, -511, -1, 0, 1,
            511, 512, 513, 1023, 1024, 1025, 1535, 1536, 1537, 3071, 3072, 3073,
            Integer.MAX_VALUE - 1, Integer.MAX_VALUE};

    public static void main(String[] args) throws Exception {
        for (int x : EDGES) for (int z : EDGES) addressing(x, z);
        var random = new Random(0x7685e65ac48b01b9L);
        for (int i = 0; i < 10_000; i++) {
            addressing(random.nextInt(), random.nextInt());
            support(random.nextInt(), random.nextInt());
        }
        for (int x : new int[]{Integer.MIN_VALUE, -2_097_152, -1_048_577, -1_048_576, -1, 0, 1,
                1_048_575, 1_048_576, 2_097_151, 2_097_152, Integer.MAX_VALUE}) {
            for (int z : EDGES) support(x, z);
        }
        assignments();
        fingerprints();
        System.out.println("SEEDED_V4_KERNEL_BOUNDARY_OK checks=" + checks
                + " legacy_addressing=true negative_coordinates=true overflow_refusals=true"
                + " solid_assignment=true host_identity=true engine_classpath=false");
    }

    private static void addressing(int x, int z) {
        var region = SeededV4RegionAddressing.regionAt(x, z);
        check(region.x() == Math.toIntExact(Math.floorDiv((long) x + 1024, 2048)), "legacy region x");
        check(region.z() == Math.toIntExact(Math.floorDiv((long) z + 512, 1024)), "legacy region z");
        check(SeededV4RegionAddressing.contains(x, z)
                == (x >= -1024 && z >= -512 && x < 1024 && z < 512), "legacy initial containment");
        support(region.x(), region.z());
    }

    private static StagedMetrePatch.Bounds legacySupport(int x, int z) {
        return new StagedMetrePatch.Bounds(Math.toIntExact(-1024L + (long) x * 2048),
                Math.toIntExact(-512L + (long) z * 1024), 2048, 1024);
    }

    private static void support(int x, int z) {
        check(observe(() -> legacySupport(x, z)).equals(observe(() -> SeededV4RegionAddressing.support(
                new SeededV4RegionAddressing.RegionKey(x, z)))), "legacy support or exact refusal");
    }

    private static void assignments() throws Exception {
        Method method = SeededV4SolidAssembler.class.getDeclaredMethod("assignedModule", long.class,
                StagedMetrePatch.Bounds.class, ScientificGenerationOptions.class);
        method.setAccessible(true);
        for (int mask = 0; mask < 8; mask++) {
            var enabled = EnumSet.noneOf(ScientificGenerationOptions.Module.class);
            if ((mask & 1) != 0) enabled.add(ScientificGenerationOptions.Module.DEBRIS);
            if ((mask & 2) != 0) enabled.add(ScientificGenerationOptions.Module.ANCIENT_ICE);
            if ((mask & 4) != 0) enabled.add(ScientificGenerationOptions.Module.RELICT_TONGUE);
            var options = new ScientificGenerationOptions(4, enabled);
            for (long seed : new long[]{Long.MIN_VALUE, Long.MIN_VALUE + 1, -4, -1, 0, 1, 4, Long.MAX_VALUE}) {
                for (int x : EDGES) for (int z : EDGES) {
                    if (x == Integer.MAX_VALUE || z == Integer.MAX_VALUE) continue;
                    var bounds = new StagedMetrePatch.Bounds(x, z, 1, 1);
                    String expected = observe(() -> legacyAssignment(seed, bounds, options));
                    String actual = observe(() -> invokeAssignment(method, seed, bounds, options));
                    check(expected.equals(actual), "legacy solid slot/seed selection or exact refusal");
                }
            }
        }
    }

    private static Object invokeAssignment(Method method, long seed, StagedMetrePatch.Bounds bounds,
                                            ScientificGenerationOptions options) {
        try {
            return method.invoke(null, seed, bounds, options);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof RuntimeException cause) throw cause;
            throw new AssertionError(failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static SeededV4SolidAssembler.SolidModule legacyAssignment(long seed, StagedMetrePatch.Bounds bounds,
                                                                     ScientificGenerationOptions options) {
        int rx = Math.toIntExact(Math.floorDiv((long) bounds.minX() + 1024, 2048));
        int rz = Math.toIntExact(Math.floorDiv((long) bounds.minZ() + 512, 1024));
        var regionBounds = legacySupport(rx, rz);
        int localSlot = Math.min(9, Math.toIntExact(((long) bounds.minX() - regionBounds.minX() + 1) * 10
                - 1) / regionBounds.width());
        long globalSlot = (((long) rz * 1_000_003L + rx) * 10) + localSlot;
        var eligible = new ArrayList<SeededV4SolidAssembler.SolidModule>();
        if (options.enabled(ScientificGenerationOptions.Module.DEBRIS)) eligible.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
        if (options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)) eligible.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
        if (options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE)) eligible.add(SeededV4SolidAssembler.SolidModule.RELICT_TONGUE);
        eligible.add(SeededV4SolidAssembler.SolidModule.SUBSTRATE);
        int selected = (int) Math.floorMod(Math.floorMod(globalSlot, eligible.size())
                + Math.floorMod(seed, eligible.size()), eligible.size());
        return eligible.get(selected);
    }

    private static void fingerprints() throws Exception {
        check(ScientificGenerationOptions.NATURAL_MODEL.equals("v4-natural-1m-v1"), "saved natural model identity");
        for (long seed : new long[]{Long.MIN_VALUE, -932_019, -1, 0, 1, 440088799599254137L, Long.MAX_VALUE}) {
            for (boolean regional : new boolean[]{false, true}) for (boolean remediation : new boolean[]{false, true}) {
                String legacy = digest("v4-natural-1m-v1", "natural-jittered-sites-c2-host-v2", Long.toString(seed),
                        Boolean.toString(regional), Double.toHexString(4096), Double.toHexString(.1),
                        Double.toHexString(600), Double.toHexString(3500),
                        "Wendland-C2 radius=2*spacing; residual<=1.5m");
                String expected = remediation ? digest(legacy, "inherited-scale-experiment-1024m-v1", Double.toHexString(1024)) : legacy;
                check(new NaturalTerrainField(seed, regional, remediation).fingerprint().equals(expected), "original host fingerprint");
            }
        }
    }

    private static String digest(String... values) throws Exception {
        var hash = MessageDigest.getInstance("SHA-256");
        for (String value : values) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
            hash.update(bytes);
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    private static String observe(Supplier<?> operation) {
        try {
            return "value:" + operation.get();
        } catch (RuntimeException failure) {
            return "failure:" + failure.getClass().getName() + ":" + failure.getMessage();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
