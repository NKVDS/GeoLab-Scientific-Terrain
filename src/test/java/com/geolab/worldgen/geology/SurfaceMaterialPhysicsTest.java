package com.geolab.worldgen.geology;

import java.util.*;

public final class SurfaceMaterialPhysicsTest {
    private static int checks;
    private static void check(boolean condition,String why){checks++;if(!condition)throw new AssertionError(why);}
    public static void main(String[] args){
        var original=new GeologicalField(84,GeologicalField.Mode.SEDIMENTARY_STRUCTURE);var rock=original.sample(100,900,100);
        var dry=SurfaceWeathering.observe(-4,0,rock);var cold=SurfaceWeathering.observe(-40,1e-8,rock);var wet=SurfaceWeathering.observe(-4,1e-8,rock);
        check(!dry.effective()&&!cold.effective(),"Cold or no crack water fabricates frost damage");check(wet.effective(),"Explicit wet warm/cold forcing lost");
        var altered=SurfaceWeathering.apply(rock,wet);check(altered.properties().resistance()<rock.properties().resistance(),"No material weakening");
        check(altered.properties().porosity()==rock.properties().porosity()&&altered.properties().grainDensityKgM3()==rock.properties().grainDensityKgM3(),"Weathering creates particle mass");
        check(altered.composition().equals(rock.composition()),"Physical fragmentation manufactures clay minerals");
        var weather=new GeologicalField(84,GeologicalField.Mode.SEDIMENTARY_STRUCTURE,(x,z)->new GeologicalField.ExposureClimate(900.2,-4,1e-8),"fixed-pre-local-exposure-climate");
        check(!weather.fingerprint().equals(original.fingerprint()),"Climate evidence absent from approval identity");
        for(int y=895;y<906;y++){
            var m=weather.sample(100.5,y+.5,100.5);check((y==900)==m.alteration().contains(SurfaceWeathering.VERSION),"Old exposure band moves with fresh erosion");
        }
        for(var span:weather.column(100,100,895,905))for(int y=span.minY();y<=span.maxY();y++)check(span.material().equals(weather.sample(100.5,y+.5,100.5)),"Weathered frozen column differs");
        var snow=CryosphereMaterial.allocate(1e-8,180*86400,-6,.1,.6,.2,false,"preceding-winter");
        var poreIce=CryosphereMaterial.allocate(1e-8,180*86400,-6,.1,.6,.2,true,"preceding-wet-winter");
        var warm=CryosphereMaterial.allocate(1e-8,180*86400,3,.1,.6,.2,true,"preceding-warm-period");
        check(snow.snowLayers()>0&&snow.poreIceWaterM3()==0,"Cold drained soil creates ground ice");
        check(poreIce.poreIceWaterM3()>0&&poreIce.poreIceFraction()<=1,"Ground ice lacks pore capacity");
        check(warm.snowLayers()==0&&warm.poreIceWaterM3()==0,"Warm state retains unsupported snow/ice");
        check(snow.snowHeightMetres()*snow.snowDensityKgM3()/1000==snow.retainedSnowWaterM3(),"Snow material and water mass differ");
        check(CryosphereMaterial.allocate(1e-8,180*86400,-6,1,.6,.2,true,"steep").snowLayers()==0,"No slope preservation limit");
        System.out.println("SURFACE_MATERIAL_PHYSICS_OK checks="+checks+" snow_layers="+snow.snowLayers()+" water_closed=true actual_game=false");
    }
}
