package com.geolab.worldgen.v5;

public final class S2SeededMaterialAwareRunoffTest {
    private static int checks;
    public static void main(String[]args) {
        int allChanged=0,allIntegerChanged=0,nonUnitMaterial=0;
        for(var witness:new int[][]{{0,-64,-16},{73,-32,0},{74,-32,64},{73,96,96}}) {
            int seed=witness[0],minX=witness[1]*4,minZ=witness[2]*4;
            var field=new S2InheritedRelief(seed);var material=new S2InheritedRockMass(seed);
            var source=new S2TalusRedistribution(new S2DrySlabHistory(field,
                    new S2RunoffHistory(new S2RockfallHistory(field)),material));
            var v14=new S2BedrockRunoffHistory(source,field,material,true,true);
            var v15=new S2MaterialAwareRunoffHistory(source,field,material);
            int changed=0,integerChanged=0;
            for(int z=minZ;z<minZ+16;z++)for(int x=minX;x<minX+16;x++) {
                var old=v14.sample(x,z);var current=v15.sample(x,z);
                check(current.bedrockY()<=old.bedrockY()+1e-12,"no raised bedrock");
                if(current.bedrockY()!=old.bedrockY())changed++;
                if(current.rockTop()!=old.rockTop())integerChanged++;
            }
            var snow=new S2AlpineSnowHistory(seed,v15::sampleSupport);
            check(snow.sample(minX,minZ).terrain().equals(v15.sample(minX,minZ)),"snow reads v15 surface");
            var materialSample=material.sampleSupport(minX,minZ);
            if(S2MaterialAwareRunoffHistory.erodibilityMultiplier(materialSample.cohesionPa())!=1)
                nonUnitMaterial++;
            allChanged+=changed;allIntegerChanged+=integerChanged;
            System.out.println("seed="+seed+" window="+minX+","+minZ+" changed="+changed+" changed_rock_top="+integerChanged);
        }
        check(nonUnitMaterial>0,"seeded material field is non-unit");
        System.out.println("S2SeededMaterialAwareRunoffTest checks="+checks+" changed="+allChanged
                +" changed_rock_top="+allIntegerChanged+" non_unit_material="+nonUnitMaterial);
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
