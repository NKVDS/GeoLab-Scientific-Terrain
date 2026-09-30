package com.geolab.worldgen.v3;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Candidate field on actual production-sampled hosts. No lake/deposit/client
 * rendering, and no claim that this is a geological reconstruction. */
public final class AbrasionPlanViewProbe {
    public static void main(String[] args)throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("Expected image path");
        long seed=19870423;var model=new ScientificTerrainV3(seed,"cirque_lake",new FiveScaleAtlas(seed,
                new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        var examples=java.util.List.of(
            model.overdeepenings(-2,0).basins().stream().filter(b->b.shape().parent().id().endsWith("/cut/1")).findFirst().orElseThrow(),
            model.overdeepenings(-1,-3).basins().stream().filter(b->b.shape().parent().id().endsWith("/cut/1")).findFirst().orElseThrow());
        var image=new BufferedImage(1500,1040,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,1500,1040);g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.BOLD,19));
        g.drawString("Production-sampled host + individual abrasion field / seed 19870423 - NOT Minecraft screenshots",20,30);
        g.setFont(new Font("SansSerif",Font.PLAIN,14));g.drawString("North up; host/bed share a colour scale within each row. Contours: 5 blocks; excavation: 2 blocks. No water or sediment.",20,53);
        for(int row=0;row<examples.size();row++){
            var b=examples.get(row);var bounds=b.shape().bounds();int x0=(int)Math.floor(bounds.minX()),z0=(int)Math.floor(bounds.minZ());
            int nx=(int)Math.ceil(bounds.maxX())-x0+1,nz=(int)Math.ceil(bounds.maxZ())-z0+1;
            double[][] values=new double[3][nx*nz];double min=Double.POSITIVE_INFINITY,max=-min,maxDepth=0;
            for(var p:b.candidate().columns()){
                int i=(p.z()-z0)*nx+p.x()-x0;double removal=b.removal(p.x(),p.z());
                values[0][i]=p.host();values[1][i]=p.host()-removal;values[2][i]=removal;
                min=Math.min(min,values[1][i]);max=Math.max(max,values[0][i]);maxDepth=Math.max(maxDepth,removal);
            }
            int top=120+row*455;g.setColor(Color.BLACK);g.drawString(b.shape().id()+" / "+b.shape().kind(),25,top-28);
            for(int panel=0;panel<3;panel++){
                int left=25+panel*495,w=445,h=360;double scale=Math.min(w/(double)nx,h/(double)nz);
                int pw=(int)(nx*scale),ph=(int)(nz*scale);double range=panel==2?Math.max(1,maxDepth):max-min;
                var raster=new BufferedImage(nx,nz,BufferedImage.TYPE_INT_RGB);
                for(int z=0;z<nz;z++)for(int x=0;x<nx;x++){
                    int i=z*nx+x;double v=values[panel][i],normal=(v-(panel==2?0:min))/range;
                    int color=panel==2?Color.HSBtoRGB(.63f-(float)(.55*normal),.7f,.96f):Color.HSBtoRGB(.53f-(float)(.43*normal),.34f,.92f);
                    double interval=panel==2?2:5;boolean contour=x>0&&(int)Math.floor(v/interval)!=(int)Math.floor(values[panel][i-1]/interval)
                            ||z>0&&(int)Math.floor(v/interval)!=(int)Math.floor(values[panel][i-nx]/interval);
                    if(contour){var c=new Color(color);color=new Color((int)(c.getRed()*.65),(int)(c.getGreen()*.65),(int)(c.getBlue()*.65)).getRGB();}
                    raster.setRGB(x,z,color);
                }
                g.drawImage(raster,left,top,pw,ph,null);g.setColor(Color.BLACK);g.drawString(new String[]{"Inherited host","Host minus accommodated abrasion","Actual excavation (not proposal)"}[panel],left,top+ph+24);
                g.drawString(String.format(java.util.Locale.ROOT,"range %.2f..%.2f blocks; %d x %d columns",panel==2?0:min,panel==2?maxDepth:max,nx,nz),left,top+ph+45);
            }
            System.out.printf("PLAN_VIEW_SOURCE id=%s kind=%s columns=%d volume=%.9f max_depth=%.9f below_reference=%d%n",b.shape().id(),b.shape().kind(),nx*nz,b.removedVolume(),maxDepth,b.belowReferenceColumns());
        }
        g.dispose();ImageIO.write(image,"png",Path.of(args[0]).toFile());System.out.println("PLAN_VIEW_SAVED="+Path.of(args[0]).toAbsolutePath());
    }
}
