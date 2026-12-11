package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

public final class AntecedentValleysTest {
    private static final int CORE = 48;
    private static final int SIDE = CORE + 2 * AntecedentValleys.HALO + 1;

    private static AntecedentValleys.History valley(int offset, boolean dry, boolean closed) {
        double[] bed = new double[SIDE * SIDE];
        double[] runoff = new double[bed.length];
        Arrays.fill(runoff, dry ? 0 : 1);
        for (int z = 0; z < SIDE; z++) {
            for (int x = 0; x < SIDE; x++) {
                int east = offset + x - AntecedentValleys.HALO;
                int north = z - AntecedentValleys.HALO - CORE / 2;
                double floor = closed ? 2 * Math.abs(east - CORE) : -2 * east;
                bed[z * SIDE + x] = 1500 + floor + 14 * Math.abs(north);
            }
        }
        return AntecedentValleys.evolve(SIDE, bed, 0, runoff, () -> {});
    }

    public static void main(String[] args) {
        verifyPreparedLithology();
        verifyPreparedHeadwaterHistory();
        verifyCachedBed();
        verifyBatchedValleys();
        verifySlopeAreaInitiation();
        verifyConservativeHeadwaters();
        verifyCoupledHeadwaters(false);
        verifyCoupledHeadwaters(true);
        verifyCoverTransport();
        verifyLithologicHeadwaters();
        verifyConvergentHeadwaters();
        verifyHeadwaterRefinement();
        var upstream = valley(0, false, false);
        var downstream = valley(CORE, false, false);
        var dry = valley(0, true, false);
        var basin = valley(0, false, true);
        int centre = (AntecedentValleys.HALO + CORE / 2) * SIDE + AntecedentValleys.HALO + CORE;
        if (upstream.channelCut()[centre] <= 0 || upstream.flankCut()[centre + SIDE] <= 0)
            throw new AssertionError("wet valley needs channel incision and adjacent slope response");
        for (int z = 0; z <= CORE; z++) {
            int left = (AntecedentValleys.HALO + z) * SIDE + AntecedentValleys.HALO + CORE;
            int right = left - CORE;
            if (upstream.channelCut()[left] != downstream.channelCut()[right]
                    || upstream.flankCut()[left] != downstream.flankCut()[right])
                throw new AssertionError("tile mismatch at " + z);
        }
        if (Arrays.stream(dry.channelCut()).anyMatch(cut -> cut != 0)
                || Arrays.stream(dry.flankCut()).anyMatch(cut -> cut != 0))
            throw new AssertionError("dry surface eroded");
        for (int step = 0; step <= 12; step++) {
            if (basin.channelCut()[centre - step] != 0 || basin.flankCut()[centre - step] != 0)
                throw new AssertionError("cut at or immediately upstream of a closed sink");
        }
        System.out.printf("VALLEY_CONTROLS commonNodes=%d channel=%.3f flank=%.3f%n",
                CORE + 1, upstream.channelCut()[centre], upstream.flankCut()[centre + SIDE]);
    }

    private static void verifyPreparedLithology() {
        var rocks = java.util.EnumSet.noneOf(com.geolab.worldgen.geology.ScientificRockType.class);
        int comparisons = 0;
        for (long seed : new long[]{0, 73, 74, 75, Long.MIN_VALUE, Long.MAX_VALUE}) {
            var field = new com.geolab.worldgen.v5.dag.S2BedrockLithologyField(seed);
            for (int z = -8; z <= 8; z++) for (int x = -8; x <= 8; x++) {
                int wx = x * 1931, wz = z * 2053;
                var column = field.prepareColumn(wx, wz);
                for (double y = -2048.5; y <= 6143; y += 17.25) {
                    var direct = field.sampleColumn(wx, wz, y);
                    if (!direct.equals(column.sampleAt(y)))
                        throw new AssertionError("prepared rock differs at " + seed + ":" + wx + "," + y + "," + wz);
                    rocks.add(direct.rock());
                    comparisons++;
                }
                for (double period : new double[]{36, 42, 56}) {
                    double contact = 35 * period - column.foldWave();
                    for (double y : new double[]{Math.nextDown(contact), contact, Math.nextUp(contact)}) {
                        if (!field.sampleColumn(wx, wz, y).equals(column.sampleAt(y)))
                            throw new AssertionError("prepared rock changed a stratigraphic contact");
                        comparisons++;
                    }
                }
            }
        }
        if (rocks.size() != com.geolab.worldgen.geology.ScientificRockType.values().length)
            throw new AssertionError("prepared rock controls did not cover every geological material");
        System.out.printf("PREPARED_LITHOLOGY_OK exact_samples=%d rocks=%d%n", comparisons, rocks.size());
    }

