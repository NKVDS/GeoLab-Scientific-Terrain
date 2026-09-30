package com.geolab.worldgen.v3;

import java.util.List;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.HexFormat;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Run against pre/post refactor classpaths. Hash actual geometry, not labels. */
public final class TillCoverCompatibilityProbe {
    public static void main(String[] args)throws Exception{
        var digest=MessageDigest.getInstance("SHA-256");var buffer=ByteBuffer.allocate(8);int bodies=0,absent=0;
        var cut=new Cut("geolab:compat/cut",0,0,100,70,0,1,.8);
        var route=new Outlet("geolab:compat/route",0,0,250,0,100,70,48);
        for(int seed=0;seed<32;seed++)for(boolean dissected:new boolean[]{false,true})for(boolean sloped:new boolean[]{false,true}){
            var history=new MoraineHistory.Snapshot("geolab:compat/history",cut,route,100,.7,dissected,List.of());
            var plan=TillCover.plan(seed,history,(x,z)->sloped?100+.07*x+.04*z+.4*Math.sin(x*.03):100);
            digest.update((byte)(plan.proposal().isPresent()?1:0));
            if(plan.proposal().isEmpty()){absent++;continue;}bodies++;var p=plan.proposal().orElseThrow();var d=p.body();
            digest.update((byte)p.scenario().ordinal());
            for(double value:new double[]{d.x(),d.z(),d.axis(),d.length(),d.width(),d.thickness()})add(digest,buffer,value);
            int radius=(int)Math.ceil(Math.hypot(d.length(),d.width()));
            for(int z=(int)Math.floor(d.z())-radius;z<=Math.ceil(d.z())+radius;z++)
                for(int x=(int)Math.floor(d.x())-radius;x<=Math.ceil(d.x())+radius;x++)add(digest,buffer,d.addition(x,z));
        }
        System.out.printf("TILL_COVER_LEGACY_DIGEST bodies=%d absent=%d sha256=%s%n",bodies,absent,HexFormat.of().formatHex(digest.digest()));
    }
    private static void add(MessageDigest digest,ByteBuffer buffer,double value){buffer.clear();buffer.putLong(Double.doubleToLongBits(value));digest.update(buffer.array());}
}
