package com.geolab.worldgen.v5;

public final class S2SeededRunoffTalusTest {
    private static int checks;

    public static void main(String[]args) {
        int seed=73,gx=-32,gz=0;
        var field=new S2InheritedRelief(seed);var material=new S2InheritedRockMass(seed);
        var frozen=new S2TalusRedistribution(new S2DrySlabHistory(field,
                new S2RunoffHistory(new S2RockfallHistory(field)),material));
        var v13=new S2BedrockRunoffHistory(frozen,field,material,true);
        var v14=new S2BedrockRunoffHistory(frozen,field,material,true,true);

        var repeatField=new S2InheritedRelief(seed);var repeatMaterial=new S2InheritedRockMass(seed);
        var repeatFrozen=new S2TalusRedistribution(new S2DrySlabHistory(repeatField,
                new S2RunoffHistory(new S2RockfallHistory(repeatField)),repeatMaterial));
        var repeatV13=new S2BedrockRunoffHistory(repeatFrozen,repeatField,repeatMaterial,true);

        int samples=0,changed=0,blockTopChanged=0,bedrockRaised=0;
        for(int z=gz*4;z<(gz+16)*4;z++)for(int x=gx*4;x<(gx+16)*4;x++) {
            var old=v13.sample(x,z);var again=repeatV13.sample(x,z);var current=v14.sample(x,z);
            check(old.equals(again),"explicit v13 path is reproducible");
            if(current.bedrockY()>old.bedrockY()+1e-12)bedrockRaised++;
            if(current.rockTop()!=old.rockTop()||current.surfaceTop()!=old.surfaceTop()
                    ||current.bedrockY()!=old.bedrockY()||current.coverMetres()!=old.coverMetres())changed++;
            if(current.rockTop()!=old.rockTop()||current.surfaceTop()!=old.surfaceTop())blockTopChanged++;
            samples++;
        }
        check(changed>0,"v14 changes at least one integer world column");
        check(blockTopChanged>0,"v14 changes at least one projected block column");
        check(bedrockRaised==0,"post-runoff talus never raises bedrock");

        var snow=new S2AlpineSnowHistory(seed,v14::sampleSupport);
        int snowSamples=0;
        for(int z=gz*4;z<=gz*4+64;z+=16)for(int x=gx*4;x<=gx*4+64;x+=16) {
            check(snow.sample(x,z).terrain().equals(v14.sample(x,z)),"snow reads v14 surface");
            snowSamples++;
        }
        System.out.println("S2SeededRunoffTalusTest checks="+checks+" seed="+seed+" grid="+gx+","+gz
                +" sampled_columns="+samples+" changed_columns="+changed
                +" changed_block_columns="+blockTopChanged
                +" bedrock_raised="+bedrockRaised+" snow_samples="+snowSamples);
    }

    private static void check(boolean ok,String why) {
        checks++;if(!ok)throw new AssertionError(why);
    }
}
