// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import java.util.concurrent.atomic.AtomicReferenceArray;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;

/** One wind transfer and a bounded descent on equal-area 32 m cells.
 * Only local snowfall can be exported. Received snow terminates at its destination. */
public final class AlpineSlopeTransfers {
    public static final int STEP = 32;
    static final long CACHE_BYTES = 850 * 1024;
    private final AtomicReferenceArray<Height> heights = new AtomicReferenceArray<>(1024);
    private final AtomicReferenceArray<Source> sources = new AtomicReferenceArray<>(1024);
    private final AtomicReferenceArray<Cell> cells = new AtomicReferenceArray<>(1024);
    private final FoundationFieldBus bus;
    private final int windSign;
    private final int steps;
    private final boolean routed;
    private final boolean fans;
    private record End(int i, int j, Source receiver) {}
    private final AtomicReferenceArray<End> ends = new AtomicReferenceArray<>(1024);

    private record Height(int i, int j, double bed) {}
    public record Source(int i, int j, double elevation, double grade, int windI, int windJ,
                         int downI, int downJ, double windSnow, double slideSnow,
                         double rockDepth, ScientificRockType rock, double permeability,
                         double joints, AlpineSurface.Season season) {}
    public record Cell(Source source, double windInput, double slideInput, double rockInput,
                       Source largestSource, AlpineSurface.Water water, AlpineSurface.Soil soil) {}
    public record Cover(double snowM, double scarpM, double debrisM, Source source,
                        double avalancheMm, double persistedMm, double meltMm, double iceDemandMm,
                        double windMm, double sublimatedMm, double rainMm, double heat, double soilIce,
                        double windLossMm, double snowfallMm) {}

    public AlpineSlopeTransfers(FoundationFieldBus bus) { this(bus, 1); }

    // Controlled wind reversal for the identical terrain, precipitation and reference season.
    AlpineSlopeTransfers(FoundationFieldBus bus, int windSign) {
        if (Math.abs(windSign) != 1) throw new IllegalArgumentException("Wind direction must be +1 or -1");
        this.bus = bus;
        this.windSign = windSign;
        routed = bus instanceof V6GeophysicalFieldSampler f && f.identity().usesAlpineTransfers();
        fans = bus instanceof V6GeophysicalFieldSampler f && f.identity().usesHydrography();
        steps = routed ? 4 : 2;
    }

    public int maximumSteps() { return steps; }
    public int snowRadius() { return fans ? steps + 1 : steps; }
    public Cell at(int x, int z) { return cell(Math.floorDiv(x,STEP),Math.floorDiv(z,STEP)); }

    private static int slot(int i, int j) { return (i & 31) + 32 * (j & 31); }
    public static int center(int index) { return index * STEP + STEP / 2; }

