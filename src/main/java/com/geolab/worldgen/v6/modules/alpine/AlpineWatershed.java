// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.concurrent.atomic.AtomicReferenceArray;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;
import static com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.CELL_STEP_M;

/** One climate-normal year, m3 water equivalent. Sediment is a separate single-event
 * solid volume. Routes use the frozen regional receivers, including across tile edges. */
public final class AlpineWatershed {
    private static final int HOPS = 6;
    private static final int N = CELL_STEP_M / AlpineSlopeTransfers.STEP;
    private static final double MM_TO_M3 = AlpineSlopeTransfers.STEP * AlpineSlopeTransfers.STEP / 1000.0;
    private final ValleyNetwork network;
    private final AlpineSlopeTransfers slope;
    private final Surface surface;
    private final FoundationFieldBus bus;
    private final boolean hydrography;
    private final java.util.function.Function<com.geolab.worldgen.v6.mainbatch.CirqueErosion.Site, AlpineCirqueBasin> basins;
    private final AtomicReferenceArray<Budget> budgets = new AtomicReferenceArray<>(1024);
    private final AtomicReferenceArray<Reach> reaches = new AtomicReferenceArray<>(256);

    @FunctionalInterface
    interface Surface { V6ColumnProfile at(int x, int z); }

    AlpineWatershed(FoundationFieldBus bus, AlpineSlopeTransfers slope, Surface surface,
            java.util.function.Function<com.geolab.worldgen.v6.mainbatch.CirqueErosion.Site, AlpineCirqueBasin> basins) {
        this.bus = bus;
        hydrography = bus instanceof com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler sampler
                && sampler.identity().usesHydrography();
        this.basins = basins;
        network = RegionalLandscape.from(bus).network();
        this.slope = slope;
        this.surface = surface;
    }

    public record Budget(ValleyNetwork.Node node, double rain, double melt, double iceLoss, double lakeOverflow,
                         double evaporation, double quickFlow, double recharge, double mobileDebris,
                         double lakeRecharge, double diffuseOverflow) {
        public double error() {
            return rain + melt + iceLoss + lakeOverflow + lakeRecharge - evaporation - quickFlow - recharge;
        }
    }

    public record Reach(Budget local, int sources, double incoming, double groundwaterIn, double spring,
                        double outgoing, double groundwaterOut, double retained, double throughSediment,
                        double deposited, double sedimentIn, double channelLoss, double aquiferStorage,
                        int upstreamCutoffs) {
        public double surfaceSupply() { return incoming - channelLoss + local.quickFlow + spring; }
        public double groundwaterError() {
            return groundwaterIn + local.recharge + channelLoss - spring - groundwaterOut - aquiferStorage;
        }
        public double error() {
            return incoming + groundwaterIn + local.quickFlow + local.recharge - outgoing - groundwaterOut - retained;
        }
        public double sedimentError() { return local.mobileDebris + sedimentIn - throughSediment - deposited; }
    }

    AlpineRunoff.Route route(ValleyNetwork.Node node) {
        return AlpineRunoff.local(bus,node,slope.at(node.worldX(),node.worldZ()));
    }

    public Reach at(int x, int z) {
        return receive(network.node(Math.floorDiv(x,CELL_STEP_M),Math.floorDiv(z,CELL_STEP_M)),HOPS);
    }

    // Each donor has exactly one lower receiver. Truncate by distance in edges, never by cache window.
    private Reach receive(ValleyNetwork.Node node, int remaining) {
        int slot = (node.x() & 15) + (node.z() & 15) * 16;
        var prior = reaches.get(slot);
        if (remaining == HOPS && prior != null && prior.local.node.equals(node)) return prior;
        var local = local(node);
        int sources = 1, cutoffs = 0;
        double incoming = 0, buried = 0, cargo = 0;
        for (int j=-1; j<=1; j++) for (int i=-1; i<=1; i++) {
            if (i==0 && j==0) continue;
            var donor = network.node(node.x()+i,node.z()+j);
            if (donor.nextX()!=node.x() || donor.nextZ()!=node.z()) continue;
            if (remaining == 0) {
                cutoffs++;
                continue;
            }
            var upstream = receive(donor,remaining-1);
            cutoffs += upstream.upstreamCutoffs;
            incoming += upstream.outgoing;
            buried += upstream.groundwaterOut;
            cargo += upstream.throughSediment;
            sources += upstream.sources;
        }
        var patch = slope.at(node.worldX(),node.worldZ());
        double transfer = smoothRamp(-15,-11.5,patch.source().permeability());
        double thaw = 1 - Math.min(0.94,patch.soil().iceFraction()*2);
        double loss = incoming * transfer * thaw * 0.55;
        double aquifer = buried + local.recharge + loss;
        double spring = aquifer * (1-transfer) * (1-smoothRamp(0.06,0.46,node.grade())) * 0.74;
        double runoff = incoming - loss + local.quickFlow + spring;
        double store = (aquifer - spring) * 0.12;
        double solid = cargo + local.mobileDebris;
        double carried = Math.min(solid,runoff * Math.min(0.05,node.grade()) * 0.035);
        var reach = new Reach(local,sources,incoming,buried,spring,node.sink()?0:runoff,
                node.sink()?0:aquifer-spring-store,node.sink()?aquifer-spring+runoff:store,
                node.sink()?0:carried,node.sink()?solid:solid-carried,cargo,loss,
                node.sink()?aquifer-spring:store,cutoffs);
        if (remaining==HOPS) reaches.set(slot,reach);
        return reach;
    }

