package com.geolab.worldgen.v6.carrier;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Consumer;

/** Temporary world-local protection for the verified DH 3.4.0 12-bit LOD format. */
public final class V6DistantHorizonsGuard {
    public interface Adapter {
        boolean ready() throws ReflectiveOperationException;
        Object worldIdentity() throws ReflectiveOperationException;
        boolean readOnly() throws ReflectiveOperationException;
        void readOnly(boolean value) throws ReflectiveOperationException;
    }

    private final Adapter adapter;
    private final Consumer<String> info;
    private final Consumer<String> warning;
    private Object world;
    private boolean acquired;
    private boolean previousReadOnly;
    private Object acquiredWorld;
    private boolean failed;
    private boolean failureReported;

    public V6DistantHorizonsGuard(Adapter adapter, Consumer<String> info, Consumer<String> warning) {
        this.adapter = adapter;
        this.info = info;
        this.warning = warning;
    }

    public synchronized void update(Object currentWorld, boolean scientificWorld) {
        if (world != currentWorld) {
            release();
            world = currentWorld;
            failed = false;
        }
        if (adapter == null || currentWorld == null || !scientificWorld || failed) {
            if (!scientificWorld) release();
            return;
        }
        if (acquired) return;
        try {
            if (!adapter.ready()) return;
            previousReadOnly = adapter.readOnly();
            acquiredWorld = adapter.worldIdentity();
            if (!previousReadOnly) adapter.readOnly(true);
            acquired = true;
            info.accept("GeoLab temporarily pauses new Distant Horizons LOD imports and generation "
                    + "for this world. DH 3.4.0 uses 12-bit LOD heights, while this world has 8192 blocks. "
                    + "Existing rendering remains enabled. Already-running DH tasks cannot be cancelled by this API.");
        } catch (ReflectiveOperationException | RuntimeException exception) {
            fail(exception);
        }
    }

    private void release() {
        if (!acquired) return;
        try {
            if (!previousReadOnly && adapter.ready() && adapter.worldIdentity() == acquiredWorld
                    && adapter.readOnly()) adapter.readOnly(false);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            fail(exception);
        } finally {
            acquired = false;
            acquiredWorld = null;
        }
    }

    private void fail(Exception exception) {
        failed = true;
        if (!failureReported) {
            failureReported = true;
            Throwable cause = exception instanceof InvocationTargetException invocation
                    ? invocation.getTargetException() : exception;
            warning.accept("GeoLab V6 could not apply or restore Distant Horizons temporary protection. "
                    + "No DH configuration file was changed. " + cause.getClass().getSimpleName()
                    + ": " + cause.getMessage());
        }
    }

    public synchronized boolean active() {
        return acquired;
    }

    public static Optional<Adapter> discover(ClassLoader loader, Consumer<String> warning) {
        try {
            Class<?> api = Class.forName("com.seibel.distanthorizons.api.DhApi", false, loader);
            String version = (String) api.getMethod("getModVersion").invoke(null);
            int major = (int) api.getMethod("getApiMajorVersion").invoke(null);
            int minor = (int) api.getMethod("getApiMinorVersion").invoke(null);
            if (!"3.4.0".equals(version) || major != 7 || minor != 3) {
                warning.accept("GeoLab V6 DH compatibility has only been verified for DH 3.4.0 / API 7.3. "
                        + "Detected " + version + " / " + major + "." + minor
                        + "; temporary protection was not applied.");
                return Optional.empty();
            }
            Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed", false, loader);
            var proxy = delayed.getField("worldProxy");
            Class<?> worldApi = Class.forName(
                    "com.seibel.distanthorizons.api.interfaces.world.IDhApiWorldProxy", false, loader);
            Method loaded = worldApi.getMethod("worldLoaded");
            Method level = worldApi.getMethod("getSinglePlayerLevel");
            Method read = worldApi.getMethod("getReadOnly");
            Method write = worldApi.getMethod("setReadOnly", boolean.class);
            return Optional.of(new Adapter() {
                @Override public boolean ready() throws ReflectiveOperationException {
                    Object current = proxy.get(null);
                    return current != null && (boolean) loaded.invoke(current);
                }
                @Override public Object worldIdentity() throws ReflectiveOperationException {
                    return level.invoke(proxy.get(null));
                }
                @Override public boolean readOnly() throws ReflectiveOperationException {
                    return (boolean) read.invoke(proxy.get(null));
                }
                @Override public void readOnly(boolean value) throws ReflectiveOperationException {
                    write.invoke(proxy.get(null), value);
                }
            });
        } catch (ClassNotFoundException exception) {
            return Optional.empty();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            warning.accept("GeoLab V6 could not initialize optional Distant Horizons protection. "
                    + "No DH configuration file was changed. " + exception.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
