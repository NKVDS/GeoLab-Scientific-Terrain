package com.geolab.worldgen.v3;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Final model substrate census only, not Minecraft rendering. Fixed owner order. */
public final class TillCoverObservationPreview {
    private record Item(int rx,int rz,ScientificTerrainV3.Deposit body,TillCoverObservation.Observation observed){}
    public static void main(String[] args)throws Exception{
        var model=new ScientificTerrainV3(19870423L,"typical_landscape");
        var items=new java.util.ArrayList<Item>();
        for(int[] owner:new int[][]{{-1,-1},{1,0},{0,1},{1,1}}){
            var material=model.materials(owner[0],owner[1]);
            for(var compiled:model.observeTillCovers(owner[0],owner[1])){
                var o=compiled.observation();var d=material.deposits().stream().filter(b->b.id().equals(o.id())).findFirst().orElseThrow();
                items.add(new Item(owner[0],owner[1],d,o));
            }
        }
        if(items.isEmpty()||items.size()>40)throw new IllegalStateException("Preview body budget; do not silently crop");
        int height=30+430*((items.size()+4)/5);var image=new BufferedImage(1500,height,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,1500,height);g.setFont(new Font("SansSerif",Font.PLAIN,12));g.setColor(Color.BLACK);
        g.drawString("Positive support census | green=1, ochre=2, brown=3+, blue=water, grey=other/unqueried | red=anchor | NOT Minecraft",12,20);
        int panel=0;
        for(var item:items){
                var d=item.body();var o=item.observed();int[] owner={item.rx(),item.rz()};
                int origin=(panel%5)*300,dy=(panel/5)*430;panel++;
                int n=133,x0=(int)Math.floor(d.x())-n/2,z0=(int)Math.floor(d.z())-n/2;
                if(Math.ceil(Math.hypot(d.length(),d.width()))>65)throw new IllegalStateException("Full footprint outside preview");
                g.translate(0,dy);
                for(int z=0;z<n;z++)for(int x=0;x<n;x++){
                    int wx=x+x0,wz=z+z0;Color color=new Color(233,234,231);
                    if(d.addition(wx,wz)>0){
                        var s=model.moraineSurface(wx,wz);
                        if(s.submerged())color=new Color(135,187,215);
                        else if(d.id().equals(s.sourceId()))color=s.thickness()>=3?new Color(119,67,34):s.thickness()==2?new Color(204,166,74):new Color(114,167,113);
                    }
                    g.setColor(color);g.fillRect(origin+12+x*2,42+z*2,2,2);
                }
                if(o.visible()){
                    int ax=origin+12+(o.x()-x0)*2,az=42+(o.z()-z0)*2;
                    if(ax<origin+12||ax>=origin+12+n*2||az<42||az>=42+n*2)throw new IllegalStateException("Anchor outside preview");
                    g.setColor(Color.RED);g.drawOval(ax-4,az-4,8,8);
                }
                g.setColor(Color.BLACK);g.drawString("owner "+owner[0]+","+owner[1]+" | "+o.status(),origin+12,332);
                g.drawString("columns="+o.exposedColumns()+" patches="+o.significantPatches(),origin+12,351);
                g.drawString("max="+o.maxThickness()+" thick="+o.thickColumns(),origin+12,369);
                g.drawString("thin="+o.thin()+" patchy="+o.patchy(),origin+12,388);
                g.drawString("thick="+o.thick()+" parent="+(d.id().contains("/bed_history/")?"cut floor":"route"),origin+12,407);
                g.translate(0,-dy);System.out.println("CENSUS_PANEL id="+d.id()+" status="+o.status());
        }
        g.dispose();ImageIO.write(image,"png",new File(args[0]));System.out.println("TILL_COVER_FINAL_CENSUS_PREVIEW_OK panels="+panel+" file="+args[0]);
    }
}
