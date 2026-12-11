package com.geolab.worldgen.v5.dag.ops;

import java.util.List;

/** Focused S01 family contract: variants are geometry-derived, not label-only. */
public final class S01HornFamilyTest {
    public static void main(String[] args) {
        check(profile(64, 68, 72).variantKeys().equals(List.of("horn_symmetric")), "symmetric variant");
        check(profile(32, 56, 64, 36, 58, 66).variantKeys().equals(List.of("horn_asymmetric")),
                "asymmetric variant");
        check(profile(40, 44, 48).variantKeys().equals(List.of("horn_symmetric","tall_narrow_peak")), "tall narrow variant");
        check(profile(86, 92, 94).variantKeys().equals(List.of("horn_symmetric","low_stocky_peak")), "low stocky variant");
        check(profile(40, 55, 60, 50).variantKeys().equals(List.of("residual_polyhedral_peak")),
                "polyhedral variant");
        check(profile(39, 40, 42, 44).variantKeys().equals(List.of("residual_polyhedral_peak","tall_narrow_peak")),
                "scale also applies to four-sided crowns");
        check(profile(32, 56, 64, 36, 60, 68).variantKeys().isEmpty(), "inherited asymmetry is not near symmetry");
        check(profileWithZeroLowering().variantKeys().isEmpty(), "invalid profile rejected");
        java.util.function.IntBinaryOperator point = (x,z) -> 104 - (int)(Math.hypot(x,z)/2);
        java.util.function.IntBinaryOperator cap = (x,z) -> Math.min(101, point.applyAsInt(x,z));
        int loss = CirqueCrownProfile.bluntedCapLoss(0,0,point,cap,()->{});
        check(loss == 3, "truncated upper cap");
        check(new CirqueCrownProfile.Profile(0,0,profile(64,68,72).sides(),loss)
                .variantKeys().contains("blunted_top_horn"), "valid horn with blunted cap");
        check(new CirqueCrownProfile.Profile(0,0,profileWithZeroLowering().sides(),loss)
                .variantKeys().isEmpty(), "broad cap alone cannot establish a horn");
        check(CirqueCrownProfile.bluntedCapLoss(0,0,cap,(x,z)->cap.applyAsInt(x,z)-1,()->{}) == 0,
                "inherited cap lowered uniformly");
        check(CirqueCrownProfile.bluntedCapLoss(0,0,point,(x,z)->point.applyAsInt(x,z)-2,()->{}) == 0,
                "sharp point lowered uniformly");
        verifySteepHeadwalls();
        verifyPeakProportions();
        verifyConnectedCirqueSources();
        verifyFinePeakAnchors();
        verifyObservationJoin();

        var labels = com.geolab.worldgen.v5.dag.S2ObservationSearch.landformLabels(
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.VERSION);
        for (String key : List.of("horn_symmetric", "horn_asymmetric",
                "residual_polyhedral_peak", "tall_narrow_peak", "low_stocky_peak", "blunted_top_horn")) {
            check(labels.containsKey(key) && labels.get(key).startsWith("S01"), "missing label " + key);
        }
        check(!com.geolab.worldgen.v5.dag.S2ObservationSearch.landformLabels(
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.RETREAT_VERSION).containsKey("horn_symmetric"),
                "retreat model advertises S01");
        System.out.println("S01_HORN_FAMILY_OK variants=6 labels=6");
    }

    private static void verifyFinePeakAnchors() {
        CirquePeakAnchors.Surface rock = (x,z) -> {
            double ridgeA = 120 - 12 * Math.abs(x + 3) - 4 * Math.abs(z + 1);
            double ridgeB = 100 - 7 * Math.abs(x - 6) - 2 * Math.abs(z);
            return Math.max(ridgeA, ridgeB);
        };
        check(rock.rock(0,0) < rock.rock(6,0), "point-sampled process grid skips the true higher crest");
        var full = CirquePeakAnchors.select(-2,-2,5,5,rock,()->{});
        check(full.equals(List.of(new CirquePeakAnchors.Anchor(0,0,-12,-4,120))),
                "fine ridge on a negative midpoint must belong to exactly one cell");
        check(CirquePeakAnchors.select(-2,-2,2,5,rock,()->{}).isEmpty()
                        && CirquePeakAnchors.select(0,-2,3,5,rock,()->{}).equals(full),
                "partitioning must preserve fine peak position and ownership");
        check(CirquePeakAnchors.select(-2,-2,5,5,(x,z)->x,()->{}).isEmpty(),
                "a rising flank must not be turned into a peak at a clipped edge");
        System.out.println("HORN_FINE_ANCHOR_OK coarse_miss_recovered=true stable_partition=true flank_rejected=true");
    }

