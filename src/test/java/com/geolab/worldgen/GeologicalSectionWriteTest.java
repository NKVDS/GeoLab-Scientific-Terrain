package com.geolab.worldgen;

import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.*;

/** Runs the actual leased section loop against approved columns; this is not an actual MC chunk. */
public final class GeologicalSectionWriteTest {
    public static void main(String[] args){
        long seed=73;var field=new GeologicalField(seed,GeologicalField.Mode.MINIMAL_CROSS_SECTION);var h=field.history(2048,2048);var body=h.intrusions().get(0).body();
        int chunkX=Math.floorDiv((int)body.minX(),16),chunkZ=128;
        var bounds=new StagedMetrePatch.Bounds(chunkX*16,chunkZ*16,16,16);
        var common=new GeologicalEnvironment(seed,null,GeologicalField.Mode.MINIMAL_CROSS_SECTION).freeze(seed,bounds,"actual-geological-write-loop-fixture");
        var host=common.hostPatch(bounds,256);var material=SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry("geolab:geological-substrate",field.fingerprint(),256,256)));
        var slot=new SpatialMetrePlanCompiler.Slot("section",bounds);
        var parent=new SpatialMetrePlanCompiler.Parent("teaching-section",bounds,field.fingerprint(),"dry-no-water",List.of(slot),ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){public String version(){return "section-test-v1";}
            public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int n){return new SpatialMetrePlanCompiler.FinalClassification(SpatialMetrePlanCompiler.FinalRole.ORDINARY,"dry",g.materials().fingerprint(),"fixture");}};
        var frozen=SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common,100,field.fingerprint(),new SpatialMetrePlanCompiler.Criteria(24,32),List.of(parent),List.of(),classifier,ScientificGenerationOptions.REGIONAL_ALPINE_MATERIAL_MODEL);
        var compiled=frozen.compile(List.of(new SpatialMetrePlanCompiler.Geometry("section","dry",host,null,material)));
        var source=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
        var snapshot=source.chunkSnapshot(chunkX,chunkZ);var voxels=new byte[8192*256];int[] writes={0},sections={0};
        ScientificNativeChunkFill.writeHeightfield(snapshot,-1024,snapshot::withWriteLease,new ScientificNativeChunkFill.SectionWriter(){
            public void beginSection(int y){sections[0]++;}
            public void write(int x,int y,int z,ScientificNativeChunkFill.NoiseMaterial m){voxels[(y+2048)*256+z*16+x]=(byte)(m.ordinal()+1);writes[0]++;}
        });
        int granites=0,country=0;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            double worldX=chunkX*16+x+.5;
            var expected=worldX>=body.minX()&&worldX<body.maxX()?ScientificNativeChunkFill.NoiseMaterial.GRANITE:ScientificNativeChunkFill.NoiseMaterial.SANDSTONE;
            if(voxels[2048*256+z*16+x]!=(byte)(expected.ordinal()+1))throw new AssertionError("Actual section output does not cut through dike and sandy country");
            if(expected==ScientificNativeChunkFill.NoiseMaterial.GRANITE)granites++;else country++;
            var c=snapshot.column(x,z);if(voxels[(c.solidTopY()+2048)*256+z*16+x]==0)throw new AssertionError("Lost exposed rock");
            if(voxels[(c.solidTopY()+1+2048)*256+z*16+x]!=0)throw new AssertionError("Invented block above approved surface");
        }
        if(granites==0||country==0)throw new AssertionError("Section failed to span contact");
        var dedicatedVoxels=new byte[8192*256];int[] dedicatedWrites={0};
        ScientificNativeChunkFill.writeHeightfield(snapshot,-1024,snapshot::withWriteLease,new ScientificNativeChunkFill.SectionWriter(){
            public void beginSection(int y){}
            public void write(int x,int y,int z,ScientificNativeChunkFill.NoiseMaterial m){dedicatedVoxels[(y+2048)*256+z*16+x]=(byte)(m.ordinal()+1);dedicatedWrites[0]++;}
        },true);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            var c=snapshot.column(x,z);
            for(int y=snapshot.minY();y<=c.substrateTopY();y++){
                var expected=ScientificNativeChunkFill.rockMaterial(c.rockAt(y),true);
                if(dedicatedVoxels[(y+2048)*256+z*16+x]!=(byte)(expected.ordinal()+1))throw new AssertionError("Leased dedicated NOISE output differs from approved geology");
            }
            for(int y=c.substrateTopY()+1;y<=c.solidTopY();y++)
                if(dedicatedVoxels[(y+2048)*256+z*16+x]!=(byte)(ScientificNativeChunkFill.NoiseMaterial.STONE.ordinal()+1))
                    throw new AssertionError("Dedicated palette consumed deposit/snow placeholder");
            if(dedicatedVoxels[(c.solidTopY()+1+2048)*256+z*16+x]!=0)throw new AssertionError("Dedicated palette invented occupancy");
        }
        if(dedicatedWrites[0]!=writes[0])throw new AssertionError("Dedicated palette changed voxel budget");
        System.out.println("DEDICATED_ROCK_SECTION_WRITE_OK blocks="+dedicatedWrites[0]+" leased_loop=true geology_unchanged=true actual_chunk=false");
        System.out.println("GEOLOGICAL_SECTION_WRITE_OK blocks="+writes[0]+" sections="+sections[0]+" dikeColumns="+granites+" countryColumns="+country+" actual_chunk=false");
    }
}
