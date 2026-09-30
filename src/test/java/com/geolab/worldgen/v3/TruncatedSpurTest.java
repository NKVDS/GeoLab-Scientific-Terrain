package com.geolab.worldgen.v3;

import java.util.HashSet;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Prototype geometry regression; intentionally NOT a production completeness gate. */
public final class TruncatedSpurTest {
    private static int checks;
    public static void main(String[] args){
        int proposals=0,visible=0,absent=0,strong=0,partial=0,unchanged=0;
        var shapes=new HashSet<String>();
        for(long seed:new long[]{19870423L,6260681785106862296L,831L}){
            var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
            for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
                var site=model.site(rx,rz);var plan=SpurDissection.propose(seed,site,model::foundation);
                check(plan.equals(SpurDissection.propose(seed,site,model::foundation)),"deterministic private scenario");
                check(plan.candidates().size()<=2&&plan.considered()<=site.outlets().size()*18,"bounded candidates");
                if(plan.candidates().isEmpty())absent++;
                for(var c:plan.candidates()){
                    proposals++;shapes.add(c.halfWidth()+"/"+c.depth()+"/"+c.skew());
                    var bounds=c.bounds();double volume=0;
                    for(int z=(int)Math.floor(bounds.minZ())-4;z<=Math.ceil(bounds.maxZ())+4;z+=4)
                        for(int x=(int)Math.floor(bounds.minX())-4;x<=Math.ceil(bounds.maxX())+4;x+=4){
                            double removal=c.removal(x,z);check(Double.isFinite(removal)&&removal>=0&&removal<=c.depth()*1.08+1e-8,"erosion only within bounded depth");
                            if(x<bounds.minX()||x>bounds.maxX()||z<bounds.minZ()||z>bounds.maxZ())check(removal==0,"zero outside declared support");
                            if(removal==0)unchanged++;volume+=removal*16;
                            check(Math.abs(c.removal(x+.01,z)-removal)<.1&&Math.abs(c.removal(x,z+.01)-removal)<.1,"no step cliffs at compact support");
                        }
                    check(volume>0,"nonempty flank erosion, not a label-only candidate");
                    TruncatedSpur.Heights before=(x,z)->model.foundation(x,z)-SpurDissection.removal(plan,x,z);
                    TruncatedSpur.FinalSurface finalRock=(x,z)->{double h=Math.min(model.glacialBedBeforePeaks(x,z),before.at(x,z));return new TruncatedSpur.Surface(h,h,false,false);};
                    var result=TruncatedSpur.observe(c,before,finalRock);
                    check(!result.exhausted()&&result.columns()<=TruncatedSpur.MAX_COLUMNS,"bounded evidence");
                    if(result.observations().isEmpty())continue;
                    visible++;var o=result.observations().getFirst();
                    if(o.kind()==TruncatedSpur.Kind.STRONGLY_TRUNCATED)strong++;else partial++;
                    check(o.retainedSpine().size()==3&&o.inheritedProminence()>=3&&o.removedNose()>=8&&o.faceRelief()>=18&&o.steepening()>=.25,"separate old spur and actual truncation evidence");
                    check(TruncatedSpur.observe(c,before,(x,z)->{var p=finalRock.at(x,z);return new TruncatedSpur.Surface(p.rock(),p.top()+3,false,false);}).observations().isEmpty(),"buried spur not exposed");
                    check(TruncatedSpur.observe(c,before,(x,z)->{var p=finalRock.at(x,z);return new TruncatedSpur.Surface(p.rock(),p.top(),true,false);}).observations().isEmpty(),"water does not certify visible face");
                    check(TruncatedSpur.observe(c,before,(x,z)->{var p=finalRock.at(x,z);return new TruncatedSpur.Surface(p.rock(),p.top(),false,true);}).observations().isEmpty(),"carved opening not solid scarp");
                    check(TruncatedSpur.observe(c,before,(x,z)->{double h=before.at(x,z);return new TruncatedSpur.Surface(h,h,false,false);}).observations().isEmpty(),"untruncated inherited spur not relabelled truncated");
                }
            }
        }
        check(proposals>0&&visible>0&&absent>0&&strong>0&&partial>0&&unchanged>0&&shapes.size()>1,"fixed domain diverse prototypes and absence");
        System.out.printf("TRUNCATED_SPUR_PROTOTYPE_TEST_OK checks=%d precursors=%d visible=%d absent_owners=%d strong=%d partial=%d distinct=%d%n",checks,proposals,visible,absent,strong,partial,shapes.size());
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
