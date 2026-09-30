package com.geolab.worldgen.height;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Isolation-only tests; synthetic JAR bytes do not prove a game can start. */
public final class TallProductionProbeContextTest {
    private static int assertions;
    private static final String RUN = "context-test-01";
    private static final String WORLD = "geolab-production-" + RUN;
    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("geolab-product-context-");
        Path root = temp.resolve("run-tall-production-scientific-probe/trials/" + RUN);
        Path jar = root.resolve("mods/geolab.jar");
        Files.createDirectories(jar.getParent());
        Files.writeString(jar, "synthetic-not-a-runtime-jar");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)));
        String props = "level-name=" + WORLD + "\nlevel-type=geolab:scientific_region_terrain\n"
                + "server-ip=127.0.0.1\nserver-port=0\nenable-rcon=false\nenable-query=false\nmanagement-server-enabled=false\n";
        Path properties = root.resolve("server.properties");
        Files.writeString(properties, props);
        var context = TallProductionProbeContext.validate(root, jar, RUN, hash.toUpperCase());
        check(context.runId().equals(RUN) && context.worldName().equals(WORLD), "exact run and world identity");
        check(context.productSha256().equals(hash), "normalized frozen hash");
        rejects(() -> TallProductionProbeContext.validate(root, jar, "../escape", hash));
        rejects(() -> TallProductionProbeContext.validate(root, jar, null, hash));
        rejects(() -> TallProductionProbeContext.validate(root, jar, RUN, "0".repeat(64)));
        rejects(() -> TallProductionProbeContext.validate(root, jar, RUN, null));
        rejects(() -> TallProductionProbeContext.validate(temp, jar, RUN, hash));
        for (String replacement : new String[] {
                props.replace("127.0.0.1", "0.0.0.0"), props.replace("server-port=0", "server-port=25565"),
                props.replace("level-type=geolab:scientific_region_terrain", "level-type=minecraft:normal"),
                props.replace(WORLD, "user-save"), props.replace("enable-rcon=false", "enable-rcon=true"),
                props.replace("enable-query=false", "enable-query=true"),
                props.replace("management-server-enabled=false", "management-server-enabled=true")}) {
            Files.writeString(properties, replacement);
            rejects(() -> TallProductionProbeContext.validate(root, jar, RUN, hash));
        }
        Files.writeString(properties, props);
        Path extra = root.resolve("mods/qa.jar");
        Files.writeString(extra, "not-allowed");
        rejects(() -> TallProductionProbeContext.validate(root, jar, RUN, hash));
        Files.move(extra, root.resolve("preserved-extra-qa.jar"));
        Files.writeString(root.resolve("production-stopped.properties"), "stale");
        rejects(() -> TallProductionProbeContext.validate(root, jar, RUN, hash));
        Files.move(root.resolve("production-stopped.properties"), root.resolve("preserved-stale-receipt.txt"));
        Files.createDirectory(root.resolve(WORLD));
        rejects(() -> TallProductionProbeContext.validate(root, jar, RUN, hash));
        System.out.println("TALL_PRODUCTION_PROBE_CONTEXT_OK assertions=" + assertions
                + " scope=isolation_contract_only runtime=unverified");
    }
    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
    private static void rejects(Throwing action) throws Exception {
        assertions++;
        try { action.run(); } catch (IllegalStateException expected) { return; }
        throw new AssertionError("Unsafe production probe context was accepted");
    }
    private interface Throwing { void run() throws Exception; }
}
