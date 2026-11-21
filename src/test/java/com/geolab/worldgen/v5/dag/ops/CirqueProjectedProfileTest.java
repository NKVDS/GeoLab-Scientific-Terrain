package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Locale;

/** Compare complete production pipelines on the same inherited mountain. Candidate discovery is separate. */
public final class CirqueProjectedProfileTest {
    public static void main(String[] args) {
        long seed = 73;
        String old = S2MacroPatchEngine.RETREAT_VERSION;
        var before = new S2MacroPatchEngine(seed, S2WorldNbt.prepare(seed,old,S2WorldNbt.generationIdentity(old)));
        var after = S2MacroPatchEngine.createDefault(seed);
        int[][] walls = {{-72,648},{168,720},{96,840}};
        for (int[] wall : walls) {
            int x = wall[0], z = wall[1];
            int b = before.projectColumn(x,z).bedrockTop(), a = after.projectColumn(x,z).bedrockTop();
            int summit = after.projectColumn(0,720).bedrockTop();
            int radiusBefore = firstDrop(before,x,z,16), radiusAfter = firstDrop(after,x,z,16);
            int altered = 0, maxDiff = 0, surfaceChanges = 0;
            for (int d = -12; d <= 12; d++) {
                var p = before.projectColumn(x+d,z);
                var q = after.projectColumn(x+d,z);
                if (p.bedrockTop() != q.bedrockTop()) altered++;
                if (p.top() != q.top()) surfaceChanges++;
                maxDiff = Math.max(maxDiff,p.bedrockTop()-q.bedrockTop());
            }
            System.out.printf(Locale.ROOT,"CIRQUE_PROJECTED seed=%d wall=%d,%d bed=%d->%d changed_beds=%d/25 changed_ground=%d/25 max_lowering=%d summit=%d radius16=%d->%d%n",
                    seed,x,z,b,a,altered,surfaceChanges,maxDiff,summit,radiusBefore,radiusAfter);
        }
    }

    private static int firstDrop(S2MacroPatchEngine e, int wallX, int wallZ, int depth) {
        int peak = e.projectColumn(0,720).bedrockTop();
        double dz = wallZ-720, length = Math.hypot(wallX,dz);
        for (int r = 1; r <= 240; r++) {
            int x = (int)Math.round(r*wallX/length), z = 720+(int)Math.round(r*dz/length);
            if (peak-e.projectColumn(x,z).bedrockTop() >= depth) return r;
        }
        return -1;
    }
}
