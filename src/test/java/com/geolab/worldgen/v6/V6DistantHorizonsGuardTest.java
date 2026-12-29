package com.geolab.worldgen.v6;

import com.geolab.worldgen.v6.carrier.V6DistantHorizonsGuard;
import java.util.ArrayList;

public final class V6DistantHorizonsGuardTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        if (args.length == 1 && args[0].equals("installed-api")) {
            verifyInstalledApi();
            return;
        }
        var info = new ArrayList<String>();
        var warnings = new ArrayList<String>();
        var adapter = new FakeAdapter();
        var guard = new V6DistantHorizonsGuard(adapter, info::add, warnings::add);
        Object world = new Object();
        guard.update(world, false);
        require(adapter.writes == 0, "ordinary worlds are unchanged");
        adapter.ready = false;
        guard.update(world, true);
        require(!guard.active(), "unready DH retries later");
        adapter.ready = true;
        guard.update(world, true);
        require(guard.active() && adapter.value && adapter.writes == 1, "V6 protection applies");
        guard.update(world, true);
        require(adapter.writes == 1, "no repeated writes");
        guard.update(null, false);
        require(!adapter.value && adapter.writes == 2, "original false restored");
        adapter.value = true;
        guard.update(world, true);
        guard.update(null, false);
        require(adapter.value && adapter.writes == 2, "preexisting true preserved");
        adapter.value = false;
        guard.update(world, true);
        adapter.token = new Object();
        adapter.value = true;
        guard.update(new Object(), false);
        require(adapter.value, "world switch never writes into a different DH world");
        adapter.value = false;
        guard.update(world, true);
        require(adapter.value, "reentry applies again");
        guard.update(null, false);
        require(!adapter.value, "reentry restores again");
        adapter.fail = true;
        guard.update(world, true);
        guard.update(world, true);
        guard.update(null, false);
        guard.update(new Object(), true);
        require(warnings.size() == 1, "API failures report once");
        var absent = new V6DistantHorizonsGuard(null, info::add, warnings::add);
        absent.update(world, true);
        require(!absent.active(), "no DH remains usable");
        require(V6DistantHorizonsGuard.discover(new ClassLoader(null) {}, warnings::add).isEmpty(),
                "absent API discovered without linkage failure");
        require(warnings.size() == 1, "absent DH is silent");
        System.out.println("V6_DH_GUARD_OK lifecycle=10 no_dh=true failure_log_once=true");
    }

    private static void verifyInstalledApi() throws ReflectiveOperationException {
        ClassLoader loader = V6DistantHorizonsGuardTest.class.getClassLoader();
        var warnings = new ArrayList<String>();
        var adapter = V6DistantHorizonsGuard.discover(loader, warnings::add).orElseThrow();
        require(warnings.isEmpty(), "installed public API discovery");
        var delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
        var field = delayed.getField("worldProxy");
        Object prior = field.get(null);
        boolean[] readOnly = {false};
        Object level = java.lang.reflect.Proxy.newProxyInstance(loader,
                new Class<?>[] {Class.forName("com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper")},
                (proxy, method, values) -> null);
        Object proxy = java.lang.reflect.Proxy.newProxyInstance(loader,
                new Class<?>[] {Class.forName("com.seibel.distanthorizons.api.interfaces.world.IDhApiWorldProxy")},
                (self, method, values) -> switch (method.getName()) {
                    case "worldLoaded" -> true;
                    case "getReadOnly" -> readOnly[0];
                    case "getSinglePlayerLevel" -> level;
                    case "setReadOnly" -> { readOnly[0] = (boolean) values[0]; yield null; }
                    default -> null;
                });
        try {
            field.set(null, proxy);
            var guard = new V6DistantHorizonsGuard(adapter, text -> {}, warnings::add);
            guard.update(new Object(), true);
            require(readOnly[0] && guard.active(), "installed API readOnly call");
            guard.update(null, false);
            require(!readOnly[0], "installed API restoration call");
            Class<?> data = Class.forName("com.seibel.distanthorizons.core.util.FullDataPointUtil");
            long encoded = (long) data.getMethod("encode", int.class, int.class, int.class, byte.class, byte.class)
                    .invoke(null, 1, 16, 5000, (byte) 0, (byte) 15);
            int bottom = (int) data.getMethod("getBottomY", long.class).invoke(null, encoded);
            require(bottom == 904, "installed 12-bit relative minY limit");
            require(warnings.isEmpty(), "installed API lifecycle without warnings");
            System.out.println("V6_DH_INSTALLED_API_OK version=3.4.0 api=7.3 reflection=true "
                    + "restoration=true encoded_min_y_5000=" + bottom);
        } finally {
            field.set(null, prior);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class FakeAdapter implements V6DistantHorizonsGuard.Adapter {
        boolean ready = true;
        boolean value;
        boolean fail;
        int writes;
        Object token = new Object();
        @Override public boolean ready() { return ready; }
        @Override public Object worldIdentity() { return token; }
        @Override public boolean readOnly() { return value; }
        @Override public void readOnly(boolean next) throws ReflectiveOperationException {
            if (fail) throw new ReflectiveOperationException("test failure");
            value = next;
            writes++;
        }
    }
}
