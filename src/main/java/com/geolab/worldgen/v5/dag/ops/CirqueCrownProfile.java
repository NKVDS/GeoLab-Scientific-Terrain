package com.geolab.worldgen.v5.dag.ops;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** RES-02/03 screen on the published metre rock surface and the paired no-headwall surface. */
public final class CirqueCrownProfile {
    private static final double HEADWALL_MIN_GRADE = Math.tan(Math.toRadians(31.0));

    public record Side(CirqueSummitSources.Wall source, int oldRadius, int radius, int wallLowering,
                       int oldContourRadius, int contourRadius) {
        public Side(CirqueSummitSources.Wall source,int oldRadius,int radius,int wallLowering) {
            this(source,oldRadius,radius,wallLowering,oldRadius,radius);
        }
    }
    public record Proportions(double reliefMetres, double basalDiameterMetres) {
        public double heightWidthRatio() { return reliefMetres / basalDiameterMetres; }
        boolean resolved() {
            return Double.isFinite(reliefMetres) && Double.isFinite(basalDiameterMetres)
                    && reliefMetres > 0 && basalDiameterMetres > 0;
        }
    }
    public record Profile(int summitX, int summitZ, List<Side> sides, int bluntedCapLoss, Proportions proportions,
                          HornContourBand.Evidence contourBand) {
        public Profile(int summitX, int summitZ, List<Side> sides) { this(summitX, summitZ, sides, 0, null); }
        public Profile(int summitX, int summitZ, List<Side> sides, int bluntedCapLoss) {
            this(summitX, summitZ, sides, bluntedCapLoss, null);
        }
        public Profile(int summitX, int summitZ, List<Side> sides, int bluntedCapLoss, Proportions proportions) {
            this(summitX, summitZ, sides, bluntedCapLoss, proportions, null);
        }
        public Profile { sides = List.copyOf(sides); }
        public boolean validHorn() {
            return sides.size() >= 3
                    && sides.stream().allMatch(s -> s.oldRadius >= 1 && s.radius >= 1 && s.wallLowering >= 1);
        }
        public boolean asymmetricHorn() {
            if (!hasAsymmetricShape()) return false;
            if (contourBand != null) return contourBand.persistent();
            int mostAdvance = Integer.MIN_VALUE, leastAdvance = Integer.MAX_VALUE;
            for (Side s : sides) {
                if(s.oldContourRadius<1 || s.contourRadius<1) return false;
                int advance = s.oldContourRadius-s.contourRadius;
                mostAdvance = Math.max(mostAdvance,advance); leastAdvance = Math.min(leastAdvance,advance);
            }
            return mostAdvance >= 2 && mostAdvance-leastAdvance >= 2;
        }

        private boolean hasAsymmetricShape() {
            if (sides.size()!=3 || !validHorn()) return false;
            int min = Integer.MAX_VALUE, max = 0, oldMin=Integer.MAX_VALUE, oldMax=0;
            for (Side s : sides) {
                min = Math.min(min,s.radius); max = Math.max(max,s.radius);
                oldMin=Math.min(oldMin,s.oldRadius); oldMax=Math.max(oldMax,s.oldRadius);
            }
            return max >= 1.7*min && max-min >= 12 && max-min >= oldMax-oldMin+2;
        }

        Profile withContourBand(HornContourBand.Rock control, HornContourBand.Rock terrain, Runnable checkpoint) {
            if (!hasAsymmetricShape()) return this;
            return new Profile(summitX, summitZ, sides, bluntedCapLoss, proportions,
                    HornContourBand.measure(summitX, summitZ, sides, control, terrain, checkpoint));
        }
        public List<String> variantKeys() {
            if (!validHorn()) return List.of();
            var keys = new ArrayList<String>(2);
            double mean = sides.stream().mapToDouble(Side::radius).average().orElse(0.0);
            int min = sides.stream().mapToInt(Side::radius).min().orElse(0);
            int max = sides.stream().mapToInt(Side::radius).max().orElse(0);
            if (sides.size() >= 4) keys.add("residual_polyhedral_peak");
            else if (asymmetricHorn()) keys.add("horn_asymmetric");
            // A large inherited contrast is not evidence for either near symmetry
            // or additional asymmetry caused by retreat.
            else if (max < 1.7 * min && max - min < 12) keys.add("horn_symmetric");
            if (proportions == null) {
                if (mean <= 48.0 && max - min < 12) keys.add("tall_narrow_peak");
                if (mean >= 88.0 && max - min < 16) keys.add("low_stocky_peak");
            } else if (proportions.resolved()) {
                // Project descriptors, measured to cirque toes. These ratio
                // thresholds are not universal geomorphological definitions.
                if (proportions.heightWidthRatio() >= .75) keys.add("tall_narrow_peak");
                if (proportions.heightWidthRatio() <= .35) keys.add("low_stocky_peak");
            }
            if (bluntedCapLoss > 0) keys.add("blunted_top_horn");
            return List.copyOf(keys);
        }
        public boolean hornFamily() { return !variantKeys().isEmpty(); }
        public String describe() { return describe(false); }
        public String describe(boolean commonContourMeasured) {
            var deepest=sides.stream().max(java.util.Comparator.comparingDouble(s->s.source.loss())).orElseThrow();
            var wall=deepest.source;
            String ns=wall.wallZ()<summitZ ? "北" : wall.wallZ()>summitZ ? "南" : "";
            String ew=wall.wallX()<summitX ? "西" : wall.wallX()>summitX ? "东" : "";
            return String.format(java.util.Locale.ROOT,
                    "%s（模型候选） · 后壁削低最多在%s%s侧 (%d,%d)，%.1f m；峰冠半径（无后壁退蚀→实际，m）：%s",
                    String.join("、", variantKeys().stream().map(key -> switch (key) {
                        case "horn_asymmetric" -> "不等侧三面角峰";
                        case "horn_symmetric" -> "近对称三面角峰";
                        case "residual_polyhedral_peak" -> "残余多面角峰";
                        case "tall_narrow_peak" -> "高窄角峰";
                        case "low_stocky_peak" -> "矮壮角峰";
                        case "blunted_top_horn" -> "顶部钝化角峰（8 m 半径峰帽，中心削低 "+bluntedCapLoss+" m）";
                        default -> "角峰候选";
                    }).toList()),
                    ew,ns,wall.wallX(),wall.wallZ(),wall.loss(),
                    sides.stream().map(s->s.oldRadius+"→"+s.radius).collect(java.util.stream.Collectors.joining(" / ")))
                    + (contourBand != null && contourBand.persistent() ? String.format(java.util.Locale.ROOT,
                        "；Y=%d..%d 同高轮廓：壁脚 (%d,%d) 一侧在 %d/%d 层内退至少 2 m，且比壁脚 (%d,%d) 一侧至少多退 2 m",
                        contourBand.lowY(), contourBand.highY(), sides.get(contourBand.side()).source().toeX(),
                        sides.get(contourBand.side()).source().toeZ(), contourBand.supported(), contourBand.resolved(),
                        sides.get(contourBand.reference()).source().toeX(), sides.get(contourBand.reference()).source().toeZ())
                        : commonContourMeasured && asymmetricHorn() ? "；同高轮廓半径（对照→实际，m）："
                        + sides.stream().map(s->s.oldContourRadius+"→"+s.contourRadius)
                            .collect(java.util.stream.Collectors.joining(" / ")) : "")
                    + (proportions == null ? "" : String.format(java.util.Locale.ROOT,
                            "；至冰斗坡脚平均高差 %.1f m / 等效直径 %.1f m = %.3f（项目比例判据）",
                            proportions.reliefMetres(), proportions.basalDiameterMetres(), proportions.heightWidthRatio()));
        }
    }

