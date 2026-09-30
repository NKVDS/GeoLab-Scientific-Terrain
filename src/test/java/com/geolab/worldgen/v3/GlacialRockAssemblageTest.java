package com.geolab.worldgen.v3;

import java.util.*;

public final class GlacialRockAssemblageTest {
    private static int checks;
    private static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        var conditions=new FiveScaleAtlas.Conditions(.6,.7,.5,.3,.7,.5,.3,.1);
        var valley=new DrainageGeometry.Hit(0,-700,-600,100,1,0);
        var states=new HashSet<String>();var sizes=new HashSet<String>();var shapes=new HashSet<GlacialRockAssemblage.Morphology>();
        int groups=0,left=0,right=0;
        for(int i=0;i<256;i++){
            String id="geolab:cut/"+i;var p=GlacialRockAssemblage.propose(91,id,valley,conditions);
            check(p.equals(GlacialRockAssemblage.propose(91,id,valley,conditions)),"stable separate random streams");
            states.add(p.remnants().isEmpty()+"/"+p.erratics().isEmpty());
            if(p.erratics().size()==2)groups++;
            for(var r:p.all()){
                check(Math.hypot(r.x()-valley.x(),r.z()-valley.z())<130,"bounded parent corridor");
                check(r.addition(r.x()+200,r.z())==0,"compact support");
                check(ScientificTerrainV3.sampledVolume(r)>0,"positive actual volume");
                if(r.z()<valley.z())left++;else right++;
                sizes.add(r.length()+"/"+r.width());shapes.add(r.morphology());
                for(int u=-10;u<=10;u++)for(int v=-10;v<=10;v++)check(r.morphology().weight(u/10.,v/10.,r.erratic())>=0,"no negative rock");
            }
            for(var a:p.remnants())for(var b:p.erratics())check(Math.abs(b.x()-a.x()-19)>1e-6||Math.abs(b.z()-a.z()-13)>1e-6,"no old fixed pair offset");
        }
        check(states.size()==4,"both, neither, remnant-only, erratic-only all remain possible");
        check(groups>0&&left>0&&right>0&&sizes.size()>40&&shapes.size()>40,"nonconstant count, side, scale, shape");
        var noIce=new FiveScaleAtlas.Conditions(.6,.7,.5,.3,.1,.5,.3,.1);
        check(GlacialRockAssemblage.propose(91,"geolab:no_ice",valley,noIce).all().isEmpty(),"no unsupported glacial forms");
        var rock=new ScientificTerrainV3.SmallRock("test:retained",0,0,0,18,9,5,false);
        GlacialRockAssemblage.Heights absent=(x,z)->100,present=(x,z)->100+rock.addition(x,z);
        check(GlacialRockAssemblage.observe(rock,absent,present,present,present,(x,z,h)->false).visible(),"intact exposed remnant witnessed");
        check(!GlacialRockAssemblage.observe(rock,absent,present,absent,absent,(x,z,h)->false).visible(),"later erased remnant is not indexed");
        check(!GlacialRockAssemblage.observe(rock,absent,present,present,(x,z)->present.at(x,z)+3,(x,z,h)->false).visible(),"buried remnant is not indexed");
        check(!GlacialRockAssemblage.observe(rock,absent,present,present,present,(x,z,h)->true).visible(),"submerged remnant is not indexed");
        check(!GlacialRockAssemblage.observe(rock,absent,absent,absent,absent,(x,z,h)->false).visible(),"foundation-clipped proposal is not indexed");
        System.out.println("GLACIAL_ROCK_ASSEMBLAGE_TEST_OK checks="+checks+" states="+states+" groups="+groups+" distinct_sizes="+sizes.size()+" distinct_shapes="+shapes.size());
    }
}
