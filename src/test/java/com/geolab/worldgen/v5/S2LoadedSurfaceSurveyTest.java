package com.geolab.worldgen.v5;

import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.v5.S2LoadedSurfaceSurvey.*;

public final class S2LoadedSurfaceSurveyTest {
    private static int checks;
    public static void main(String[] args) {
        var reads = new HashSet<String>();
        var result = survey(-17, -33, (x,z) -> {
            check(reads.add(x+":"+z), "no repeated samples");
            if (x < -17) return null;
            Kind kind = x == -17 ? Kind.ROCK : x == -9 ? Kind.DEBRIS : Kind.SNOW;
            return new Surface(90 + (x + 17), kind);
        });
        check(reads.size() == 81 && result.loaded() == 45 && result.unavailable() == 36, "fixed bounded loaded survey");
        check(result.points().size() == 3, "all actual surface kinds observed");
        check(result.points().get(0).equals(new Point(-17,90,-33,Kind.ROCK,0)), "nearest rock in negative coordinates");
        check(result.points().get(1).equals(new Point(-9,98,-33,Kind.DEBRIS,64)), "nearest debris");
        check(result.points().get(2).equals(new Point(-1,106,-33,Kind.SNOW,256)), "nearest snow");
        var tie = survey(0,0,(x,z)-> x==0 && Math.abs(z)==8 ? new Surface(100,Kind.SNOW) : null);
        check(tie.points().getFirst().z()==-8, "deterministic equal-distance tie");
        check(survey(0,0,(x,z)->null).points().isEmpty(), "unloaded is not invented terrain");
        check(survey(0,0,(x,z)->new Surface(100,Kind.OTHER)).other()==81, "structures/water excluded");
        var count = new AtomicInteger();
        var surface = top(-64,319,y->{count.incrementAndGet();return y==300 ? Kind.OTHER : y<=100 ? Kind.ROCK : Kind.EMPTY;});
        check(surface.equals(new Surface(300,Kind.OTHER)) && count.get()==20, "highest obstruction hides underlying rock");
        count.set(0);
        surface=top(-64,319,y->{count.incrementAndGet();return Kind.EMPTY;});
        check(surface.kind()==Kind.EMPTY && count.get()==384, "empty scan bounded");
        check(top(-64,319,y->y==101?Kind.SNOW:y<=100?Kind.DEBRIS:Kind.EMPTY).kind()==Kind.SNOW,
                "snow-covered debris is snow surface");
        try {survey(Integer.MIN_VALUE,0,(x,z)->{throw new AssertionError("out of bounds read");});throw new AssertionError("bounds accepted");}
        catch(IllegalArgumentException expected){checks++;}
        try {top(-64,320,y->{throw new AssertionError("oversize read");});throw new AssertionError("oversize accepted");}
        catch(IllegalArgumentException expected){checks++;}
        System.out.println("S2LoadedSurfaceSurveyTest checks="+checks+" max_samples=81 max_block_reads=31104 minecraft_tested=false");
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