    public static Optional<Profile> measure(CirqueSummitSources.Candidate c, IntBinaryOperator oldRock,
                                            IntBinaryOperator rock, Runnable checkpoint) {
        return measure(c, oldRock, rock, checkpoint, false);
    }

    private static Optional<Profile> measure(CirqueSummitSources.Candidate c, IntBinaryOperator oldRock,
                                             IntBinaryOperator rock, Runnable checkpoint, boolean toToes) {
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
        var initial=atSummit(c,sx,sz,peak,oldRock,rock,checkpoint,toToes);
        if(!toToes || initial.map(p->p.bluntedCapLoss()>0).orElse(false)) return initial;
        // An integer summit flat can include the old apex without its nearest column being that apex.
        // Stay on the same face-connected top and within one cap radius of the original summit.
        var seen=new boolean[17*17];
        var queue=new int[seen.length];int head=0,tail=1;
        queue[0]=144;seen[144]=true;
        int[] steps={-17,-1,1,17};
        while(head<tail) {
            checkpoint.run();
            int i=queue[head++];
            for(int step:steps) {
                int j=i+step;
                if(j<0 || j>=seen.length || seen[j] || Math.abs(step)==1 && i/17!=j/17) continue;
                seen[j]=true;
                int dx=j%17-8,dz=j/17-8,x=sx+dx,z=sz+dz;
                if(dx*dx+dz*dz>64 || Math.max(Math.abs(x-c.x()),Math.abs(z-c.z()))>=24
                        || rock.applyAsInt(x,z)!=peak) continue;
                queue[tail++]=j;
                if(bluntedCapLoss(x,z,oldRock,rock,checkpoint)>0) {
                    var alternative=atSummit(c,x,z,peak,oldRock,rock,checkpoint,true);
                    if(alternative.isPresent()) return alternative;
                }
            }
        }
        return initial;
    }