    private double bed(int i, int j) {
        int slot = slot(i,j);
        var item = heights.get(slot);
        if (item != null && item.i == i && item.j == j) return item.bed;
        double h = TectonicSkeletonExtractor.evaluateBedrockElevationOnly(bus,center(i),center(j),
                TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
        heights.set(slot, new Height(i,j,h));
        return h;
    }

    public Source source(int i, int j) {
        int slot = slot(i,j);
        var cached = sources.get(slot);
        if (cached != null && cached.i == i && cached.j == j) return cached;
        int x = center(i), z = center(j);
        var climate = bus.climateAt(x,z);
        double h = bed(i,j);
        var rock = bus.lithologyAt(x, (int) Math.round(h),z);
        double east = (bed(i+1,j) - bed(i-1,j)) / (2 * STEP);
        double south = (bed(i,j+1) - bed(i,j-1)) / (2 * STEP);
        double northRim = Math.max(0, Math.max((bed(i,j-1)-h)/STEP,(bed(i,j-3)-h)/(3*STEP)));
        double southRim = Math.max(0, Math.max((bed(i,j+1)-h)/STEP,(bed(i,j+3)-h)/(3*STEP)));
        var season = AlpineSurface.season(climate,h,east,south,northRim,southRim);
        int di = i, dj = j;
        double grade = 0;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            double slope = (h - bed(i+dx,j+dz)) / (STEP * Math.hypot(dx,dz));
            if (slope > grade) { grade = slope; di = i + dx; dj = j + dz; }
        }
        double speed = Math.hypot(climate.windU(),climate.windV());
        int wx = windSign * (int) Math.round(climate.windU() / Math.max(speed, 1e-6));
        int wz = windSign * (int) Math.round(climate.windV() / Math.max(speed, 1e-6));
        double windward = (h - bed(i-wx,j-wz)) / STEP;
        double lee = (h - bed(i+wx,j+wz)) / STEP;
        double blow = season.snow() * 0.48 * smoothRamp(0,0.65,speed)
                * smoothRamp(-0.12,0.58,windward) * smoothRamp(-0.1,0.55,lee);
        double slide = (season.snow() - blow) * 0.82 * smoothRamp(0.52,0.95,grade);
        double joints = bus.stressAt(x,z).shearProximity();
        var soil = AlpineSurface.soil(season, 0, rock.permeabilityLog10(),joints);
        double weak = 1 - smoothRamp(70,240,rock.ucsMpa());
        double release = smoothRamp(0.78,1.8,grade) * (0.35 + 1.8 * weak + 3.0 * soil.cracking() + 0.75 * joints);
        var result = new Source(i,j,h,grade,i+wx,j+wz,di,dj,blow,slide,release,rock.rockType(),
                rock.permeabilityLog10(),joints,season);
        sources.set(slot,result);
        return result;
    }

    public Source receiver(Source s) {
        if (!routed) {
            var first = source(s.downI,s.downJ);
            return first.grade > 0.44 ? source(first.downI,first.downJ) : first;
        }
        int slot = slot(s.i, s.j);
        var cached = ends.get(slot);
        if (cached != null && cached.i == s.i && cached.j == s.j) return cached.receiver;
        var end = s;
        for (int step = 0; step < steps; step++) {
            if (end.grade <= 0.44) break;
            end = source(end.downI,end.downJ);
        }
        ends.set(slot, new End(s.i,s.j,end));
        return end;
    }

    public java.util.List<Source> route(Source start) {
        var end = receiver(start);
        var path = new java.util.ArrayList<Source>();
        var at = start;
        path.add(at);
        for (int i = 0; i < steps && (at.i != end.i || at.j != end.j); i++) {
            at = source(at.downI,at.downJ);
            path.add(at);
        }
        return java.util.List.copyOf(path);
    }

    // Reserve up to 12% for each neighbouring part of a low-gradient runout.
    // Weights are computed at the donor, so neighbouring tiles cannot duplicate a slide.
    private double flank(Source end, int i, int j) {
        var receiver = source(i,j);
        double drop = end.elevation - receiver.elevation;
        return drop >= -1 && drop <= 12 && receiver.grade < 0.52
                ? 0.12 * (1 - smoothRamp(0.18, 0.52, receiver.grade)) : 0;
    }

    double fanShare(Source end, int i, int j) {
        int distance = Math.abs(i - end.i) + Math.abs(j - end.j);
        if (!fans || end.grade > 0.44) return distance == 0 ? 1 : 0;
        if (distance == 1) return flank(end,i,j);
        if (distance != 0) return 0;
        return 1 - flank(end,i-1,j) - flank(end,i+1,j) - flank(end,i,j-1) - flank(end,i,j+1);
    }

