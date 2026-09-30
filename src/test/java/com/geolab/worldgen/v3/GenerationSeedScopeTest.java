package com.geolab.worldgen.v3;

public final class GenerationSeedScopeTest {
    public static void main(String[] args){
        if(GenerationSeedScope.current().isPresent())throw new AssertionError("leaked initial seed");
        long a=GenerationSeedScope.withSeed(17,()->{
            if(GenerationSeedScope.require()!=17)throw new AssertionError();
            try{GenerationSeedScope.withSeed(23,()->{if(GenerationSeedScope.require()!=23)throw new AssertionError();throw new IllegalArgumentException("fixture");});}
            catch(IllegalArgumentException expected){}
            return GenerationSeedScope.require();
        });
        if(a!=17||GenerationSeedScope.current().isPresent())throw new AssertionError("seed scope restoration failed");
        try{GenerationSeedScope.require();throw new AssertionError("missing seed accepted");}catch(IllegalStateException expected){}
        System.out.println("GENERATION_SEED_SCOPE_TEST_OK");
    }
}
