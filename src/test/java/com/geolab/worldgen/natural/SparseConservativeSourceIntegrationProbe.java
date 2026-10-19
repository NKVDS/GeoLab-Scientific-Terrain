package com.geolab.worldgen.natural;

import java.lang.reflect.Method;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Read-only localization of the preserved full-support partial-source refusal.
 * Reflection reads the already admitted immutable capability, not a new model. */
public final class SparseConservativeSourceIntegrationProbe {
    private static final long WORK=8_000_000;
    public static void main(String[] args) throws Exception {
        var trace=Class.forName("com.geolab.worldgen.causal.CausalSedimentStockTraceTest");
        var fixtureClass=Class.forName("com.geolab.worldgen.causal.CausalSedimentStockProjectionTest");
        Object declaration=invoke(trace,"declaration");
        Method actual=Arrays.stream(fixtureClass.getDeclaredMethods()).filter(m->m.getName().equals("actual")).findFirst().orElseThrow();
        actual.setAccessible(true);Object fixture=actual.invoke(null,declaration);
        var component=(com.geolab.worldgen.causal.CausalRockComponentCompiler.Program)invoke(fixture,"program");
        var program=component.conservativeSedimentReconstruction(new SparseSedimentStockProjection.Limits(4000,1000,10000,200000,8192,WORK)).requireComplete();
        var policy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
        var footprint=program.prepareFootprint(-64,-64,32,32,new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,WORK),policy).requireComplete();
        var original=footprint.measureSlabs(List.of(new SparseConservativeSedimentStratigraphy.Slab(-10000,1570)),1,WORK);
        if(original.slices().isPresent())throw new AssertionError("Expected preserved original refusal");
        for(boolean boundedMode:new boolean[]{false,true}) {
        long[] work={0};var a=new Arithmetic(policy.maximumRationalBits(),n->{if(n>WORK-work[0])throw new Refusal("WORK_EXHAUSTED");work[0]+=n;},true,false,true);
        var w=new Window(a.of(-64),a.of(-64),a.of(32),a.of(32),a.of(-10000),a.of(1570));
        var groups=(List<?>)field(footprint,"groups");
        var bulk=new TreeMap<Integer,Q>();var solid=new TreeMap<String,Bound>();var mass=new TreeMap<String,Bound>();
        String phase="start";int index=-1,event=-1;String source="NONE";int positive=0;
        Q divisor=a.of(4L*(int)field(footprint,"entries")),se=a.div(a.of(policy.maximumSolidWidthM3()),divisor),me=a.div(a.of(policy.maximumMassWidthKg()),divisor);
        try {
            for(int g=0;g<groups.size();g++) {
                index=g;Object group=groups.get(g);event=((SparseSpatialSedimentStratigraphy.Event)invoke(group,"event")).firstAcceptedTransfer();
                var column=(ColumnGeometry)invoke(group,"geometry");
                phase="column-envelope";if(columnDisjoint(column,w,a))continue;
                phase="exact-column-clipping";var geometry=prepareColumnSlab(expandColumn(column,a),w,a);if(geometry.empty())continue;
                phase="source-moments";
                long before=work[0];
                var admitted=(CompiledSourceGroup)invoke(group,"sources");
                if(boundedMode&&g==125) {
                    System.out.println("BOUNDED_INPUT error="+decimal((Q)field(admitted,"error"))+" sources="+((List<?>)field(admitted,"sources")).size());
                    for(var fan:(List<?>)field(geometry,"fans")) {
                        System.out.println("BOUNDED_FAN area="+decimal((Q)invoke(fan,"area")));
                        for(var point:(List<?>)invoke(fan,"points"))System.out.println("BOUNDED_POINT h="+decimal((Q)invoke(point,"height"))+" c="+decimal((Q)invoke(point,"clipped"))+" basis="+decimal((Q)invoke(point,"a"))+","+decimal((Q)invoke(point,"b"))+","+decimal((Q)invoke(point,"c")));
                    }
                }
                var values=boundedMode?integrateBoundedCompiledGroup(geometry,admitted,policy.maximumDepth(),policy.maximumTerms(),a)
                        :integrateCompiledGroup(geometry,admitted,policy.maximumDepth(),policy.maximumTerms(),a);
                if(boundedMode)System.out.println("BOUNDED_GROUP group="+g+" event="+event+" integration_work="+(work[0]-before)+" work="+work[0]);
                positive++;var ids=(List<?>)invoke(group,"identities");
                for(int i=0;i<values.size();i++) {
                    source=(String)invoke(ids.get(i),"id");String key=event+":"+source;var value=values.get(i);
                    phase="source-solid-aggregation";var sb=value.solid();if(!sb.lower().equals(sb.upper()))sb=a.dyadicEnclosure(sb,se);
                    solid.put(key,solid.getOrDefault(key,Bound.zero()).plus(sb,a));
                    phase="source-mass-aggregation";var mb=value.mass();if(!mb.lower().equals(mb.upper()))mb=a.dyadicEnclosure(mb,me);
                    mass.put(key,mass.getOrDefault(key,Bound.zero()).plus(mb,a));
                }
                phase="event-exact-bulk-aggregation";bulk.put(event,a.add(bulk.getOrDefault(event,ZERO),geometry.bulk()));
            }
            phase="all-event-exact-bulk-aggregation";Q total=ZERO;for(var b:bulk.values())total=a.add(total,b);
            if(!boundedMode)throw new AssertionError("Refusal is after the localized integration stages: "+original.reason());
            System.out.println("BOUNDED_LOCALIZED_COMPLETE work="+work[0]);
        }catch(Refusal failure) {
            System.out.println("CONSERVATIVE_SOURCE_REFUSAL_LOCALIZED bounded="+boundedMode+" phase="+phase+" group="+index+" event="+event+" source="+source+" positive_groups="+positive+" groups="+groups.size()+" reason="+failure.reason+" work="+work[0]+" original_reason="+original.reason()+" original_work="+original.workConsumed()+" bits="+policy.maximumRationalBits()+" same_original_contacts=true production=false");
            failure.printStackTrace(System.out);
            if(!boundedMode&&!failure.reason.equals(original.reason()))throw new AssertionError("Different localized refusal",failure);
        }
        }
        var bounded=footprint.measureSlabsBoundedMoments(List.of(new SparseConservativeSedimentStratigraphy.Slab(-10000,1570)),1,WORK);
        System.out.println("CONSERVATIVE_BOUNDED_SOURCE_PROBE reason="+bounded.reason()+" work="+bounded.workConsumed()+" original_policy=true native=false");
        bounded.requireComplete();
    }
    private static Object invoke(Object owner,String name) throws Exception {
        Class<?> type=owner instanceof Class<?> c?c:owner.getClass();var m=type.getDeclaredMethod(name);m.setAccessible(true);return m.invoke(owner instanceof Class<?>?null:owner);
    }
    private static Object field(Object owner,String name) throws Exception {var f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}
    private static double decimal(Q q){return new java.math.BigDecimal(q.n()).divide(new java.math.BigDecimal(q.d()),java.math.MathContext.DECIMAL64).doubleValue();}
}
