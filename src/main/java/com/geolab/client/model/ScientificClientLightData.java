package com.geolab.client.model;

/** Stateless policy for the already-cloned native light-packet payload. */
public final class ScientificClientLightData {
    private ScientificClientLightData() {}

    public static boolean compactFullBrightness(byte[] nativeClone, boolean scientific) {
        if (!scientific || nativeClone.length != 2048) return false;
        for (byte packed : nativeClone) {
            if (packed != (byte) 0xff) return false;
        }
        // Expanded zero layers deliberately remain expanded: isEmpty() is observable.
        return true;
    }
}