    private static void verifyObservationJoin() {
        int side = 25, cells = side * side;
        double[] bed = new double[cells], wall = new double[cells], basal = new double[cells],
                deposit = new double[cells], alluvium = new double[cells], transport = new double[cells],
                receipts = new double[8 * cells];
        var phase = new CirqueFlowEvidence(cells);
        for (int i = 0; i < cells; i++) {
            bed[i] = 1000 + i;
            wall[i] = i * .125;
            basal[i] = i * .0625;
            deposit[i] = i * .25;
            alluvium[i] = i * .5;
            transport[i] = i * 2;
            phase.flow()[i] = i * 97531;
            for (int d = 0; d < 8; d++) {
                receipts[8*i+d] = i + d * .125;
                phase.wallStages()[8*i+d] = (byte)(i + 17*d);
            }
        }
        var input = new CirqueWallHistory.Input(side,bed,null,null,null,null,null);
        var result = new CirqueWallHistory.Result(wall,basal,deposit,null,transport,null,null,receipts,
                null,null,null,alluvium,phase);
        var full = new SeededCirqueHistory.Window(-12,-12,input,result);
        var local = CirqueObservationGrid.crop(full,-3,-3,7);
        // Narrow square tiles must be selected on both axes.
        var squareTiles = new java.util.HashMap<Long,CirqueObservationGrid>();
        var joined = local.complete(-1,1,8,(x,z) -> {
            int tx = -12 + Math.floorDiv(x+12,5)*5, tz = -12 + Math.floorDiv(z+12,5)*5;
            long key = ((long)tx<<32) | Integer.toUnsignedLong(tz);
            return squareTiles.computeIfAbsent(key,k -> CirqueObservationGrid.crop(full,tx,tz,5));
        }, () -> {});
        var out = joined.window();
        int checks = 0;
        for (int z = 0; z < out.input().side(); z++) for (int x = 0; x < out.input().side(); x++) {
            int i = (out.minNodeZ()+z+12)*side + out.minNodeX()+x+12;
            int j = z*out.input().side()+x;
            check(out.input().bed()[j]==bed[i] && out.result().wallCut()[j]==wall[i]
                            && out.result().bedCut()[j]==basal[i] && out.result().depositedSolid()[j]==deposit[i]
                            && out.result().remainingAlluvialSolid()[j]==alluvium[i]
                            && out.result().transportedIce()[j]==transport[i]
                            && out.result().flowEvidence().flow()[j]==phase.flow()[i],
                    "joined observation changes a process field");
            for (int d = 0; d < 8; d++) check(out.result().wallByToeDirection()[8*j+d]==receipts[8*i+d]
                            && out.result().flowEvidence().wallStages()[8*j+d]==phase.wallStages()[8*i+d],
                    "joined observation changes a wall or its phase");
            checks++;
        }
        check(local.complete(0,0,2,(x,z)->{ throw new AssertionError("unneeded neighbour"); }, () -> {}) == local,
                "complete local coverage must not load neighbours");
        int[] rows = {0};
        try {
            local.complete(-1,1,8,(x,z) -> joined, () -> {
                if (++rows[0] == 4) throw new java.util.concurrent.CancellationException();
            });
            throw new AssertionError("observation join ignored cancellation");
        } catch (java.util.concurrent.CancellationException expected) {
            check(rows[0] == 4, "join must check cancellation during row copies");
        }
        System.out.println("CIRQUE_OBSERVATION_JOIN_OK cells="+checks+" negative_boundaries=true fields=23");
    }