    private static Optional<Profile> atSummit(CirqueSummitSources.Candidate c,int sx,int sz,int peak,
                                               IntBinaryOperator oldRock,IntBinaryOperator rock,
                                               Runnable checkpoint,boolean toToes) {
        var walls=c.walls();
        if(toToes) {
            var radial=new ArrayList<CirqueSummitSources.Wall>();
            for(var f:walls) radial.add(new CirqueSummitSources.Wall(f.toeX(),f.toeZ(),f.wallX(),f.wallZ(),f.loss(),
                    Math.atan2(f.toeZ()-sz,f.toeX()-sx)));
            walls=radial;
        }
        var sides = new ArrayList<Side>();
        int oldTop=oldRock.applyAsInt(sx,sz), commonY=Math.min(oldTop,peak)-16;
        for (var f : walls) {
            checkpoint.run();
            int dx=(toToes?f.toeX():f.wallX())-sx, dz=(toToes?f.toeZ():f.wallZ())-sz;
            int oldRadius=radius(oldRock,sx,sz,dx,dz);
            int radius=radius(rock,sx,sz,dx,dz);
            int lowering=oldRock.applyAsInt(f.wallX(),f.wallZ())-rock.applyAsInt(f.wallX(),f.wallZ());
            sides.add(toToes ? new Side(f,oldRadius,radius,lowering,
                    oldTop-16==commonY?oldRadius:radiusAt(oldRock,sx,sz,dx,dz,oldTop,commonY),
                    peak-16==commonY?radius:radiusAt(rock,sx,sz,dx,dz,peak,commonY))
                    : new Side(f,oldRadius,radius,lowering));
        }
        if(toToes) {
            var selected=CirqueSummitSources.enclosingFaces(sides.stream()
                    .filter(s->s.oldRadius()>0 && s.radius()>0 && s.wallLowering()>0)
                    .map(Side::source).toList());
            if(selected.isEmpty()) return Optional.empty();
            sides.removeIf(s->!selected.contains(s.source()));
        }
        return Optional.of(new Profile(sx,sz,sides,bluntedCapLoss(sx,sz,oldRock,rock,checkpoint)));
    }

    static Optional<Profile> measureWithSteepHeadwalls(CirqueSummitSources.Candidate candidate,
            IntBinaryOperator oldRock, IntBinaryOperator rock, Runnable checkpoint) {
        return measureWithSteepHeadwalls(candidate, oldRock, rock, false, checkpoint);
    }

