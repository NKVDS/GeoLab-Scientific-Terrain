package com.geolab.worldgen.height;

import com.geolab.worldgen.HornPeakDensityFunction;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.mojang.serialization.Lifecycle;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;

/** Settings and configuration-handler regression inside an isolated, fully loaded NeoForge runtime. */
public final class ScientificLoginRuntimeProbe {
    private static int assertions;

    private ScientificLoginRuntimeProbe() {}

    public static void run(MinecraftServer server) {
        if (!Boolean.getBoolean("geolab.seededV4Probe"))
            throw new IllegalStateException("Login probe requires isolated packaged-product QA");
        assertions = 0;
        var defaults = ScientificGenerationOptions.defaultOptions();
        var defaultSettings = settings(horn(defaults), horn(defaults), TallWorldSpec.HEIGHT, false);
        check(accepts(registered("geolab:scientific_tall_bare_rock", defaultSettings)),
                "canonical preset failed login");
        check(accepts(Holder.direct(defaultSettings)), "default V4 inline editor settings failed login");
        for (int revision : new int[]{3, 4}) {
            for (var modules : List.of(EnumSet.allOf(ScientificGenerationOptions.Module.class),
                    EnumSet.of(ScientificGenerationOptions.Module.MOUNTAIN),
                    EnumSet.noneOf(ScientificGenerationOptions.Module.class))) {
                var options = new ScientificGenerationOptions(revision, modules);
                check(accepts(Holder.direct(settings(horn(options), horn(options), TallWorldSpec.HEIGHT, false))),
                        "configured V" + revision + " modules failed login: " + modules);
            }
        }
        check(!accepts(Holder.direct(settings(DensityFunctions.zero(), DensityFunctions.zero(), TallWorldSpec.HEIGHT, false))),
                "anonymous ordinary settings gained scientific transport");
        check(!accepts(registered("other:scientific_tall_bare_rock", defaultSettings)),
                "unrelated registered settings gained scientific transport");
        check(!accepts(Holder.direct(settings(horn(defaults), horn(defaults), 384, false))),
                "wrong noise height was accepted");
        check(!accepts(Holder.direct(settings(horn(defaults), horn(defaults), TallWorldSpec.HEIGHT, true))),
                "unadapted aquifers were accepted");
        check(!accepts(registered("geolab:scientific_tall_bare_rock",
                settings(horn(defaults), horn(defaults), TallWorldSpec.HEIGHT, true))),
                "canonical ID bypassed aquifer safety");
        var v3 = new ScientificGenerationOptions(3, defaults.enabled());
        check(!accepts(Holder.direct(settings(horn(defaults), horn(v3), TallWorldSpec.HEIGHT, false))),
                "conflicting density revisions were accepted");
        check(!accepts(Holder.direct(settings(
                new HornPeakDensityFunction(defaults.profile(), 300, 600, 3600, 4, 0.85, Optional.empty(), 3),
                horn(defaults), TallWorldSpec.HEIGHT, false))), "profile and revision mismatch was accepted");
        check(!accepts(Holder.direct(settings(
                new HornPeakDensityFunction("seeded-world/v4:UNKNOWN", 300, 600, 3600, 4, 0.85, Optional.empty(), 4),
                horn(defaults), TallWorldSpec.HEIGHT, false))), "malformed module profile was accepted");
        check(TallTransportNetworkRegistration.isAuthoritativelyScientific(server),
                "live scientific world failed the login identity guard");
        var generator = (net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator)
                server.overworld().getChunkSource().getGenerator();
        boolean inline = generator.generatorSettings().unwrapKey().isEmpty();
        if (Boolean.getBoolean("geolab.seededV4InlineSettings"))
            check(inline, "inline regression accidentally used the registered preset settings");
        verifyConfigurationTask(server);
        com.geolab.GeoLab.LOGGER.info("SCIENTIFIC_LOGIN_RUNTIME_OK assertions={} inline={} identity_loaded={} configuration_handler=true",
                assertions, inline, ((TallWorldIdentityAccess) server.getWorldData()).geolab$readFromSave());
    }

