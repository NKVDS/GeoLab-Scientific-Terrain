import com.geolab.worldgen.v3.TillFabric;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Diagnostic class-color swatches only; not Minecraft block textures. */
public final class TillFabricPreview {
    public static void main(String[] args) throws Exception {
        var weak=new TillFabric.SourceMix();weak.add(10,.1,.8,.9);
        var strong=new TillFabric.SourceMix();strong.add(10,.9,.2,.3);
        var mixed=new TillFabric.SourceMix();mixed.add(10,.1,.8,.9);mixed.add(30,.9,.2,.3);
        var recipes=new TillFabric.Recipe[]{weak.finish(29,"test:source"),strong.finish(29,"test:source"),mixed.finish(29,"test:source")};
        String[] labels={"More comminuted source","More resistant source","Volume-weighted mixture"};
        Color[] colors={new Color(150,115,77),new Color(177,172,166),new Color(111,121,126),new Color(63,76,83)};
        var image=new BufferedImage(1000,430,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,1000,430);g.setFont(new Font("SansSerif",Font.PLAIN,15));g.setColor(Color.BLACK);
        g.drawString("Till grain-class diagnostic | same texture seed, different source recipes | NOT Minecraft textures",18,25);
        for(int col=0;col<3;col++) {
            var r=recipes[col];int left=18+col*328;g.setColor(Color.BLACK);g.drawString(labels[col],left,55);
            for(int x=0;x<96;x++)for(int z=0;z<96;z++) {
                g.setColor(colors[TillFabric.grain(r,x-48,0,z-48).ordinal()]);g.fillRect(left+3*x,75+3*z,3,3);
            }
            g.setColor(Color.BLACK);g.drawString(String.format(java.util.Locale.ROOT,"matrix %.0f%% | gravel %.0f%% | clasts %.0f%%",100*r.fractions().matrix(),100*r.fractions().gravel(),100*r.fractions().clasts()),left,386);
        }
        g.drawString("Brown: fine-matrix proxy   Light gray: gravel   Gray/dark: intact/broken host clasts",18,417);g.dispose();
        Path output=Path.of(args[0]);Files.createDirectories(output.toAbsolutePath().getParent());
        ImageIO.write(image,"png",output.toFile());System.out.println(output.toAbsolutePath());
    }
}
