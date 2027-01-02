// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.*;
import com.geolab.worldgen.v6.prebatch.*;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.*;
import java.util.Locale;

/** Geometric continuity of the unwatered floor, independent of the climate classifier.
 * Positive entries are potential water levels, negative entries dry ground elevation.
 * This is not a substitute for V6RangeNetworkTest's walk on actual generated columns. */
final class V6RangeAudit {
    private static final V6ModuleRegistry REGISTRY=new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    private int banks, breaks, dry, count, jumps;
    private static V6PipelineEngine engine(long seed,int version) {
        var spec=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,"Do",45,"Im-A","f",
                "DEEPLY_INCISED_RANGE");
        return new V6PipelineEngine(spec.resolveIdentity(seed,REGISTRY,version),REGISTRY);
    }

    private void walk(RangeNetwork r,int start,int end,int belt,RangeNetwork.Junction j) {
        int[] prev=new int[0];
        int offset=0;
        for (int i=start; ; i+=Integer.signum(end-start)) {
            var a=r.axis(belt,i);
            int mid=(int)Math.round(j==null ? a.centre() : j.centre(i));
            int[] row=new int[41];
            int wet=0,links=0,lo=mid-20;
            for (int d=0;d<row.length;d++) {
                int s=j==null ? i : lo+d;
                int t=j==null ? lo+d : (int)Math.round(j.origin()+i*j.side());
                var p=r.at(r.x(s,t),r.z(s,t));
                if (p==null || !p.floor()) continue;
                int head=(int)Math.floor(p.gradeM()),rock=(int)Math.round(p.rockM());
                int floor=rock+p.sediment(rock,head);
                boolean channel=floor<head && p.sourceDistance()>60;
                row[d]=channel ? head : -floor;
                if (channel) wet++;
                int k=lo+d-offset;
                int last=k>=0 && k<prev.length ? prev[k] : 0;
                if (channel && last>=head) links++;
                if (last>0 && channel && head-last>1) jumps++;
                if (last*row[d]<0 && last+row[d]>0) banks++;
                if (d>0 && row[d]*row[d-1]<0 && row[d]+row[d-1]>0) banks++;
            }
            if (prev.length>0 && links==0) breaks++;
            if (wet==0) dry++;
            offset=lo;
            prev=row;
            count++;
            if (i==end) break;
        }
    }

    private void terrain() {
        for (long seed:new long[]{-3788939384591287680L,73L,50001L,5177L}) {
            var engine=engine(seed,17);
            var r=RegionalLandscape.from(engine.fieldBusForBlock(0,0)).ranges();
            for (int b=-1;b<2;b++) {
                var a=r.axis(b,0);
                walk(r,a.divide()+a.direction()*300,a.low(),b,null);
                for (int k=-2;k<=2;k++) {
                    var j=r.junction(b,k);
                    walk(r,j.length()-120,0,b,j);
                }
            }
        }
        System.out.printf("trunks=12 tributaries=60 sections=%d breaks=%d dry=%d low_banks=%d jumps=%d%n",
                count,breaks,dry,banks,jumps);
        if (breaks+dry+banks+jumps>0) throw new AssertionError("Structural continuity failed");
    }

    private static void benchmark() {
        for (int version:new int[]{17,18,18,17}) {
            var engine=engine(-3788939384591287680L,version);
            long start=System.nanoTime();
            long fingerprint=0;
            for (int i=0;i<8;i++) for (int j=0;j<8;j++) {
                for (var c:engine.projectChunkColumns(i,j)) fingerprint=fingerprint*31+c.topY();
            }
            long loaded=System.nanoTime();
            for (int i=7;i>=0;i--) for (int j=7;j>=0;j--) {
                for (var c:engine.projectChunkColumns(i,j)) fingerprint=fingerprint*31+c.topY();
            }
            long elapsed=System.nanoTime();
            System.out.printf(Locale.ROOT,"format=%d chunks=64 cold_ms=%.1f warm_ms=%.1f fingerprint=%x%n",
                    version,(loaded-start)/1e6,(elapsed-loaded)/1e6,fingerprint);
        }
    }

    public static void main(String[] args) {
        if (args.length==0) new V6RangeAudit().terrain();
        else if (args[0].equals("benchmark")) benchmark();
        else throw new IllegalArgumentException("Use no arguments or benchmark");
    }
}
