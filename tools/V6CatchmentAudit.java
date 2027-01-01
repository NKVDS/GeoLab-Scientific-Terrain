// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork.Node;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** Independently enumerate entire small drainage trees. Reject any seventh upstream edge. */
public final class V6CatchmentAudit {
    private record Cell(Node node, int steps) {}

    private static List<Cell> catchment(ValleyNetwork net, Node sink) {
        var queue = new ArrayList<Cell>();
        var seen = new HashSet<Long>();
        queue.add(new Cell(sink, 0));
        for (int k = 0; k < queue.size(); k++) {
            var cell = queue.get(k);
            var r = cell.node();
            if (!seen.add(r.id())) throw new AssertionError("duplicate source");
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                if (i == 0 && j == 0) continue;
                var donor = net.node(r.x() + i, r.z() + j);
                if (donor.nextX() != r.x() || donor.nextZ() != r.z()) continue;
                if (cell.steps() == 6) return List.of();
                if (donor.elevationM() <= r.elevationM()) throw new AssertionError("non-descending edge");
                queue.add(new Cell(donor, cell.steps() + 1));
            }
        }
        return queue;
    }

    public static void main(String[] args) throws Exception {
        var out = Files.createDirectory(Path.of(args[0]));
        var modules = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var spec = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,
                "Do", 45, "Im-A", "f", "DEEPLY_INCISED_RANGE");
        int format = args.length>1 ? Integer.parseInt(args[1]) : 16;
        if (format!=15 && format!=16) throw new IllegalArgumentException("Expected format 15 or 16");
        var engine = new V6PipelineEngine(spec.resolveIdentity(-3788939384591287680L, modules, format), modules);
        var net = RegionalLandscape.from(engine.fieldBusForBlock(0, 0)).network();
        int audited = 0, crossing = 0, truncated = 0;
        try (var writer = Files.newBufferedWriter(out.resolve("catchments.csv"))) {
            writer.write("sink_x,sink_z,steps,x,z,to_x,to_z,regional_m,top_y,cover,rain,melt,ice_loss,lake_overflow,evaporation,recharge,surface_in,surface_out,ground_in,ground_out,spring,retained,mobile,sediment_in,through,deposited,lake_recharge,diffuse_overflow,channel_loss,aquifer_storage,cutoffs\n");
            for (int i = -8; i <= 8; i++) for (int j = -8; j <= 8; j++) {
                var sink = net.node(i, j);
                if (!sink.sink()) continue;
                var cells = catchment(net, sink);
                if (cells.isEmpty()) { truncated++; continue; }
                double supply = 0, stored = 0, mobile = 0, deposited = 0, ice = 0;
                int borders = 0;
                for (var cell : cells) {
                    var n = cell.node();
                    var to = net.node(n.nextX(), n.nextZ());
                    int x = n.worldX(), z = n.worldZ();
                    if (Math.floorDiv(x, 512) != Math.floorDiv(to.worldX(), 512)
                            || Math.floorDiv(z, 512) != Math.floorDiv(to.worldZ(), 512)) borders++;
                    var r = GlaciatedAlpineModule.runoffAt(engine.situationDomainForBlock(x, z), x, z);
                    var b = r.local();
                    if (!b.node().equals(n) || n.sink() && r.sources() != cells.size())
                        throw new AssertionError("different contributing area");
                    if (r.upstreamCutoffs()!=0 || !(Math.abs(r.groundwaterError())<1e-6))
                        throw new AssertionError("not a closed water budget");
                    supply += b.rain() + b.melt() + b.iceLoss() + b.lakeOverflow() + b.lakeRecharge() - b.evaporation();
                    ice += b.iceLoss();
                    mobile += b.mobileDebris();
                    stored += r.retained();
                    deposited += r.deposited();
                    var c = engine.projectColumn(x, z);
                    writer.write(sink.worldX()+","+sink.worldZ()+","+cell.steps()+","+x+","+z+","
                            +to.worldX()+","+to.worldZ()+","+n.elevationM()+","+c.topY()+","+c.groundCover()+","
                            +b.rain()+","+b.melt()+","+b.iceLoss()+","+b.lakeOverflow()+","+b.evaporation()+","
                            +b.recharge()+","+r.incoming()+","+r.outgoing()+","+r.groundwaterIn()+","+r.groundwaterOut()+","
                            +r.spring()+","+r.retained()+","+b.mobileDebris()+","+r.sedimentIn()+","+r.throughSediment()+","
                            +r.deposited()+","+b.lakeRecharge()+","+b.diffuseOverflow()+","+r.channelLoss()+","
                            +r.aquiferStorage()+","+r.upstreamCutoffs()+"\n");
                }
                if (!(Math.abs(supply - stored) < 1e-6 && Math.abs(mobile - deposited) < 1e-6))
                    throw new AssertionError("basin imbalance at " + sink);
                audited++;
                if (borders > 0) crossing++;
                System.out.printf(Locale.ROOT, "SINK %d,%d cells=%d longest=%d crossings=%d net_m3=%.3f ice_m3=%.3f solid_m3=%.3f%n",
                        sink.worldX(), sink.worldZ(), cells.size(), cells.getLast().steps(), borders, supply, ice, mobile);
            }
        }
        if (crossing == 0) throw new AssertionError("no complete cross-domain case");
        System.out.println("CATCHMENTS_OK complete=" + audited + " cross_domain=" + crossing + " excluded=" + truncated);
    }
}
