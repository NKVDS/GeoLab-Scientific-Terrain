package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;

/** Single-owner reproduction with the integration test's unchanged atlas. */
public final class TalusOwnerDiagnostic {
    public static void main(String[] args) throws IOException {
        var model=new ScientificTerrainV3(19870423,"talus_rock_glacier",
                new FiveScaleAtlas(19870423,new Grid(-4,-4,9,9,WORLD_CELL)));
        int x=args.length>0?Integer.parseInt(args[0]):-3;
        int z=args.length>1?Integer.parseInt(args[1]):-2;
        var materials=model.materials(x,z);
        System.out.println("OWNER_RESULT owner="+x+","+z+" talus="+materials.talus().size());
        if(args.length<3)return;
        var plan=materials.talus().stream().filter(p->p.kind()==TalusAccumulation.Kind.APRON).findFirst().orElseThrow();
        var bounds=new TalusAccumulation.Candidate(plan.id(),plan.parent(),plan.kind(),plan.feeders(),plan.body()).bounds();
        try(var out=new PrintWriter(Files.newBufferedWriter(Path.of(args[2]+".csv")))){
            out.println("x,z,host,final_height,other_deposit,talus");
            for(int pz=(int)Math.floor(bounds.minZ())-8;pz<=bounds.maxZ()+8;pz+=2)
                for(int px=(int)Math.floor(bounds.minX())-8;px<=bounds.maxX()+8;px+=2){
                    double other=0;for(var d:materials.deposits())if(!d.id().equals(plan.body().id()))other+=d.addition(px,pz);
                    out.printf(Locale.ROOT,"%d,%d,%.6f,%.6f,%.6f,%.6f%n",px,pz,model.glacialBed(px,pz),model.dryHeight(px,pz),other,plan.body().addition(px,pz));
                }
        }
        try(var out=new PrintWriter(Files.newBufferedWriter(Path.of(args[2]+"-routes.csv")))){
            out.println("feeder,step,x,z,height");
            for(int i=0;i<plan.feeders().size();i++){
                var route=plan.feeders().get(i).route();
                for(int j=0;j<route.size();j++){var p=route.get(j);out.printf(Locale.ROOT,"%d,%d,%.6f,%.6f,%.6f%n",i,j,p.x(),p.z(),p.height());}
            }
        }
    }
}
