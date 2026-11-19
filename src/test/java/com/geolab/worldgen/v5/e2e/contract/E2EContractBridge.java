package com.geolab.worldgen.v5.e2e.contract;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Dynamic reflection-backed bridge to Batch 3 interfaces and classes.
 * Ensures tests can run and compile unconditionally even before all implementation
 * classes are merged.
 */
public final class E2EContractBridge {
    public static final String FQCN_PLANETARY_COORDINATE_SYSTEM = "com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem";
    public static final String FQCN_L7_CLIMATE_FIELDS = "com.geolab.worldgen.v5.climate.L7ClimateFields";
    public static final String FQCN_TRICELL_CIRCULATION = "com.geolab.worldgen.v5.climate.TriCellAtmosphericCirculation";
    public static final String FQCN_ROSSBY_WAVE = "com.geolab.worldgen.v5.climate.RossbyWavePerturbation";
    public static final String FQCN_ELEVATION_MATRIX = "com.geolab.worldgen.v5.climate.ElevationMappingMatrix";
    public static final String FQCN_S2_WORLD_NBT = "com.geolab.worldgen.v5.S2WorldNbt";
    public static final String FQCN_S2_WORLD_NBT_IDENTITY = "com.geolab.worldgen.v5.S2WorldNbt$Identity";
    public static final String FQCN_CLIMATE_DRAFT = "com.geolab.client.ClimateTerrainDecisionDraft";
    public static final String FQCN_PRESET_SCREEN = "com.geolab.client.ScientificTerrainPresetScreen";
    public static final String FQCN_PLANET_PAYLOAD = "com.geolab.network.PlanetPositionPayload";
    public static final String FQCN_PLANET_BROADCASTER = "com.geolab.server.PlanetPositionBroadcaster";
    public static final String FQCN_PLANET_BANNER_OVERLAY = "com.geolab.client.PlanetBannerOverlay";

    private static final List<String> ALL_CONTRACT_CLASSES = List.of(
            FQCN_PLANETARY_COORDINATE_SYSTEM,
            FQCN_L7_CLIMATE_FIELDS,
            FQCN_TRICELL_CIRCULATION,
            FQCN_ROSSBY_WAVE,
            FQCN_ELEVATION_MATRIX,
            FQCN_S2_WORLD_NBT_IDENTITY,
            FQCN_CLIMATE_DRAFT,
            FQCN_PRESET_SCREEN,
            FQCN_PLANET_PAYLOAD,
            FQCN_PLANET_BROADCASTER,
            FQCN_PLANET_BANNER_OVERLAY
    );

    private static final PlanetaryContract PLANETARY_INSTANCE = new PlanetaryContract();
    private static final UIWizardContract UI_WIZARD_INSTANCE = new UIWizardContract();
    private static final NetworkBannerContract NETWORK_BANNER_INSTANCE = new NetworkBannerContract();

    private E2EContractBridge() {
    }

    public static PlanetaryContract planetary() {
        return PLANETARY_INSTANCE;
    }

    public static UIWizardContract uiWizard() {
        return UI_WIZARD_INSTANCE;
    }

    public static NetworkBannerContract networkBanner() {
        return NETWORK_BANNER_INSTANCE;
    }