    private static void verifySteepHeadwalls() {
        var west = new CirqueSummitSources.Wall(-72, 0, -48, 0, 2, Math.PI);
        var north = new CirqueSummitSources.Wall(0, -72, 0, -48, 2, -Math.PI / 2);
        var southeast = new CirqueSummitSources.Wall(72, 72, 48, 48, 2, Math.PI / 4);
        var candidate = new CirqueSummitSources.Candidate(0, 0, List.of(west, north, southeast));
        check(CirqueSummitSources.canSurroundPeak(candidate.walls()), "retain three enclosing faces before basin solving");
        var east = new CirqueSummitSources.Wall(72, 0, 48, 0, 2, 0);
        check(!CirqueSummitSources.canSurroundPeak(List.of(west,north,east)),
                "faces in one closed half-plane cannot surround a summit");
        check(CirqueSummitSources.canSurroundPeak(List.of(west,north,southeast,east)),
                "additional receipts must not reject an enclosing subset");
        java.util.function.IntBinaryOperator steep = (x,z) -> 200 - Math.min(16, (int) (Math.hypot(x,z) / 2))
                - (int) Math.max(0, Math.hypot(x,z) - 32);
        java.util.function.IntBinaryOperator gentle = (x,z) -> 200 - (int) (Math.hypot(x,z) / 2);
        java.util.function.IntBinaryOperator onlyTwoSteep = (x,z) -> z > 0 ? gentle.applyAsInt(x,z) : steep.applyAsInt(x,z);
        check(CirqueCrownProfile.measureWithSteepHeadwalls(candidate, (x,z) -> steep.applyAsInt(x,z) + 2,
                steep, () -> {}).orElseThrow().variantKeys().contains("horn_symmetric"), "three enclosing steep walls");
        check(CirqueCrownProfile.measure(candidate, (x,z) -> gentle.applyAsInt(x,z) + 2, gentle, () -> {})
                .orElseThrow().hornFamily(), "legacy contour and receipts alone accept rounded slopes");
        check(CirqueCrownProfile.measureWithSteepHeadwalls(candidate, (x,z) -> gentle.applyAsInt(x,z) + 2,
                gentle, () -> {}).isEmpty(), "gentle slopes do not qualify as headwalls");
        check(CirqueCrownProfile.measureWithSteepHeadwalls(candidate, (x,z) -> onlyTwoSteep.applyAsInt(x,z) + 2,
                onlyTwoSteep, () -> {}).isEmpty(), "two steep walls cannot enclose a horn");
    }

    private static void verifyConnectedCirqueSources() {
        int side = 181, centre = 90 * side + 90, n = side * side;
        double[] bed = new double[n], wallCut = new double[n], bedCut = new double[n], transported = new double[n],
                directional = new double[8 * n];
        java.util.Arrays.fill(bed, 180);
        java.util.Arrays.fill(transported, 1);
        bed[centre] = 300;
        int[] dx = {1,0,-1,0}, dz = {0,1,0,-1};
        for (int direction = 0; direction < 4; direction++) {
            for (int radius = 2; radius <= 10; radius++)
                bed[centre + radius * dx[direction] + radius * dz[direction] * side] = 140 - 4 * radius;
            int toe = centre + 3 * dx[direction] + 3 * dz[direction] * side;
            int wall = centre + 2 * dx[direction] + 2 * dz[direction] * side;
            directional[8 * toe + ((2 * direction + 4) % 8)] = 2;
            wallCut[wall] = 2;
        }
        var input = new CirqueWallHistory.Input(side, bed, new double[n], new double[n], new double[n], new double[n]);
        var result = new CirqueWallHistory.Result(wallCut, bedCut, new double[n], new double[n], transported,
                new double[n], new double[n], directional, new int[n], new int[n], new double[n], new double[n]);
        var window = new SeededCirqueHistory.Window(-90, -90, input, result);
        check(CirqueSummitSources.find(window,90,90,1,1).isEmpty(), "connected transported ice is one legacy component");
        check(CirqueSummitSources.find(window,90,90,1,1,CirqueSummitSources.SourceMode.LOCAL_OUTLETS)
                        .getFirst().walls().size() == 4,
                "separate hollow floors retain four local outlets despite connected ice");
        check(CirqueSummitSources.find(window,90,90,1,1,CirqueSummitSources.SourceMode.CIRQUE_PROFILES).isEmpty(),
                "parallel gullies and weak headwall grades are not cirques");
        java.util.Arrays.fill(directional,0);
        check(CirqueSummitSources.find(window,90,90,1,1,CirqueSummitSources.SourceMode.LOCAL_OUTLETS).isEmpty(),
                "drainage cannot invent missing wall erosion");
    }

