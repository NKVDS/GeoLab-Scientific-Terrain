package com.geolab.worldgen.v5.e2e.harness;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.v5.S2WorldAccess;
import com.geolab.worldgen.v5.S2WorldNbt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Dynamic proxy and mock factory for Minecraft storage, network, and player contracts
 * without launching a Minecraft client, server, or registry bootstrapping.
 */
public final class StubWorldData {

    private StubWorldData() {
    }

    /**
     * Unified interface combining WorldData with Geolab tall world and S2 identity accessors.
     */
    public interface StubWorldDataAccess extends WorldData, TallWorldIdentityAccess, S2WorldAccess {
        void setTallIdentity(TallWorldWorldMetadata metadata);

        void setS2Identity(S2WorldNbt.Identity identity);

        void setLoadedFromSave(boolean loadedFromSave);

        Map<String, Object> getExtendedAttributes();

        void setExtendedAttribute(String key, Object value);

        Object getExtendedAttribute(String key);
    }

    /**
     * Creates a composite dynamic proxy implementing WorldData, TallWorldIdentityAccess, and S2WorldAccess.
     */
    public static StubWorldDataAccess createWorldData(
            boolean loadedFromSave,
            TallWorldWorldMetadata initialTall,
            S2WorldNbt.Identity initialS2
    ) {
        AtomicReference<TallWorldWorldMetadata> tallRef = new AtomicReference<>(initialTall);
        AtomicReference<S2WorldNbt.Identity> s2Ref = new AtomicReference<>(initialS2);
        AtomicBoolean fromSaveRef = new AtomicBoolean(loadedFromSave);
        Map<String, Object> attributes = new ConcurrentHashMap<>();

        return (StubWorldDataAccess) Proxy.newProxyInstance(
                StubWorldData.class.getClassLoader(),
                new Class<?>[]{StubWorldDataAccess.class},
                (proxy, method, args) -> {
                    String methodName = method.getName();
                    switch (methodName) {
                        case "geolab$tallIdentity" -> {
                            return Optional.ofNullable(tallRef.get());
                        }
                        case "geolab$readFromSave" -> {
                            return fromSaveRef.get();
                        }
                        case "geolab$identifyNewScientificWorld" -> {
                            String preset = (String) args[0];
                            TallWorldCapabilities caps = (TallWorldCapabilities) args[1];
                            var spec = TallWorldAdmission.requireCommit(preset,
                                    TallWorldSpec.forPreset(preset), caps, fromSaveRef.get());
                            tallRef.set(TallWorldWorldMetadata.from(spec));
                            return null;
                        }
                        case "geolab$s2Seed" -> {
                            S2WorldNbt.Identity id = s2Ref.get();
                            return id == null ? OptionalLong.empty() : OptionalLong.of(id.seed());
                        }
                        case "geolab$s2Model" -> {
                            S2WorldNbt.Identity id = s2Ref.get();
                            return id == null ? Optional.empty() : Optional.of(id.model());
                        }
                        case "geolab$s2GenerationIdentity" -> {
                            S2WorldNbt.Identity id = s2Ref.get();
                            return id == null ? Optional.empty() : Optional.of(id.generationIdentity());
                        }
                        case "geolab$commitFreshS2World" -> {
                            long seed = (long) args[0];
                            String model = (String) args[1];
                            String genId = (String) args[2];
                            TallWorldCapabilities caps = (TallWorldCapabilities) args[3];
                            var spec = TallWorldAdmission.requireCommit(TallWorldSpec.S2_SEEDED_ALPINE_PRESET,
                                    TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET), caps, fromSaveRef.get());
                            tallRef.set(TallWorldWorldMetadata.from(spec));
                            s2Ref.set(S2WorldNbt.prepare(seed, model, genId));
                            return null;
                        }
                        case "setTallIdentity" -> {
                            tallRef.set((TallWorldWorldMetadata) args[0]);
                            return null;
                        }
                        case "setS2Identity" -> {
                            s2Ref.set((S2WorldNbt.Identity) args[0]);
                            return null;
                        }
                        case "setLoadedFromSave" -> {
                            fromSaveRef.set((boolean) args[0]);
                            return null;
                        }
                        case "getExtendedAttributes" -> {
                            return attributes;
                        }
                        case "setExtendedAttribute" -> {
                            attributes.put((String) args[0], args[1]);
                            return null;
                        }
                        case "getExtendedAttribute" -> {
                            return attributes.get((String) args[0]);
                        }
                        case "getLevelName" -> {
                            return "GeolabE2ETestWorld";
                        }
                        case "toString" -> {
                            return "StubWorldDataAccess[tall=" + tallRef.get() + ", s2=" + s2Ref.get() + ", fromSave=" + fromSaveRef.get() + "]";
                        }
                        case "hashCode" -> {
                            return System.identityHashCode(proxy);
                        }
                        case "equals" -> {
                            return proxy == args[0];
                        }
                        default -> {
                            Class<?> returnType = method.getReturnType();
                            if (returnType.equals(boolean.class)) return false;
                            if (returnType.equals(int.class)) return 0;
                            if (returnType.equals(long.class)) return 0L;
                            if (returnType.equals(double.class)) return 0.0;
                            if (returnType.equals(float.class)) return 0.0f;
                            if (returnType.equals(Optional.class)) return Optional.empty();
                            if (returnType.equals(OptionalLong.class)) return OptionalLong.empty();
                            return null;
                        }
                    }
                }
        );
    }

    /**
     * Creates a default valid scientific S2 world data stub.
     */
    public static StubWorldDataAccess createDefaultScientific() {
        var spec = TallWorldSpec.scientificBareRock();
        var tall = TallWorldWorldMetadata.from(spec);
        String model = com.geolab.worldgen.v5.S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);
        var s2 = S2WorldNbt.prepare(42L, model, genId);
        return createWorldData(false, tall, s2);
    }

    /**
     * Context recording replies and disconnections from IPayloadContext.
     */
    public static final class PayloadRecordingContext {
        private final List<Object> sentReplies = Collections.synchronizedList(new ArrayList<>());
        private final AtomicReference<Object> disconnectedReason = new AtomicReference<>();
        private final AtomicBoolean finished = new AtomicBoolean(false);

        public List<Object> getSentReplies() {
            return Collections.unmodifiableList(sentReplies);
        }

        public Object getLastReply() {
            return sentReplies.isEmpty() ? null : sentReplies.get(sentReplies.size() - 1);
        }

        public Object getDisconnectedReason() {
            return disconnectedReason.get();
        }

        public boolean isFinished() {
            return finished.get();
        }

        public boolean hasReplied() {
            return !sentReplies.isEmpty();
        }

        public boolean isDisconnected() {
            return disconnectedReason.get() != null;
        }
    }

    /**
     * Creates a dynamic proxy for NeoForge IPayloadContext with recording hooks.
     */
    public static IPayloadContext createPayloadContext(PayloadRecordingContext recordingContext) {
        return (IPayloadContext) Proxy.newProxyInstance(
                StubWorldData.class.getClassLoader(),
                new Class<?>[]{IPayloadContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "reply" -> {
                        recordingContext.sentReplies.add(args[0]);
                        yield null;
                    }
                    case "disconnect" -> {
                        recordingContext.disconnectedReason.set(args[0]);
                        yield null;
                    }
                    case "finishCurrentTask" -> {
                        recordingContext.finished.set(true);
                        yield null;
                    }
                    case "enqueueWork" -> {
                        if (args[0] instanceof Runnable runnable) {
                            runnable.run();
                        }
                        yield null;
                    }
                    case "toString" -> "StubIPayloadContext[replies=" + recordingContext.sentReplies.size() + "]";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> {
                        Class<?> rt = method.getReturnType();
                        if (rt.equals(boolean.class)) yield false;
                        if (rt.equals(int.class)) yield 0;
                        yield null;
                    }
                }
        );
    }

    /**
     * Instantiates an uninitialized ServerPlayer via Unsafe or proxy fallback,
     * allowing test cases to pass a ServerPlayer instance to authoritative broadcasters
     * without starting a real network server.
     */
    public static ServerPlayer createMockServerPlayer(double x, double y, double z, MinecraftServer server) {
        try {
            Field unsafeField = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
            unsafeField.setAccessible(true);
            Object unsafe = unsafeField.get(null);
            Method allocateInstance = unsafe.getClass().getMethod("allocateInstance", Class.class);
            ServerPlayer player = (ServerPlayer) allocateInstance.invoke(unsafe, ServerPlayer.class);

            // Attempt to assign coordinates and server if matching fields exist
            setFieldIfExists(player, "server", server);
            setFieldIfExists(player, "position", new Vec3(x, y, z));
            setFieldIfExists(player, "blockPosition", BlockPos.containing(x, y, z));

            return player;
        } catch (Throwable t) {
            // If Unsafe cannot instantiate on current runtime, throw descriptive exception
            throw new UnsupportedOperationException("Unable to allocate headless ServerPlayer instance: " + t.getMessage(), t);
        }
    }

    private static void setFieldIfExists(Object target, String fieldName, Object value) {
        Class<?> current = target.getClass();
        while (current != null && current != Object.class) {
            try {
                Field f = current.getDeclaredField(fieldName);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (Throwable ignored) {
                return;
            }
        }
    }

    /**
     * Generic dynamic proxy creator for arbitrary interfaces.
     */
    @SuppressWarnings("unchecked")
    public static <T> T createInterfaceProxy(Class<T> interfaceClass, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(
                StubWorldData.class.getClassLoader(),
                new Class<?>[]{interfaceClass},
                handler
        );
    }
}
