package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Objects;

/** Final-state observation, not a recipe that raises a dam to obtain a label.
 * Overdeepening is tested against an inherited downstream fluvial reference,
 * not current water depth. It may survive later sediment filling.
 * All size, exposure and tolerance thresholds are uncalibrated block-scale
 * teaching criteria, not field classification thresholds.
 */
public final class BasinMorphologyObservation {
    public record History(String erosionEvent, String drainageParent, double ancientIce,
                          double referenceX, double referenceZ, double fluvialBase) {
        public History {
            if (erosionEvent == null || erosionEvent.isBlank() || drainageParent == null || drainageParent.isBlank()
                    || !Double.isFinite(ancientIce) || ancientIce < 0 || ancientIce > 1
                    || !Double.isFinite(referenceX) || !Double.isFinite(referenceZ) || !Double.isFinite(fluvialBase))
                throw new IllegalArgumentException("Invalid inherited basin history");
        }
    }
    public record Observation(boolean bedrockTarn, boolean overdeepened, int wetColumns,
                              int exposedRockColumns, double bedrockSpill, double surfaceSpill,
                              int coherentExcavatedColumns, int broadCoreColumns, History history) {}

    private BasinMorphologyObservation() {}

    /** erodedBelowReference must identify actual inherited ice excavation, not
     * generic low bedrock or a subsequent joint slot. Both surfaces are complete
     * one-block grids; rock includes later source removal but no deposits.
     * Missing history is a valid unclassified branch, never invented climate.
     */
    public static Observation observe(StaticBasinSolver.Grid surface, StaticBasinSolver.Grid rock,
                                      int seed, BitSet approvedOutlets, StaticBasinSolver.Result solved,
                                      History history, BitSet erodedBelowReference) {
        Objects.requireNonNull(erodedBelowReference);
        if (surface.step() != 1 || rock.step() != 1 || surface.width() != rock.width()
                || surface.height() != rock.height() || !surface.position(0).equals(rock.position(0))
                || erodedBelowReference.length() > surface.size())
            throw new IllegalArgumentException("Mismatched basin observations");
        for (int i = 0; i < surface.size(); i++) {
            if (rock.bed(i) > surface.bed(i) + 1e-8)
                throw new IllegalArgumentException("Deposited surface below its rock substrate");
        }
        // A counterfactual removal of loose material tests whether the effective
        // spill is supported by rock. It never changes the production terrain.
        var rockResult = StaticBasinSolver.solve(rock, seed, approvedOutlets,
                new StaticBasinSolver.WaterBudget(1, 0, rock.bed(seed)));
        var water = StaticBasinSolver.realizeBlocks(surface, solved);
        int exposed = 0;
        var wet = water.columns();
        for (int i = wet.nextSetBit(0); i >= 0; i = wet.nextSetBit(i + 1))
            if (Math.floor(surface.bed(i)) == Math.floor(rock.bed(i))) exposed++;
        boolean bounded = solved.state() != StaticBasinSolver.State.UNRESOLVED_BOUNDARY
                && rockResult.state() != StaticBasinSolver.State.UNRESOLVED_BOUNDARY;
        boolean glacial = history != null && history.ancientIce >= .35;
        boolean rockControl = bounded && rockResult.hasLake()
                && Math.abs(solved.spillLevel() - rockResult.spillLevel()) <= .5;
        boolean tarn = glacial && water.hasWater() && wet.cardinality() >= 16
                && exposed >= .75 * wet.cardinality() && rockControl;

        BitSet eligible = new BitSet(surface.size());
        if (glacial && bounded) {
            for (int i = erodedBelowReference.nextSetBit(0); i >= 0; i = erodedBelowReference.nextSetBit(i + 1))
                if (!rock.boundary(i) && rock.bed(i) <= history.fluvialBase - 2
                        && rockResult.wet(i)) eligible.set(i);
        }
        // Reject an isolated deep pixel or a one/two-block fracture slot. Keep
        // the connected component with the strongest genuinely broad interior.
        int bestArea = 0, bestCore = 0;
        BitSet unseen = (BitSet) eligible.clone();
        while (!unseen.isEmpty()) {
            int first = unseen.nextSetBit(0), area = 0, core = 0;
            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(first); unseen.clear(first);
            while (!queue.isEmpty()) {
                int i = queue.removeFirst(); area++;
                int x = i % rock.width(), z = i / rock.width();
                boolean broad = true;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++)
                    if (!eligible.get(rock.index(x + dx, z + dz))) broad = false;
                if (broad) core++;
                for (int n : new int[]{i - 1, i + 1, i - rock.width(), i + rock.width()})
                    if (unseen.get(n)) { unseen.clear(n); queue.add(n); }
            }
            if (core > bestCore || (core == bestCore && area > bestArea)) { bestArea = area; bestCore = core; }
        }
        boolean overdeepened = glacial && bounded && bestArea >= 16 && bestCore >= 4;
        return new Observation(tarn, overdeepened, wet.cardinality(), exposed,
                rockResult.spillLevel(), solved.spillLevel(), bestArea, bestCore, history);
    }
}