    private static void verifyPeakProportions() {
        var walls = new java.util.ArrayList<CirqueSummitSources.Wall>();
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 2;
            walls.add(new CirqueSummitSources.Wall((int)Math.round(120*Math.cos(angle)),
                    (int)Math.round(120*Math.sin(angle)), (int)Math.round(96*Math.cos(angle)),
                    (int)Math.round(96*Math.sin(angle)), 2, angle));
        }
        var candidate = new CirqueSummitSources.Candidate(0, 0, walls);
        java.util.function.IntBinaryOperator low = (x,z) -> 200
                - (int)Math.min(20, Math.hypot(x,z)/2) - (int)Math.max(0, Math.hypot(x,z)-96);
        java.util.function.IntBinaryOperator tall = (x,z) -> 500 - (int)(2*Math.hypot(x,z));
        var lowProfile = CirqueCrownProfile.measureWithSteepHeadwalls(candidate,
                (x,z) -> low.applyAsInt(x,z)+2, low, true, () -> {}).orElseThrow();
        var tallProfile = CirqueCrownProfile.measureWithSteepHeadwalls(candidate,
                (x,z) -> tall.applyAsInt(x,z)+2, tall, true, () -> {}).orElseThrow();
        check(lowProfile.sides().stream().allMatch(s -> s.radius() <= 48), "narrow cap regression fixture");
        check(lowProfile.variantKeys().contains("low_stocky_peak") && !lowProfile.variantKeys().contains("tall_narrow_peak"),
                "small upper contour cannot label a low broad peak tall");
        check(tallProfile.variantKeys().contains("tall_narrow_peak") && !tallProfile.variantKeys().contains("low_stocky_peak"),
                "tall peak uses resolved summit-to-toe relief and diameter");
        check(lowProfile.proportions().reliefMetres() == 44 && lowProfile.proportions().basalDiameterMetres() == 240,
                "proportions must measure the actual published surface");
        check(new CirqueCrownProfile.Profile(0, 0, lowProfile.sides(), 0,
                new CirqueCrownProfile.Proportions(0, 0)).variantKeys().equals(List.of("residual_polyhedral_peak")),
                "unresolved proportions cannot assign scale variants");
        System.out.printf(java.util.Locale.ROOT, "HORN_PROPORTIONS_OK low_ratio=%.6f tall_ratio=%.6f%n",
                lowProfile.proportions().heightWidthRatio(), tallProfile.proportions().heightWidthRatio());
    }

    private static CirqueCrownProfile.Profile profile(int... radii) {
        int count = radii.length >= 6 ? 3 : radii.length;
        var sides = new java.util.ArrayList<CirqueCrownProfile.Side>();
        for (int i = 0; i < count; i++) {
            int current = radii[i];
            int old = radii.length >= 6 ? radii[count + i] : current + 4;
            sides.add(side(i, old, current));
        }
        return new CirqueCrownProfile.Profile(0, 0, sides);
    }

    private static CirqueCrownProfile.Profile profileWithZeroLowering() {
        return new CirqueCrownProfile.Profile(0, 0, List.of(
                side(0, 64, 60), side(1, 68, 64), new CirqueCrownProfile.Side(
                        new CirqueSummitSources.Wall(0, 0, 1, 1, 2.0, 2.0), 72, 68, 0)));
    }

    private static CirqueCrownProfile.Side side(int index, int oldRadius, int radius) {
        double angle = index * (Math.PI * 2.0 / 4.0);
        int wallX = (int) Math.round(Math.cos(angle) * radius);
        int wallZ = (int) Math.round(Math.sin(angle) * radius);
        return new CirqueCrownProfile.Side(
                new CirqueSummitSources.Wall(0, 0, wallX, wallZ, 2.0 + index, angle),
                oldRadius, radius, Math.max(1, oldRadius - radius));
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
