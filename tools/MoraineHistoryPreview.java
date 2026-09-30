import com.geolab.worldgen.v3.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import javax.imageio.ImageIO;

/** Fixed-order parent sample; colors show only the topmost composed material
 * belonging to that parent's history. NOT a Minecraft screenshot or texture. */
public final class MoraineHistoryPreview {
    public static void main(String[] args)throws Exception{
        long seed=19870423L;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new FiveScaleAtlas.Grid(-2,-2,5,5,FiveScaleAtlas.WORLD_CELL)));
        var plans=new ArrayList<MoraineHistory.Plan>();
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++)for(var h:model.site(rx,rz).moraineHistories())if(plans.size()<6)plans.add(h);
        int panel=280,cell=4,n=61;
        var image=new BufferedImage(840,660,BufferedImage.TYPE_INT_RGB);var g=image.createGraphics();
        g.setColor(Color.WHITE);g.fillRect(0,0,840,660);g.setColor(Color.BLACK);g.setFont(new Font("SansSerif",Font.PLAIN,12));
        g.drawString("Final composed material | 6 parents in fixed owner order | seed 19870423 | NOT Minecraft textures",10,18);
        for(int index=0;index<plans.size();index++){
            var history=plans.get(index);var h=history.snapshot().orElseThrow();
            var lookup=new LinkedHashMap<String,MoraineHistory.Proposal>();history.proposals().forEach(p->lookup.put(p.id(),p));
            int px=index%3*panel+15,py=index/3*310+55,count=0;
            for(int z=0;z<n;z++)for(int x=0;x<n;x++){
                int wx=(int)Math.round(h.cut().x())+(x-30)*cell,wz=(int)Math.round(h.cut().z())+(z-30)*cell;
                double height=model.dryHeight(wx,wz);int gray=(int)Math.clamp(40+.7*height,45,230);Color color=new Color(gray,gray,gray);
                var layers=model.materialLayers(wx,wz);
                if(!layers.isEmpty()){
                    var top=layers.getLast();var p=lookup.get(top.sourceId());
                    if(p!=null){
                        count++;
                        color=p.side()<0?new Color(30,175,85):p.side()>0?new Color(160,75,190):
                                p.stage()==0?new Color(225,140,30):p.stage()==1?new Color(25,140,205):new Color(210,55,70);
                    }
                }
                g.setColor(color);g.fillRect(px+x*cell,py+z*cell,cell,cell);
            }
            g.setColor(Color.BLACK);g.drawString("Parent "+index+" | proposals="+lookup.size()+" visible samples="+count,px,py-9);
            g.drawString(h.id().replace("geolab:site/","owner "),px,py+n*cell+17);
            System.out.printf("MORAINE_HISTORY_PREVIEW parent=%s proposals=%d visible_samples=%d%n",h.id(),lookup.size(),count);
        }
        g.setColor(Color.BLACK);g.drawString("Orange/blue/red: older to younger margins; green/purple: left/right. Gray: other final terrain.",10,646);
        g.dispose();var out=Path.of(args.length==0?"build/moraine-history-production-r2.png":args[0]);ImageIO.write(image,"png",out.toFile());
        System.out.println("MORAINE_HISTORY_PREVIEW_SAVED "+out.toAbsolutePath());
    }
}