    public Cell cell(int i, int j) {
        int slot = slot(i,j);
        var cached = cells.get(slot);
        if (cached != null && cached.source.i == i && cached.source.j == j) return cached;
        var here = source(i,j);
        double wind = 0, avalanche = 0, debris = 0;
        Source largest = null;
        int radius = snowRadius();
        for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
            if (dx == 0 && dz == 0) continue;
            var donor = source(i+dx, j+dz);
            if (donor.windI == i && donor.windJ == j) wind += donor.windSnow;
            if (donor.slideSnow == 0 && donor.rockDepth == 0) continue;
            var end = receiver(donor);
            if (donor.slideSnow > 0) avalanche += donor.slideSnow * fanShare(end,i,j);
            if (end.i != i || end.j != j) continue;
            debris += donor.rockDepth;
            if (donor.rockDepth > 0 && (largest == null || donor.rockDepth > largest.rockDepth)) largest = donor;
        }
        var climate = bus.climateAt(center(i),center(j));
        double aridity = 1 - smoothRamp(-45, 80, climate.moistureIndexIm());
        double ventilation = smoothRamp(0, 1, Math.hypot(climate.windU(),climate.windV()));
        // Exposure is an annual scenario fraction, not a measured turbulent flux.
        double loss = routed ? 0.015 + 0.13 * aridity * ventilation + 0.035 * here.season.radiation() : 0;
        var water = AlpineSurface.balance(here.season,here.windSnow,wind,here.slideSnow,avalanche,loss);
        var soil = AlpineSurface.soil(here.season,water.residual(),here.permeability,here.joints);
        var result = new Cell(here,wind,avalanche,debris,largest,water,soil);
        cells.set(slot,result);
        return result;
    }

    // A compact radial footprint avoids square melt edges around a lone snowy station.
    // Normalizing the four translates preserves both a uniform field and the
    // integrated area of each source over the metre lattice.
    private static double kernel(double u, double v) {
        double t=Math.max(0,1-u*u-v*v);
        return t*t;
    }

    static double weight(int a, int b, double u, double v) {
        double sum=kernel(u,v)+kernel(1-u,v)+kernel(u,1-v)+kernel(1-u,1-v);
        return kernel(u-a,v-b)/sum;
    }

    public Cover cover(int x, int z) {
        int i = Math.floorDiv(x - STEP/2, STEP), j = Math.floorDiv(z - STEP/2, STEP);
        double u = (x - center(i)) / (double) STEP, v = (z - center(j)) / (double) STEP;
        double residual = 0, scar = 0, sediment = 0, biggest = 0, slides = 0;
        double heat=0, soilIce=0, windLoss=0, snowfall=0;
        double melt = 0, demand = 0, wind = 0, sublimation = 0, rain = 0;
        Source donor = null;
        for (int b = 0; b < 2; b++) for (int a = 0; a < 2; a++) {
            double w = fans ? weight(a,b,u,v) : (a == 0 ? 1-u : u) * (b == 0 ? 1-v : v);
            if (w == 0) continue;
            var c = cell(i+a,j+b);
            residual += w * c.water.residual();
            scar += w * c.source.rockDepth;
            sediment += w * c.rockInput;
            slides += w * c.slideInput;
            melt += w * c.water.melt();
            demand += w * c.water.iceDemand();
            wind += w * c.windInput;
            sublimation += w * c.water.sublimation();
            rain += w * c.source.season.rain();
            if (fans) {
                heat+=w*c.source.season.thawIndex();
                soilIce+=w*c.soil.iceFraction();
                windLoss+=w*c.source.windSnow;
                snowfall+=w*c.source.season.snow();
            }
            if (c.largestSource != null && w * c.largestSource.rockDepth > biggest) {
                donor = c.largestSource;
                biggest = w * donor.rockDepth;
            }
        }
        if (!fans) {
            var patch=at(x,z);
            heat=patch.source.season.thawIndex();
            soilIce=patch.soil.iceFraction();
            windLoss=patch.source.windSnow;
            snowfall=patch.source.season.snow();
        }
        return new Cover(residual / 450.0,scar,sediment,donor,slides,residual,melt,demand,wind,sublimation,rain,
                heat,soilIce,windLoss,snowfall);
    }
}
