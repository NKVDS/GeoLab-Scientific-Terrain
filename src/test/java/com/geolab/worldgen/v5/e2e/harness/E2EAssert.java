package com.geolab.worldgen.v5.e2e.harness;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * High-precision assertion library for E2E tests with structured error tracing.
 */
public final class E2EAssert {
    private static final AtomicLong ASSERTION_COUNTER = new AtomicLong(0);

    private E2EAssert() {
    }

    public static long getAssertionCount() {
        return ASSERTION_COUNTER.get();
    }

    public static void resetAssertionCount() {
        ASSERTION_COUNTER.set(0);
    }

    private static void recordAssertion() {
        ASSERTION_COUNTER.incrementAndGet();
    }

    public static void check(boolean condition, String message) {
        recordAssertion();
        if (!condition) {
            throw new E2EAssertionError(message, Boolean.TRUE, Boolean.FALSE);
        }
    }

    public static void assertTrue(boolean condition, String message) {
        check(condition, message);
    }

    public static void assertFalse(boolean condition, String message) {
        recordAssertion();
        if (condition) {
            throw new E2EAssertionError(message, Boolean.FALSE, Boolean.TRUE);
        }
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        recordAssertion();
        if (!Objects.equals(expected, actual)) {
            throw new E2EAssertionError(message + " [Expected: " + expected + ", Actual: " + actual + "]", expected, actual);
        }
    }

    public static void assertNotEquals(Object unexpected, Object actual, String message) {
        recordAssertion();
        if (Objects.equals(unexpected, actual)) {
            throw new E2EAssertionError(message + " [Unexpected value encountered: " + actual + "]", "not " + unexpected, actual);
        }
    }

    public static void assertEquals(double expected, double actual, double tolerance, String message) {
        assertTolerance(expected, actual, tolerance, message);
    }

    public static void assertTolerance(double expected, double actual, double tolerance, String message) {
        recordAssertion();
        double diff = Math.abs(expected - actual);
        if (diff > tolerance) {
            throw new E2EAssertionError(
                    String.format("%s [Expected: %.6f, Actual: %.6f, Diff: %.6f > Tolerance: %.6f]",
                            message, expected, actual, diff, tolerance),
                    expected, actual);
        }
    }

    public static void assertBetween(double value, double minInclusive, double maxInclusive, String message) {
        recordAssertion();
        if (value < minInclusive || value > maxInclusive) {
            throw new E2EAssertionError(
                    String.format("%s [Value: %.6f out of bounds [%.6f, %.6f]]", message, value, minInclusive, maxInclusive),
                    "[" + minInclusive + ", " + maxInclusive + "]", value);
        }
    }

    public static void assertBetween(int value, int minInclusive, int maxInclusive, String message) {
        recordAssertion();
        if (value < minInclusive || value > maxInclusive) {
            throw new E2EAssertionError(
                    String.format("%s [Value: %d out of bounds [%d, %d]]", message, value, minInclusive, maxInclusive),
                    "[" + minInclusive + ", " + maxInclusive + "]", value);
        }
    }

    public static void assertBetween(long value, long minInclusive, long maxInclusive, String message) {
        recordAssertion();
        if (value < minInclusive || value > maxInclusive) {
            throw new E2EAssertionError(
                    String.format("%s [Value: %d out of bounds [%d, %d]]", message, value, minInclusive, maxInclusive),
                    "[" + minInclusive + ", " + maxInclusive + "]", value);
        }
    }

    public static void assertNotNull(Object value, String message) {
        recordAssertion();
        if (value == null) {
            throw new E2EAssertionError(message + " [Expected non-null value, got null]", "non-null", null);
        }
    }

    public static void assertNull(Object value, String message) {
        recordAssertion();
        if (value != null) {
            throw new E2EAssertionError(message + " [Expected null, got: " + value + "]", null, value);
        }
    }

    public static void assertRejection(Runnable action, String message) {
        recordAssertion();
        try {
            action.run();
        } catch (Throwable expected) {
            return;
        }
        throw new E2EAssertionError("Expected rejection but action completed normally: " + message, "Exception", "none");
    }

    public static void assertRejection(Runnable action, Class<? extends Throwable> expectedType, String message) {
        recordAssertion();
        try {
            action.run();
        } catch (Throwable t) {
            if (expectedType.isInstance(t)) {
                return;
            }
            throw new E2EAssertionError("Expected rejection with " + expectedType.getSimpleName() + " but caught " + t.getClass().getSimpleName() + ": " + message, expectedType.getName(), t.getClass().getName(), t);
        }
        throw new E2EAssertionError("Expected rejection with " + expectedType.getSimpleName() + " but action completed normally: " + message, expectedType.getName(), "none");
    }

    public static void assertSignature(Class<?> clazz, String methodName, Class<?> returnType, Class<?>... parameterTypes) {
        recordAssertion();
        Objects.requireNonNull(clazz, "Target class cannot be null");
        Objects.requireNonNull(methodName, "Method name cannot be null");
        try {
            Method method = clazz.getDeclaredMethod(methodName, parameterTypes);
            if (!returnType.isAssignableFrom(method.getReturnType())) {
                throw new E2EAssertionError(
                        String.format("Method %s.%s return type mismatch: expected %s, found %s",
                                clazz.getSimpleName(), methodName, returnType.getName(), method.getReturnType().getName()),
                        returnType.getName(), method.getReturnType().getName());
            }
        } catch (NoSuchMethodException e) {
            throw new E2EAssertionError(
                    String.format("Method not found: %s.%s(%s)",
                            clazz.getName(), methodName, Arrays.toString(parameterTypes)),
                    methodName, "NoSuchMethodException", e);
        }
    }

    public static void assertField(Class<?> clazz, String fieldName, Class<?> fieldType) {
        recordAssertion();
        Objects.requireNonNull(clazz, "Target class cannot be null");
        Objects.requireNonNull(fieldName, "Field name cannot be null");
        try {
            Field field = clazz.getDeclaredField(fieldName);
            if (!fieldType.isAssignableFrom(field.getType())) {
                throw new E2EAssertionError(
                        String.format("Field %s.%s type mismatch: expected %s, found %s",
                                clazz.getSimpleName(), fieldName, fieldType.getName(), field.getType().getName()),
                        fieldType.getName(), field.getType().getName());
            }
        } catch (NoSuchFieldException e) {
            throw new E2EAssertionError(
                    String.format("Field not found: %s.%s", clazz.getName(), fieldName),
                    fieldName, "NoSuchFieldException", e);
        }
    }

    public static void fail(String message) {
        recordAssertion();
        throw new E2EAssertionError(message);
    }

    public static void fail(String message, Throwable cause) {
        recordAssertion();
        throw new E2EAssertionError(message, cause);
    }

    public static class E2EAssertionError extends AssertionError {
        private final Object expected;
        private final Object actual;

        public E2EAssertionError(String message) {
            super(message);
            this.expected = null;
            this.actual = null;
        }

        public E2EAssertionError(String message, Throwable cause) {
            super(message, cause);
            this.expected = null;
            this.actual = null;
        }

        public E2EAssertionError(String message, Object expected, Object actual) {
            super(message);
            this.expected = expected;
            this.actual = actual;
        }

        public E2EAssertionError(String message, Object expected, Object actual, Throwable cause) {
            super(message, cause);
            this.expected = expected;
            this.actual = actual;
        }

        public Object getExpected() {
            return expected;
        }

        public Object getActual() {
            return actual;
        }
    }
}
