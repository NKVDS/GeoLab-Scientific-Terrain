package com.geolab.worldgen.v3;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Actual deterministic model sections, not Minecraft screenshots. No lakes,
 * deposits or rendering mods are sampled: isolate the ice-bed composition. */
public final class BasinProductionSectionProbe {
    record Example(String id, double x,double z,double axis,boolean broad) {}
    public static void main(String[] args)throws Exception {
        if(args.length<1||args.length>2)throw new IllegalArgumentException("Expected output prefix [worst]");
        long seed=19870423L;
        var model=new ScientificTerrainV3(seed,"cirque_lake",new FiveScaleAtlas(seed,
                new FiveScaleAtlas.Grid(-4,-4,9,9,FiveScaleAtlas.WORLD_CELL)));
        var examples=new ArrayList<Example>();
        boolean gotBroad=false,gotSlot=false;
        for(int rz=-2;rz<=2&&!(gotBroad&&gotSlot);rz++)for(int rx=-2;rx<=2&&!(gotBroad&&gotSlot);rx++) {
            var plan=model.overdeepenings(rx,rz);
            if(!gotBroad&&!plan.basins().isEmpty()) {
                var s=plan.basins().getFirst().shape();
                examples.add(new Example(s.id(),s.parent().x(),s.parent().z(),s.axis(),true));gotBroad=true;
            }
            if(!gotSlot)for(var s:model.site(rx,rz).slots()) {
                if(plan.basins().stream().anyMatch(b->b.shape().parent().id().equals(s.parent().id())))continue;
                examples.add(new Example(s.id(),s.x(),s.z(),s.axis(),false));gotSlot=true;break;
            }
        }
        if(!(gotBroad&&gotSlot))throw new IllegalStateException("Missing fixed-domain broad/slot witness");
        if(args.length==2&&args[1].equals("worst")){
            examples.clear();
            examples.add(new Example("geolab:site/-2/0/cut/1/overdeepening / fixed adverse interface",-1548,165,Math.PI/2,true));
            examples.add(new Example("geolab:site/1/-2/floor_slot/0 / unchanged comparison coordinates",931.1233798002363,-1259.112807341283,-1.1280740168396846,false));
        }
        var image=new BufferedImage(1400,800,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,1400,800);g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif",Font.BOLD,18));g.drawString("Actual model ice-bed sections / seed 19870423 / cirque_lake / finite atlas - NOT game screenshots",20,25);
        g.setFont(new Font("SansSerif",Font.PLAIN,14));g.drawString("Grey: before excavation. Orange: composed glacial bed. Fixed first witnesses; no visual cherry-picking.",20,49);
        var csv=new StringBuilder("id,section,d,x,z,host,ice_bed\n");
        for(int row=0;row<examples.size();row++) {
            var e=examples.get(row);System.out.println("SOURCE "+e);
            for(int section=0;section<2;section++) {
                double[][] values=new double[161][2];double min=Double.POSITIVE_INFINITY,max=-min,maxHost=0,maxBed=0;
                for(int i=0;i<161;i++) {
                    int d=i-80;double a=e.axis+(section==0?0:Math.PI/2),x=e.x+d*Math.cos(a),z=e.z+d*Math.sin(a);
                    values[i][0]=model.glacialBedBeforeSlots(x,z);values[i][1]=model.glacialBed(x,z);
                    for(double v:values[i]){min=Math.min(min,v);max=Math.max(max,v);}
                    if(i>0){maxHost=Math.max(maxHost,Math.abs(values[i][0]-values[i-1][0]));maxBed=Math.max(maxBed,Math.abs(values[i][1]-values[i-1][1]));}
                    csv.append(String.format(Locale.ROOT,"%s,%s,%d,%.6f,%.6f,%.9f,%.9f%n",e.id,section==0?"along":"across",d,x,z,values[i][0],values[i][1]));
                }
                min=Math.floor((min-5)/10)*10;max=Math.ceil((max+5)/10)*10;
                int left=65+section*690,top=107+row*347,w=605,h=245;
                boolean fixedAxes=args.length==2&&args[1].equals("worst")&&row==0;
                g.setColor(Color.BLACK);g.drawString((e.broad?"BROAD":"LOCAL SLOT")+" / "+(fixedAxes?(section==0?"world Z audit":"world X audit"):(section==0?"along flow":"across flow")),left,top-29);
                g.setFont(new Font("SansSerif",Font.PLAIN,11));g.drawString(e.id,left,top-12);g.setFont(new Font("SansSerif",Font.PLAIN,14));
                for(double y=min;y<=max;y+=20){int py=top+h-(int)((y-min)*h/(max-min));g.setColor(new Color(230,230,230));g.drawLine(left,py,left+w,py);g.setColor(Color.GRAY);g.drawString(""+(int)y,left-35,py+4);}
                for(int d=-80;d<=80;d+=20){int px=left+(d+80)*w/160;g.setColor(new Color(230,230,230));g.drawLine(px,top,px,top+h);g.setColor(Color.GRAY);g.drawString(""+d,px-10,top+h+18);}
                g.setStroke(new BasicStroke(2));
                for(int kind=0;kind<2;kind++){g.setColor(kind==0?Color.GRAY:new Color(190,90,25));for(int i=1;i<161;i++)g.drawLine(left+(i-1)*w/160,top+h-(int)((values[i-1][kind]-min)*h/(max-min)),left+i*w/160,top+h-(int)((values[i][kind]-min)*h/(max-min)));}
                String metric=String.format(Locale.ROOT,"Max 1-block step: before %.3f / ice bed %.3f",maxHost,maxBed);
                g.setColor(Color.BLACK);g.drawString(metric,left,top+h+41);System.out.println((e.broad?"BROAD":"SLOT")+" section="+section+" "+metric);
            }
        }
        g.dispose();Files.writeString(Path.of(args[0]+".csv"),csv);
        ImageIO.write(image,"png",Path.of(args[0]+".png").toFile());
        System.out.println("CLASSES="+Overdeepening.class.getProtectionDomain().getCodeSource().getLocation());
        System.out.println("PRODUCTION_ICE_SECTIONS_OK "+Path.of(args[0]).toAbsolutePath());
    }
}