    private Budget local(ValleyNetwork.Node node) {
        int slot = (node.x() & 31) + (node.z() & 31)*32;
        var previous = budgets.get(slot);
        if (previous!=null && previous.node.equals(node)) return previous;
        // The outlet cell owns the basin export. Exclude the lake and its local
        // runoff donors from the grid quadrature to avoid reusing their supply.
        var lakes = lakesNear(node);
        double rain=0, melt=0, ice=0, evaporation=0, recharge=0, debris=0, overflow=0;
        double lakeRecharge=0, diffuse=0;
        for (var lake : lakes) {
            var r = lake.report();
            int x = r.outlet().isEmpty() ? r.site().x() : r.outlet().getFirst().x();
            int z = r.outlet().isEmpty() ? r.site().z() : r.outlet().getFirst().z();
            if (Math.floorDiv(x,CELL_STEP_M)==node.x() && Math.floorDiv(z,CELL_STEP_M)==node.z()) {
                overflow += r.annualOverflowM3();
                if (hydrography && !lake.surfaceOutlet()) diffuse+=r.annualOverflowM3();
            }
            // The lake floor recharges its own rock unit. Never also credit it
            // to the sill, which may be across a catchment boundary.
            if (hydrography && r.stage()!=null && Math.floorDiv(r.site().x(),CELL_STEP_M)==node.x()
                    && Math.floorDiv(r.site().z(),CELL_STEP_M)==node.z()) {
                lakeRecharge+=r.stage().flux().seepage();
            }
        }
        for (int j=0;j<N;j++) for (int i=0;i<N;i++) {
            var cell = slope.cell(node.x()*N+i,node.z()*N+j);
            var src = cell.source();
            var season = src.season();
            double liquid = season.rain() * MM_TO_M3;
            double snow = cell.water().melt() * MM_TO_M3;
            double evap = Math.min(liquid+snow, (0.04+0.23*season.radiation())*season.thawIndex()*MM_TO_M3);
            double porosity = smoothRamp(-15.0,-11.0,src.permeability());
            double fissures = 0.12 + 0.42*porosity + 0.21*src.joints();
            double loss = 0;
            int x = AlpineSlopeTransfers.center(src.i()), z = AlpineSlopeTransfers.center(src.j());
            boolean allocated = false;
            for (var lake : lakes) {
                if (lake.footprintAt(x,z) || lake.drainsToBasin(x,z)) { allocated=true; break; }
            }
            if (allocated) continue;
            var col = surface.at(x,z);
            if (col.hasStandingWater()) continue;
            if (AlpineIceLedger.glacier(col)) {
                double depth = col.icePhase()==V6ColumnProfile.IcePhase.DEBRIS_MANTLED_ICE_CORE
                        ? col.depositThicknessBlocks() : 0;
                loss = MM_TO_M3 * Math.min((col.iceThicknessBlocks()-col.subglacialCavityBlocks())*910.0,
                        cell.water().iceDemand()*AlpineSurface.debrisMeltFactor(depth));
                fissures *= 0.15;
            } else if (col.depositThicknessBlocks()>0) {
                fissures += switch (col.depositType()) {
                    case ALLUVIAL_GRAVEL,TALUS_BRECCIA -> 0.18;
                    case GLACIAL_TILL,ALLUVIAL_SILT -> -0.09;
                    default -> 0.0;
                };
            }
            double available = liquid+snow+loss-evap;
            double infiltrated = available * Math.clamp(fissures,0,0.95) * (1-Math.min(0.94,cell.soil().iceFraction()*2));
            recharge += infiltrated;
            rain += liquid;
            melt += snow;
            evaporation += evap;
            ice += loss;
            // Only a thin mobile skin of an exposed deposit is available, not the entire slope inventory.
            if (col.depositThicknessBlocks()>0 && col.iceThicknessBlocks()==0)
                debris += Math.min(0.04 * col.depositThicknessBlocks()*1024, (available-infiltrated)*0.015*src.grade());
        }
        double quick=rain+melt+ice+overflow-evaporation-recharge;
        var b = new Budget(node,rain,melt,ice,overflow,evaporation,quick,
                recharge+lakeRecharge,debris,lakeRecharge,diffuse);
        budgets.set(slot,b);
        return b;
    }

    private java.util.List<AlpineCirqueBasin> lakesNear(ValleyNetwork.Node node) {
        var list = new java.util.ArrayList<AlpineCirqueBasin>();
        int step = com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.NUCLEUS_GRID_M;
        int i = Math.floorDiv(node.worldX(),step), j = Math.floorDiv(node.worldZ(),step);
        for (int dz=-1; dz<=1; dz++) for (int dx=-1; dx<=1; dx++) {
            for (var site : com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.cirquesInCell(bus,i+dx,j+dz)) {
                if (Math.abs(site.x()-node.worldX()) > CELL_STEP_M/2+site.lengthM()
                        || Math.abs(site.z()-node.worldZ()) > CELL_STEP_M/2+site.lengthM()) continue;
                var basin = basins.apply(site);
                if (basin.report().wet()) list.add(basin);
            }
        }
        return list;
    }
}
