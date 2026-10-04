package com.geolab.worldgen.extension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/** Fixed physical interchange vocabulary; private controls do not belong here. */
public final class ExtensionTypes {
    private ExtensionTypes() {}

    public enum Unit { NONE, RATIO, MODEL_METRE, CUBIC_MODEL_METRE, MODEL_METRE_PER_STAGE }
    public enum Scale { REGION, CATCHMENT, FEATURE, COLUMN }
    public enum Quality { PROXY, CALIBRATED, VALIDATED }
    public enum Capability { GEOMETRY, MATERIAL, TRANSPORT, HYDROLOGY, TOPOLOGY, MULTI_SPAN_3D }
    public enum StateKey { GEOMETRY, MATERIAL, INVENTORY, BASIN, HYDROLOGY, TOPOLOGY }
    public enum AbsencePolicy { SKIP_WITH_REASON, REQUIRED }

    public record Id(String value) implements Comparable<Id> {
        public Id {
            if (value == null || !value.matches("[a-z][a-z0-9_.-]*:[a-z][a-z0-9_./-]*"))
                throw new IllegalArgumentException("Expected stable namespace id: " + value);
        }
        @Override public int compareTo(Id other) { return value.compareTo(other.value); }
        @Override public String toString() { return value; }
    }

    public record Epoch(String id, int stage) {
        public Epoch { text(id, "epoch"); if (stage < 0) throw new IllegalArgumentException("Negative stage"); }
    }

    public record Cell(int x, int z) implements Comparable<Cell> {
        @Override public int compareTo(Cell other) {
            int c = Integer.compare(x, other.x);
            return c != 0 ? c : Integer.compare(z, other.z);
        }
    }

    /** Inclusive complete support, including any halo, in model metres. */
    public record Support(int minX, int minZ, int maxX, int maxZ, Scale scale) {
        public Support {
            Objects.requireNonNull(scale);
            if (minX > maxX || minZ > maxZ) throw new IllegalArgumentException("Inverted support");
            Math.multiplyExact((long) maxX - minX + 1, (long) maxZ - minZ + 1);
        }
        public long cells() { return Math.multiplyExact((long) maxX - minX + 1, (long) maxZ - minZ + 1); }
        public boolean contains(Cell cell) {
            return cell.x >= minX && cell.x <= maxX && cell.z >= minZ && cell.z <= maxZ;
        }
        public boolean contains(Support other) {
            return scale == other.scale && minX <= other.minX && minZ <= other.minZ
                    && maxX >= other.maxX && maxZ >= other.maxZ;
        }
        public Support expand(int halo) {
            if (halo < 0) throw new IllegalArgumentException("Negative halo");
            return new Support(Math.subtractExact(minX, halo), Math.subtractExact(minZ, halo),
                    Math.addExact(maxX, halo), Math.addExact(maxZ, halo), scale);
        }
    }

    public record WorkBudget(long maxSupportCells, long maxWorkUnits) {
        public WorkBudget {
            if (maxSupportCells < 1 || maxWorkUnits < 1) throw new IllegalArgumentException("Unbounded work");
        }
        public void validate(Support support) {
            if (support.cells() > maxSupportCells) throw new IllegalArgumentException("Support exceeds work budget");
        }
    }

    public static String text(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + label);
        return value;
    }
    public static double nonNegative(double value, String label) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid " + label);
        return value;
    }
    public static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    public static String token(Object value) {
        String text = Objects.toString(value);
        return text.length() + ":" + text;
    }
}
