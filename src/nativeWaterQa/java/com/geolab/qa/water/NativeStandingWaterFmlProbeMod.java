package com.geolab.qa.water;

import com.geolab.GeoLab;
import com.geolab.worldgen.NativeStandingWaterRealizationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Disposable fixture-only probe. No world creation, admission override, or QA mixins. */
@Mod("geolab_native_water_qa")
public final class NativeStandingWaterFmlProbeMod {
    private static final Logger LOGGER = LoggerFactory.getLogger(NativeStandingWaterFmlProbeMod.class);
    private static final String SCOPE = "approved_fixture_density_real_blockstate_fake_level_writes";

    public NativeStandingWaterFmlProbeMod(IEventBus bus) {
        if (!Boolean.getBoolean("geolab.nativeWaterFmlProbe"))
            throw new IllegalStateException("Native water QA companion requires its isolated Gradle probe");
        // Pinned loader 11.0.16: FMLLoadCompleteEvent extends ParallelDispatchEvent.
        // Patched 26.2.0.76 server Main loads FML before accessing any world storage.
        // API source: https://docs.neoforged.net/docs/concepts/events/#mod-event-bus
        bus.addListener(this::onLoadComplete);
    }

    private void onLoadComplete(FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> {
            try {
                runFixture();
                System.out.flush();
                System.err.flush();
                System.exit(0);
            } catch (Throwable failure) {
                LOGGER.error("GEOLAB_NATIVE_WATER_FML_FAILED scope={}", SCOPE, failure);
                failure.printStackTrace(System.err);
                System.err.flush();
                System.exit(1);
            }
        });
    }

    private static void runFixture() throws Exception {
        Path root = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        String runId = System.getProperty("geolab.nativeWaterFmlRunId", "");
        String productSha = System.getProperty("geolab.nativeWaterProductSha256", "");
        String qaSha = System.getProperty("geolab.nativeWaterQaSha256", "");
        if (!runId.matches("[A-Za-z0-9_-]{8,64}") || !root.getFileName().toString().equals(runId)
                || !root.equals(root.toRealPath()) || !productSha.matches("[a-f0-9]{64}")
                || !qaSha.matches("[a-f0-9]{64}"))
            throw new IllegalStateException("Probe run directory or SHA identity mismatch");
        Path trials = root.getParent();
        if (!trials.getFileName().toString().equals("trials")
                || !trials.getParent().getFileName().toString().equals("native-water-fml-runtime")
                || !trials.getParent().getParent().getFileName().toString().equals("build"))
            throw new IllegalStateException("Probe is outside the isolated build trial directory");
        Path product = codeSource(GeoLab.class);
        Path qa = codeSource(NativeStandingWaterFmlProbeMod.class);
        Path fixture = codeSource(NativeStandingWaterRealizationTest.class);
        if (!product.getParent().equals(root.resolve("mods")) || !qa.getParent().equals(root.resolve("mods"))
                || product.equals(qa) || !fixture.equals(qa)
                || !sha256(product).equals(productSha) || !sha256(qa).equals(qaSha))
            throw new IllegalStateException("Probe must execute the staged product and isolated fixture JARs");
        try (var files = Files.list(root.resolve("mods"))) {
            var staged = files.toList();
            if (staged.size() != 2 || !staged.contains(product) || !staged.contains(qa))
                throw new IllegalStateException("Probe requires exactly the two current staged JARs");
        }
        requireNoWorld(root);
        // Empty arguments deliberately execute the full density + real WATER BlockState path,
        // never the approval-only fallback that bypasses Minecraft/FML initialization.
        NativeStandingWaterRealizationTest.main(new String[0]);
        requireNoWorld(root);
        Properties receipt = new Properties();
        receipt.setProperty("run_id", runId);
        receipt.setProperty("product_sha256", productSha);
        receipt.setProperty("qa_sha256", qaSha);
        receipt.setProperty("status", "completed_before_world_storage");
        receipt.setProperty("scope", SCOPE);
        try (var output = Files.newOutputStream(root.resolve("native-water-fml-success.properties"),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            receipt.store(output, "Pinned FML fixture success; not production world generation evidence");
        }
        LOGGER.info("GEOLAB_NATIVE_WATER_FML_OK run_id={} product_sha256={} qa_sha256={} scope={}",
                runId, productSha, qaSha, SCOPE);
    }

    private static Path codeSource(Class<?> type) throws Exception {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
    }

    private static String sha256(Path path) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    private static void requireNoWorld(Path root) throws Exception {
        if (Files.exists(root.resolve("world")) || Files.exists(root.resolve("server.properties")))
            throw new IllegalStateException("Probe proceeded past FML into server/world setup");
        try (var paths = Files.walk(root)) {
            if (paths.anyMatch(path -> path.getFileName().toString().equals("level.dat")
                    || path.getFileName().toString().equals("session.lock")))
                throw new IllegalStateException("World storage was created by the fixture-only probe");
        }
    }
}
