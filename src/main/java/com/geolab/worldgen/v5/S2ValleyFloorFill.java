package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** S17 thin fill witness on an interior, transversely confined reach that actually passed sediment. */
public record S2ValleyFloorFill(int gridX, int gridZ, int downstreamGridX, int downstreamGridZ,
                                double incomingSolidM3, double outgoingSolidM3, double retainedGainM3) {
    private static final class Reach {
        double incoming, outgoing;
        int downstream = -1;
        boolean changedRoute;
    }

    static List<S2ValleyFloorFill> observe(S2InheritedGlacierEvolution.Domain domain, SparseLandscapeEvolution.Result pulse) {
        int width = domain.width(), count = width * domain.depth();
        var indices = new HashMap<String, Integer>();
        var reaches = new Reach[count];
        var initial = new double[count];
        var end = new double[count];
        var gain = new double[count];
        for (var node : pulse.initialNodes()) {
            int x = (int) Math.floor(node.xMetres() / domain.cellSizeMetres()) - domain.minGridX();
            int z = (int) Math.floor(node.zMetres() / domain.cellSizeMetres()) - domain.minGridZ();
            int i = z * width + x;
            indices.put(node.id(), i);
            reaches[i] = new Reach();
            initial[i] = node.surfaceYMetres();
            end[i] = pulse.node(node.id()).surfaceYMetres();
            gain[i] = pulse.sedimentSolidCubicMetres(node.id()) - node.sedimentSolidCubicMetres();
        }
        for (var transfer : pulse.transfers()) {
            PlanningCancellation.checkpoint();
            if (transfer.kind() != SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT) continue;
            int from = indices.get(transfer.fromId()), to = indices.get(transfer.toId());
            var donor = reaches[from];
            donor.changedRoute |= donor.downstream >= 0 && donor.downstream != to;
            donor.downstream = to;
            donor.outgoing += transfer.solidCubicMetres();
            reaches[to].incoming += transfer.solidCubicMetres();
        }

        var fills = new ArrayList<S2ValleyFloorFill>();
        for (int z = 1; z + 1 < domain.depth(); z++) {
            PlanningCancellation.checkpoint();
            for (int x = 1; x + 1 < width; x++) {
                int i = z * width + x;
                var reach = reaches[i];
                if (reach.downstream < 0 || reach.changedRoute || gain[i] <= 0 || reach.incoming <= reach.outgoing) continue;
                int step = reach.downstream - i;
                int flank = Math.abs(step) == 1 ? width : 1;
                var upstream = reaches[i - step];
                if (upstream.changedRoute || upstream.downstream != i) continue;
                if (!confinedDescending(initial, i, step, flank) || !confinedDescending(end, i, step, flank)) continue;
                double net = reach.incoming - reach.outgoing;
                double tolerance = 1e-10 * Math.max(reach.incoming, reach.outgoing) + 1e-10;
                if (net <= tolerance || Math.abs(gain[i] - net) > tolerance) continue;
                fills.add(new S2ValleyFloorFill(domain.minGridX() + x, domain.minGridZ() + z,
                        domain.minGridX() + reach.downstream % width, domain.minGridZ() + reach.downstream / width,
                        reach.incoming, reach.outgoing, gain[i]));
            }
        }
        return List.copyOf(fills);
    }

    private static boolean confinedDescending(double[] surface, int i, int step, int flank) {
        return surface[i - step] > surface[i] && surface[i] > surface[i + step]
                && surface[i - flank] > surface[i] && surface[i + flank] > surface[i];
    }
}
