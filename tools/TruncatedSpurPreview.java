package com.geolab.worldgen.v3;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import javax.imageio.ImageIO;

/** First three precursor candidates, not selected for observation success. */
public final class TruncatedSpurPreview {
    public static void main(String[] args)throws Exception{
        long seed=19870423L;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
        boolean production=args.length>1&&args[1].equals("production");
        var candidates=new ArrayList<SpurDissection.Candidate>();
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var list=production?model.inheritedSpurs(rx,rz).accepted().stream().map(InheritedSpurPlan.Accepted::candidate).toList():SpurDissection.propose(seed,model.site(rx,rz),model::foundation).candidates();
            for(var c:list)if(candidates.size()<3)candidates.add(c);
        }
        int size=250,n=125;var image=new BufferedImage(810,940,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,810,940);g.setFont(new Font("SansSerif",Font.PLAIN,12));
        String[] names={"Original scaffold",production?"Composed inherited bed":"Local flank erosion",production?"Final dry surface":"Then parent valley cuts"};
        for(int r=0;r<candidates.size();r++){
            var c=candidates.get(r);double[][][] h=new double[3][n+2][n+2];
            for(int z=0;z<n+2;z++)for(int x=0;x<n+2;x++){
                double px=c.headX()+(x-n/2)*2,pz=c.headZ()+(z-n/2)*2;
                h[0][z][x]=model.foundation(px,pz);
                h[1][z][x]=production?model.inheritedBed(px,pz):h[0][z][x]-c.removal(px,pz);
                h[2][z][x]=production?model.dryHeight(px,pz):Math.min(model.glacialBedBeforeSpurs(px,pz),h[1][z][x]);
            }
            for(int p=0;p<3;p++){
                int ox=15+p*270,oy=40+r*290;
                for(int z=1;z<=n;z++)for(int x=1;x<=n;x++){
                    double dx=(h[p][z][x+1]-h[p][z][x-1])/4,dz=(h[p][z+1][x]-h[p][z-1][x])/4;
                    double light=(.7-.4*dx-.4*dz)/Math.sqrt(1+dx*dx+dz*dz);int v=(int)Math.clamp(85+120*light,25,225);
                    if(((int)Math.floor(h[p][z][x]))%10==0)v=Math.max(20,v-28);
                    g.setColor(new Color(v,v,v));g.fillRect(ox+(x-1)*2,oy+(z-1)*2,2,2);
                }
                g.setColor(Color.RED);g.drawOval(ox+size/2-4,oy+size/2-4,8,8);g.setColor(Color.BLACK);g.drawString(names[p],ox,oy-10);
            }
            g.drawString("Candidate "+r+" | "+c.id(),15,40+r*290+size+18);
        }
        g.setColor(Color.BLACK);g.drawString("250-block square; first 3 candidates; red: inherited head; grayscale relief + 10-block contours.",15,915);
        g.drawString(production?"Production dry heights incl. sediment; excludes water, snow and MC textures. NOT a client screenshot.":"Prototype only: excludes final sediment, water, snow and Minecraft textures. NOT a client screenshot.",15,932);
        g.dispose();var file=new java.io.File(args.length>0?args[0]:"build/truncated-spur-prototype-r2.png");ImageIO.write(image,"png",file);System.out.println(file.getAbsolutePath());
    }
}
