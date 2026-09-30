package com.geolab.worldgen.v3;

import java.util.*;

/** Fixed-domain adverse-interface audit against the supplied classpath/JAR.
 * Measures each accepted basin against its sampled host; not final materials. */
public final class BasinHostTransitionAudit {
    public static void main(String[] args) {
        boolean accommodated=args.length==1&&args[0].equals("accommodated");
        long seed=19870423L;
        var model=new ScientificTerrainV3(seed,"cirque_lake",new FiveScaleAtlas(seed,
                new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        int count=0;double worst=Double.NEGATIVE_INFINITY;String witness="none";
        for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++) {
            for(var a:model.overdeepenings(rx,rz).basins()) {
                count++;var s=a.shape();var cols=a.candidate().columns();
                int width=(int)Math.ceil(s.bounds().maxX())-(int)Math.floor(s.bounds().minX())+1;
                double local=Double.NEGATIVE_INFINITY;String detail="";
                for(int i=0;i<cols.size();i++)for(int stride:new int[]{1,width}) {
                    if(i+stride>=cols.size()||stride==1&&(i+1)%width==0)continue;
                    var p=cols.get(i);var q=cols.get(i+stride);
                    double dp=accommodated?a.removal(p.x(),p.z()):s.removal(p.x(),p.z(),p.host());
                    double dq=accommodated?a.removal(q.x(),q.z()):s.removal(q.x(),q.z(),q.host());
                    if(accommodated&&Math.abs(dp-dq)>1.25000001)throw new AssertionError("Spatial slope budget violated "+s.id());
                    if(dp==0&&dq==0)continue;
                    double before=Math.abs(q.host()-p.host());
                    double after=Math.abs(q.host()-dq-(p.host()-dp));double extra=after-before;
                    if(extra>local){local=extra;detail=String.format(Locale.ROOT,
                            "id=%s xyz=%d,%.9f,%d neighbor=%d,%.9f,%d floor=%.9f removal=%.9f,%.9f before_step=%.9f after_step=%.9f extra=%.9f",
                            s.id(),p.x(),p.host(),p.z(),q.x(),q.host(),q.z(),s.parent().floor(),dp,dq,before,after,extra);}
                }
                System.out.println("BASIN_INTERFACE "+detail);
                if(local>worst){worst=local;witness=detail;}
            }
            System.out.println("OWNER_COMPLETE "+rx+","+rz);
        }
        System.out.println("WORST_INTERFACE "+witness);
        System.out.println("CLASSES="+Overdeepening.class.getProtectionDomain().getCodeSource().getLocation());
        System.out.println("BASIN_HOST_AUDIT_OK basins="+count+" owners=25 seed="+seed+" profile=cirque_lake finite_atlas=-4,-4,9,9 accommodated="+accommodated);
    }
}
