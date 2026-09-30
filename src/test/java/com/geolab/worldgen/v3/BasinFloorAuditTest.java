package com.geolab.worldgen.v3;

import java.util.List;
import static com.geolab.worldgen.v3.BasinFloorAudit.*;

public final class BasinFloorAuditTest {
    private static int assertions;
    private static void check(boolean ok) { assertions++; if (!ok) throw new AssertionError(); }
    private static void rejects(Runnable action) {
        assertions++;
        try { action.run(); } catch (IllegalStateException expected) { return; }
        throw new AssertionError("Invalid floor passed");
    }
    public static void main(String[] args) {
        var spans = List.of(new Opening(112, 118, true));
        var wet = verify(117, -60, spans, y -> y >= 112 && y <= 118, y -> y == 111);
        check(wet.nominalY() == 117 && wet.supportY() == 111 && wet.waterVoxels() == 7);
        check(verify(117, -60, List.of(), y -> false, y -> y == 117).supportY() == 117);
        rejects(() -> verify(117, -60, spans, y -> y != 115, y -> true));
        rejects(() -> verify(117, -60, spans, y -> y != 118, y -> true));
        rejects(() -> verify(117, -60, spans, y -> true, y -> false));
        rejects(() -> verify(117, -60, List.of(), y -> true, y -> false));
        rejects(() -> verify(117, -60, List.of(new Opening(112,118,false)), y -> true, y -> true));
        rejects(() -> verify(117, -60, List.of(new Opening(-60,118,true)), y -> true, y -> true));
        rejects(() -> verify(117, -60, List.of(new Opening(112,118,true),new Opening(116,118,true)), y -> true, y -> true));
        check(verify(117,-60,List.of(new Opening(115,118,true),new Opening(112,114,true)),y->true,y->y==111).supportY()==111);
        System.out.println("BasinFloorAuditTest passed assertions=" + assertions);
    }
}
