package com.geolab.worldgen.performance;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Scoped to the requesting thread; cancellation is not a rejected scientific proposal. */
public final class PlanningCancellation {
    private static final ThreadLocal<BooleanSupplier> CURRENT=new ThreadLocal<>();
    private PlanningCancellation() {}

    public static final class Cancelled extends RuntimeException {
        private Cancelled(){super("Scientific terrain planning cancelled");}
    }

    public static void checkpoint() {
        var requested=CURRENT.get();
        if(requested!=null&&requested.getAsBoolean())throw new Cancelled();
    }

    public static <T> T run(BooleanSupplier requested,Supplier<T> work) {
        Objects.requireNonNull(requested);Objects.requireNonNull(work);
        var previous=CURRENT.get();
        CURRENT.set(previous==null?requested:()->previous.getAsBoolean()||requested.getAsBoolean());
        try {checkpoint();T result=work.get();checkpoint();return result;}
        finally {if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
    }
    public static BooleanSupplier capture() {
        var current=CURRENT.get();return current==null?()->false:current;
    }
    public static void rethrowIfCancelled(RuntimeException failure) {
        if(failure instanceof Cancelled)throw failure;
    }
}
