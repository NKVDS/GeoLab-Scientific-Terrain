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
        System.out.println("SCIENTIFIC_SEDIMENT_OK checks="+checks+" units="+particles.components().size()+" proxies="+proxies+" bulk="+voxels+" solid="+source.solidCubicMetres()+" actual_game=false");
    }
}
