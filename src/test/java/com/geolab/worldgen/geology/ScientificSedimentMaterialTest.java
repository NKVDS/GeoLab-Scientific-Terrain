package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import java.util.*;

/** Actual removed intervals, independent particle credit, sourced clasts and false stock tests. */
public final class ScientificSedimentMaterialTest {
    private static long checks;
    private static void check(boolean condition,String why){checks++;if(!condition)throw new AssertionError(why);}
    private static void reject(Runnable r){checks++;try{r.run();}catch(IllegalArgumentException expected){return;}throw new AssertionError("Invalid material account admitted");}
    public static void main(String[] args){
        var geology=new GeologicalField(83,GeologicalField.Mode.INTRUSIVE_SYSTEM);var control=new MetreRegionalEnvironment.Control(2124,.6,.2,0,.1,0,.8,8,.006,1e-9,.4,0);
        var grid=new MetreRegionalEnvironment.Grid(1008,944,4,4,16);var controls=new ArrayList<MetreRegionalEnvironment.Control>();for(int i=0;i<16;i++)controls.add(control);
        var fields=new MetreRegionalEnvironment.ContinuousFields(){public MetreRegionalEnvironment.Control at(double x,double z){return control;}public Optional<GeologicalField> geology(){return Optional.of(geology);}};
        var common=MetreRegionalEnvironment.freezeContinuous(83,"material-fixture",geology.fingerprint(),MetreRegionalEnvironment.Reference.scientific(),grid,controls,128,fields);
        var bounds=new StagedMetrePatch.Bounds(1024,960,32,32);var host=common.hostPatch(bounds,1024);
        var sourceBounds=new StagedMetrePatch.Bounds(1024,960,8,8);
        var raw=common.stageContinuousProcess((x,z)->new StagedMetrePatch.DryColumn(1100,200),"independent-fixed-900m-cut",sourceBounds,64,MetreGenerationEvents.Stage.DETACHMENT);
        var source=new MetreErosionInventory.Source("measured-source",raw);
        var particles=source.geologicalParticles().orElseThrow();check(particles.components().size()>1,"Crossed rocks lost mixed composition");
        long voxels=0;double actualSolid=0,actualMass=0;
        for(int z=960;z<968;z++)for(int x=1024;x<1032;x++)for(int y=201;y<=1100;y++){
            var rock=geology.sample(x+.5,y+.5,z+.5);voxels++;actualSolid+=1-rock.properties().porosity();actualMass+=(1-rock.properties().porosity())*rock.properties().grainDensityKgM3();
        }
        check(voxels==particles.removedVoxels(),"Removed occupancy mismatch");check(Math.abs(actualSolid-particles.solidM3())<1e-6,"Pore space credited as particles");
        check(Math.abs(actualMass-particles.massKg())<1e-2,"Source mass mismatch");check(source.solidCubicMetres()==(long)Math.floor(actualSolid),"Rounded up fractional source");
        check(source.solidCubicMetres()<voxels,"Original rock pore space not deducted");
        check(new MetreErosionInventory(List.of(source)).totalSolidCubicMetres()==source.solidCubicMetres(),"Inventory still counts bulk as solid");
        reject(()->new MetreErosionInventory.Source(source.id(),source.patch(),null));
        var deposits=new ArrayList<SpatialMetreMaterialLedger.DepositDebit>();var proxies=new HashSet<SpatialMetreMaterialLedger.DepositMaterial>();
        for(int grain=0;grain<4;grain++){
            final int group=grain;var d=SpatialMetreMaterialLedger.sampleDeposit(host,"grain/"+grain,source.resource(),SpatialMetreMaterialLedger.DepositMaterial.ANDESITE,grain==3?0:.25,
                    (x,z)->1100+(x>=1040+group*2&&x<1042+group*2&&z>=976&&z<980?1:0),1024).withSediment(source,SedimentMaterial.Process.GLACIAL,grain);
            deposits.add(d);
            for(var e:d.sedimentEvidence().values()){
                check(e.sourceFingerprint().equals(particles.fingerprint()),"Foreign source composition");check(e.poreIceFraction()==0,"Cold creates unbudgeted ice");
                if(grain==3){check(particles.components().stream().anyMatch(c->SedimentMaterial.rockProxy(c.rock().proxy())==e.proxy()),"Erratic has unsourced lithology");}
                if(grain==0)check(e.semantic().contains("mineral-particle"),"Fine grain equated to clay mineral");proxies.add(e.proxy());
            }
        }
        SedimentMaterial.verify(deposits);var materials=SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry("geology",geology.fingerprint(),1024,1024)),deposits);
        check(materials.layersAt(1040,976).get(0).sediment()!=null,"Physical evidence lost in frozen column");check(proxies.size()>=3,"No grain/rock differentiation");
        var bare=SpatialMetreMaterialLedger.sampleDeposit(host,"no-physics",source.resource(),SpatialMetreMaterialLedger.DepositMaterial.CLAY,.2,(x,z)->1101,1024);
        reject(()->SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry("geology",geology.fingerprint(),1024,1024)),List.of(bare)));
        var tooFine=SpatialMetreMaterialLedger.sampleDeposit(host,"fine-overdraw",source.resource(),SpatialMetreMaterialLedger.DepositMaterial.CLAY,.2,(x,z)->1150,1024).withSediment(source,SedimentMaterial.Process.GLACIAL,0);
        reject(()->SedimentMaterial.verify(List.of(tooFine)));
        var ordinary=SedimentMaterial.derive(source,SedimentMaterial.Process.COLLUVIAL,-1,.25,-5,1040,980);
        var packed=SedimentMaterial.derive(source,SedimentMaterial.Process.COLLUVIAL,-1,.15,-5,1040,980);
        check(packed.conductivityMPerS()<ordinary.conductivityMPerS(),"Packing has no physical consequence");
        var mixed=deposits.get(0).grainDebit();check(Math.abs(Arrays.stream(mixed).sum()-deposits.get(0).solidCubicMetres())<1e-8,"Grain rounding reserve not closed");
        // Independent carbonate/siliciclastic source with genuinely different
        // grain densities: an intact carbonate clast cannot inherit mixture density.
        var massField=new GeologicalField(84,GeologicalField.Mode.SEDIMENTARY_STRUCTURE);
        var massControl=new MetreRegionalEnvironment.Control(4724,.6,.2,0,.1,0,.8,8,.006,1e-9,.4,0);
        var massFields=new MetreRegionalEnvironment.ContinuousFields(){
            public MetreRegionalEnvironment.Control at(double x,double z){return massControl;}
            public Optional<GeologicalField> geology(){return Optional.of(massField);}
        };
        var massControls=new ArrayList<MetreRegionalEnvironment.Control>();for(int i=0;i<16;i++)massControls.add(massControl);
        var massCommon=MetreRegionalEnvironment.freezeContinuous(84,"distinct-density-source",massField.fingerprint(),
                MetreRegionalEnvironment.Reference.scientific(),grid,massControls,128,massFields);
        var massRaw=massCommon.stageContinuousProcess((x,z)->new StagedMetrePatch.DryColumn(3700,3200),
                "independent-carbonate-sandstone-cut",sourceBounds,64,MetreGenerationEvents.Stage.DETACHMENT);
        var massSource=new MetreErosionInventory.Source("different-densities",massRaw);
        var massStock=massSource.geologicalParticles().orElseThrow();
        check(massStock.components().stream().map(c->c.rock().properties().grainDensityKgM3()).distinct().count()>1,
                "Mass fixture does not cross independently different densities");
        var denseRock=massStock.components().stream().max(Comparator.comparingDouble(c->c.rock().properties().grainDensityKgM3())).orElseThrow().rock();
        var denseClast=SedimentMaterial.derive(massSource,SedimentMaterial.Process.GLACIAL,3,0,-5,1040,980,denseRock);
        check(Math.abs(denseClast.massKg(2)-2*denseRock.properties().grainDensityKgM3())<1e-9,"Intact clast gets source mixture density");
        var densityMixture=SedimentMaterial.derive(massSource,SedimentMaterial.Process.GLACIAL,-1,.25,-5,1040,980);
        check(Math.abs(densityMixture.massKg(2)-2*massStock.massKg()/massStock.solidM3())<1e-9,"Mixed grains lose source mass fractions");
        reject(()->denseClast.massKg(-1));
        var allocator=new SedimentAllocation(source,SedimentMaterial.Process.GLACIAL);
        double[] drawn=new double[4];var drawnClasts=new TreeMap<String,Double>();
        for(int i=0;i<1000;i++){
            var choice=allocator.take(100,((i*137L)%1000)/1000d,false);if(choice==null)break;
            drawn[choice.grain()]+=100;if(choice.clast()!=null)drawnClasts.merge(choice.clast().unitId(),100d,Double::sum);
        }
        var yields=SedimentMaterial.productionGrains(SedimentMaterial.Process.GLACIAL);
        for(int i=0;i<4;i++){check(drawn[i]>0,"Allocator never executes an available grain");check(drawn[i]<=source.solidCubicMetres()*yields.fraction(i),"Allocator creates grain supply");}
        var stock=new TreeMap<String,Double>();for(var c:particles.components())stock.merge(c.rock().unitId(),c.solidM3(),Double::sum);
        for(var c:drawnClasts.entrySet())check(c.getValue()<=stock.get(c.getKey())/particles.solidM3()*source.solidCubicMetres()*yields.blocks(),"Allocator enlarges rare source rock");
        check(allocator.take(source.solidCubicMetres(),.5,true)==null,"Allocator manufactures unfunded intact clasts");

        // A single geological unit has many independently measured late
        // weathering receipts. One erratic is still one m3, not one per receipt.
        var weatherField=new GeologicalField(83,GeologicalField.Mode.INTRUSIVE_SYSTEM,
                (x,z)->new GeologicalField.ExposureClimate(1100,0,1e-8+x*1e-12),"varying-fixed-exposure");
        var weatherFields=new MetreRegionalEnvironment.ContinuousFields(){
            public MetreRegionalEnvironment.Control at(double x,double z){return control;}
            public Optional<GeologicalField> geology(){return Optional.of(weatherField);}
        };
        var weatherCommon=MetreRegionalEnvironment.freezeContinuous(83,"weather-source",weatherField.fingerprint(),
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,128,weatherFields);
        var weatherRaw=weatherCommon.stageContinuousProcess((x,z)->new StagedMetrePatch.DryColumn(1100,1099),
                "fixed-one-metre-weathered-source",sourceBounds,64,MetreGenerationEvents.Stage.DETACHMENT);
        var weatherSource=new MetreErosionInventory.Source("weather-variants",weatherRaw);
        var ancientRaw=weatherCommon.stageContinuousProcess((x,z)->new StagedMetrePatch.DryColumn(1100,1099),
                "same-interval-ancient-ice",sourceBounds,64,MetreGenerationEvents.Stage.GLACIAL_EROSION);
        var ancientSource=new MetreErosionInventory.Source("before-late-weathering",ancientRaw);
        check(ancientSource.geologicalParticles().orElseThrow().components().stream().noneMatch(c->c.rock().unitId().contains("exposure-weathered")),
                "Ancient ice receives late weathering history");
        check(SedimentMaterial.fragmentationProcess(ancientSource,SedimentMaterial.Process.LAKE_FLOOR)==SedimentMaterial.Process.GLACIAL,
                "Lake transport changes actual glacial fragment production");
        var before=weatherField.sampleBeforeExposure(1024.5,1100.5,960.5);
        check(weatherCommon.sampleBeforeExposureAtHeight(1024,1100,960).rockResistance()==before.properties().resistance(),
                "Ancient ice spends work on late weathered strength");
        var weatherStock=weatherSource.geologicalParticles().orElseThrow();var grouped=new TreeMap<String,Double>();
        for(var c:weatherStock.components())grouped.merge(c.rock().unitId(),c.solidM3(),Double::sum);
        var unit=grouped.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
        check(weatherStock.components().stream().filter(c->c.rock().unitId().equals(unit.getKey())).count()>1,"Fixture misses shared-unit state records");
        var rock=weatherStock.components().stream().filter(c->c.rock().unitId().equals(unit.getKey())).findFirst().orElseThrow().rock();
        double blockCredit=unit.getValue()/weatherStock.solidM3()*weatherSource.solidCubicMetres()*.10;
        check(blockCredit>=1,"Shared-unit source lacks independently funded clast");
        var weatherHost=weatherCommon.hostPatch(bounds,1024);int index=(976-bounds.minZ())*bounds.width()+1040-bounds.minX();
        var oneClast=SpatialMetreMaterialLedger.sampleDeposit(weatherHost,"one-weather-clast",weatherSource.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.STONE,0,(x,z)->1100+(x==1040&&z==976?1:0),1024)
                .withSediment(weatherSource,SedimentMaterial.Process.GLACIAL,3,Map.of(index,rock));
        check(Math.abs(oneClast.componentGrainDebit().get(unit.getKey())[3]-1)<1e-12,"One clast charged once per weathering receipt");
        SedimentMaterial.verify(List.of(oneClast));
        int excessive=(int)Math.floor(blockCredit)+1;
        var falseClasts=SpatialMetreMaterialLedger.sampleDeposit(weatherHost,"weather-unit-overdraw",weatherSource.resource(),
                SpatialMetreMaterialLedger.DepositMaterial.STONE,0,(x,z)->1100+(x==1040&&z==976?excessive:0),1024)
                .withSediment(weatherSource,SedimentMaterial.Process.GLACIAL,3,Map.of(index,rock));
        reject(()->SedimentMaterial.verify(List.of(falseClasts)));
        System.out.println("SCIENTIFIC_SEDIMENT_OK checks="+checks+" units="+particles.components().size()+" proxies="+proxies+" bulk="+voxels+" solid="+source.solidCubicMetres()+" actual_game=false");
    }
}
