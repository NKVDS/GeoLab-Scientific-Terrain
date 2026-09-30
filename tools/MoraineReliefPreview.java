import com.geolab.worldgen.v3.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.imageio.ImageIO;

/** Fixed-order one-block dry-surface diagnostic. Approximate palette, NOT
 * Minecraft textures or an actual-block screenshot. No favorable selection. */
public final class MoraineReliefPreview {
    public static void main(String[] args)throws Exception{
        boolean covers=args.length>1&&args[1].equals("--covers");
        long seed=19870423L;var model=covers?new ScientificTerrainV3(seed,"typical_landscape"):
                new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
        var bodies=new ArrayList<ScientificTerrainV3.Deposit>();
        int offset=args.length>2?Integer.parseInt(args[2]):0,seen=0;
        for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++)for(var d:model.materials(x,z).deposits())
            if(d.cover()==ScientificTerrainV3.Cover.TILL&&(!covers||d.shape()==ScientificTerrainV3.DepositShape.TILL_COVER)&&seen++>=offset&&bodies.size()<6)bodies.add(d);
        int w=400,h=330,n=91;var image=new BufferedImage(1200,730,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,image.getWidth(),image.getHeight());g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.PLAIN,12));
        g.drawString("Fixed funded till "+(covers?"covers":"bodies")+" #"+(offset+1)+" onward | one-block dry surface | yellow outlines: selected body | NOT Minecraft",12,19);
        for(int k=0;k<bodies.size();k++){
            var d=bodies.get(k);int ox=(int)Math.floor(d.x())-n/2,oz=(int)Math.floor(d.z())-n/2;
            double[][] heights=new double[n][n];Color[][] colors=new Color[n][n];boolean[][] target=new boolean[n][n];int targetColumns=0;double min=1e9,max=-1e9;
            for(int z=0;z<n;z++)for(int x=0;x<n;x++){
                int wx=ox+x,wz=oz+z;double y=Math.floor(model.dryHeight(wx,wz));heights[x][z]=y;min=Math.min(min,y);max=Math.max(max,y);
                Color color=new Color(148,151,148);var layers=model.materialLayers(wx,wz);
                if(!layers.isEmpty()){
                    var top=layers.getLast();
                    if(top.sourceId().equals(d.id())){target[x][z]=true;targetColumns++;}
                    if(top.cover()==ScientificTerrainV3.Cover.TILL){
                        var grain=TillFabric.grain(top.tillFabric(),wx,(int)y,wz);
                        color=switch(grain){case MATRIX->new Color(124,92,65);case GRAVEL->new Color(138,133,126);case HOST_CLAST->new Color(156,157,153);case BROKEN_CLAST->new Color(111,112,109);};
                    }else if(top.cover()==ScientificTerrainV3.Cover.SEDIMENT)color=new Color(146,153,167);
                }
                colors[x][z]=color;
            }
            // Fit BOTH projected axes. Vertical-only fitting let neighboring
            // panels overlap and made apparent geometry impossible to judge.
            double scale=Math.min((w-24.0)/(2*(n-1)*1.7),260.0/((n-1)*.9+(max-min)*1.25));
            int px=k%3*w+w/2,py=k/3*h+64;
            for(int diagonal=0;diagonal<2*(n-1);diagonal++)for(int x=0;x<n-1;x++){
                int z=diagonal-x;if(z<0||z>=n-1)continue;
                int[] xs=new int[4],ys=new int[4];int[] dx={0,1,1,0},dz={0,0,1,1};
                for(int c=0;c<4;c++){
                    int xx=x+dx[c],zz=z+dz[c];xs[c]=(int)Math.round(px+(xx-zz)*1.7*scale);
                    ys[c]=(int)Math.round(py+((xx+zz)*.45+(max-heights[xx][zz])*1.25)*scale);
                    if(xs[c]<k%3*w+10||xs[c]>(k%3+1)*w-10||ys[c]<py||ys[c]>py+261)
                        throw new AssertionError("Diagnostic projection escaped its panel");
                }
                double slope=(heights[x+1][z]-heights[x][z])*.08-(heights[x][z+1]-heights[x][z])*.06;
                double light=Math.clamp(.92+slope,.45,1.25);var color=colors[x][z];
                g.setColor(new Color((int)Math.clamp(color.getRed()*light,0,255),(int)Math.clamp(color.getGreen()*light,0,255),(int)Math.clamp(color.getBlue()*light,0,255)));
                g.fillPolygon(xs,ys,4);
                if(target[x][z]&&(x==0||z==0||!target[x+1][z]||!target[x][z+1]||!target[Math.max(0,x-1)][z]||!target[x][Math.max(0,z-1)])){
                    g.setColor(new Color(214,176,72));g.drawPolygon(xs,ys,4);
                }
            }
            g.setColor(Color.BLACK);g.drawString(d.id().replace("geolab:site/",""),k%3*w+12,k/3*h+45);
            g.drawString(String.format("L=%.1f W=%.1f H=%.1f | window 91 x 91 blocks",d.length(),d.width(),d.thickness()),k%3*w+12,(k+3)/3*h+26);
            System.out.println("MORAINE_RELIEF_SAMPLE id="+d.id()+" origin="+ox+","+oz+" min="+min+" max="+max+" target_columns="+targetColumns);
        }
        g.setColor(Color.BLACK);g.drawString("Dry terrain only: water, snow and 3-D passages omitted. Fixed world-axis view. Diagnostic cannot certify in-game appearance.",12,715);g.dispose();
        Path out=Path.of(args.length==0?"build/moraine-034-relief-r1.png":args[0]);ImageIO.write(image,"png",out.toFile());System.out.println("MORAINE_RELIEF_SAVED "+out.toAbsolutePath());
    }
}
