package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.FrozenMacroPatch;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v5.dag.S2ObservationSearch;
import java.util.Arrays;

public final class FracturedPeakTest {
    public static void main(String[] args) {
        verifyShoulders();
        verifySlab(0, true);
        verifySlab(1_000_000, false);
        verifyJointedCrown();
        if (args.length > 0 && args[0].equals("synthetic")) return;
        for (long seed : new long[]{73, 74}) {
            String model = S2MacroPatchEngine.FRACTURE_VERSION;
            var active = new S2MacroPatchEngine(seed, S2WorldNbt.prepare(seed, model, S2WorldNbt.generationIdentity(model)));
            String baseline = S2MacroPatchEngine.HORN_FAMILY_VERSION;
            var control = new S2MacroPatchEngine(seed,S2WorldNbt.prepare(seed,baseline,S2WorldNbt.generationIdentity(baseline)));
            int px = seed == 73 ? -1 : -2, pz = 5;
            var left = active.macroPatch(px, pz);
            var right = active.macroPatch(px + 1, pz);
            for (int offset = 0; offset <= 32; offset++) {
                int gx = (px + 1) * 32, gz = pz * 32 + offset;
                int a = left.nodeIndex(gx, gz), b = right.nodeIndex(gx, gz);
                require(left.zBedrock(a) == right.zBedrock(b) && left.hTalus(a) == right.hTalus(b),
                        "fracture process differs at common grid node");
            }
            int changed = 0, maxDrop = 0, maxRise = 0;
            for (int cz = pz * 8; cz < (pz + 1) * 8; cz++) {
                for (int cx = px * 8; cx < (px + 2) * 8; cx++) {
                    var before = control.projectChunkColumns(cx, cz);
                    var after = active.projectChunkColumns(cx, cz);
                    for (int i = 0; i < after.length; i++) {
                        int drop = before[i].bedrockTop() - after[i].bedrockTop();
                        if (drop != 0) changed++;
                        maxDrop = Math.max(maxDrop, drop);
                        maxRise = Math.max(maxRise, -drop);
                    }
                }
            }
            require(changed > 0, "no resolved rock response");
            System.out.printf("FRACTURED_ROCK_RESPONSE seed=%d tested=32768 changed=%d maxDrop=%d maxRise=%d%n",
                    seed, changed, maxDrop, maxRise);
            int summitX = seed == 73 ? -2 : -240;
            for (var profile : active.horns().orElseThrow().within(summitX-24,696,summitX+24,744,()->false)) {
                System.out.printf("FRACTURED_HORN seed=%d x=%d z=%d keys=%s%n",
                        seed,profile.summitX(),profile.summitZ(),profile.variantKeys());
            }
            String key = seed == 73 ? "double_peak" : "main_secondary_peak";
            int x = seed == 73 ? 8 : -1536, z = seed == 73 ? 712 : 1216;
            var bounds = new S2ObservationSearch.Bounds(x-72,z-72,x+72,z+72);
            var result = S2ObservationSearch.searchLandform(active,key,x+0.5,z+0.5,72,bounds,()->false);
            System.out.printf("FRACTURED_SUMMIT seed=%d key=%s status=%s target=%s%n",seed,key,
                    result.status(),result.match().map(m->m.targetX()+","+m.targetZ()).orElse("none"));
        }
    }

