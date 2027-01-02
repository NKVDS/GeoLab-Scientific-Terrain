// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.CirqueErosion.Site;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Local, metre-scale water and sediment accounting on the excavated bed. All Y values
 * are top block coordinates. The graph uses faces, so a diagonal corner cannot leak or
 * join separate lakes. A failed search never builds a wall at its cut-off.
 */
public final class AlpineCirqueBasin {
    static final int MAX_SAMPLES = 12_288;
    private static final int MAX_FOOTPRINT = 4096;
    private static final int MAX_OUTLET = 256;
    private static final int MAX_DEPTH = 96;
    private static final int UNSEEN = Integer.MIN_VALUE;
    private static final byte BASIN = -1, BANK = -2, SPILLWAY = -3, STREAM = -4,
            LOWER_OUTLET = -5, WASH = -6, SEEP = -7, EXPOSED_SILT = -8;

    public enum State {
        TARN, INFILLED, OPEN_BED, SMALL_POCKET, UNRESOLVED, ICE_BOUND, PERMEABLE, ARID, WATER_DEFICIT, GLACIER_FILLED
    }

    public record Step(int x, int z, int bedrockY) {}

    /** Fluxes are in m3/year at the bare-rock spill stage. Net is potential overflow,
     * or a deficit. Dry candidates have no simulated standing water or outflow. */
    public record Budget(double precipitation, double bankRunoff, double evaporation, double seepage,
                         int contributingBankM2, double uplandRunoff, int contributingUplandM2) {
        static final Budget EMPTY = new Budget(0, 0, 0, 0, 0, 0, 0);

        public double runoff() {
            return bankRunoff + uplandRunoff;
        }

        public int runoffAreaM2() {
            return contributingBankM2 + contributingUplandM2;
        }

        public double net() {
            return precipitation + runoff() - evaporation - seepage;
        }
    }

    public record Report(Site site, State state, int samples, int spillY, int footprintM2, int capacityM3,
                         int excavatedM3, int fineSupplyM3, int retainedSiltM3, int waterM3, int maxDepthM,
                         double maxPermeabilityLog10, Budget budget, List<Step> outlet, AlpineLakeTree.Stage stage) {
        public Report {
            outlet = List.copyOf(outlet);
        }

        public boolean wet() {
            return state==State.TARN || iceCovered();
        }

        public boolean iceCovered() {
            return state==State.ICE_BOUND && stage!=null && stage.waterVolume()>0;
        }

        public int waterY() { return stage == null ? spillY : stage.waterY(); }
        public int wetAreaM2() { return stage == null ? (wet() ? footprintM2 : 0) : stage.floodedArea(); }
        public boolean belowSill() { return wet() && waterY() < spillY; }

        public double annualOverflowM3() {
            return stage == null ? (wet() ? budget.net() : 0.0) : stage.overflow();
        }
    }

    private final Report report;
    private final int side;
    // Private fresh array transferred from Builder. Positive values encode depth of silt + 1.
    private final byte[] mask;
    private final BitSet runoff;

    private AlpineCirqueBasin(Report report, int side, byte[] mask, BitSet runoff) {
        this.report = report;
        this.side = side;
        this.mask = mask;
        this.runoff = runoff;
    }

    public Report report() {
        return report;
    }

    private byte cell(int x, int z) {
        int i = x - report.site().x() + side / 2;
        int j = z - report.site().z() + side / 2;
        return i >= 0 && i < side && j >= 0 && j < side ? mask[j * side + i] : 0;
    }

    /** True on the conservative rock catchment outside the lake at reference stage. */
    public boolean drainsToBasin(int x, int z) {
        int i = x - report.site().x() + side / 2;
        int j = z - report.site().z() + side / 2;
        return i >= 0 && i < side && j >= 0 && j < side && runoff.get(j * side + i);
    }

    public boolean footprintAt(int x, int z) {
        byte mark = cell(x, z);
        return mark == BASIN || mark > 0 || mark <= EXPOSED_SILT;
    }

