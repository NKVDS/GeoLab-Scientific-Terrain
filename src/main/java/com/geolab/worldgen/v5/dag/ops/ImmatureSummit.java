package com.geolab.worldgen.v5.dag.ops;

import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** A wide surviving inherited summit with sub-metre glacial lowering throughout its local host. */
public final class ImmatureSummit {
    private static final int CAP_RADIUS = 8;
    public record Evidence(int centreX, int centreZ, int topY, double largestIceCut) {
        public String describe() {
            return String.format(java.util.Locale.ROOT,
                    "S04 低冰蚀宽钝峰顶（发育阶段未判定），峰帽中心 (%d,%d)，岩面 Y=%d，周围 128 m 内最大冰蚀深度 %.2f m",
                    centreX,centreZ,topY,largestIceCut);
        }
    }

    public static Optional<Evidence> measure(LocalPeakCrown.Measurement crown, IntBinaryOperator rock,
                                             IntBinaryOperator inherited, GlacialDepth glacialCut,
                                             Runnable checkpoint) {
        if (crown.summits().size()!=1) return Optional.empty();
        var top = crown.summits().getFirst().summit();
        int cx = top.x(), cz = top.z();
        boolean capFound = false;
        // The topology root can be on the edge of an integer-height plateau.
        for (int dz=-16; dz<=16 && !capFound; dz++) {
            checkpoint.run();
            for (int dx=-16; dx<=16 && !capFound; dx++) {
                int x=top.x()+dx,z=top.z()+dz;
                if (rock.applyAsInt(x,z)!=top.solidTopY()) continue;
                int old=inherited.applyAsInt(x,z);
                if (Math.abs(old-top.solidTopY())>1) continue;
                if (cap(x,z,top.solidTopY(),rock) && cap(x,z,old,inherited)) {
                    cx=x; cz=z; capFound=true;
                }
            }
        }
        if (!capFound) return Optional.empty();
        double max = 0;
        // Include bounding nodes so interpolation on the metre support cannot exceed this maximum.
        for (int gz=Math.floorDiv(cz-128,4); gz<=Math.ceilDiv(cz+128,4); gz++) {
            checkpoint.run();
            for (int gx=Math.floorDiv(cx-128,4); gx<=Math.ceilDiv(cx+128,4); gx++) {
                max=Math.max(max,glacialCut.atGrid(gx,gz));
                if (max>=1) return Optional.empty();
            }
        }
        return Optional.of(new Evidence(cx,cz,top.solidTopY(),max));
    }

    @FunctionalInterface
    public interface GlacialDepth { double atGrid(int gx, int gz); }

    private static boolean cap(int x,int z,int top,IntBinaryOperator rock) {
        for (int dz=-CAP_RADIUS;dz<=CAP_RADIUS;dz++) for (int dx=-CAP_RADIUS;dx<=CAP_RADIUS;dx++) {
            if (dx*dx+dz*dz>CAP_RADIUS*CAP_RADIUS) continue;
            int drop=top-rock.applyAsInt(x+dx,z+dz);
            if (drop<0 || drop>1) return false;
        }
        return true;
    }
    private ImmatureSummit() {}
}
