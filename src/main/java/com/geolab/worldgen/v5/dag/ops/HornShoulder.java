package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.FrozenMacroPatch.SlabTransfer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** Five adjacent profiles across a bench or convex shoulder above an effective wall. */
public final class HornShoulder {
    public record Observation(String key, int x, int z, int survivingProfiles, List<SlabTransfer> slides) {
        public Observation { slides = List.copyOf(slides); }
        public String describe() {
            var text = new StringBuilder("S03 峰肩：终态保留 ")
                    .append(survivingProfiles).append(" 条，中心 (").append(x).append(',').append(z).append(')');
            if (!slides.isEmpty()) {
                var first = slides.getFirst();
                text.append(String.format(java.util.Locale.ROOT,
                        "；同址停用岩板滑落的对照保有 5 条。缺损带滑落基岩 %.2f m³，首个源格 (%d,%d) 的接收格 (%d,%d)",
                        slides.stream().mapToDouble(SlabTransfer::rockSolidM3).sum(),
                        first.sourceX(),first.sourceZ(),first.receiverX(),first.receiverZ()));
            }
            return text.toString();
        }
    }

    public static Optional<Observation> measure(int x, int z, double ux, double uz, IntBinaryOperator withoutSlabFailure,
                                                IntBinaryOperator after, List<SlabTransfer> slides) {
        int retained = 0;
        var attributed = new ArrayList<SlabTransfer>();
        for (int lane = -8; lane <= 8; lane += 4) {
            if (shoulderProfile(x,z,ux,uz,lane,after)) {
                retained++;
                continue;
            }
            int previousCount = attributed.size();
            for (var slide : slides) {
                double dx = slide.sourceX()-x, dz = slide.sourceZ()-z;
                double lateral = -dx*uz+dz*ux-lane;
                if (Math.abs(dx*ux + dz*uz)>6 || lateral < -2 || lateral >= 2
                        || slide.rockSolidM3()<16) continue;
                if (withoutSlabFailure.applyAsInt(slide.sourceX(), slide.sourceZ())
                        <= after.applyAsInt(slide.sourceX(), slide.sourceZ())) continue;
                attributed.add(slide);
            }
            if (attributed.size() == previousCount) return Optional.empty();
        }
        if (retained < 5)
            for (int lane = -8; lane <= 8; lane += 4)
                if (!shoulderProfile(x,z,ux,uz,lane,withoutSlabFailure)) return Optional.empty();
        String key = switch (retained) {
            case 5 -> "intact_peak_shoulder";
            case 2, 3, 4 -> "collapsed_peak_shoulder";
            case 1 -> "remnant_peak_shoulder";
            default -> "breached_peak_shoulder";
        };
        return Optional.of(new Observation(key,x,z,retained,attributed));
    }

    private static boolean shoulderProfile(int x,int z,double ux,double uz,int lane,IntBinaryOperator surface) {
        if (levelBench(x,z,ux,uz,lane,surface)) return true;
        // NRCS hillslope-profile terminology includes an inclined convex
        // shoulder. These metre-scale contrasts are project screening values.
        int upper = height(x,z,ux,uz,lane,-18,surface);
        int inner = height(x,z,ux,uz,lane,-6,surface);
        int outer = height(x,z,ux,uz,lane,6,surface);
        int lower = height(x,z,ux,uz,lane,18,surface);
        int upperDrop = upper-inner, middleDrop = inner-outer, lowerDrop = outer-lower;
        if (upperDrop < 0 || middleDrop < upperDrop-1
                || lowerDrop < 5 || lowerDrop < upperDrop+4 || lowerDrop < middleDrop+2) return false;
        // A notch followed by an uphill lip is a different structure.
        int lowest = upper;
        for (int d=-17; d<=18; d++) {
            int h = height(x,z,ux,uz,lane,d,surface);
            if (h > lowest+1) return false;
            lowest = Math.min(lowest,h);
        }
        return true;
    }

    private static boolean levelBench(int x,int z,double ux,double uz,int lane,IntBinaryOperator surface) {
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int d = -6; d <= 6; d++) {
            int h = height(x,z,ux,uz,lane,d,surface);
            min = Math.min(min,h);
            max = Math.max(max,h);
            if (max-min>2) return false;
        }
        return height(x,z,ux,uz,lane,-18,surface) >= max+4
                && height(x,z,ux,uz,lane,18,surface) <= min-4;
    }

    private static int height(int x,int z,double ux,double uz,int lane,int d,IntBinaryOperator surface) {
        return surface.applyAsInt(x+(int)Math.round(ux*d-uz*lane),z+(int)Math.round(uz*d+ux*lane));
    }

    private HornShoulder() {}
}
