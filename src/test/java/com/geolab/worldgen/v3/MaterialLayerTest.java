package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Checks the voxel partition against independently accumulated accepted shapes. */
public final class MaterialLayerTest {
    private static int assertions;
    public static void main(String[] args){
        List<MaterialLayer> layers=new ArrayList<>();
        appendLayer(layers,"thin",10.1,10.9,Cover.TILL);
        check(layers.isEmpty(),"sub-block deposit does not invent a voxel");
        appendLayer(layers,"crossing",10.9,11.1,Cover.TILL);
        check(layers.equals(List.of(new MaterialLayer("crossing",11,11,Cover.TILL))),"thin crossing owns one new voxel");
        appendLayer(layers,"boulder",11.1,14.9,Cover.ERRATIC);
        check(layers.getLast().equals(new MaterialLayer("boulder",12,14,Cover.ERRATIC)),"stacked boulder owns its interior");
        layers.clear();appendLayer(layers,"negative",-4.9,-1.1,Cover.SCREE);
        check(layers.equals(List.of(new MaterialLayer("negative",-4,-2,Cover.SCREE))),"negative height rounding");
        var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        int columns=0,deep=0;Set<Cover> covers=new HashSet<>();
        for(String profile:new String[]{"typical_landscape","talus_rock_glacier"}){
            var model=new ScientificTerrainV3(19870423,profile,atlas);
            for(int rz=-1;rz<=0;rz++)for(int rx=-1;rx<=0;rx++){
                var plan=model.materials(rx,rz);List<int[]> points=new ArrayList<>();
                for(var d:plan.deposits())for(int i=-1;i<=1;i++)points.add(new int[]{(int)Math.floor(d.x()+i*d.length()*.65),(int)Math.floor(d.z())});
                for(var r:plan.erratics())points.add(new int[]{(int)Math.floor(r.x()),(int)Math.floor(r.z())});
                for(var f:plan.fills())points.add(new int[]{(int)Math.floor(f.body().x()),(int)Math.floor(f.body().z())});
                points.add(new int[]{rx*768,rz*768});
                for(int[] p:points){
                    int x=p[0],z=p[1];double base=model.bedrock(x,z),height=base;
                    List<MaterialLayer> expected=new ArrayList<>();
                    int ownerX=Math.floorDiv(x,768),ownerZ=Math.floorDiv(z,768);
                    for(int stage=0;stage<3;stage++)for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                        var neighbor=model.materials(ownerX+dx,ownerZ+dz);
                        // Derive later deposits independently from process
                        // outcomes, not from the composer's prefix boundary.
                        Set<String> late=new HashSet<>();
                        for(var c:neighbor.collapses())for(var d:c.bodies())late.add(d.id());
                        for(var t:neighbor.talus())late.add(t.body().id());
                        for(var r:neighbor.relicts())late.add(r.body().id());
                        if(stage==0)for(int i=0;i<neighbor.deposits().size();i++)
                            check((i>=neighbor.inheritedDepositCount())==late.contains(neighbor.deposits().get(i).id()),"compiled chronology matches actual post-fill process ancestry");
                        if(stage==1)for(var f:neighbor.fills()){
                            double before=height;height+=f.body().addition(x,z);
                            addExpected(expected,f.body().id(),before,height,Cover.SEDIMENT);
                        }
                        if(stage!=1)for(var d:neighbor.deposits())if(late.contains(d.id())==(stage==2)){
                            double before=height;height+=d.addition(x,z);
                            addExpected(expected,d.id(),before,height,d.cover(),d.cover()==Cover.TILL?neighbor.tillFabric():null);
                        }
                        if(stage==0)for(var r:neighbor.erratics()){
                            double before=height;height+=r.addition(x,z);
                            addExpected(expected,r.id(),before,height,Cover.ERRATIC);
                        }
                    }
                    var actual=model.materialLayers(x,z);
                    check(actual.equals(expected),"material intervals agree with all neighboring accepted shapes");
                    check(Math.abs(height-model.dryHeight(x,z))<1e-8,"layer stack and density share final surface");
                    int count=0,previous=(int)Math.floor(base);
                    for(var l:actual){
                        if(l.cover()==Cover.TILL)check(l.tillFabric()!=null,"till voxel interval retains source recipe");
                        else check(l.tillFabric()==null,"other media need no till-only parameters");
                        check(l.minY()==previous+1,"contiguous non-overlapping stack");
                        check(l.maxY()<=Math.floor(height),"no material above final terrain");
                        count+=l.maxY()-l.minY()+1;previous=l.maxY();covers.add(l.cover());
                        if(l.maxY()-l.minY()>=2)deep++;
                    }
                    check(count==(int)Math.floor(height)-(int)Math.floor(base),"new lattice columns partition exactly");
                    check(actual.equals(model.materialLayers(x,z)),"repeat query stable");columns++;
                }
            }
        }
        check(covers.containsAll(Set.of(Cover.TILL,Cover.ERRATIC,Cover.SCREE)),"exercise till, transported rock and scree");
        check(deep>0,"exercise multiple interior material voxels");
        System.out.printf("MATERIAL_LAYER_TEST_OK assertions=%d columns=%d deep_layers=%d covers=%s%n",assertions,columns,deep,covers);
    }
    private static void addExpected(List<MaterialLayer> result,String source,double before,double after,Cover cover){
        addExpected(result,source,before,after,cover,null);
    }
    private static void addExpected(List<MaterialLayer> result,String source,double before,double after,Cover cover,TillFabric.Recipe recipe){
        int first=Integer.MAX_VALUE,last=Integer.MIN_VALUE;
        for(int y=(int)Math.floor(before)-1;y<=Math.ceil(after)+1;y++)if(y>before&&y<=after){first=Math.min(first,y);last=y;}
        if(first<=last)result.add(new MaterialLayer(source,first,last,cover,recipe));
    }
    private static void check(boolean value,String message){assertions++;if(!value)throw new AssertionError(message);}
}
