package com.geolab.worldgen.height;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Properties;

/** Product-only QA isolation; this validates a probe, never grants world admission. */
public record TallProductionProbeContext(Path root, String runId, String productSha256, String worldName, String phase) {
    public static TallProductionProbeContext validate(Path work, Path product, String runId, String expectedHash)
            throws IOException {
        if (runId == null || !runId.matches("[A-Za-z0-9_-]{8,64}"))
            throw new IllegalStateException("Missing or unsafe production probe run id");
        if (expectedHash == null || !expectedHash.matches("[a-fA-F0-9]{64}"))
            throw new IllegalStateException("Missing frozen production probe hash");
        Path root = work.toAbsolutePath().normalize();
        Path jar = product.toAbsolutePath().normalize();
        if (root.getNameCount() < 3 || !root.getFileName().toString().equals(runId)
                || !root.getParent().getFileName().toString().equals("trials")
                || !root.getParent().getParent().getFileName().toString().equals("run-tall-production-scientific-probe"))
            throw new IllegalStateException("Production probe requires its isolated versioned directory");
        if (!root.toRealPath().equals(root) || !jar.toRealPath().equals(jar)
                || !jar.getParent().equals(root.resolve("mods"))
                || !jar.getFileName().toString().endsWith(".jar")
                || !Files.isRegularFile(jar, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalStateException("Production probe must load a non-redirected packaged product");
        try (var entries = Files.list(root.resolve("mods"))) {
            if (!entries.toList().equals(java.util.List.of(jar)))
                throw new IllegalStateException("Production probe must contain only its product JAR");
        }
        String actual;
        try {
            actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        if (!actual.equals(expectedHash.toLowerCase(Locale.ROOT)))
            throw new IllegalStateException("Production probe product SHA-256 mismatch");
        String worldName = "geolab-production-" + runId;
        String phase = System.getProperty("geolab.tallProductionPhase", "fresh");
        if (!phase.equals("fresh") && !phase.equals("reopen"))
            throw new IllegalStateException("Unknown production probe phase: " + phase);
        boolean worldExists = Files.exists(root.resolve(worldName), LinkOption.NOFOLLOW_LINKS);
        if (phase.equals("fresh") && (worldExists
                || Files.exists(root.resolve("production-stopped.properties"), LinkOption.NOFOLLOW_LINKS)))
            throw new IllegalStateException("Fresh production probe refuses reused world or receipt");
        if (phase.equals("reopen") && (!worldExists
                || !Files.isRegularFile(root.resolve(worldName).resolve("level.dat"), LinkOption.NOFOLLOW_LINKS)))
            throw new IllegalStateException("Reopen production probe requires the saved world from its fresh run");
        Properties props = new Properties();
        try (var input = Files.newInputStream(root.resolve("server.properties"))) { props.load(input); }
        if (!worldName.equals(props.getProperty("level-name"))
                || !TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(props.getProperty("level-type"))
                || !"127.0.0.1".equals(props.getProperty("server-ip"))
                || !"0".equals(props.getProperty("server-port"))
                || !"false".equals(props.getProperty("enable-rcon"))
                || !"false".equals(props.getProperty("enable-query"))
                || !"false".equals(props.getProperty("management-server-enabled")))
            throw new IllegalStateException("Production probe isolation properties mismatch");
        return new TallProductionProbeContext(root, runId, actual, worldName, phase);
    }
}
