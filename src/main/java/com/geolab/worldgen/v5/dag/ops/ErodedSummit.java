package com.geolab.worldgen.v5.dag.ops;

import java.util.Optional;
import java.util.function.IntBinaryOperator;

/** S04 observations of paired rock crowns with one erosional process disabled. */
public final class ErodedSummit {
    public static final String BLUNT = "blunt_peak";
    public static final String TRUNCATED = "truncated_peak";
    public static final String BREACHED = "breached_peak";

    private static final int CAP_RADIUS = 8;
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};

    public enum Process { CIRQUE, SHALLOW_SLAB }

    public record Evidence(String key, int controlY, int finalY, int resolvedSectors, Process process) {
        public String describe() {
            String name = switch (key) {
                case BLUNT -> "钝化残峰";
                case TRUNCATED -> "削截峰顶";
                case BREACHED -> "被切穿的原峰冠";
                default -> throw new IllegalStateException(key);
            };
            String control = process == Process.CIRQUE ? "停用冰斗占据对照" : "停用浅层岩板滑落对照";
            return "S04 " + name + "（模型候选），" + control + " → 生成态基岩 Y=" + controlY + "→" + finalY
                    + "，" + (key.equals(BREACHED) ? "两侧保留高于缺口的岩脊" : "峰帽外围有明显坡折的方位数 " + resolvedSectors + "/8");
        }
    }

    public static boolean isKey(String key) {
        return BLUNT.equals(key) || TRUNCATED.equals(key) || BREACHED.equals(key);
    }

    /** Integer thresholds are metre-scale teaching screens for the paired terrain, not age estimates. */
    public static Optional<Evidence> cap(int x, int z, IntBinaryOperator control, IntBinaryOperator rock,
                                         double additionalIceCut, Runnable checkpoint) {
        return cap(x,z,control,rock,additionalIceCut,Process.CIRQUE,checkpoint);
    }

    public static Optional<Evidence> slabCap(int x, int z, IntBinaryOperator control, IntBinaryOperator rock,
                                             double recordedSlabCut, Runnable checkpoint) {
        return cap(x,z,control,rock,recordedSlabCut,Process.SHALLOW_SLAB,checkpoint);
    }

    private static Optional<Evidence> cap(int x, int z, IntBinaryOperator control, IntBinaryOperator rock,
                                          double processCut, Process process, Runnable checkpoint) {
        int top = rock.applyAsInt(x,z), oldTop = control.applyAsInt(x,z);
        int lowering = oldTop-top;
        if (lowering < 3 || processCut < 1) return Optional.empty();
        int quadrants = 0;
        for (int dz = -CAP_RADIUS; dz <= CAP_RADIUS; dz++) {
            checkpoint.run();
            for (int dx = -CAP_RADIUS; dx <= CAP_RADIUS; dx++) {
                if (dx*dx+dz*dz > CAP_RADIUS*CAP_RADIUS) continue;
                int before = oldTop-control.applyAsInt(x+dx,z+dz);
                int after = top-rock.applyAsInt(x+dx,z+dz);
                if (before < 0 || after < 0 || after > 2) return Optional.empty();
                if (dx != 0 && dz != 0 && before >= after+3)
                    quadrants |= 1 << ((dx > 0 ? 2 : 0) + (dz > 0 ? 1 : 0));
            }
        }
        if (Integer.bitCount(quadrants) < 3) return Optional.empty();
        int shoulders = 0;
        for (int direction = 0; direction < DX.length; direction++) {
            int rim = sample(rock,x,z,direction,12);
            int outer = sample(rock,x,z,direction,24);
            if (top-rim <= 2 && rim-outer >= 8) shoulders++;
        }
        String key = lowering >= 4 && shoulders >= 6 ? TRUNCATED : BLUNT;
        return Optional.of(new Evidence(key,oldTop,top,shoulders,process));
    }

    /** Find a transverse opening through a former high point, with rock remaining at both sides. */
    public static Optional<Evidence> breach(int x, int z, IntBinaryOperator control, IntBinaryOperator rock,
                                            double additionalIceCut, Runnable checkpoint) {
        int oldTop = control.applyAsInt(x,z), floor = rock.applyAsInt(x,z);
        if (oldTop-floor < 6 || additionalIceCut < 2) return Optional.empty();
        for (int direction = 0; direction < DX.length; direction++) {
            for (int radius : new int[]{4,8,12})
                if (sample(control,x,z,direction,radius) > oldTop) return Optional.empty();
        }
        for (int axis = 0; axis < 4; axis++) {
            checkpoint.run();
            int back = axis+4, flank = (axis+2)%8, otherFlank = (axis+6)%8;
            if (sample(control,x,z,axis,12) > oldTop-4 || sample(control,x,z,back,12) > oldTop-4)
                continue;
            if (sample(rock,x,z,flank,8) < floor+4 || sample(rock,x,z,otherFlank,8) < floor+4)
                continue;
            if (sample(rock,x,z,axis,12) > floor-3 || sample(rock,x,z,back,12) > floor-3)
                continue;
            if (open(rock,x,z,axis,floor) && open(rock,x,z,back,floor))
                return Optional.of(new Evidence(BREACHED,oldTop,floor,2,Process.CIRQUE));
        }
        return Optional.empty();
    }

    private static boolean open(IntBinaryOperator rock, int x, int z, int direction, int floor) {
        for (int radius = 1; radius < 12; radius++)
            if (sample(rock,x,z,direction,radius) > floor+1) return false;
        return true;
    }

    private static int sample(IntBinaryOperator surface, int x, int z, int direction, int metres) {
        int dx = DX[direction], dz = DZ[direction];
        double scale = metres/Math.hypot(dx,dz);
        return surface.applyAsInt(x+(int)Math.round(scale*dx),z+(int)Math.round(scale*dz));
    }

    private ErodedSummit() {}
}