    public boolean wetAt(int x, int z) {
        return report.wet() && cell(x, z) > 0;
    }

    public int siltAt(int x, int z) {
        byte m = cell(x,z);
        return m <= EXPOSED_SILT ? EXPOSED_SILT-m : Math.max(0,m-1);
    }

    public boolean shoreAt(int x, int z) {
        if (!report.wet()) return false;
        if (outflowAt(x,z)) return false;
        if (report.belowSill()) {
            if (wetAt(x,z)) return false;
            return wetAt(x+1,z) || wetAt(x-1,z) || wetAt(x,z+1) || wetAt(x,z-1);
        }
        if (cell(x, z) == BANK) return true;
        if (report.outlet().isEmpty()) return false;
        Step sill = report.outlet().getFirst();
        return sill.x() == x && sill.z() == z;
    }

    public boolean outflowAt(int x, int z) {
        byte m=cell(x,z);
        return m==STREAM || m==LOWER_OUTLET;
    }

    public boolean washAt(int x,int z) { return cell(x,z)==WASH; }
    public boolean seepAt(int x,int z) { return cell(x,z)==SEEP; }

    public int outletDrop(int x,int z) { return cell(x,z)==LOWER_OUTLET ? 1 : 0; }

    public boolean surfaceOutlet() {
        if (report.outlet().isEmpty()) return false;
        var first=report.outlet().getFirst();
        return outflowAt(first.x(),first.z());
    }

    public boolean besideOutlet(int x,int z) {
        return outflowAt(x-1,z) || outflowAt(x+1,z) || outflowAt(x,z-1) || outflowAt(x,z+1);
    }

    public boolean spillwayAt(int x, int z) {
        return cell(x, z) == SPILLWAY;
    }

    boolean controlsSurfaceAt(int x, int z) {
        return cell(x, z) != 0;
    }

    /** The production sampler and synthetic topology tests share this exact solver. */
    interface Terrain {
        int bedrockY(int x, int z);
        Forcing at(int x, int z, int bedY);
    }

    record Forcing(int cutM, double strengthMpa, double permeabilityLog10, boolean karst,
                   double precipitationM, double temperatureC, double annualAmplitudeC,
                   double moistureIndex, double elaY) {}