    private static void verifyShoulders() {
        java.util.function.IntBinaryOperator before = (x,z) -> 100 + (x < -6 ? -6-x : x>6 ? 6-x : 0);
        for (int lost : new int[]{0, 2, 4, 5}) {
            var ledger = new java.util.ArrayList<FrozenMacroPatch.SlabTransfer>();
            for (int n=0; n<lost; n++) ledger.add(new FrozenMacroPatch.SlabTransfer(0,-8+4*n,4,-8+4*n,64,0,100));
            java.util.function.IntBinaryOperator after = (x,z) ->
                    before.applyAsInt(x,z) - (Math.abs(x)<=2 && z>=-8 && z < -8+4*lost ? 4 : 0);
            var obs = HornShoulder.measure(0,0,1,0,before,after,ledger).orElseThrow();
            String expected = switch (lost) {
                case 0 -> "intact_peak_shoulder";
                case 2 -> "collapsed_peak_shoulder";
                case 4 -> "remnant_peak_shoulder";
                default -> "breached_peak_shoulder";
            };
            require(obs.key().equals(expected) && obs.slides().size()==lost, "wrong shoulder state");
            if (lost>0) require(HornShoulder.measure(0,0,1,0,before,after,java.util.List.of()).isEmpty(),
                    "collapse without source ledger");
        }
        require(HornShoulder.measure(0,0,1,0,(x,z)->{ throw new AssertionError("unnecessary control"); },
                before,java.util.List.of()).orElseThrow().key().equals("intact_peak_shoulder"),
                "intact shoulder is measured on the final rock surface");
        java.util.function.IntBinaryOperator damaged = (x,z) -> before.applyAsInt(x,z)
                - (Math.abs(x)<=2 && z>=-8 && z<-4 ? 4 : 0);
        var unrelated = java.util.List.of(new FrozenMacroPatch.SlabTransfer(0,-8,4,-8,64,0,100));
        require(HornShoulder.measure(0,0,1,0,damaged,damaged,unrelated).isEmpty(),
                "a nearby receipt without a change at its source cannot explain a missing shoulder");
        var furtherLoss = (java.util.function.IntBinaryOperator) (x,z) ->
                damaged.applyAsInt(x,z) - (x == 0 && z == -8 ? 1 : 0);
        require(HornShoulder.measure(0,0,1,0,damaged,furtherLoss,unrelated).isEmpty(),
                "lowering a source in an already missing shoulder cannot explain its original absence");
        require(HornShoulder.measure(0,0,1,0,before,(x,z)->100-x,java.util.List.of()).isEmpty(),
                "planar slope misidentified as shoulder");
        java.util.function.IntBinaryOperator convex = (x,z) -> x < -6
                ? 110-Math.floorDiv(x+6,6) : x <= 6 ? 110-Math.floorDiv(x+6,3) : 106-(x-6);
        require(HornShoulder.measure(0,0,1,0,convex,convex,java.util.List.of()).orElseThrow()
                        .key().equals("intact_peak_shoulder"),
                "an inclined convex shoulder must not require a horizontal platform");
        java.util.function.IntBinaryOperator steepConvex = (x,z) -> convex.applyAsInt(x,z)-x;
        require(HornShoulder.measure(0,0,1,0,steepConvex,steepConvex,java.util.List.of()).orElseThrow()
                        .key().equals("intact_peak_shoulder"),
                "convex shoulder recognition must not impose a low absolute slope cap");
        java.util.function.IntBinaryOperator concave = (x,z) -> x < -6
                ? 110-6-x : x <= 6 ? 110-Math.floorDiv(x+6,3) : 106-Math.floorDiv(x-6,6);
        require(HornShoulder.measure(0,0,1,0,concave,concave,java.util.List.of()).isEmpty(),
                "a concave footslope is not an upper convex shoulder");
        var convexSlides = java.util.List.of(
                new FrozenMacroPatch.SlabTransfer(0,-8,4,-8,64,0,108),
                new FrozenMacroPatch.SlabTransfer(0,-4,4,-4,64,0,108));
        java.util.function.IntBinaryOperator brokenConvex = (x,z) -> convex.applyAsInt(x,z)
                - (Math.abs(x)<=2 && z>=-8 && z<0 ? 4 : 0);
        require(HornShoulder.measure(0,0,1,0,convex,brokenConvex,convexSlides).orElseThrow()
                        .key().equals("collapsed_peak_shoulder"), "inclined shoulder collapse attribution");
        require(HornShoulder.measure(0,0,1,0,convex,brokenConvex,java.util.List.of()).isEmpty(),
                "inclined shoulder collapse still requires actual source receipts");
        System.out.println("HORN_SHOULDER_COUNTERFACTUAL_OK variants=4");
    }

