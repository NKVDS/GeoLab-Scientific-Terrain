// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Two registered maps and a true-scale transverse profile of the monsoon field site. */
final class V6ChannelPlate {
    private static final int INK=0x183844, WATER=0x0068bb, POOL=0x003a72, SNOW=0xf8fcfc;
    private static final int BED=0x919d9c, DRIFT=0xb8a37a, MOSS=0x74987a;
    private static final long SEED=4293595612900914243L;

    private static void label(Graphics2D g,int x,int y,int size,String s) {
        g.setColor(new Color(INK));
        g.setFont(new Font("Microsoft YaHei",size>21?Font.BOLD:Font.PLAIN,size));
        g.drawString(s,x,y);
    }

    private static int tone(int base,double slope) {
        double k=Math.clamp(0.94+0.053*slope,0.69,1.05);
        var c=new Color(base);
        return new Color(Math.min(255,(int)(k*c.getRed())),Math.min(255,(int)(k*c.getGreen())),
                Math.min(255,(int)(k*c.getBlue()))).getRGB();
    }

    private static int water(V6ColumnProfile c) {
        return c.waterSurfaceY()-c.solidOrIceTopY()>1 ? POOL : WATER;
    }

    private static void map(Graphics2D g,PrintWriter table,V6PipelineEngine e,
                            int sx,int sy,int x0,int z0,int columns,int rows,int unit) {
        var heights=new int[rows+2][columns+2];
        var surface=new V6ColumnProfile[rows][columns];
        for (int j=-1;j<=rows;j++) for (int i=-1;i<=columns;i++) {
            var c=e.projectColumn(i+x0,j+z0);
            heights[j+1][i+1]=c.topY();
            if (i>=0 && j>=0 && i<columns && j<rows) surface[j][i]=c;
        }
        int wetted=0, deepest=0;
        for (int j=0;j<rows;j++) for (int i=0;i<columns;i++) {
            var c=surface[j][i];
            int color=c.groundCover()!=V6ColumnProfile.Cover.NONE ? MOSS : c.depositThicknessBlocks()>0 ? DRIFT : BED;
            if (c.snowBlocks()>0 || c.snowLayers()>0) color=SNOW;
            double slope=heights[j+1][i+2]-heights[j+1][i]+heights[j+2][i+1]-heights[j][i+1];
            if (c.hasSurfaceWater()) {
                wetted++;
                deepest=Math.max(deepest,c.waterSurfaceY()-c.solidOrIceTopY());
                color=water(c);
            } else color=tone(color,slope);
            g.setColor(new Color(color));
            g.fillRect(sx+i*unit,sy+j*unit,unit,unit);
            table.println(e.identity().formatVersion()+","+c.worldX()+","+c.worldZ()+","+c.bedrockTopY()+","
                    +c.solidOrIceTopY()+","+c.topY()+","+(c.hasSurfaceWater()?c.waterSurfaceY():"")+","
                    +c.flowLevel()+","+(8*c.snowBlocks()+c.snowLayers())+","+c.situationId());
        }
        g.setColor(new Color(INK));
        g.fillRect(sx+16,sy+rows*unit-18,10*unit,4);
        label(g,sx+16,sy+rows*unit-25,16,"10 m");
        label(g,sx,sy+rows*unit+27,18,"水面 "+wetted+" 格     最深 "+deepest+" 格");
    }

    private static void section(Graphics2D g,V6PipelineEngine e,int x0,int y0) {
        for (int i=0;i<36;i++) {
            var c=e.projectColumn(52+i,-684);
            for (int y=2217;y<=2230;y++) {
                if (y>c.topY()) continue;
                int color=y<=c.bedrockTopY() ? BED : y<=c.solidOrIceTopY() ? DRIFT
                        : c.hasSurfaceWater() ? water(c) : SNOW;
                int height=c.snowLayers()>0 && y==c.topY() ? 2*c.snowLayers() : 16;
                g.setColor(new Color(color));
                g.fillRect(x0+i*16,y0+(2231-y)*16-height,15,height-1);
            }
        }
        for (int i=0;i<36;i+=6) label(g,x0+i*16-4,y0+245,15,""+(52+i));
    }

    public static void main(String[] args) throws Exception {
        var dir=Files.createDirectory(Path.of(args[0]));
        var canvas=new BufferedImage(1280,1420,BufferedImage.TYPE_INT_RGB);
        var g=canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xedf2f2));
        g.fillRect(0,0,1280,1420);
        label(g,44,50,32,"亚热带山原的溪流与岸坡");
        label(g,44,84,18,"同一种子与气候  ·  北纬 28°  /  C  /  Im-A  /  w  ·  俯视北向上  ·  生成模型逐米回放");
        label(g,44,163,18,"雪谷溪段    X = 20 至 115，Z = −716 至 −621");
        label(g,44,849,18,"谷底溪段    X = −202 至 −89，Z = 180 至 219");
        label(g,44,1129,18,"雪谷横断面    Z = −684，X = 52 至 87，Y = 2217 至 2230    横纵等比例，水体按所占方块表示");
        try (var table=new PrintWriter(Files.newBufferedWriter(dir.resolve("channel-columns.csv")))) {
            table.println("format,x,z,rock_y,solid_y,top_y,water_y,flow_level,snow_eighths,situation");
            for (int k=0;k<2;k++) {
                var registry=new V6ModuleRegistry().register(new GlaciatedAlpineModule());
                var draft=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,"C",28,"Im-A","w","ELEVATED_ALPINE_PLATEAU");
                var e=new V6PipelineEngine(draft.resolveIdentity(SEED,registry,15+k),registry);
                int x=44+616*k;
                label(g,x,128,24,k==0 ? "V6.15" : "V6.16");
                map(g,table,e,x,177,20,-716,96,96,6);
                map(g,table,e,x,863,-202,180,114,40,5);
                section(g,e,x,1146);
            }
            if (table.checkError()) throw new java.io.IOException("Section export failed");
        }
        String[] names={"水面","深水","积雪","岩面","沉积物","土被"};
        int[] colors={WATER,POOL,SNOW,BED,DRIFT,MOSS};
        for (int i=0;i<names.length;i++) {
            g.setColor(new Color(colors[i]));
            g.fillRect(525+118*i,31,22,22);
            label(g,556+118*i,49,18,names[i]);
        }
        g.dispose();
        ImageIO.write(canvas,"png",dir.resolve("channel-comparison.png").toFile());
        System.out.println("V6_CHANNEL_PLATE_OK "+dir);
    }
}