    /**
     * Checks if a class is present on the current classloader.
     */
    public static boolean isClassAvailable(String fqcn) {
        try {
            Class.forName(fqcn, false, E2EContractBridge.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            return false;
        }
    }

    /**
     * Returns the Class object or Optional.empty() if missing.
     */
    public static Optional<Class<?>> findClass(String fqcn) {
        try {
            return Optional.of(Class.forName(fqcn, false, E2EContractBridge.class.getClassLoader()));
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            return Optional.empty();
        }
    }

    /**
     * Returns the Class object or throws ContractUnimplementedException if missing.
     */
    public static Class<?> requireClass(String fqcn) {
        try {
            return Class.forName(fqcn, false, E2EContractBridge.class.getClassLoader());
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            throw new ContractUnimplementedException(fqcn, "class definition", e);
        }
    }

    /**
     * Status of all Batch 3 contract classes.
     */
    public static Map<String, Boolean> checkAllContractStatus() {
        Map<String, Boolean> statusMap = new LinkedHashMap<>();
        for (String fqcn : ALL_CONTRACT_CLASSES) {
            statusMap.put(fqcn, isClassAvailable(fqcn));
        }
        return statusMap;
    }

    /**
     * Invokes a static method via reflection with clean unwrapped exceptions.
     */
    public static Object invokeStatic(Class<?> clazz, String methodName, Class<?>[] paramTypes, Object... args) {
        try {
            Method m = clazz.getDeclaredMethod(methodName, paramTypes);
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (NoSuchMethodException e) {
            throw new ContractUnimplementedException(clazz.getName(), methodName + "(" + Arrays.toString(paramTypes) + ")", e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) throw re;
            if (cause instanceof Error err) throw err;
            throw new RuntimeException("Underlying exception from " + clazz.getSimpleName() + "." + methodName, cause);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Access denied calling " + clazz.getSimpleName() + "." + methodName, e);
        }
    }

    /**
     * Invokes an instance method via reflection with clean unwrapped exceptions.
     */
    public static Object invokeInstance(Object instance, String methodName, Class<?>[] paramTypes, Object... args) {
        Objects.requireNonNull(instance, "Instance cannot be null for invokeInstance");
        Class<?> clazz = instance.getClass();
        try {
            Method m = findMethodHierarchy(clazz, methodName, paramTypes);
            if (m == null) {
                throw new NoSuchMethodException(clazz.getName() + "." + methodName);
            }
            m.setAccessible(true);
            return m.invoke(instance, args);
        } catch (NoSuchMethodException e) {
            throw new ContractUnimplementedException(clazz.getName(), methodName, e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) throw re;
            if (cause instanceof Error err) throw err;
            throw new RuntimeException("Underlying exception from " + clazz.getSimpleName() + "." + methodName, cause);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Access denied calling " + clazz.getSimpleName() + "." + methodName, e);
        }
    }

    private static Method findMethodHierarchy(Class<?> clazz, String methodName, Class<?>[] paramTypes) {
        Class<?> curr = clazz;
        while (curr != null && curr != Object.class) {
            try {
                return curr.getDeclaredMethod(methodName, paramTypes);
            } catch (NoSuchMethodException ignored) {
                curr = curr.getSuperclass();
            }
        }
        for (Class<?> iface : clazz.getInterfaces()) {
            try {
                return iface.getMethod(methodName, paramTypes);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    /**
     * Instantiates a class with given constructor argument types.
     */
    public static Object instantiate(Class<?> clazz, Class<?>[] paramTypes, Object... args) {
        try {
            Constructor<?> ctor = clazz.getDeclaredConstructor(paramTypes);
            ctor.setAccessible(true);
            return ctor.newInstance(args);
        } catch (NoSuchMethodException e) {
            throw new ContractUnimplementedException(clazz.getName(), "constructor(" + Arrays.toString(paramTypes) + ")", e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) throw re;
            if (cause instanceof Error err) throw err;
            throw new RuntimeException("Constructor threw exception in " + clazz.getSimpleName(), cause);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Failed to instantiate " + clazz.getName(), e);
        }
    }

    /**
     * Reads a static or instance field safely.
     */
    public static Object getField(Object targetOrClass, String fieldName) {
        Class<?> clazz = (targetOrClass instanceof Class<?> c) ? c : targetOrClass.getClass();
        Object instance = (targetOrClass instanceof Class<?>) ? null : targetOrClass;
        Class<?> curr = clazz;
        while (curr != null && curr != Object.class) {
            try {
                Field f = curr.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f.get(instance);
            } catch (NoSuchFieldException ignored) {
                curr = curr.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new RuntimeException("Cannot access field " + fieldName + " on " + clazz.getName(), e);
            }
        }
        throw new ContractUnimplementedException(clazz.getName(), "field: " + fieldName);
    }
}
