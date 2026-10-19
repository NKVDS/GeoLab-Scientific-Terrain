package com.geolab.worldgen.contract;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

/** Length framing and collection sizes prevent ambiguous concatenation. */
final class CanonicalHash {
    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final DataOutputStream output = new DataOutputStream(bytes);

    CanonicalHash(String schema) { text(schema); }

    CanonicalHash text(String value) {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        try {
            output.writeInt(encoded.length);
            output.write(encoded);
        } catch (IOException impossible) { throw new AssertionError(impossible); }
        return this;
    }

    CanonicalHash number(long value) {
        try { output.writeLong(value); }
        catch (IOException impossible) { throw new AssertionError(impossible); }
        return this;
    }

    CanonicalHash strings(Map<String, String> values) {
        number(values.size());
        new TreeMap<>(values).forEach((key, value) -> text(key).text(value));
        return this;
    }

    RecipeFingerprint finish() {
        try {
            return new RecipeFingerprint(HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())));
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