    private static void verifyPreparedHeadwaterHistory() {
        int side = 73, minX = -42, minZ = -35;
        double[] bed = new double[side * side], runoff = new double[bed.length];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            bed[i] = 3200 - 8 * x + 9 * Math.abs(z - side / 2) + 13 * Math.sin(.17 * x);
            runoff[i] = .8;
        }
        for (String model : new String[]{com.geolab.worldgen.v5.dag.S2MacroPatchEngine.LITHOLOGIC_HEADWATERS_VERSION,
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.CONVERGENT_HEADWATER_VERSION,
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.CONSISTENT_GLACIAL_CLIMATE_VERSION}) {
            var identity = com.geolab.worldgen.v5.S2WorldNbt.prepare(73, model,
                    com.geolab.worldgen.v5.S2WorldNbt.generationIdentity(model));
            var field = new com.geolab.worldgen.v5.dag.S2BedrockLithologyField(identity.seed());
            HeadwaterExnerHistory.Erodibility direct = (x,z,y) -> field.sampleColumn(
                    (minX + x) * CirqueWallHistory.SPACING, (minZ + z) * CirqueWallHistory.SPACING,
                    y).erodibilityMultiplier();
            long start = System.nanoTime();
            var expected = com.geolab.worldgen.v5.dag.S2MacroPatchEngine.hasConvergentHeadwaters(model)
                    ? HeadwaterExnerHistory.evolveConvergentHeadwaters(side, bed, identity.regionalMinY(), runoff, () -> {}, direct)
                    : HeadwaterExnerHistory.evolveCoverCoupled(side, bed, identity.regionalMinY(), runoff, () -> {}, direct);
            long directTime = System.nanoTime() - start;
            start = System.nanoTime();
            var actual = AntecedentValleyOperator.evolveHistory(identity, field, minX, minZ, side, bed, runoff, () -> {});
            long preparedTime = System.nanoTime() - start;
            if (!Arrays.equals(expected.channelCut(), actual.channelCut())
                    || !Arrays.equals(expected.flankCut(), actual.flankCut())
                    || !Arrays.equals(expected.depositedSolid(), actual.depositedSolid()))
                throw new AssertionError("prepared geology changed headwater history in " + model);
            int changedRockColumns = 0;
            for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                int i = z * side + x;
                int wx = (minX + x) * CirqueWallHistory.SPACING;
                int wz = (minZ + z) * CirqueWallHistory.SPACING;
                if (field.sampleColumn(wx, wz, bed[i]).rock()
                        != field.sampleColumn(wx, wz, bed[i] - actual.channelCut()[i]).rock())
                    changedRockColumns++;
            }
            if (changedRockColumns == 0)
                throw new AssertionError("headwater control must cross a rock contact in " + model);
            verifyHeadwaterBudget(bed, actual);
            System.out.printf(java.util.Locale.ROOT,
                    "PREPARED_HEADWATER_HISTORY_OK model=%s exact_nodes=%d changed_rock_columns=%d max_cut_m=%.3f direct_ms=%.1f prepared_ms=%.1f%n",
                    model, bed.length, changedRockColumns, Arrays.stream(actual.channelCut()).max().orElseThrow(),
                    directTime / 1e6, preparedTime / 1e6);
        }
    }

    private static void verifyCachedBed() {
        String model = com.geolab.worldgen.v5.dag.S2MacroPatchEngine.VERSION;
        var identity = com.geolab.worldgen.v5.S2WorldNbt.prepare(73, model,
                com.geolab.worldgen.v5.S2WorldNbt.generationIdentity(model));
        var terrain = new com.geolab.worldgen.v5.dag.S2MacroPatchEngine(73, identity);
        var relief = terrain.inheritedRelief();
        int spacing = CirqueWallHistory.SPACING, side = 17;
        double[] batch = new double[side * side];
        for (int offset : new int[]{-49, -4, 0, 47}) {
            int minX = offset * spacing, minZ = (-offset - 1) * spacing;
            relief.fillProcessWindow(minX, minZ, spacing, side, batch, () -> {});
            for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                double point = relief.spectralSplitElevation1m(minX + x * spacing, minZ + z * spacing);
                if (Double.doubleToLongBits(batch[z * side + x]) != Double.doubleToLongBits(point))
                    throw new AssertionError("batch inherited relief changed at " + offset + ":" + x + "," + z);
            }
        }
        var valleys = new AntecedentValleyOperator(relief, terrain.lithologyField(), identity);
        int checks = 0;
        for (int gz : new int[]{-49, -48, -1, 0, 47, 48}) {
            for (int gx : new int[]{-49, -48, -1, 0, 47, 48}) {
                double expected = relief.spectralSplitElevation1m(gx * CirqueWallHistory.SPACING,
                        gz * CirqueWallHistory.SPACING);
                if (Double.doubleToLongBits(expected) != Double.doubleToLongBits(valleys.coarseBed(gx, gz, () -> {})))
                    throw new AssertionError("cached inherited bed changed at " + gx + "," + gz);
                checks++;
            }
        }
        System.out.println("CACHED_INHERITED_BED_OK bit_identical_nodes=" + checks);
    }

    private static void verifyBatchedValleys() {
        for (String model : new String[]{com.geolab.worldgen.v5.dag.S2MacroPatchEngine.COUPLED_FLUVIAL_VERSION,
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.LITHOLOGIC_HEADWATERS_VERSION,
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.CONVERGENT_HEADWATER_VERSION}) {
            var identity = com.geolab.worldgen.v5.S2WorldNbt.prepare(73, model,
                    com.geolab.worldgen.v5.S2WorldNbt.generationIdentity(model));
            var terrain = new com.geolab.worldgen.v5.dag.S2MacroPatchEngine(73, identity);
            var separate = new AntecedentValleyOperator(terrain.inheritedRelief(), terrain.lithologyField(), identity);
            var batched = new AntecedentValleyOperator(terrain.inheritedRelief(), terrain.lithologyField(), identity);
            int[] xNodes = {-49,-48,-1,0,47,48,51};
            int[] zNodes = {-47,-1,0,47,48,52};
            long start = System.nanoTime();
            batched.prepareTiles(-49,-47,101,() -> {});
            long batchTime = System.nanoTime() - start;
            start = System.nanoTime();
            for (int z : zNodes) for (int x : xNodes) separate.coarseCut(x,z,() -> {});
            long separateTime = System.nanoTime() - start;
            for (int z : zNodes) for (int x : xNodes) {
                if (Double.doubleToLongBits(separate.coarseCut(x,z,() -> {}))
                            != Double.doubleToLongBits(batched.coarseCut(x,z,() -> {}))
                        || Double.doubleToLongBits(separate.coarseSediment(x,z,() -> {}))
                            != Double.doubleToLongBits(batched.coarseSediment(x,z,() -> {})))
                    throw new AssertionError("Batched valley differs at " + x + "," + z + " in " + model);
            }
            System.out.printf("BATCHED_HEADWATERS_OK model=%s exact_nodes=%d batch_ms=%.1f separate_ms=%.1f%n",
                    model, xNodes.length*zNodes.length, batchTime/1e6, separateTime/1e6);
        }
    }

    private static void verifyConservativeHeadwaters() {
        int side=2*HeadwaterExnerHistory.HALO+CORE+1, n=side*side;
        double[] initial=new double[n], shifted=new double[n], water=new double[n];
        Arrays.fill(water,1);
        for(int z=0;z<side;z++) for(int x=0;x<side;x++) {
            initial[z*side+x]=2000-.5*24*x+12*Math.abs(z-side/2);
            shifted[z*side+x]=2000-.5*24*(x+CORE)+12*Math.abs(z-side/2);
        }
        var left=HeadwaterExnerHistory.evolve(side,initial,-10_000,water,()->{});
        var right=HeadwaterExnerHistory.evolve(side,shifted,-10_000,water,()->{});
        double ceiling=Arrays.stream(initial).max().orElseThrow();
        for(int i=0;i<n;i++) {
            if(initial[i]-left.channelCut()[i]+left.depositedSolid()[i]/CirqueWallHistory.SOLID_FRACTION>ceiling+1e-8)
                throw new AssertionError("shared alluvial receiver space exceeded the inherited maximum");
        }
        double cut=Arrays.stream(left.channelCut()).sum(), deposit=Arrays.stream(left.depositedSolid()).sum();
        if (cut<=0 || Math.abs(cut-deposit)>1e-8*Math.max(1,cut))
            throw new AssertionError("headwater sediment must conserve detached rock");
        for(int z=HeadwaterExnerHistory.HALO;z<=HeadwaterExnerHistory.HALO+CORE;z++) {
            int a=z*side+HeadwaterExnerHistory.HALO+CORE, b=a-CORE;
            if (left.channelCut()[a]!=right.channelCut()[b] || left.depositedSolid()[a]!=right.depositedSolid()[b])
                throw new AssertionError("conservative headwater halo mismatch at "+z);
        }
        // An upstream tributary can incise towards a closed basin. Its sediment is retained.
        for(int z=0;z<side;z++) for(int x=0;x<side;x++)
            initial[z*side+x]=2000+12*Math.abs(x-side/2)+12*Math.abs(z-side/2);
        var basin=HeadwaterExnerHistory.evolve(side,initial,0,water,()->{});
        int bottom=(side/2)*side+side/2;
        cut=Arrays.stream(basin.channelCut()).sum();
        deposit=Arrays.stream(basin.depositedSolid()).sum();
        ceiling=Arrays.stream(initial).max().orElseThrow();
        for(int i=0;i<n;i++) {
            if(initial[i]-basin.channelCut()[i]+basin.depositedSolid()[i]/CirqueWallHistory.SOLID_FRACTION>ceiling+1e-8)
                throw new AssertionError("closed basin deposition exceeded the inherited maximum");
        }
        if(cut<=0 || basin.channelCut()[bottom]!=0 || basin.depositedSolid()[bottom]<=0
                || Math.abs(cut-deposit)>1e-8*Math.max(1,cut))
            throw new AssertionError("closed basin must retain sediment while tributaries erode");
        Arrays.fill(water,0);
        var dry=HeadwaterExnerHistory.evolve(side,initial,0,water,()->{});
        if(Arrays.stream(dry.channelCut()).anyMatch(v->v!=0) || Arrays.stream(dry.depositedSolid()).anyMatch(v->v!=0))
            throw new AssertionError("dry headwater cannot detach or transport sediment");
        System.out.printf(java.util.Locale.ROOT,"CONSERVATIVE_HEADWATERS_OK shared_nodes=49 basin_cut_m3=%.3f basin_deposit_m3=%.3f%n",cut*24*24,deposit*24*24);
    }

    private static void verifySlopeAreaInitiation() {
        int centre=(SIDE/2)*SIDE+SIDE/2;
        double[] bed=new double[SIDE*SIDE], runoff=new double[bed.length];
        runoff[centre]=1;
        for (double gradient : new double[]{.1,.5}) {
            for(int z=0;z<SIDE;z++) for(int x=0;x<SIDE;x++) bed[z*SIDE+x]=2000-24*gradient*x;
            var old=AntecedentValleys.evolve(SIDE,bed,0,runoff,()->{});
            var updated=AntecedentValleys.evolveSlopeArea(SIDE,bed,0,runoff,()->{});
            if(old.channelCut()[centre]!=0 || (updated.channelCut()[centre]>0)!=(gradient==.5))
                throw new AssertionError("headwater initiation must depend on slope at the same contributing runoff area");
        }
    }

    private static void verifyCoupledHeadwaters(boolean evolvingCover) {
        int halo = evolvingCover ? HeadwaterExnerHistory.COVER_COUPLED_HALO : HeadwaterExnerHistory.COUPLED_HALO;
        int side = 2 * halo + CORE + 1;
        double[] initial = new double[side * side];
        double[] shifted = new double[initial.length];
        double[] water = new double[initial.length];
        Arrays.fill(water, 1);
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            initial[z * side + x] = 5000 - 12 * x + 12 * Math.abs(z - side / 2);
            shifted[z * side + x] = 5000 - 12 * (x + CORE) + 12 * Math.abs(z - side / 2);
        }
        var left = coupled(side, initial, -10_000, water, evolvingCover);
        var right = coupled(side, shifted, -10_000, water, evolvingCover);
        verifyHeadwaterBudget(initial, left);
        verifyHeadwaterBudget(shifted, right);
        for (int z = halo; z <= halo + CORE; z++) {
            int a = z * side + halo + CORE;
            int b = a - CORE;
            if (left.channelCut()[a] != right.channelCut()[b]
                    || left.depositedSolid()[a] != right.depositedSolid()[b])
                throw new AssertionError("coupled headwater halo mismatch at " + z);
        }
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++)
            initial[z * side + x] = 2000 + 12 * Math.abs(x - side / 2) + 12 * Math.abs(z - side / 2);
        var basin = coupled(side, initial, 0, water, evolvingCover);
        verifyHeadwaterBudget(initial, basin);
        int bottom = (side / 2) * side + side / 2;
        if (basin.channelCut()[bottom] != 0 || basin.depositedSolid()[bottom] <= 0)
            throw new AssertionError("coupled closed basin must retain tributary sediment");
        Arrays.fill(water, 0);
        var dry = coupled(side, initial, 0, water, evolvingCover);
        if (Arrays.stream(dry.channelCut()).anyMatch(v -> v != 0)
                || Arrays.stream(dry.depositedSolid()).anyMatch(v -> v != 0))
            throw new AssertionError("coupled dry headwater changed");
        System.out.printf(java.util.Locale.ROOT,
                "COUPLED_HEADWATERS_OK evolving_cover=%b halo=%d shared_nodes=%d cut_m3=%.3f deposit_m3=%.3f%n",
                evolvingCover, halo, CORE + 1, Arrays.stream(left.channelCut()).sum() * 24 * 24,
                Arrays.stream(left.depositedSolid()).sum() * 24 * 24);
    }

    private static AntecedentValleys.History coupled(int side, double[] bed, double base, double[] water,
                                                       boolean evolvingCover) {
        return evolvingCover ? HeadwaterExnerHistory.evolveCoverCoupled(side, bed, base, water, () -> {})
                : HeadwaterExnerHistory.evolveCoupled(side, bed, base, water, () -> {});
    }

    private static void verifyCoverTransport() {
        for (double stock : new double[]{0, 1e-8, .1, 1, 10, 1000}) {
            for (double capacity : new double[]{0, 1e-8, .1, 1, 10, 1000}) {
                double oneStep = HeadwaterExnerHistory.entrainedCover(stock, capacity);
                double first = HeadwaterExnerHistory.entrainedCover(stock, .5 * capacity);
                double twoSteps = first + HeadwaterExnerHistory.entrainedCover(stock - first, .5 * capacity);
                if (!Double.isFinite(oneStep) || oneStep < 0 || oneStep > Math.min(stock, capacity)
                        || Math.abs(oneStep - twoSteps) > 1e-12 * Math.max(1, oneStep))
                    throw new AssertionError("cover stock/capacity or frozen-flux subdivision at " + stock + "," + capacity);
            }
        }
        System.out.println("INTEGRATED_FLUVIAL_COVER_OK stock_capacity_pairs=36");
    }

    private static void verifyLithologicHeadwaters() {
        int side = 33, n = side * side, centre = (side / 2) * (side + 1);
        double[] bed = new double[n], water = new double[n];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++)
            bed[z*side+x] = 4000 - 24*x + 8*Math.abs(z-side/2);
        water[centre] = 1;
        double contact = bed[centre] - 2;
        var soft = HeadwaterExnerHistory.evolveCoverCoupled(side,bed,0,water,() -> {},(x,z,y) -> 1.4);
        int[] transitioned = {0};
        var layered = HeadwaterExnerHistory.evolveCoverCoupled(side,bed,0,water,() -> {},(x,z,y) -> {
            if (x == side/2 && z == side/2 && y < contact) {
                transitioned[0]++;
                return 0;
            }
            return 1.4;
        });
        verifyHeadwaterBudget(bed,soft);
        verifyHeadwaterBudget(bed,layered);
        if (transitioned[0] == 0 || Math.abs(layered.channelCut()[centre] - (bed[centre] - contact)) > 1e-9
                || layered.channelCut()[centre] >= soft.channelCut()[centre])
            throw new AssertionError("Resistant layer response: samples=" + transitioned[0]
                    + " uniform=" + soft.channelCut()[centre] + " layered=" + layered.channelCut()[centre]);
        System.out.printf("LITHOLOGIC_HEADWATERS_OK contact_m=%.1f uniform_cut_m=%.6f layered_cut_m=%.6f%n",
                contact, soft.channelCut()[centre], layered.channelCut()[centre]);
    }

    private static void verifyHeadwaterBudget(double[] initial, AntecedentValleys.History history) {
        double cut = Arrays.stream(history.channelCut()).sum();
        double deposit = Arrays.stream(history.depositedSolid()).sum();
        if (cut <= 0 || Math.abs(cut - deposit) > 1e-8 * Math.max(1, cut))
            throw new AssertionError("coupled headwater mineral budget");
        double ceiling = Arrays.stream(initial).max().orElseThrow();
        for (int i = 0; i < initial.length; i++) {
            double surface = initial[i] - history.channelCut()[i]
                    + history.depositedSolid()[i] / CirqueWallHistory.SOLID_FRACTION;
            if (history.channelCut()[i] < 0 || history.depositedSolid()[i] < 0
                    || !Double.isFinite(surface) || surface > ceiling + 1e-8)
                throw new AssertionError("coupled shared receiver capacity at " + i);
        }
    }

    private static void verifyConvergentHeadwaters() {
        int side = 33, centre = (side / 2) * (side + 1);
        double[] valley = new double[side * side], plane = new double[valley.length], ridge = new double[valley.length];
        double[] water = new double[valley.length], isolated = new double[valley.length];
        Arrays.fill(water, 1);
        isolated[centre] = 1;
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            plane[i] = 1500 - 24 * x;
            double flank = 8 * Math.abs(z - side / 2);
            valley[i] = plane[i] + flank;
            ridge[i] = plane[i] - flank;
        }
        HeadwaterExnerHistory.Erodibility rock = (x, z, y) -> 1;
        Runnable check = () -> {};
        var control = HeadwaterExnerHistory.evolveCoverCoupled(side, valley, 0, isolated, check, rock);
        if (!(control.channelCut()[centre] > 0))
            throw new AssertionError("legacy control must incise on local runoff alone");
        var wet = HeadwaterExnerHistory.evolveConvergentHeadwaters(side, valley, 0, water, check, rock);
        var local = HeadwaterExnerHistory.evolveConvergentHeadwaters(side, valley, 0, isolated, check, rock);
        var planar = HeadwaterExnerHistory.evolveConvergentHeadwaters(side, plane, 0, water, check, rock);
        var convex = HeadwaterExnerHistory.evolveConvergentHeadwaters(side, ridge, 0, water, check, rock);
        if (!(wet.channelCut()[centre] > 1) || local.channelCut()[centre] != 0
                || planar.channelCut()[centre] != 0 || convex.channelCut()[centre] != 0)
            throw new AssertionError("bed incision must distinguish a supplied hollow from planar and convex slopes");
        verifyHeadwaterBudget(valley, wet);
        System.out.printf(java.util.Locale.ROOT,
                "CONVERGENT_HEADWATERS_OK supplied_hollow_cut_m=%.3f legacy_local_rain_cut_m=%.3f%n",
                wet.channelCut()[centre], control.channelCut()[centre]);
    }

    private static void verifyHeadwaterRefinement() {
        int side = 97;
        double[] initial = new double[side * side];
        double[] water = new double[initial.length];
        Arrays.fill(water, 1);
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++)
            initial[z * side + x] = 4000 - 12 * x + 12 * Math.abs(z - side / 2);
        var reference = HeadwaterExnerHistory.evolve(side, initial, 0, water, () -> {}, 64);
        verifyHeadwaterBudget(initial, reference);
        for (int steps : new int[]{0, 4, 8, 16, 32}) {
            var result = HeadwaterExnerHistory.evolve(side, initial, 0, water, () -> {}, steps);
            verifyHeadwaterBudget(initial, result);
            double error = 0;
            for (int i = 0; i < initial.length; i++)
                error += Math.abs(result.channelCut()[i] - reference.channelCut()[i]);
            System.out.printf(java.util.Locale.ROOT,
                    "HEADWATER_REFINEMENT steps_per_epoch=%d cut_sum_m=%.6f mean_cut_error_m=%.6f%n",
                    steps, Arrays.stream(result.channelCut()).sum(), error / initial.length);
        }
        var coverReference = HeadwaterExnerHistory.evolveCoverCoupled(side, initial, 0, water, () -> {}, 64);
        for (int steps : new int[]{4, 8, 16, 32}) {
            var result = HeadwaterExnerHistory.evolveCoverCoupled(side, initial, 0, water, () -> {}, steps);
            verifyHeadwaterBudget(initial, result);
            double error = 0;
            for (int i = 0; i < initial.length; i++)
                error += Math.abs(result.channelCut()[i] - coverReference.channelCut()[i]);
            System.out.printf(java.util.Locale.ROOT,
                    "HEADWATER_COVER_REFINEMENT steps_per_epoch=%d mean_cut_error_m=%.6f%n", steps, error / initial.length);
        }
    }
}
