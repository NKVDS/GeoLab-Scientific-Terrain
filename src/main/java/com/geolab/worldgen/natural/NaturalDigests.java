package com.geolab.worldgen.natural;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

final class NaturalDigests {
    private NaturalDigests() {}
    static String digest(String... values) {
        try {
            var hash=MessageDigest.getInstance("SHA-256");
            for(String value:values) {
                byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                hash.update(bytes);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch(NoSuchAlgorithmException impossible) {throw new IllegalStateException(impossible);}
    }
}