    static Optional<Profile> measureWithSteepHeadwalls(CirqueSummitSources.Candidate candidate,
            IntBinaryOperator oldRock, IntBinaryOperator rock, boolean measureProportions, Runnable checkpoint) {
        return measureWithSteepHeadwalls(candidate,oldRock,rock,measureProportions,false,checkpoint);
    }

    static Optional<Profile> measureWithSteepHeadwalls(CirqueSummitSources.Candidate candidate,
            IntBinaryOperator oldRock, IntBinaryOperator rock, boolean measureProportions, boolean toToes, Runnable checkpoint) {
        var steep = new ArrayList<CirqueSummitSources.Wall>(candidate.walls().size());
        for (var wall : candidate.walls()) {
            checkpoint.run();
            double run = Math.hypot(wall.wallX() - wall.toeX(), wall.wallZ() - wall.toeZ());
            int rise = rock.applyAsInt(wall.wallX(), wall.wallZ()) - rock.applyAsInt(wall.toeX(), wall.toeZ());
            if (run > 0 && rise >= run * HEADWALL_MIN_GRADE) steep.add(wall);
        }
        var enclosing = toToes ? steep : CirqueSummitSources.enclosingFaces(steep);
        if(enclosing.size()<3) return Optional.empty();
        if (enclosing.isEmpty()) return Optional.empty();
        return measure(new CirqueSummitSources.Candidate(candidate.x(), candidate.z(), enclosing), oldRock, rock, checkpoint,toToes)
                .map(profile -> {
                    if (!measureProportions) return profile;
                    double relief = 0, radius = 0;
                    int top = rock.applyAsInt(profile.summitX(), profile.summitZ());
                    for (var side : profile.sides()) {
                        var wall = side.source();
                        relief += top - rock.applyAsInt(wall.toeX(), wall.toeZ());
                        radius += Math.hypot(wall.toeX() - profile.summitX(), wall.toeZ() - profile.summitZ());
                    }
                    var proportions = new Proportions(relief / profile.sides().size(), 2 * radius / profile.sides().size());
                    return new Profile(profile.summitX(), profile.summitZ(), profile.sides(), profile.bluntedCapLoss(), proportions);
                });
    }

    // A cap resolved on all sides at metre scale; pre-existing flats and shifted summits are censored.
    static int bluntedCapLoss(int x, int z, IntBinaryOperator before, IntBinaryOperator after, Runnable checkpoint) {
        int oldTop = before.applyAsInt(x,z), top = after.applyAsInt(x,z);
        if (top >= oldTop) return 0;
        int steeperQuadrants = 0;
        for (int dz = -8; dz <= 8; dz++) {
            checkpoint.run();
            for (int dx = -8; dx <= 8; dx++) {
                if (dx*dx + dz*dz > 64) continue;
                int oldDrop = oldTop - before.applyAsInt(x+dx,z+dz);
                int drop = top - after.applyAsInt(x+dx,z+dz);
                if (oldDrop < 0 || drop < 0 || drop > 1) return 0;
                if (oldDrop >= 3 && dx != 0 && dz != 0)
                    steeperQuadrants |= 1 << ((dx > 0 ? 2 : 0) + (dz > 0 ? 1 : 0));
            }
        }
        return Integer.bitCount(steeperQuadrants) >= 3 ? oldTop - top : 0;
    }

    private static int radius(IntBinaryOperator bed,int x,int z,int dx,int dz) {
        int top=bed.applyAsInt(x,z);
        return radiusAt(bed,x,z,dx,dz,top,top-16);
    }

    static int radiusAt(IntBinaryOperator bed,int x,int z,int dx,int dz,int top,int level) {
        double length=Math.hypot(dx,dz);
        for (int r=1;r<=Math.ceil(length);r++) {
            int h=bed.applyAsInt(x+(int)Math.round(r*dx/length),z+(int)Math.round(r*dz/length));
            if (h > top) return -1;
            if (h<=level) return r;
        }
        return -1;
    }
    private CirqueCrownProfile() {}
}
