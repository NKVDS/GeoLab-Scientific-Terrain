// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Run after java tools/V6Model.java verify. Uses the actual continuous bed, with no block overlays. */
class V6RegionalProfiles {
    static final int HALF = 1536, SPACING = 12, SIZE = 2 * HALF / SPACING + 1, PANEL = 514;
    static final String[] STYLES = {"DEEPLY_INCISED_RANGE", "FAULT_BLOCK_ESCARPMENT", "ELEVATED_ALPINE_PLATEAU"};
    static final String[] LABELS = {"深切峡谷山系", "断块迎风陡崖", "高耸山原山结"};
    static final Color[] RAMP = {new Color(41,80,79),new Color(99,141,129),new Color(187,187,149),
            new Color(193,159,127),new Color(151,143,145),new Color(236,240,244)};
    static final Color INK = new Color(27,52,59);
    static final Color CUT = new Color(181,60,36);

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Choose a new output directory");
        Path root = Files.createDirectory(Path.of(args[0]));
        BufferedImage plate = new BufferedImage(1690, 962, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = plate.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(248,249,247));
        g.fillRect(0,0,plate.getWidth(),plate.getHeight());
        g.setColor(INK);
        g.setFont(new Font("SansSerif",Font.BOLD,33));
        g.drawString("GeoLab   /   同一种子下的三种山体骨架",56,51);
        g.setFont(new Font("SansSerif",Font.PLAIN,19));
        g.drawString("格式 12     种子 73     Dc   42.5° N    Im-B    w       每幅 3.072 × 3.072 km    采样间距 12 m    北向上",57,85);
        for(int i=0;i<3;i++) plot(g,root,i);
        g.setColor(INK);
        g.setFont(new Font("SansSerif",Font.PLAIN,18));
        g.drawString("红线为 Z = 0 的东西向剖面。三幅共用海拔色阶和纵轴，显示岩床模型，不含覆冰和沉积层。",58,932);
        for(int x=0;x<260;x++){
            g.setColor(color(1800+3000*x/260.0,1));
            g.drawLine(1265+x,912,1265+x,930);
        }
        g.setColor(INK);g.drawString("1,800 m",1185,930);g.drawString("4,800 m",1537,930);
        g.dispose();
        ImageIO.write(plate,"png",root.resolve("regional-profiles.png").toFile());
        climateSections(root);
        crossTileNetwork(root);
    }

    static void climateSections(Path root) throws Exception {
        var m = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(m);
        var rows = new StringBuilder("zone,latitude,moisture,level,elevation_m,month,mean_c,night_c,day_c,snow_fraction,precipitation_mm\n");
        String[] zones = {"A","B","C","Do","Dc","E","F"};
        double[] lat = {5,29,28,46.5,42.5,61,71};
        for (int i = 0; i < zones.length; i++) {
            String moisture = i == 1 ? "Im-D_E" : "Im-B";
            var id = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", m.moduleId(), zones[i], lat[i], moisture,
                    "w", STYLES[0]).resolveIdentity(917213, registry);
            var f = new V6GeophysicalFieldSampler(id, m.designatedEnvelopeFor(zones[i], moisture, STYLES[0]), 0);
            double low = f.envelope().minValleyFloorM(), high = f.envelope().maxSummitEnvelopeM();
            for (int k = 0; k < 3; k++) for (int month = 1; month <= 12; month++) {
                double height = low + (high - low) * k / 2;
                var c = RegionalLandscape.normal(f.climateAt(0, 0), height, month);
                rows.append(String.format(Locale.ROOT,"%s,%.1f,%s,%d,%.1f,%d,%.3f,%.3f,%.3f,%.5f,%.3f%n",
                        zones[i], lat[i], moisture, k, height, month, c.meanC(), c.freezingNightC(), c.daytimeC(),
                        c.snowFraction(), c.precipitationMm()));
            }
        }
        Files.writeString(root.resolve("climate.csv"), rows);
    }

    static void crossTileNetwork(Path root) throws Exception {
        var m = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(m);
        var id = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", m.moduleId(),"Dc",42.5,"Im-B","w",STYLES[0])
                .resolveIdentity(91173, registry);
        var f = new V6GeophysicalFieldSampler(id, m.designatedEnvelopeFor("Dc","Im-B",STYLES[0]),0);
        var graph = f.landscape().network();
        var rows = new StringBuilder("x,z,next_x,next_z,head_m,bed_m,local_cells,inlets,progress,sink_x,sink_z,remaining_m,ice_route,ice_next_x,ice_next_z,transfluence,bed_link\n");
        for (int j = -18; j <= 18; j++) for (int i = -18; i <= 18; i++) {
            var reach = graph.reach(i,j);
            var node = reach.node();
            var next = graph.node(node.nextX(),node.nextZ());
            var trace = graph.trace(node,64);
            if (!trace.reachedSink()) throw new IllegalStateException("Incomplete reference stream");
            var ice = f.landscape().formerFlow(node);
            double bed = TectonicSkeletonExtractor.evaluateBedrockElevationOnly(f,node.worldX(),node.worldZ(),
                    TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
            var status = TectonicSkeletonExtractor.traceBed(f, node, 1).status();
            String link = switch (status) {
                case OBSTRUCTED -> "OBSTRUCTED";
                case REGIONAL_MINIMUM -> node.sink() ? "REGIONAL_MINIMUM" : "DESCENDING";
                case LIMIT -> "DESCENDING";
            };
            rows.append(String.format(Locale.ROOT,"%d,%d,%d,%d,%.3f,%.3f,%d,%d,%.5f,%d,%d,%.3f,%b,%d,%d,%b,%s%n",
                    node.worldX(), node.worldZ(), next.worldX(), next.worldZ(), node.elevationM(), bed,
                    reach.localAreaCells(), reach.inletCount(), reach.progress(), trace.end().worldX(),
                    trace.end().worldZ(), trace.lengthM(), ice.routed(), graph.node(ice.nextX(),ice.nextZ()).worldX(),
                    graph.node(ice.nextX(),ice.nextZ()).worldZ(), ice.crossesDivide(), link));
        }
        Files.writeString(root.resolve("network.csv"), rows);
    }

    static Color color(double h, double shade){
        double t=Math.clamp((h-1800)/600,0,4.9999);
        int a=(int)t;
        int rgb=0;
        for(int shift:new int[]{16,8,0}){
            int low=(RAMP[a].getRGB()>>shift)&255,high=(RAMP[a+1].getRGB()>>shift)&255;
            rgb |= Math.clamp((int)Math.round((low+(t-a)*(high-low))*shade),0,255)<<shift;
        }
        return new Color(rgb);
    }

    static void plot(Graphics2D g,Path root,int index)throws Exception{
        var m=new GlaciatedAlpineModule();
        var reg=new V6ModuleRegistry().register(m);
        var id=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",m.moduleId(),"Dc",42.5,"Im-B","w",STYLES[index]).resolveIdentity(73,reg);
        var f=new V6GeophysicalFieldSampler(id,m.designatedEnvelopeFor("Dc","Im-B",STYLES[index]),0);
        int left=58+index*551,top=146;
        double[][] heights=new double[SIZE][SIZE];
        double low=Double.MAX_VALUE,high=-Double.MAX_VALUE;
        var section=new StringBuilder("x,z,bed_m,regional_potential_m,relative_scour,opening_count,glacial_history\n");
        for(int j=0;j<SIZE;j++)for(int i=0;i<SIZE;i++){
            int x=i*SPACING-HALF,z=j*SPACING-HALF;
            var p=TectonicSkeletonExtractor.evaluatePoint(f,x,z,TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
            double h=p.continuousBedrockElevationM();
            heights[j][i]=h;
            low=Math.min(low,h);high=Math.max(high,h);
            var s=p.skeleton();
            if(z==0)section.append(String.format(Locale.ROOT,"%d,0,%.3f,%.3f,%.5f,%d,%s%n",x,h,f.landscape().potential(x,z),
                    s.region().inheritedScour(),s.cirqueOpeningCount(),s.region().history().regime()));
        }
        Files.writeString(root.resolve("section-"+index+".csv"),section);
        for(int j=0;j<SIZE;j++)for(int i=0;i<SIZE;i++){
            double dx=(heights[j][Math.min(i+1,SIZE-1)]-heights[j][Math.max(i-1,0)])/(2*SPACING);
            double dz=(heights[Math.min(j+1,SIZE-1)][i]-heights[Math.max(j-1,0)][i])/(2*SPACING);
            double light=(0.50*dx+0.40*dz+0.78)/Math.sqrt(dx*dx+dz*dz+1);
            g.setColor(color(heights[j][i],0.80+0.42*light));
            g.fillRect(left+2*i,top+2*j,2,2);
        }
        g.setColor(INK);g.setFont(new Font("SansSerif",Font.BOLD,23));g.drawString(LABELS[index],left,130);
        g.setFont(new Font("SansSerif",Font.PLAIN,17));
        g.drawString(String.format(Locale.ROOT,"%.0f  至  %.0f m",low,high),left+348,130);
        g.setColor(CUT);g.setStroke(new BasicStroke(2));
        g.drawLine(left,top+PANEL/2,left+PANEL,top+PANEL/2);
        g.setStroke(new BasicStroke(1));g.setFont(new Font("SansSerif",Font.PLAIN,15));
        for(int h=2000;h<=4500;h+=500){
            int y=scale(h);g.setColor(new Color(201,214,211));g.drawLine(left,y,left+PANEL,y);
            if(index==0){g.setColor(INK);g.drawString(Integer.toString(h),11,y+5);}
        }
        g.setColor(INK);g.drawString("−1536 m",left,885);g.drawString("0",left+253,885);g.drawString("+1536 m",left+446,885);
        g.setColor(CUT);g.setStroke(new BasicStroke(2));
        for(int i=1;i<SIZE;i++)g.drawLine(left+2*i-2,scale(heights[SIZE/2][i-1]),left+2*i,scale(heights[SIZE/2][i]));
        ValleyNetwork graph=f.landscape().network();
        ValleyNetwork.Trace longest=null;
        ValleyNetwork.Node head=null;
        for(int z=-12;z<=11;z++)for(int x=-12;x<=11;x++){
            var start=graph.node(x,z);
            var trace=graph.trace(start,64);
            if(trace.reachedSink()&&(longest==null||trace.lengthM()>longest.lengthM())){longest=trace;head=start;}
        }
        var path=new StringBuilder("x,z,potential_m,bed_m,next_grid_x,next_grid_z,progress,local_cells,inlets,terminal\n");
        for(int j=0;j<=longest.steps();j++){
            var r=graph.reach(head.x(),head.z());
            var h=TectonicSkeletonExtractor.evaluateBedrockElevationOnly(f,head.worldX(),head.worldZ(),TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
            path.append(String.format(Locale.ROOT,"%d,%d,%.3f,%.3f,%d,%d,%.4f,%d,%d,%b%n",head.worldX(),head.worldZ(),head.elevationM(),h,
                    head.nextX(),head.nextZ(),r.progress(),r.localAreaCells(),r.inletCount(),head.sink()));
            head=graph.node(head.nextX(),head.nextZ());
        }
        Files.writeString(root.resolve("route-"+index+".csv"),path);
        System.out.printf(Locale.ROOT,"%s bed=%.1f..%.1f route=%.1f m%n",STYLES[index],low,high,longest.lengthM());
    }
    static int scale(double h){return 857-(int)Math.round((h-1800)*0.056);}
}
