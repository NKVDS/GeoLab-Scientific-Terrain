package com.geolab.worldgen.v5.dag.ops;

import java.util.function.IntBinaryOperator;

final class LocalPeakCrownTest {
    static void verify() {
        IntBinaryOperator twin = (x,z)->Math.max(cone(x,z,0,100), cone(x,z,14,98));
        var unequal=LocalPeakCrown.at(0,0,twin,()->{}).orElseThrow();
        check(unequal.summits().size()==2 && unequal.summits().getFirst().summit().solidTopY()==100,
                "two independent summits");
        var lower=unequal.summits().get(1);
        check(unequal.matches("double_peak") && unequal.matches("main_secondary_peak"),"independent structure keys");
        check(lower.summit().x()==14 && lower.summit().solidTopY()==98
                && lower.mergeSaddle().orElseThrow().solidTopY()==92, "true lower summit and key saddle");
        check(LocalPeakCrown.at(14,0,twin,()->{}).isEmpty(),"secondary cannot stand in for group maximum");
        var equal=LocalPeakCrown.at(0,0,(x,z)->Math.max(cone(x,z,0,100),cone(x,z,20,100)),()->{}).orElseThrow();
        check(equal.summits().size()==2 && equal.describe().contains("等高峰"),"equal distinct tops");
        check(equal.matches("double_peak") && !equal.matches("main_secondary_peak"), "equal top query");
        var shallow=LocalPeakCrown.at(0,0,(x,z)->Math.max(cone(x,z,0,100),cone(x,z,4,100)),()->{}).orElseThrow();
        check(shallow.summits().size()==1,"two metre saddle below resolution");
        var separate=LocalPeakCrown.at(0,0,(x,z)->Math.max(cone(x,z,0,100),cone(x,z,40,105)),()->{}).orElseThrow();
        check(separate.summits().size()==1,"unconnected neighbour not in crown");
        check(LocalPeakCrown.at(0,0,(x,z)->Math.min(100,cone(x,z,0,105)),()->{}).orElseThrow()
                .summits().size()==1,"flat plateau counted only once");
        check(LocalPeakCrown.at(0,0,(x,z)->100-Math.abs(z),()->{}).isEmpty(),"open crest");
        IntBinaryOperator three=(x,z)->Math.max(cone(x,z,0,100),
                Math.max(cone(x,z,13,99),cone(x,z,29,98)));
        var row=LocalPeakCrown.at(0,0,three,()->{}).orElseThrow();
        IntBinaryOperator uncut=(x,z)->Math.max(three.applyAsInt(x,z),
                98-Math.abs(z)-Math.max(0,Math.max(-x,x-29)));
        check(ToothedCrown.measure(row,three,uncut,()->{}).orElseThrow().deepened()==2,"irregular teeth");
        check(ToothedCrown.measure(row,three,three,()->{}).isEmpty(),"inherited teeth");
        check(ToothedCrown.measure(row,three,(x,z)->three.applyAsInt(x,z)+4,()->{}).isEmpty(),"uniform lowering");
        check(ToothedCrown.measure(row,three,(x,z)->x<=13 ? uncut.applyAsInt(x,z) : three.applyAsInt(x,z),
                ()->{}).isEmpty(),"erosion of one saddle must not certify two notches");
        check(ToothedCrown.measure(unequal,twin,uncut,()->{}).isEmpty(),"double peak is not a tooth row");
        IntBinaryOperator triangular = (x,z)->Math.max(twin.applyAsInt(x,z), 99-Math.abs(x-6)-Math.abs(z-12));
        var cluster=LocalPeakCrown.at(0,0,triangular,()->{}).orElseThrow();
        check(cluster.summits().size()==3 && ToothedCrown.measure(cluster,triangular,(x,z)->105,()->{}).isEmpty(),
                "three summits in a compact triangle");
        IntBinaryOperator detour = (x,z) -> detour(x,z,92);
        var detoured=LocalPeakCrown.at(0,0,detour,()->{}).orElseThrow();
        check(detoured.summits().size()==3 && ToothedCrown.hasToothRow(detoured)
                        && ToothedCrown.measure(detoured,detour,(x,z)->detour(x,z,95),()->{}).isEmpty(),
                "joining at one off-axis junction is not a row of adjacent saddles");
        verifyErodedSummits();
        System.out.println("LOCAL_PEAK_CROWN_OK");
    }

    private static int detour(int x, int z, int junction) {
        if (z == 0 && (x == 0 || x == 16 || x == 32)) return 100 - x / 16;
        if (z > 0 && z < 10 && (x == 0 || x == 16 || x == 32)) return 97;
        if (z == 10 && x >= 0 && x <= 32) return junction;
        return 80;
    }

    private static void verifyErodedSummits() {
        IntBinaryOperator control = (x,z)->110-(int)Math.floor(Math.hypot(x,z)*.75);
        IntBinaryOperator truncated = (x,z)->Math.min(control.applyAsInt(x,z),100);
        IntBinaryOperator blunt = (x,z)->Math.min(control.applyAsInt(x,z),
                100-(int)Math.floor(Math.max(0,Math.hypot(x,z)-4)/3));
        check(ErodedSummit.cap(0,0,control,truncated,10,()->{}).orElseThrow().key().equals(ErodedSummit.TRUNCATED),
                "eroded cap with perimeter breaks");
        check(ErodedSummit.cap(0,0,control,blunt,10,()->{}).orElseThrow().key().equals(ErodedSummit.BLUNT),
                "eroded cap with gradual margins");
        check(ErodedSummit.cap(0,0,truncated,truncated,10,()->{}).isEmpty(),"inherited flat must not count as excavation");
        check(ErodedSummit.cap(0,0,control,truncated,0,()->{}).isEmpty(),"rock removal alone does not attribute ice");
        var slab = ErodedSummit.slabCap(0,0,control,truncated,10,()->{}).orElseThrow();
        check(slab.key().equals(ErodedSummit.TRUNCATED) && slab.process() == ErodedSummit.Process.SHALLOW_SLAB,
                "summit truncation attributed to a recorded rock slab on the paired surface");
        check(ErodedSummit.slabCap(0,0,control,truncated,0,()->{}).isEmpty(),"no accepted slab source");
        check(ErodedSummit.slabCap(0,0,truncated,truncated,10,()->{}).isEmpty(),"a slab receipt without crown change");
        check(ErodedSummit.cap(0,0,control,(x,z)->control.applyAsInt(x,z)-10,10,()->{}).isEmpty(),"uniform lowering");

        IntBinaryOperator through = (x,z)->Math.abs(z)>2 ? control.applyAsInt(x,z)
                : Math.min(control.applyAsInt(x,z),96-Math.abs(x)/3);
        check(ErodedSummit.breach(0,0,control,through,14,()->{}).isPresent(),"two open sides through the old crown");
        check(ErodedSummit.breach(0,0,control,(x,z)->x<0 ? control.applyAsInt(x,z) : through.applyAsInt(x,z),
                14,()->{}).isEmpty(),"one-sided gully is not a breached crown");
        check(ErodedSummit.breach(0,0,through,through,14,()->{}).isEmpty(),"inherited pass");
        check(ErodedSummit.breach(0,0,control,truncated,10,()->{}).isEmpty(),"flattened cap without higher flanks");
    }
    private static int cone(int x,int z,int center,int y) { return y-Math.abs(x-center)-Math.abs(z); }
    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }
}
