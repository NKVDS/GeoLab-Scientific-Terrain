package com.geolab.worldgen.performance;

import com.geolab.worldgen.natural.NaturalTerrainField;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PlanningCancellationTest {
    public static void main(String[] args) throws Exception {
        PlanningCancellation.checkpoint();
        if(PlanningCancellation.run(()->false,()->7)!=7)throw new AssertionError("Unexpected result");
        cancelled(()->PlanningCancellation.run(()->true,()->7));
        PlanningCancellation.checkpoint();
        cancelled(()->PlanningCancellation.run(()->true,()->PlanningCancellation.run(()->false,()->7)));
        PlanningCancellation.checkpoint();
        var requested=new AtomicBoolean();var started=new CountDownLatch(1);
        try(var executor=Executors.newSingleThreadExecutor()) {
            var future=executor.submit(()->{
                cancelled(()->PlanningCancellation.run(requested::get,()->{
                    var field=new NaturalTerrainField(73);started.countDown();
                    for(int i=0;i<Integer.MAX_VALUE;i++) {
                        try {field.at(i%1024,i/1024);}
                        catch(IllegalArgumentException|IllegalStateException rejectedProposal) {
                            throw new AssertionError("Cancellation swallowed by proposal rejection",rejectedProposal);
                        }
                    }
                    return 1;
                }));
                PlanningCancellation.checkpoint();
                return "worker cleared";
            });
            if(!started.await(2,TimeUnit.SECONDS))throw new AssertionError("Worker never started");
            PlanningCancellation.checkpoint();requested.set(true);
            if(!future.get(2,TimeUnit.SECONDS).equals("worker cleared"))throw new AssertionError("Worker not cleared");
            if(executor.submit(()->PlanningCancellation.run(()->false,()->42)).get()!=42)throw new AssertionError("Next creation poisoned");
        }
        var domainCancelled=new AtomicBoolean();var domainStarted=new CountDownLatch(1);
        var domain=PlanningCancellation.run(domainCancelled::get,()->RegionalPlanningWork.submit(()->{
            domainStarted.countDown();var field=new NaturalTerrainField(74);
            for(int i=0;i<Integer.MAX_VALUE;i++)field.at(i%512,i/512);
            return 1;
        }));
        if(!domainStarted.await(2,TimeUnit.SECONDS))throw new AssertionError("Domain worker not started");
        domainCancelled.set(true);
        expectFutureCancelled(domain);
        if(RegionalPlanningWork.await(RegionalPlanningWork.submit(()->42))!=42)throw new AssertionError("Domain worker poisoned");
        System.out.println("PLANNING_CANCELLATION_TEST_OK active_thread_stop=true isolated=true next_work=true");
    }
    private static void expectFutureCancelled(java.util.concurrent.CompletableFuture<?> future) throws Exception {
        try {future.get(2,TimeUnit.SECONDS);throw new AssertionError("Domain cancellation not propagated");}
        catch(java.util.concurrent.ExecutionException failure) {
            if(!(failure.getCause() instanceof PlanningCancellation.Cancelled))throw failure;
        }
    }
    private static void cancelled(Runnable work) {
        try {work.run();throw new AssertionError("Expected cancellation");}
        catch(PlanningCancellation.Cancelled expected) {}
    }
}
