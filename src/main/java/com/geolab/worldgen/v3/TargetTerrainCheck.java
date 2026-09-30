package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Bounded occupancy witnesses, not a full landform reconstruction or edit repair. */
public final class TargetTerrainCheck {
    public enum State { SOLID, AIR, WATER, ICE, SNOW, OTHER }
    public record Witness(int x,int y,int z,State expected,boolean allowSnow) {
        public Witness {
            Objects.requireNonNull(expected);
            if(allowSnow&&expected!=State.AIR)throw new IllegalArgumentException("Snow only over planned air");
        }
    }
    public record Result(boolean matches,int checked,Witness mismatch,State actual) {}
    public static final int MAX_WITNESSES=160;
    private TargetTerrainCheck() {}
    public static Result verify(List<Witness> witnesses,Function<Witness,State> blocks) {
        witnesses=List.copyOf(witnesses);
        if(witnesses.isEmpty()||witnesses.size()>MAX_WITNESSES)throw new IllegalArgumentException("Unbounded/empty target witnesses");
        int checked=0;
        for(var w:witnesses){
            State actual=Objects.requireNonNull(blocks.apply(w));checked++;
            if(actual!=w.expected()&&!(w.allowSnow()&&actual==State.SNOW))return new Result(false,checked,w,actual);
        }
        return new Result(true,checked,null,null);
    }
}
