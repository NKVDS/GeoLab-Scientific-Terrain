package com.geolab.worldgen.v3;

import java.util.OptionalLong;
import java.util.function.Supplier;

/** Synchronous RandomState initialization scope; nested calls and exceptions restore the prior seed. */
public final class GenerationSeedScope {
    private static final ThreadLocal<Long> SEED=new ThreadLocal<>();
    private GenerationSeedScope(){}
    public static OptionalLong current(){Long seed=SEED.get();return seed==null?OptionalLong.empty():OptionalLong.of(seed);}
    public static long require(){return current().orElseThrow(()->new IllegalStateException("Scientific terrain initialized without actual world seed"));}
    public static <T>T withSeed(long seed,Supplier<T> action){Long old=SEED.get();SEED.set(seed);try{return action.get();}finally{if(old==null)SEED.remove();else SEED.set(old);}}
}
