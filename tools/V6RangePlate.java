// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.*;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Plan views of actual columns. Fixed metres per pixel and the same hillshade in both panels. */
final class V6RangePlate {
    static final int N=288;
    static final long SEED=-3788939384591287680L;
    static final V6ModuleRegistry REGISTRY=new V6ModuleRegistry().register(new GlaciatedAlpineModule());

    static int surface(V6ColumnProfile p) {
        if (p.hasSurfaceWater()) return p.hasFlowingWater()?0x2599c4:0x317cb9;
        if (p.iceThicknessBlocks()>0) return 0x99d8e6;
        if (p.snowBlocks()>0 || p.snowLayers()>0) return 0xe6f4ff;
        if (p.plant()==V6ColumnProfile.Plant.SHRUB) return 0x235b39;
        if (p.plant()==V6ColumnProfile.Plant.FERN) return 0x427a46;
        return switch (p.groundCover()) {
            case MEADOW -> 0x85a956;
            case WET_SOIL -> 0x63a574;
            case SNOWBED,TUNDRA -> 0x96a479;
            case STEPPE -> 0xbca878;
            case SKELETAL -> 0x938c75;
            case NONE -> p.depositType()==null ? 0x93918e : p.depositType().gravityFalling()?0xb8ac97:0xaa977c;
        };
    }

    static void panel(Graphics2D g,int left,String moisture,String season,int x,int z) {
        var spec=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,
                "Dc",43,moisture,season,"DEEPLY_INCISED_RANGE");
        var engine=new V6PipelineEngine(spec.resolveIdentity(SEED,REGISTRY,17),REGISTRY);
        int[] floor=new int[N*N];
        int[] tones=new int[N*N];
        int flow=0,plants=0,ice=0,wet=0;
        for(int j=0;j<N;j++) for(int i=0;i<N;i++) {
            var c=engine.projectColumn(x+i,z+j);
            int k=i+j*N;
            floor[k]=c.hasSurfaceWater()?c.waterSurfaceY():c.solidOrIceTopY();
            tones[k]=surface(c);
            if(c.hasFlowingWater()) flow++;
            if(c.plant()!=V6ColumnProfile.Plant.NONE)plants++;
            if(c.groundIceDepth()>0)ice++;
            if(c.groundCover()==V6ColumnProfile.Cover.WET_SOIL)wet++;
        }
        for(int j=0;j<N;j++) for(int i=0;i<N;i++) {
            int k=i+j*N;
            double diff=(floor[Math.max(0,i-1)+j*N]-floor[Math.min(N-1,i+1)+j*N]
                    +floor[i+Math.max(0,j-1)*N]-floor[i+Math.min(N-1,j+1)*N])*0.125;
            double light=1+0.41*Math.tanh(diff);
            int rgb=tones[k];
            g.setColor(new Color(Math.min(255,(int)((rgb>>16)*light)),Math.min(255,(int)(((rgb>>8)&255)*light)),
                    Math.min(255,(int)((rgb&255)*light))));
            g.fillRect(left+i*2,61+j*2,2,2);
        }
        g.setColor(new Color(0x263233));
        g.setFont(new Font("SansSerif",Font.BOLD,19));
        g.drawString("Dc   /   "+moisture+"   /   "+season,left,39);
        g.setFont(new Font("SansSerif",Font.PLAIN,15));
        g.drawString("Flowing water   "+flow+"      Wet soil   "+wet+"      Plants   "+plants,left,662);
        System.out.println(moisture+" flowing="+flow+" wet="+wet+" plant="+plants+" groundIce="+ice);
    }

    public static void main(String[] args) throws Exception {
        int x=Integer.parseInt(args[1]),z=Integer.parseInt(args[2]);
        var image=new BufferedImage(1224,722,BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xf5f7f5));
        g.fillRect(0,0,image.getWidth(),image.getHeight());
        panel(g,24,"Im-A","f",x,z);
        panel(g,624,"Im-D_E","f",x,z);
        g.drawString("GeoLab 6.17     /     X "+x+"    Z "+z+"     /     288 m per panel     /     North up",24,700);
        g.fillRect(1098,694,100,3);
        g.drawString("50 m",1047,700);
        g.dispose();
        try (var out=Files.newOutputStream(Path.of(args[0]),StandardOpenOption.CREATE_NEW)) {
            ImageIO.write(image,"png",out);
        }
    }
}
