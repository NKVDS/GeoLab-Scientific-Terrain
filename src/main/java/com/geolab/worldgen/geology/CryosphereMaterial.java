package com.geolab.worldgen.geology;

/** Finite prior-season water reservoir and a static snow/ground-ice allocation.
 * No current catchment rain is double-credited; only explicit prior-period precipitation.
 * Layer snow can be retained below a metre; ground ice requires pre-existing pore capacity. */
public final class CryosphereMaterial {
    public static final String VERSION="prior-season-water-phase-v1";
    public record Receipt(double priorWaterM3,double retainedSnowWaterM3,double poreIceWaterM3,
            double exportedWaterM3,double unallocatedWaterM3,int snowLayers,double poreIceFraction,
            double snowDensityKgM3,double poreVolumeM3,double temperatureC,String epoch) {
        public Receipt {GeologicalMaterial.finite(priorWaterM3,retainedSnowWaterM3,poreIceWaterM3,exportedWaterM3,unallocatedWaterM3,poreIceFraction,snowDensityKgM3,temperatureC);
            if(Math.min(Math.min(priorWaterM3,retainedSnowWaterM3),Math.min(poreIceWaterM3,Math.min(exportedWaterM3,unallocatedWaterM3)))<0||snowLayers<0||snowLayers>7||poreIceFraction<0||poreIceFraction>1
                    ||Math.abs(priorWaterM3-retainedSnowWaterM3-poreIceWaterM3-exportedWaterM3-unallocatedWaterM3)>1e-10
                    ||snowDensityKgM3<=0||poreVolumeM3<0||Math.abs(retainedSnowWaterM3-snowLayers/8d*snowDensityKgM3/1000)>1e-10
                    ||Math.abs(poreIceWaterM3-poreVolumeM3*poreIceFraction*.917)>1e-10
                    ||temperatureC>=0&&(snowLayers>0||poreIceWaterM3>0))throw new IllegalArgumentException("Unclosed seasonal phase account");
            GeologicalMaterial.text(epoch);}
        public double snowHeightMetres(){return snowLayers/8d;}
    }
    private CryosphereMaterial(){}
    public static Receipt allocate(double precipitationMPerS,double previousSeasonSeconds,double temperatureC,
            double slope,double retention,double availablePoreM3,boolean saturatedPores,String epoch){
        GeologicalMaterial.finite(precipitationMPerS,previousSeasonSeconds,temperatureC,slope,retention,availablePoreM3);
        if(precipitationMPerS<0||previousSeasonSeconds<=0||slope<0||retention<0||retention>1||availablePoreM3<0)throw new IllegalArgumentException("Invalid prior seasonal source");
        double source=precipitationMPerS*previousSeasonSeconds,density=250;
        if(temperatureC>=0||slope>.5)return new Receipt(source,0,0,source,0,0,0,density,availablePoreM3,temperatureC,epoch);
        double available=source*retention,exported=source-available;
        double ice=saturatedPores?Math.min(available,availablePoreM3*.917):0;available-=ice;
        int layers=(int)Math.min(7,Math.floor(available*1000/density*8));double snow=layers/8d*density/1000;
        return new Receipt(source,snow,ice,exported,available-snow,layers,availablePoreM3==0?0:ice/.917/availablePoreM3,density,availablePoreM3,temperatureC,epoch);
    }
}
