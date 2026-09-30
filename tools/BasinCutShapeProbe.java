package com.geolab.worldgen.v3;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Isolated equations from the supplied JAR on diagnostic hosts. NOT sampled
 * Minecraft terrain, NOT evidence that the user saw this exact location. */
public final class BasinCutShapeProbe {
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Expected output PNG");
        var parent=new ScientificTerrainV3.Cut("geolab:diagnostic",0,0,100,42,0,1,2);
        var outlet=new ScientificTerrainV3.Outlet("geolab:diagnostic/outlet",0,0,200,0,105,78,40);
        double ice=.85,joints=.8;
        var broad=Overdeepening.candidate("geolab:diagnostic/broad",parent,outlet,Overdeepening.Kind.BROAD,ice,.5,(x,z)->100).shape();
        var slot=new CirqueFloorIncision.Slot("geolab:diagnostic/slot",parent,0,0,0,42*.62,42*(.13+.045*(1-joints)),8+16*ice*joints);
        var image=new BufferedImage(1200,750,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,1200,750);g.setFont(new Font("SansSerif",Font.BOLD,18));g.setColor(Color.BLACK);
        g.drawString("Installed JAR excavation equations on diagnostic hosts - NOT a game screenshot",20,27);
        g.setFont(new Font("SansSerif",Font.PLAIN,13));
        g.drawString("Grey: final bed on flat host. Orange: final bed on descending host (100 - 0.4*x). Dashed: descending host.",20,51);
        for(int row=0;row<2;row++)for(int section=0;section<2;section++){
            int left=65+section*590,top=100+row*325,w=490,h=235;
            g.setColor(Color.BLACK);g.drawString((row==0?"BROAD overdeepening":"LOCAL floor slot")+(section==0?" / along flow":" / across flow"),left,top-17);
            for(int y=20;y<=140;y+=20){int py=top+h-(y-20)*h/120;g.setColor(new Color(225,225,225));g.drawLine(left,py,left+w,py);g.setColor(Color.GRAY);g.drawString(""+y,left-29,py+4);}
            for(int x=-70;x<=70;x+=20){int px=left+(x+70)*w/140;g.setColor(Color.LIGHT_GRAY);g.drawLine(px,top,px,top+h);g.setColor(Color.GRAY);g.drawString(""+x,px-9,top+h+18);}
            double prior=Double.NaN,maxStep=0;
            for(int kind=0;kind<3;kind++){
                g.setColor(kind==0?new Color(125,125,125):kind==1?new Color(190,90,25):new Color(130,160,190));
                g.setStroke(kind==2?new BasicStroke(1,0,0,1,new float[]{4,4},0):new BasicStroke(2));
                int lastX=0,lastY=0;
                for(int d=-70;d<=70;d++){
                    double x=section==0?d:0,z=section==0?0:d,host=kind==0?100:100-.4*x;
                    double removal=kind==2?0:row==0?broad.removal(x,z,host):slot.removal(x,z,host);
                    double height=host-removal;
                    if(kind==1){if(Double.isFinite(prior))maxStep=Math.max(maxStep,Math.abs(height-prior));prior=height;}
                    int px=left+(d+70)*w/140,py=top+h-(int)Math.round((height-20)*h/120);
                    if(d> -70)g.drawLine(lastX,lastY,px,py);lastX=px;lastY=py;
                }
            }
            g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.PLAIN,13));
            String metric=String.format(java.util.Locale.ROOT,"Max adjacent-column height change: %.3f blocks (diagnostic only)",maxStep);
            g.drawString(metric,left,top+h+40);System.out.println((row==0?"BROAD":"SLOT")+" section="+section+" "+metric);
        }
        g.dispose();ImageIO.write(image,"png",new File(args[0]));
        System.out.println("BASIN_CUT_DIAGNOSTIC_JAR="+Overdeepening.class.getProtectionDomain().getCodeSource().getLocation());
        System.out.println("BASIN_CUT_DIAGNOSTIC_SAVED="+new File(args[0]).getAbsolutePath());
    }
}