    private static boolean occupied(FoundationFieldBus bus, Site site) {
        int cold = 0;
        // Check the undisturbed shoulder, so cutting the rock does not remove its own ice supply.
        for (int i = 0; i < 9; i++) {
            int x = site.x() + (i % 3 - 1) * 14, z = site.z() + (i / 3 - 1) * 14;
            var p = TectonicSkeletonExtractor.evaluatePoint(bus, x, z, TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
            var s = p.skeleton();
            double h = p.continuousBedrockElevationM() + p.cirqueCutM();
            double relative = h - bus.localElaElevationM(x,z);
            if (s.cirqueBowlAffinity() > 0.38 && relative > -24 && bus.climateAt(x,z).moistureIndexIm() > -18
                    && (s.supraElaIceSupply() > 0.06 || relative > 35)) cold++;
        }
        return cold >= 3;
    }

    public static AlpineCirqueBasin resolve(FoundationFieldBus bus, Site site) {
        if (bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler sampler
                && sampler.identity().usesAlpineSurface() && occupied(bus, site)) {
            return new AlpineCirqueBasin(new Report(site, State.GLACIER_FILLED, 9, UNSEEN, 0, 0, 0, 0, 0,
                    0, 0, Double.NaN, Budget.EMPTY, List.of(), null), 0, new byte[0], new BitSet());
        }
        return new Builder(site, new Terrain() {
            @Override public int bedrockY(int x, int z) {
                double bed = TectonicSkeletonExtractor.evaluateBedrockElevationOnly(
                        bus, x, z, TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
                return V6WorldIdentity.toWorldY(V6DeterministicHash.clamp(bed, -460, 4985));
            }

            @Override public Forcing at(int x, int z, int bedY) {
                var point = TectonicSkeletonExtractor.evaluatePoint(
                        bus, x, z, TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
                double inherited = point.continuousBedrockElevationM() + point.cirqueCutM();
                int originalY = V6WorldIdentity.toWorldY(V6DeterministicHash.clamp(inherited, -460, 4985));
                int h = V6WorldIdentity.toTrueElevationMetres(bedY);
                var rock = bus.lithologyAt(x, h, z);
                var climate = bus.climateAt(x, z);
                return new Forcing(originalY - bedY, rock.ucsMpa(), rock.permeabilityLog10(),
                        rock.rockType() == ScientificRockType.LIMESTONE, climate.annualPrecipMm() / 1000.0,
                        climate.meanSeaLevelTempC() - h * climate.lapseRateCPerM(), climate.seasonalAmpC(),
                        climate.moistureIndexIm(), bus.localElaElevationM(x, z) + V6WorldIdentity.SEA_LEVEL_Y);
            }
        }, com.geolab.worldgen.v6.prebatch.RegionalLandscape.from(bus) != null,
                bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler sampler
                        && sampler.identity().usesAlpineWatersheds(),
                bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler f
                && f.identity().usesHydrography(),
                bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler v
                && v.identity().usesRangeNetwork(),
                bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler r
                && r.identity().usesCatchmentJudgment()).build();
    }

    static AlpineCirqueBasin solve(Site site, Terrain terrain) {
        return solve(site, terrain, false);
    }

    static AlpineCirqueBasin solve(Site site, Terrain terrain, boolean regional) {
        return solve(site, terrain, regional, false);
    }

    static AlpineCirqueBasin solve(Site site, Terrain terrain, boolean regional, boolean staged) {
        return solve(site,terrain,regional,staged,false);
    }

    static AlpineCirqueBasin solve(Site site, Terrain terrain, boolean regional, boolean staged, boolean hydrography) {
        return new Builder(site,terrain,regional,staged,hydrography,false,false).build();
    }

    private static final class Builder {
        private final Site site;
        private final Terrain terrain;
        private final int radius, side, center;
        private final int[] offsets;
        private final int[] bed, queue;
        private final byte[] mask;
        private final BitSet runoff = new BitSet();
        private int samples;
        private int spill = UNSEEN, low, area, capacity, removed, supply, silt;
        private double maxK = Double.NEGATIVE_INFINITY;
        private Budget budget = Budget.EMPTY;
        private List<Step> outlet = List.of();

        private final boolean regional;

        private final boolean staged;
        private final boolean hydrography;
        private final int sampleLimit, areaLimit;
        private AlpineLakeTree.Stage stage;

        private final boolean ordinal;
        private final boolean hypsometry;

        Builder(Site site, Terrain terrain, boolean regional, boolean staged, boolean hydrography,boolean ordinal,
                boolean hypsometry) {
            this.hypsometry=hypsometry;
            this.ordinal=ordinal;
            this.hydrography = hydrography;
            this.staged = staged;
            this.regional = regional;
            this.site = site;
            this.terrain = terrain;
            // Any D4 step crossing the search radius remains inside the erosion site's
            // non-overlap guarantee, including the final downstream receiver.
            radius = (int) Math.floor(site.lengthM()) - 1;
            if (radius < 4 || radius > 81) throw new IllegalArgumentException("Unsupported cirque radius");
            side = 2 * radius + 3;
            offsets = new int[]{-side, -1, 1, side};
            center = side * side / 2;
            sampleLimit = staged ? side * side : MAX_SAMPLES;
            areaLimit = staged ? side * side : MAX_FOOTPRINT;
            bed = new int[side * side];
            Arrays.fill(bed, UNSEEN);
            queue = new int[bed.length];
            mask = new byte[bed.length];
        }

        private int x(int i) { return site.x() + i % side - side / 2; }
        private int z(int i) { return site.z() + i / side - side / 2; }

        private boolean edge(int i) {
            int dx = i % side - side / 2, dz = i / side - side / 2;
            return dx * dx + dz * dz >= radius * radius;
        }

        private int height(int i) {
            if (bed[i] == UNSEEN) {
                if (samples >= sampleLimit) return Integer.MAX_VALUE;
                samples++;
                bed[i] = terrain.bedrockY(x(i), z(i));
            }
            return bed[i];
        }

        private AlpineCirqueBasin build() {
            spill = escapeHeight();
            if (samples >= sampleLimit || spill > 3996) return unresolved();
            if (spill <= bed[center]) return finish(State.OPEN_BED);
            if (!delineate() || samples >= sampleLimit) return unresolved();
            if (area < 8 || spill - low < 2) return finish(State.SMALL_POCKET);
            if (spill - low > MAX_DEPTH) return unresolved();
            outlet = downhillOutlet();
            if ((!staged && outlet.isEmpty()) || samples >= sampleLimit) return unresolved();
            traceRunoff();
            if (samples >= sampleLimit) return unresolved();
            State state = account();
            if (samples >= sampleLimit) return unresolved();
            if (staged && (ordinal || state != State.ICE_BOUND || hydrography && budget.precipitation()>0))
                return selectStage(state);
            if (state == State.TARN) {
                settle();
                if (silt == capacity) state = State.INFILLED;
            }
            return finish(state);
        }

        /** Expand the connected set over the lowest frontier. Its highest crossing by
         * the first exit is the minimum over all paths of their maximum bed elevation. */
        private int escapeHeight() {
            var frontier = new PriorityQueue<Integer>(Comparator.<Integer>comparingInt(i -> bed[i])
                    .thenComparingInt(i -> i));
            int highest = height(center);
            frontier.add(center);
            while (!frontier.isEmpty() && samples < sampleLimit) {
                int i = frontier.remove();
                highest = Math.max(highest, bed[i]);
                if (edge(i)) return highest;
                for (int d : offsets) {
                    int n = i + d;
                    if (bed[n] == UNSEEN && height(n) != Integer.MAX_VALUE) frontier.add(n);
                }
            }
            return Integer.MAX_VALUE;
        }

        /** Mark exactly the centre-connected component strictly below spill. */
        private boolean delineate() {
            queue[area++] = center;
            mask[center] = BASIN;
            low = bed[center];
            for (int cursor = 0; cursor < area; cursor++) {
                int i = queue[cursor];
                low = Math.min(low, bed[i]);
                capacity += spill - bed[i];
                for (int d : offsets) {
                    int n = i + d;
                    if (mask[n] != 0) continue;
                    if (edge(n)) return false;
                    if (height(n) < spill) {
                        if (area == areaLimit) return false;
                        mask[n] = BASIN;
                        queue[area++] = n;
                    } else {
                        mask[n] = BANK;
                    }
                }
            }
            return true;
        }

        private record Trail(int cell, int missedFall, int length) {}

        /** Minimax alone would permit a downstream re-climb. Seek a nonascending
         * D4 spillway with the least cumulative departure from the steepest available
         * face at each step. Distance breaks ties, including on level sills. */
        private List<Step> downhillOutlet() {
            int[] parent = new int[bed.length];
            Trail[] best = new Trail[bed.length];
            var order = Comparator.comparingInt(Trail::missedFall).thenComparingInt(Trail::length)
                    .thenComparingInt(Trail::cell);
            var frontier = new PriorityQueue<>(order);
            for (int i = 0; i < mask.length; i++) {
                if (mask[i] == BANK && bed[i] == spill) {
                    parent[i] = -1;
                    best[i] = new Trail(i, 0, 1);
                    frontier.add(best[i]);
                }
            }
            while (!frontier.isEmpty() && samples < sampleLimit) {
                var current = frontier.remove();
                int i = current.cell();
                if (current != best[i]) continue;
                if (edge(i)) {
                    if (bed[i] > spill - 2) continue;
                    var path = new ArrayList<Step>();
                    for (int k = i; k != -1; k = parent[k]) {
                        path.add(new Step(x(k), z(k), bed[k]));
                        mask[k] = SPILLWAY;
                    }
                    return path.reversed();
                }
                if (current.length() >= MAX_OUTLET) continue;
                int lowest = bed[i];
                for (int d : offsets) {
                    int n = i + d;
                    if (mask[n] != BASIN) lowest = Math.min(lowest, height(n));
                }
                for (int d : offsets) {
                    int n = i + d;
                    if (mask[n] == BASIN || height(n) > bed[i]) continue;
                    var next = new Trail(n, current.missedFall() + bed[n] - lowest, current.length() + 1);
                    if (best[n] == null || order.compare(next, best[n]) < 0) {
                        parent[n] = i;
                        best[n] = next;
                        frontier.add(next);
                    }
                }
            }
            return List.of();
        }

        // For a cold basin only melt that is available during daytime thaws
        // can recharge a liquid reservoir. No water is inferred from ELA alone.
        private Forcing liquid(Forcing f) {
            if (!hydrography || f.temperatureC()+f.annualAmplitudeC()>0) return f;
            double daylight=3+4.5*(1-V6DeterministicHash.smoothRamp(-45,90,f.moistureIndex()));
            double thaw=0;
            for (int month=0;month<12;month++)
                thaw+=Math.max(0,f.temperatureC()+f.annualAmplitudeC()*Math.cos(month*Math.PI/6)+daylight);
            double melt=Math.min(f.precipitationM(),thaw*(365.25/48)*1.55/1000);
            return new Forcing(f.cutM(),f.strengthMpa(),f.permeabilityLog10(),f.karst(),melt,
                    f.temperatureC(),f.annualAmplitudeC(),f.moistureIndex(),f.elaY());
        }

        private State account() {
            double rain = 0, bank = 0, upland = 0, evaporated = 0, seepage = 0, fines = 0;
            int bankArea = 0, uplandArea = 0;
            boolean arid = false, leaky = false, frozen = false;
            for (int i = 0; i < mask.length; i++) {
                if (runoff.get(i)) {
                    if (ordinal) {
                        if (mask[i]==BANK) bankArea++; else uplandArea++;
                        continue;
                    }
                    var f = terrain.at(x(i), z(i), bed[i]);
                    double infiltrating = V6DeterministicHash.smoothRamp(-15.0, -10.5, f.permeabilityLog10());
                    double supply = (!regional && bed[i] >= f.elaY()) || f.temperatureC() + f.annualAmplitudeC() <= 0 ? 0.0
                            : Math.max(0, f.precipitationM() * (1.0 - infiltrating) - evaporation(f.temperatureC()));
                    if (mask[i] == BANK) {
                        bank += supply;
                        bankArea++;
                    } else {
                        upland += supply;
                        uplandArea++;
                    }
                }
                if (mask[i] != BASIN) continue;
                var f = liquid(terrain.at(x(i), z(i), bed[i]));
                if (!ordinal) {
                    rain += f.precipitationM();
                    evaporated += evaporation(f.temperatureC());
                    double head = spill - bed[i];
                    seepage += Math.pow(10.0, f.permeabilityLog10()) * (1000 * 9.81 / 0.0015)
                            * 31_557_600.0 * head / (20.0 + head);
                }
                maxK = Math.max(maxK, f.permeabilityLog10());
                leaky |= f.karst() || f.permeabilityLog10() > -12.0;
                arid |= f.moistureIndex() < -25.0;
                frozen |= (!regional && spill >= f.elaY()) || f.temperatureC() + f.annualAmplitudeC() <= 0;
                removed += f.cutM();
                double weak = 1.0 - V6DeterministicHash.smoothRamp(76.0, 220.0, f.strengthMpa());
                fines += f.cutM() * (0.016 + 0.050 * weak);
            }
            supply = (int) Math.floor(fines);
            budget = new Budget(rain, bank, evaporated, seepage, bankArea, upland, uplandArea);
            if (ordinal) return frozen ? State.ICE_BOUND : leaky ? State.PERMEABLE : arid ? State.ARID : State.TARN;
            if (regional) {
                if (frozen) return State.ICE_BOUND;
                if (budget.net() > 0) return State.TARN;
            }
            if (leaky) return State.PERMEABLE;
            if (arid) return State.ARID;
            if (frozen) return State.ICE_BOUND;
            return budget.net() > 0 ? State.TARN : State.WATER_DEFICIT;
        }

        private static double evaporation(double tempC) {
            return Math.max(0.0, tempC + 5.0) * 0.030;
        }

        /**
         * Reverse the steepest-face network on the pre-cover bed, with lake cells held
         * at the common spill head. A donor joins only once all its steepest neighbours
         * are already proved. Flat and ambiguous divides contribute nothing. A cell
         * rejected on a tie is reconsidered when its other receiver joins the queue.
         * The site boundary truncates inflow and is never used as a retaining wall.
         */
        private void traceRunoff() {
            int count = 0;
            for (int i = 0; i < mask.length; i++) if (mask[i] == BASIN) queue[count++] = i;
            for (int cursor = 0; cursor < count && samples < sampleLimit; cursor++) {
                int receiver = queue[cursor];
                int head = mask[receiver] == BASIN ? spill : bed[receiver];
                for (int d : offsets) {
                    int n = receiver + d;
                    if (mask[n] == BASIN || runoff.get(n) || edge(n) || height(n) <= head) continue;
                    boolean certain = true;
                    for (int step : offsets) {
                        int next = n + step;
                        int level = mask[next] == BASIN ? spill : height(next);
                        if (level < head || (level == head && mask[next] != BASIN && !runoff.get(next))) {
                            certain = false;
                            break;
                        }
                    }
                    if (certain) {
                        runoff.set(n);
                        queue[count++] = n;
                    }
                }
            }
        }

        // A second hollow may sit below the current stage but behind a dry
        // saddle. Record the lowest crossing from the principal depression
        // over the sediment surface, not just its height at full storage.
        private int[] connectedFloor() {
            int[] access=new int[mask.length];
            Arrays.fill(access,Integer.MAX_VALUE);
            int start=center;
            for (int i=0;i<mask.length;i++) {
                if (mask[i]>0 && bed[i]+mask[i]<bed[start]+mask[start]) start=i;
            }
            var frontier=new PriorityQueue<Integer>(Comparator.<Integer>comparingInt(i->access[i])
                    .thenComparingInt(i->i));
            access[start]=bed[start]+mask[start]-1;
            frontier.add(start);
            while (!frontier.isEmpty()) {
                int i=frontier.remove();
                for (int d:offsets) {
                    int n=i+d;
                    if (mask[n]<=0 || access[n]!=Integer.MAX_VALUE) continue;
                    access[n]=Math.max(access[i],bed[n]+mask[n]-1);
                    frontier.add(n);
                }
            }
            return access;
        }

        private AlpineCirqueBasin selectStage(State full) {
            settle();
            if (silt == capacity) return finish(State.INFILLED);
            var patches = new AlpineLakeTree.Patch[area];
            int[] access=hypsometry ? connectedFloor() : null;
            int j = 0, bottom = spill;
            for (int i = 0; i < mask.length; i++) {
                if (mask[i] <= 0) continue;
                int floor = bed[i] + mask[i] - 1;
                bottom = Math.min(bottom, floor);
                var f = liquid(terrain.at(x(i), z(i), bed[i]));
                if (ordinal) {
                    patches[j++]=new AlpineLakeTree.Patch(floor,f,0,0,hypsometry ? access[i] : floor);
                    continue;
                }
                double infiltration = V6DeterministicHash.smoothRamp(-15, -10.5, f.permeabilityLog10());
                double evaporated = evaporation(f.temperatureC());
                patches[j++] = new AlpineLakeTree.Patch(floor, f, evaporated,
                        Math.max(0, f.precipitationM() * (1 - infiltration) - evaporated));
            }
            stage = hypsometry ? AlpineLakeTree.fromShorelines(patches,spill,bottom,budget,full==State.ICE_BOUND)
                    : ordinal ? AlpineLakeTree.byEvidence(patches,spill,bottom,budget,full==State.ICE_BOUND)
                    : AlpineLakeTree.select(patches, spill, bottom, budget);
            if (stage.waterVolume() == 0) {
                // No lacustrine sediment without evidence of deposition in standing water.
                silt = 0;
                for (int i=0; i<mask.length; i++) if (mask[i]>0) mask[i]=BASIN;
                if (hypsometry && full!=State.ICE_BOUND) return finish(switch(stage.control()) {
                    case SEEPAGE -> State.PERMEABLE;
                    case EVAPORATION -> State.ARID;
                    default -> State.WATER_DEFICIT;
                });
                return finish(full == State.TARN ? State.WATER_DEFICIT : full);
            }
            for (int i=0; i<mask.length; i++) {
                if (mask[i]>0 && (hypsometry ? access[i] : bed[i]+mask[i]-1)>=stage.waterY())
                    mask[i] = hydrography ? (byte)(EXPOSED_SILT - (mask[i]-1)) : BASIN;
            }
            if (full==State.ICE_BOUND) return finish(State.ICE_BOUND);
            if (ordinal && stage.control()==AlpineLakeTree.Control.SEEPAGE) fitSeep();
            if (hydrography) fitOverflow();
            else routeOverflow();
            return finish(State.TARN);
        }

        // Render only a connected, bank-supported part of a real surplus. A
        // downhill search trace by itself never strips a layer off the terrain.
        // A lower seep requires a permeable path under the sill and a confining contact.
        private void fitSeep() {
            boolean conduit=false;
            for (var step:outlet) {
                int i=center+step.x()-site.x()+(step.z()-site.z())*side;
                if (edge(i) || bed[i]>stage.waterY()+10) return;
                var f=terrain.at(step.x(),step.z(),Math.min(bed[i],stage.waterY()-1));
                if (f.permeabilityLog10()>-13.0) { conduit=true; continue; }
                if (conduit && bed[i]<stage.waterY() && f.temperatureC()+f.annualAmplitudeC()>0) {
                    for (int d:offsets) if (mask[i+d]<=0 && height(i+d)==bed[i]) mask[i+d]=SEEP;
                    mask[i]=SEEP;
                }
                return;
            }
        }

        private void fitOverflow() {
            if (!stage.spills() || outlet.isEmpty()) return;
            // Faint, intermittent spill at the sill is not a metre of open water.
            int length=0;
            for (Step p:outlet) {
                int col=center+p.x()-site.x()+(p.z()-site.z())*side;
                if (edge(col) || length>=3) break;
                mask[col]=WASH;
                length++;
            }
            if ((!ordinal && stage.overflow()<1200) || outlet.size()<4) return;
            // Choose the longest prefix whose last receiving cell can contain the
            // preceding stage on every side. A search radius is not a dam.
            int size=outlet.size();
            int[] path=new int[size], sides=new int[size], levels=new int[size];
            for (int i=0;i<size;i++) {
                Step p=outlet.get(i);
                path[i]=center+p.x()-site.x()+(p.z()-site.z())*side;
            }
            for (int i=0;i<size-1;i++) {
                int col=path[i];
                sides[i]=Integer.MAX_VALUE;
                for (int d:offsets) {
                    int bank=col+d;
                    if (i>0 && bank==path[i-1] || bank==path[i+1] || mask[bank]>0) continue;
                    sides[i]=Math.min(sides[i],height(bank));
                }
            }
            sides[size-1]=bed[path[size-1]];
            int previous=spill, supported=0;
            for (int i=0;i<size-1;i++) {
                int col=path[i];
                int head=Math.min(Math.min(previous,bed[col]),Math.min(sides[i],sides[i+1]));
                if (head<bed[col]-1 || previous>sides[i] || previous-head>1
                        || head<spill && maskIsBank(col)) break;
                levels[i]=head;
                if (previous<=bed[path[i+1]]) supported=i+1;
                previous=head;
            }
            if (supported<3) return;
            for (int i=0;i<supported;i++) {
                int col=path[i];
                mask[col]=levels[i]==bed[col] ? STREAM : LOWER_OUTLET;
            }
            if (ordinal ? stage.supply()!=AlpineRunoff.Supply.STREAM : stage.overflow()<2100) return;
            for (Step p:outlet) {
                int col=center+p.x()-site.x()+(p.z()-site.z())*side;
                if (mask[col]!=STREAM) continue;
                for (int d:offsets) {
                    int n=col+d;
                    if (edge(n) || mask[n]!=0 || height(n)!=bed[col]) continue;
                    boolean safe=true;
                    for (int other:offsets) if (height(n+other)<bed[col] && mask[n+other]<=0) safe=false;
                    if (safe) mask[n]=STREAM;
                }
            }
        }

        private boolean maskIsBank(int col) {
            for (int d:offsets) if (mask[col+d]>0) return true;
            return false;
        }

        private void routeOverflow() {
            if (stage.overflow()<1200 || outlet.size()<4) return;
            int accepted=0;
            for (Step p:outlet) {
                int col=center+p.x()-site.x()+(p.z()-site.z())*side;
                if (edge(col)) break;
                boolean safe=true;
                for (int d:offsets) {
                    int n=col+d;
                    if (mask[n]>0 || mask[n]==SPILLWAY) continue;
                    if (height(n)<bed[col]) { safe=false; break; }
                }
                if (!safe) break;
                accepted++;
            }
            // End at the last supported lip rather than drawing a blind ditch.
            while (accepted>0 && accepted<outlet.size() && outlet.get(accepted).bedrockY()<outlet.get(accepted-1).bedrockY()) accepted--;
            if (accepted<3) return;
            for (int k=0;k<accepted;k++) {
                Step p=outlet.get(k);
                int col=center+p.x()-site.x()+(p.z()-site.z())*side;
                mask[col]=STREAM;
                if (stage.overflow()<2100) continue;
                for (int d:offsets) {
                    int n=col+d;
                    if (edge(n) || mask[n]!=0 || height(n)!=bed[col]) continue;
                    boolean bank=true;
                    for (int other:offsets) if (height(n+other)<bed[col] && mask[n+other]<=0) bank=false;
                    if (bank) mask[n]=STREAM;
                }
            }
        }

        /** Level only complete fine-grained layers supported by the excavated inventory.
         * Exhausted accommodation leaves a dry sediment flat at spill level. */
        private void settle() {
            int[] histogram = new int[spill - low];
            for (int i = 0; i < mask.length; i++) if (mask[i] == BASIN) histogram[bed[i] - low]++;
            int flooded = 0, horizon = low;
            while (horizon < spill) {
                flooded += histogram[horizon - low];
                if (silt + flooded > supply) break;
                silt += flooded;
                horizon++;
            }
            for (int i = 0; i < mask.length; i++) {
                if (mask[i] == BASIN) mask[i] = (byte) (1 + Math.max(0, horizon - bed[i]));
            }
        }

        private AlpineCirqueBasin unresolved() {
            return new AlpineCirqueBasin(new Report(site, staged ? State.OPEN_BED : State.UNRESOLVED, samples, UNSEEN, 0, 0, 0, 0, 0,
                    0, 0, Double.NaN, Budget.EMPTY, List.of(), null), 0, new byte[0], new BitSet());
        }

        private AlpineCirqueBasin finish(State state) {
            boolean wet = state==State.TARN || state==State.ICE_BOUND && stage!=null && stage.waterVolume()>0;
            int depth = 0;
            for (int i = 0; i < mask.length; i++) {
                if (mask[i] > 0) depth = Math.max(depth, spill - bed[i] - (mask[i] - 1));
                if (!wet && mask[i] < 0 && mask[i] != BASIN) mask[i] = 0;
            }
            return new AlpineCirqueBasin(new Report(site, state, samples, spill, area, capacity, removed, supply,
                    silt, stage != null ? stage.waterVolume() : wet ? capacity - silt : 0,
                    stage != null ? stage.depth() : depth, Double.isFinite(maxK) ? maxK : Double.NaN,
                    budget, outlet, stage), side, mask, runoff);
        }
    }
}
