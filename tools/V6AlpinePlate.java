// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Reproject the polar field site in formats 12 and 14 without opening a save. */
class V6AlpinePlate {
    static final int X = -3467, Z = -700, N = 100, UNIT = 6;
    static final Color TEXT = new Color(0x173745), BG = new Color(0xf5f8f8);
    static final Color ICE = new Color(0x79c6d8), WATER = new Color(0x145194);
    static final Color SNOW = new Color(0xf8ffff), TILL = new Color(0xd4ad62), BED = new Color(0x677372);
    static final Color CUT = new Color(0xbc3820), SKY = new Color(0xe0eaea);

    static void text(Graphics2D g, int x, int y, int size, String label) {
        g.setColor(TEXT);
        g.setFont(new Font("Microsoft YaHei", size > 21 ? Font.BOLD : Font.PLAIN, size));
        g.drawString(label,x,y);
    }

    static Color layer(V6ColumnProfile c, int y) {
        if (y > c.topY()) return SKY;
        if (y > c.solidOrIceTopY()) return c.hasSurfaceWater() ? WATER : SNOW;
        if (y <= c.bedrockTopY()) return BED;
        int base = c.mineralGroundTopY();
        if (y <= base || y > base + c.iceThicknessBlocks()) return TILL;
        if (y <= base + c.subglacialCavityBlocks()) return y == base + 1 ? WATER : SKY;
        return ICE;
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createDirectory(Path.of(args[0]));
        var image = new BufferedImage(1420,1190,BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(BG);
        g.fillRect(0,0,1420,1190);
        text(g,60,52,34,"极地山原的冰斗与泄水路径");
        text(g,60,86,19,"GeoLab    /    F    70° N    Im-B    f      ·      同种子逐格重建      ·      俯视范围 100 × 100 m      ·      北向上");
        var table = new StringBuilder("format,x,z,bedrock_y,ice_m,water_y,snow_eighths,surface_y,situation\n");
        var samples = new V6ColumnProfile[2][N];
        int low = 0, high = 0;
        for (int k=0; k<2; k++) {
            var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
            var id = new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,"F",70,"Im-B","f",
                    "ELEVATED_ALPINE_PLATEAU").resolveIdentity(-164967214050149781L,registry,12+2*k);
            var en = new V6PipelineEngine(id,registry);
            int left = 72+k*700;
            text(g,left,133,24,k==0 ? "V6.12    露底的单格路径" : "V6.14    连续的冰雪覆盖");
            for (int j=0;j<N;j++) for (int i=0;i<N;i++) {
                var c=en.projectColumn(X+i-40,Z+j-50);
                g.setColor(layer(c,c.topY()));
                g.fillRect(left+i*UNIT,155+j*UNIT,UNIT,UNIT);
                if (i != 40) continue;
                samples[k][j]=c;
                low=Math.min(low,c.bedrockTopY()-3);
                high=Math.max(high,c.topY()+5);
                table.append(String.format("%d,%d,%d,%d,%d,%s,%d,%d,%s%n",12+2*k,X,c.worldZ(),c.bedrockTopY(),
                        c.iceThicknessBlocks()-c.subglacialCavityBlocks(),c.hasSurfaceWater()?c.waterSurfaceY():"",
                        c.snowBlocks()*8+c.snowLayers(),c.topY(),c.situationId()));
            }
            g.setColor(TEXT);
            g.drawRect(left,155,600,600);
            g.setColor(CUT);
            g.drawLine(left+243,155,left+243,755);
            g.setStroke(new BasicStroke(2));
            g.drawOval(left+232,447,22,22);
            g.setStroke(new BasicStroke(1));
            text(g,left,791,19,"X = −3467      ·      Z = −700 与 −699 的表面高差    "
                    + Math.abs(samples[k][50].topY()-samples[k][51].topY())+" m");
        }
        double scale=262.0/(high-low+1);
        for (int k=0;k<2;k++) {
            int left=72+k*700;
            for(int j=0;j<N;j++) for(int y=low;y<=high;y++){
                g.setColor(layer(samples[k][j],y));
                int py=817+(int)((high-y)*scale);
                g.fillRect(left+j*6,py,6,Math.max(1,817+(int)((high-y+1)*scale)-py));
            }
            g.setColor(CUT);
            g.drawLine(left+303,817,left+303,1078);
            for (int y=0; y<=high; y+=20) {
                int py=817+(int)((high-y)*scale);
                text(g,left-47,py+5,15,"Y"+y);
                g.drawLine(left-4,py,left-1,py);
            }
            text(g,left,1103,16,"北   Z −750");
            text(g,left+270,1103,16,"Z −700");
            text(g,left+513,1103,16,"南   Z −651");
        }
        Color[] colors={BED,TILL,ICE,WATER,SNOW};
        String[] names={"基岩","堆积物","冰层","水体","雪层"};
        for(int i=0;i<5;i++){
            g.setColor(colors[i]);g.fillRect(72+i*135,1140,24,20);
            g.setColor(TEXT);g.drawRect(72+i*135,1140,24,20);
            text(g,105+i*135,1158,18,names[i]);
        }
        text(g,775,1158,17,"红圈为存档退出点。剖面共用纵轴，薄雪以所在格显示。");
        g.dispose();
        ImageIO.write(image,"png",dir.resolve("polar-section.png").toFile());
        Files.writeString(dir.resolve("polar-section.csv"),table);
    }
}
