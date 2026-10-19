package com.geolab.worldgen.performance;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.natural.NaturalMetrePlanSource;
import com.geolab.worldgen.natural.RegionalAlpinePlanSource;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Actual default source cancellation, including a waiting reader and retry after cancellation. */
public final class RegionalPreparationCancellationTest {
    public static void main(String[] args) throws Exception {
        var defaults=NaturalExtensionRegistry.defaults();
        var options=ScientificGenerationOptions.regionalAlpineMaterials(defaults.naturalSelections(),defaults.definitionsFingerprint());
        var source=new RegionalAlpinePlanSource(options);
        var field=RegionalAlpinePlanSource.class.getDeclaredField("flights");field.setAccessible(true);
        var cache=RegionalAlpinePlanSource.class.getDeclaredField("cached");cache.setAccessible(true);
        try(var executor=Executors.newFixedThreadPool(2)) {
            for(int attempt=0;attempt<2;attempt++) {
                var ownerCancelled=new AtomicBoolean();
                var owner=executor.submit(()->expectCancelled(()->PlanningCancellation.run(ownerCancelled::get,
                        () -> source.diagnose(73,new NaturalMetrePlanSource.RegionKey(0,0)))));
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
                while(flights(source,field)!=1) {
                    if(System.nanoTime()>deadline)throw new AssertionError("Planning did not claim one source flight");
                    Thread.sleep(5);
                }
                var readerCancelled=new AtomicBoolean();
                var reader=executor.submit(()->expectCancelled(()->PlanningCancellation.run(readerCancelled::get,
                        () -> source.diagnose(73,new NaturalMetrePlanSource.RegionKey(0,0)))));
                Thread.sleep(50);readerCancelled.set(true);reader.get(2,TimeUnit.SECONDS);
                if(flights(source,field)!=1||owner.isDone())throw new AssertionError("Cancelling a waiter cancelled its owner");
                ownerCancelled.set(true);owner.get(2,TimeUnit.SECONDS);
                if(flights(source,field)!=0||cache.get(source)!=null)throw new AssertionError("Cancelled result retained/poisoned source");
            }
        }
        System.out.println("REGIONAL_PREPARATION_CANCELLATION_OK actual_default_source=true reader_isolated=true retry=true published=false");
    }
    private static int flights(RegionalAlpinePlanSource source,java.lang.reflect.Field field) throws Exception {
        synchronized(source){return ((Map<?,?>)field.get(source)).size();}
    }
    private static void expectCancelled(Runnable work) {
        try {work.run();throw new AssertionError("Expected cooperative cancellation");}
        catch(PlanningCancellation.Cancelled expected) {}
    }
}