    private static void verifyConfigurationTask(MinecraftServer server) {
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
        try {
            // NeoForge's test helper supplies negotiated channels; the listener and GeoLab task are real.
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
            var profile = new com.mojang.authlib.GameProfile(new java.util.UUID(0, 38), "GeoLabLoginQA");
            var listener = new net.minecraft.server.network.ServerConfigurationPacketListenerImpl(server, connection,
                    net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
            var event = new net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent(listener);
            TallTransportNetworkRegistration.registerConfigurationTask(event);
            check(event.getConfigurationTasks().size() == 1
                    && event.getConfigurationTasks().peek() instanceof TallTransportConfigurationTask,
                    "real configuration listener did not register the scientific task");
            var task = (TallTransportConfigurationTask) event.getConfigurationTasks().peek();
            var offer = new java.util.concurrent.atomic.AtomicReference<net.minecraft.network.protocol.common.custom.CustomPacketPayload>();
            task.run(offer::set);
            check(offer.get() instanceof TallTransportCapabilityPayload payload && !payload.acknowledgement(),
                    "registered configuration task did not send an offer");
            var finished = new java.util.concurrent.atomic.AtomicReference<Object>();
            var disconnected = new java.util.concurrent.atomic.AtomicReference<Object>();
            var context = (net.neoforged.neoforge.network.handling.IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(
                    ScientificLoginRuntimeProbe.class.getClassLoader(),
                    new Class<?>[]{net.neoforged.neoforge.network.handling.IPayloadContext.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "connection" -> connection;
                        case "protocol" -> net.minecraft.network.ConnectionProtocol.CONFIGURATION;
                        case "flow" -> net.minecraft.network.protocol.PacketFlow.SERVERBOUND;
                        case "finishCurrentTask" -> { finished.set(args[0]); yield null; }
                        case "disconnect" -> { disconnected.set(args[0]); yield null; }
                        default -> throw new AssertionError("Unexpected payload context call: " + method.getName());
                    });
            TallTransportConfigurationTask.handleServer(new TallTransportCapabilityPayload(
                    TallWorldHandshake.forSpec(TallWorldSpec.scientificBareRock()), true), context);
            check(finished.get() != null && disconnected.get() == null,
                    "configuration acknowledgement failed");
            check(TallWorldTransportConnectionState.isNegotiated(connection),
                    "configuration task did not negotiate scientific transport");
        } finally {
            TallTransportConfigurationTask.forget(connection);
            channel.finishAndReleaseAll();
        }
    }

    private static boolean accepts(Holder<NoiseGeneratorSettings> settings) {
        return TallTransportNetworkRegistration.hasSupportedScientificNoise(settings);
    }

    private static HornPeakDensityFunction horn(ScientificGenerationOptions options) {
        return new HornPeakDensityFunction(options.profile(), 300, 600, 3600, 4, 0.85, Optional.empty(), options.revision());
    }

    private static NoiseGeneratorSettings settings(DensityFunction finalDensity, DensityFunction surface,
                                                    int height, boolean aquifers) {
        var zero = DensityFunctions.zero();
        return new NoiseGeneratorSettings(new NoiseSettings(TallWorldSpec.MIN_Y, height, 1, 2),
                Blocks.STONE.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                new NoiseRouter(zero, zero, zero, zero, zero, zero, zero, zero, zero, zero,
                        surface, finalDensity, zero, zero, zero),
                SurfaceRules.state(Blocks.STONE.defaultBlockState()), List.of(), -1024, false, aquifers, false, false);
    }

    private static Holder<NoiseGeneratorSettings> registered(String id, NoiseGeneratorSettings settings) {
        var registry = new MappedRegistry<NoiseGeneratorSettings>(Registries.NOISE_SETTINGS, Lifecycle.stable());
        var key = ResourceKey.create(Registries.NOISE_SETTINGS, Identifier.parse(id));
        Registry.register(registry, key, settings);
        return registry.freeze().getOrThrow(key);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        assertions++;
    }
}
