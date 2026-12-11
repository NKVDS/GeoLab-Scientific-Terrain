package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.metre.MetreSummitTopology;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** Measures one connected upper rock crown, not every peak in the surrounding square. */
public final class LocalPeakCrown {
    static final int DROP = 16, MIN_SADDLE_RELIEF = 3, LIMIT = 128;
    private static final int WIDTH = 2 * LIMIT + 1;
    public record Measurement(List<MetreSummitTopology.Summit> summits) {
        public Measurement { summits = List.copyOf(summits); }

        public boolean matches(String key) {
            return switch (key) {
                case "double_peak" -> summits.size()==2;
                case "main_secondary_peak" -> summits.stream().skip(1)
                        .anyMatch(s->s.summit().solidTopY()<summits.getFirst().summit().solidTopY());
                default -> false;
            };
        }

        public String describe() {
            var highest = summits.getFirst().summit();
            var note = new StringBuilder("· S02 岩面峰顶：顶下 ").append(DROP)
                    .append(" m 等高线内，").append(summits.size()).append(" 个可分辨峰顶");
            if (summits.size() == 2) note.append("（同冠双峰）");
            note.append("；局部最高 Y=").append(highest.solidTopY());
            for (var s : summits.stream().skip(1).limit(3).toList()) {
                var p = s.summit();
                note.append("；").append(p.solidTopY()==highest.solidTopY() ? "等高峰" : "次峰")
                        .append(" (").append(p.x()).append(',').append(p.z()).append(") Y=")
                        .append(p.solidTopY()).append("，并合鞍部 Y=")
                        .append(s.mergeSaddle().orElseThrow().solidTopY());
            }
            return note.toString();
        }
    }

    public static Optional<Measurement> at(int x, int z, IntBinaryOperator rock, Runnable checkpoint) {
        return at(x,z,rock,checkpoint,null);
    }

    /** Reused only within a single search; marks avoid clearing the entire 257 m square per probe. */
    public static final class Workspace {
        private final int[] queue=new int[WIDTH*WIDTH], height=new int[WIDTH*WIDTH], marks=new int[WIDTH*WIDTH];
        private int generation;
    }

    public static Optional<Measurement> at(int x,int z,IntBinaryOperator rock,Runnable checkpoint,Workspace work) {
        int top = rock.applyAsInt(x,z), threshold = top - DROP;
        for (int dz=-1; dz<=1; dz++) for (int dx=-1; dx<=1; dx++)
            if (rock.applyAsInt(x+dx,z+dz)>top) return Optional.empty();
        int center=LIMIT*WIDTH+LIMIT;
        var w=work==null ? new Workspace() : work;
        if(++w.generation==0) { Arrays.fill(w.marks,0); w.generation=1; }
        int[] q=w.queue, height=w.height, marks=w.marks;
        int generation=w.generation;
        marks[center]=generation;
        q[0]=center;
        height[center]=top;
        int xmin=LIMIT, xmax=LIMIT, zmin=LIMIT, zmax=LIMIT;
        for (int i=0, end=1;i<end;i++) {
            if ((i&255)==0) checkpoint.run();
            int p=q[i], u=p%WIDTH, v=p/WIDTH;
            for (int dz=-1;dz<=1;dz++) for (int dx=-1;dx<=1;dx++) {
                int a=u+dx, b=v+dz, j=b*WIDTH+a;
                if (marks[j]==generation) continue;
                marks[j]=generation;
                int h=rock.applyAsInt(x+a-LIMIT,z+b-LIMIT);
                height[j]=h;
                if (h<threshold) continue;
                if (h>top || a==0 || a==WIDTH-1 || b==0 || b==WIDTH-1) return Optional.empty();
                xmin=Math.min(xmin,a); xmax=Math.max(xmax,a);
                zmin=Math.min(zmin,b); zmax=Math.max(zmax,b);
                q[end++]=j;
            }
        }
        var bounds=new StagedMetrePatch.Bounds(x+xmin-LIMIT-1,z+zmin-LIMIT-1,xmax-xmin+3,zmax-zmin+3);
        // Embed only this connected component in a one-cell low rim. Unvisited
        // islands cannot contribute a summit, even when their bounding boxes intersect.
        var evidence=MetreSummitTopology.observeFinalSurface(bounds,"s2-connected-rock-crown",
                (wx,wz)->{
                    int j=(wz-z+LIMIT)*WIDTH+wx-x+LIMIT;
                    return marks[j]==generation ? Math.max(threshold-1,height[j]) : threshold-1;
                },
                MIN_SADDLE_RELIEF, WIDTH*WIDTH);
        var summits=evidence.summits();
        if (summits.isEmpty() || summits.getFirst().summit().solidTopY()!=top) return Optional.empty();
        // Equal-height maxima may appear in a different order from the topology
        // solver's plateau representative. Put its unique surviving root first.
        var root=summits.stream().filter(s->s.mergeSaddle().isEmpty()).findFirst().orElseThrow();
        var peaks=new java.util.ArrayList<MetreSummitTopology.Summit>();
        peaks.add(root);
        summits.stream().filter(MetreSummitTopology.Summit::hasClosedSaddle)
                .filter(s->s.mergeSaddle().orElseThrow().solidTopY()>=threshold).forEach(peaks::add);
        return Optional.of(new Measurement(peaks));
    }
    private LocalPeakCrown() {}
}