    private static void verifySlab(double cohesion, boolean expectRelease) {
        var window = new GeoStateWindow(0, 0, 4);
        double[] bed = window.channel(FieldKey.Z_BEDROCK);
        Arrays.fill(bed, 100);
        Arrays.fill(window.channel(FieldKey.Z_ROCK_FLOOR), 100);
        Arrays.fill(window.channel(FieldKey.COHESION_PA), cohesion);
        int source = window.index(20, 20);
        bed[source] = 108;
        window.channel(FieldKey.Z_ROCK_FLOOR)[source] = 96;
        new ShallowSlabFailureOperator(true).apply(window, new GeoOperator.Context(1, null, () -> false));
        double debit = 108 - bed[source];
        double[] talus = window.channel(FieldKey.H_TALUS);
        require((debit > 0) == expectRelease, "wrong slope response");
        require(debit == window.channel(FieldKey.CUT_MASS_WASTING)[source], "source debit");
        require(Math.abs(debit - Arrays.stream(talus).sum() * GeoStateWindow.DEPOSIT_SOLID_FRACTION) < 1e-10,
                "slide volume balance");
        require(100 + Arrays.stream(talus).max().orElseThrow() <= bed[source], "deposit overtops donor");
        var patch = FrozenMacroPatch.captureFromWindow(window, new byte[FrozenMacroPatch.CORE_AREA], java.util.List.of());
        require(patch.slabTransfers().size() == (expectRelease ? 1 : 0), "slide record count");
        if (expectRelease) {
            var transfer = patch.slabTransfers().getFirst();
            int receiver = window.index(transfer.receiverX()/4+4, transfer.receiverZ()/4+4);
            require(transfer.sourceX() == 64 && transfer.sourceZ() == 64 && transfer.coverSolidM3() == 0
                            && transfer.sourceBedrockY() == 108,
                    "wrong source grid cell or cover debit");
            require(Math.abs(transfer.rockSolidM3()-talus[receiver]*GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE) < 1e-9,
                    "receipt does not identify the actual receiver");
        }
    }

    private static void verifyJointedCrown() {
        var east = new FrozenMacroPatch.SlabTransfer(4,0,8,0,48,0,110);
        var north = new FrozenMacroPatch.SlabTransfer(0,-4,0,-8,48,0,110);
        var west = new FrozenMacroPatch.SlabTransfer(-4,0,-8,0,48,0,110);
        java.util.function.IntBinaryOperator steps = (x,z) -> Math.abs(x)<4 && Math.abs(z)<4 ? 110 : 107;
        var evidence = JointedCrown.measure(0,0,steps,java.util.List.of(east,north),s -> s == east ? 1 : 2);
        require(evidence.isPresent() && evidence.get().first() == east && evidence.get().second() == north,
                "two visible crown steps with independent weak-band receipts");
        require(JointedCrown.measure(0,0,steps,java.util.List.of(east,north),s -> 1).isEmpty(),
                "two failures from one weakness family are insufficient");
        require(JointedCrown.measure(0,0,steps,java.util.List.of(east,west),s -> s == east ? 1 : 2).isEmpty(),
                "opposed faces alone do not delimit a blocky crown");
        require(JointedCrown.measure(0,0,(x,z)->110,java.util.List.of(east,north),s -> 3).isEmpty(),
                "failure receipt without surviving scar must fail");
        require(JointedCrown.measure(0,0,steps,java.util.List.of(),s -> 3).isEmpty(),
                "steps without recorded detachment must fail");
        require(S2ObservationSearch.LANDFORM_LABELS.containsKey(JointedCrown.KEY), "jointed crown missing from the player locator");
        System.out.println("JOINTED_CROWN_OK faces=2 bands=2 morphology_and_receipts=true");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
