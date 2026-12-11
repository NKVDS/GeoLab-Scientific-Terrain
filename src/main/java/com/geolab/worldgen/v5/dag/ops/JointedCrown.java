package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.FrozenMacroPatch.SlabTransfer;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntBinaryOperator;
import java.util.function.ToIntFunction;

/** Screens for a surviving crown bounded by visible steps at recorded fracture-zone failures. */
public final class JointedCrown {
    public static final String KEY = "jointed_blocky_peak";
    public static final int RADIUS = 16;

    public record Evidence(SlabTransfer first, SlabTransfer second) {
        public String describe() {
            return String.format(Locale.ROOT,
                    "S02 节理块化顶候选。纵向弱带 (%d,%d) 剥落 %.1f m³ 至 (%d,%d)，横向弱带 (%d,%d) 剥落 %.1f m³ 至 (%d,%d)",
                    first.sourceX(),first.sourceZ(),first.rockSolidM3(),first.receiverX(),first.receiverZ(),
                    second.sourceX(),second.sourceZ(),second.rockSolidM3(),second.receiverX(),second.receiverZ());
        }
    }

    private record Face(SlabTransfer transfer, int bands, double x, double z) {}

    public static Optional<Evidence> measure(int x, int z, IntBinaryOperator rock, List<SlabTransfer> transfers,
                                              ToIntFunction<SlabTransfer> weaknessBands) {
        if (transfers.size() < 2) return Optional.empty();
        int top = rock.applyAsInt(x,z);
        var faces = new ArrayList<Face>();
        for (var transfer : transfers) {
            int sx = transfer.sourceX(), sz = transfer.sourceZ();
            double dx = sx-x, dz = sz-z, length = Math.hypot(dx,dz);
            if (length < 3 || length > RADIUS || transfer.rockSolidM3() < GeoStateWindow.CELL_AREA_M2) continue;
            if (dx*(transfer.receiverX()-sx)+dz*(transfer.receiverZ()-sz) <= 0) continue;
            int bands = weaknessBands.applyAsInt(transfer);
            if (bands == 0) continue;
            int scar = rock.applyAsInt(sx,sz);
            if (transfer.sourceBedrockY()-scar < 1 || top-scar < 2 || top-scar > 12) continue;
            double ux = dx/length, uz = dz/length;
            int lipX = sx-(int)Math.round(2*ux), lipZ = sz-(int)Math.round(2*uz);
            int lip = rock.applyAsInt(lipX,lipZ);
            if (top-lip > 1 || lip > top || lip-scar < 2) continue;
            int tangentX = (int)Math.round(-uz), tangentZ = (int)Math.round(ux);
            if (Math.abs(rock.applyAsInt(lipX+tangentX,lipZ+tangentZ)-lip) > 1
                    || Math.abs(rock.applyAsInt(lipX-tangentX,lipZ-tangentZ)-lip) > 1) continue;
            for (var prior : faces) {
                // Two opposed faces alone are compatible with a straight ridge.
                if (Math.abs(ux*prior.x+uz*prior.z) > .5) continue;
                if ((prior.bands & 1) != 0 && (bands & 2) != 0)
                    return Optional.of(new Evidence(prior.transfer,transfer));
                if ((prior.bands & 2) != 0 && (bands & 1) != 0)
                    return Optional.of(new Evidence(transfer,prior.transfer));
            }
            faces.add(new Face(transfer,bands,ux,uz));
        }
        return Optional.empty();
    }

    private JointedCrown() {}
}
