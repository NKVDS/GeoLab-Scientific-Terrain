package com.geolab.worldgen.v5.dag.ops;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** RES-02/03 screen on the published metre rock surface and the paired no-headwall surface. */
public final class CirqueCrownProfile {
    public record Side(CirqueSummitSources.Wall source, int oldRadius, int radius, int wallLowering) {}
    public record Profile(int summitX, int summitZ, List<Side> sides) {
        public Profile { sides = List.copyOf(sides); }
        public boolean asymmetricHorn() {
            if (sides.size()!=3 || sides.stream().anyMatch(s -> s.oldRadius<1 || s.radius<1 || s.wallLowering<1)) return false;
            int min = Integer.MAX_VALUE, max = 0, oldMin=Integer.MAX_VALUE, oldMax=0;
            int mostAdvance = Integer.MIN_VALUE, leastAdvance = Integer.MAX_VALUE;
            for (Side s : sides) {
                min = Math.min(min,s.radius); max = Math.max(max,s.radius);
                oldMin=Math.min(oldMin,s.oldRadius); oldMax=Math.max(oldMax,s.oldRadius);
                int advance = s.oldRadius-s.radius;
                mostAdvance = Math.max(mostAdvance,advance); leastAdvance = Math.min(leastAdvance,advance);
            }
            // Project's metre-scale asymmetric crown criterion, plus a resolved
            // differential retreat of its contour; a static inherited asymmetry fails.
            return max >= 1.7*min && max-min >= 12 && max-min >= oldMax-oldMin+2
                    && mostAdvance >= 2 && mostAdvance-leastAdvance >= 2;
        }
        public String describe() {
            var deepest=sides.stream().max(java.util.Comparator.comparingDouble(s->s.source.loss())).orElseThrow();
            var wall=deepest.source;
            String ns=wall.wallZ()<summitZ ? "北" : wall.wallZ()>summitZ ? "南" : "";
            String ew=wall.wallX()<summitX ? "西" : wall.wallX()>summitX ? "东" : "";
            return String.format(java.util.Locale.ROOT,
                    "不等侧三面角峰 · 后壁削低最多在%s%s侧 (%d,%d)，%.1f m；三面峰冠半径（无后壁退蚀→实际，m）：%s",
                    ew,ns,wall.wallX(),wall.wallZ(),wall.loss(),
                    sides.stream().map(s->s.oldRadius+"→"+s.radius).collect(java.util.stream.Collectors.joining(" / ")));
        }
    }

    public static Optional<Profile> measure(CirqueSummitSources.Candidate c, IntBinaryOperator oldRock,
                                            IntBinaryOperator rock, Runnable checkpoint) {
        // Refine the coarse local maximum on the final rock surface (integer flats
        // take the nearest point, then stable scan order). Discard an exterior maximum.
        int sx=c.x(), sz=c.z(), peak=rock.applyAsInt(sx,sz), nearest=0;
        for (int dz=-24; dz<=24; dz++) {
            checkpoint.run();
            for (int dx=-24; dx<=24; dx++) {
                int h=rock.applyAsInt(c.x()+dx,c.z()+dz), d2=dx*dx+dz*dz;
                if (h>peak || h==peak && d2<nearest) { peak=h; sx=c.x()+dx; sz=c.z()+dz; nearest=d2; }
            }
        }
        if (Math.abs(sx-c.x())==24 || Math.abs(sz-c.z())==24) return Optional.empty();
        var sides = new ArrayList<Side>();
        for (var f : c.walls()) {
            checkpoint.run();
            int dx=f.wallX()-sx, dz=f.wallZ()-sz;
            int oldRadius=radius(oldRock,sx,sz,dx,dz);
            int radius=radius(rock,sx,sz,dx,dz);
            int lowering=oldRock.applyAsInt(f.wallX(),f.wallZ())-rock.applyAsInt(f.wallX(),f.wallZ());
            sides.add(new Side(f,oldRadius,radius,lowering));
        }
        return Optional.of(new Profile(sx,sz,sides));
    }

    private static int radius(IntBinaryOperator bed,int x,int z,int dx,int dz) {
        double length=Math.hypot(dx,dz);
        int top=bed.applyAsInt(x,z);
        for (int r=1;r<=Math.ceil(length);r++) {
            int h=bed.applyAsInt(x+(int)Math.round(r*dx/length),z+(int)Math.round(r*dz/length));
            if (h > top) return -1;
            if (top-h>=16) return r;
        }
        return -1;
    }
    private CirqueCrownProfile() {}
}
