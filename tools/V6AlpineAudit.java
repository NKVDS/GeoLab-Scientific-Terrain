// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.AlpineIceLedger;
import com.geolab.worldgen.v6.modules.alpine.AlpineSlopeTransfers;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Repeatable 32 m observation grid. Point observations must not be summed as a census of ice volumes. */
public final class V6AlpineAudit {
    private static final String RANGE = "DEEPLY_INCISED_RANGE";
    private static final List<String> ICE = List.of("active_valley_glacier_trunk","clean_retreating_ablation_tongue",
            "debris_mantled_semi_ablated_glacier","geothermal_enhanced_collapsing_glacier","relict_rock_glacier_tongue");
    private static V6ClimateDraftSpec draft(String belt, double lat, String water, String rain, String style) {
        return new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,belt,lat,water,rain,style);
    }
    private static int net(V6ColumnProfile p) { return p.iceThicknessBlocks()-p.subglacialCavityBlocks(); }

    public static void main(String[] args) throws Exception {
        var out = Files.createDirectory(Path.of(args[0]));
        var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var climates = List.of(draft("Dc",42.5,"Im-B","w",RANGE),
                draft("Do",46.5,"Im-A","f","ELEVATED_ALPINE_PLATEAU"),
                draft("B",29,"Im-D_E","w","FAULT_BLOCK_ESCARPMENT"), draft("F",71,"Im-C","f",RANGE),
                draft("Dc",43,"Im-C","w",RANGE));
        int samples = 0, hits = 0, empty = 0;
        try (var table = Files.newBufferedWriter(out.resolve("ice-grid.csv"));
             var ports = Files.newBufferedWriter(out.resolve("transfers.csv"));
             var stats = Files.newBufferedWriter(out.resolve("ice-summary.csv"))) {
            table.write("profile,seed,x,z,situation,net_ice_m,surface_y,storage_mmwe,surface_melt_mmwe,basal_limit_mmwe,temperate_candidate\n");
            ports.write("profile,seed,cell_x,cell_z,snow_mmwe,wind_in,wind_out,wind_x,wind_z,slide_in,slide_out,snow_melt,sublimation,retained,down_x,down_z,truncated,wall_sample_m3,rock,foot_x,foot_z\n");
            stats.write("profile,seed,type,grid_points,positive_ice,zero_ice,positive_center_nodes,located_x,located_z,located_net_ice_m\n");
            for (int profile=0; profile<climates.size(); profile++) for (long seed : new long[]{73,51338,50001}) {
                var id = climates.get(profile).resolveIdentity(seed,registry,14);
                var engine = new V6PipelineEngine(id,registry);
                int[] grid = new int[ICE.size()], positive = new int[ICE.size()];
                int[] witnesses = new int[ICE.size()];
                int glacierPoints = 0;
                for (int z=-1024; z<1024; z+=32) for (int x=-1024; x<1024; x+=32) {
                    var c = engine.projectColumn(x,z);
                    int ice = net(c);
                    if (ice < 0) throw new AssertionError("Negative ice");
                    int k = ICE.indexOf(c.situationId().substring(c.situationId().lastIndexOf('/')+1));
                    if (k>=0) {
                        grid[k]++;
                        if (ice>0) positive[k]++;
                    }
                    if (AlpineIceLedger.glacier(c)) glacierPoints++;
                    var b = AlpineIceLedger.account(engine,c);
                    if (b.surfaceLossMm()+b.basalLossMm()>ice*910.0+1e-6) throw new AssertionError("Overdrawn ice");
                    String key = profile+","+seed+",";
                    table.write(key+x+","+z+","+c.situationId()+","+ice+","+c.topY()+","+b.accumulationMm()+","
                            +b.surfaceLossMm()+","+b.basalLossMm()+","+(b.glacier() ? b.warmBed() : "")+"\n");
                    var domain = engine.situationDomainForBlock(x,z);
                    var graph = GlaciatedAlpineModule.transfers(domain);
                    var cell = graph.at(x,z);
                    var s = cell.source();
                    var dst = graph.receiver(s);
                    double error = cell.water().accounted()+s.windSnow()+s.slideSnow()-s.season().snow()
                            -cell.windInput()-cell.slideInput();
                    if (!Double.isFinite(error) || Math.abs(error)>1e-6) throw new AssertionError("Water balance "+error);
                    int cx = AlpineSlopeTransfers.center(s.i()), cz = AlpineSlopeTransfers.center(s.j());
                    var center = engine.projectColumn(cx,cz);
                    int centerType = ICE.indexOf(center.situationId().substring(center.situationId().lastIndexOf('/')+1));
                    if (centerType>=0 && net(center)>0) witnesses[centerType]++;
                    var parcel = GlaciatedAlpineModule.rockfallAt(domain,cx,cz);
                    String source = parcel != null && parcel.startsAt(cx,cz)
                            ? parcel.blocks()+","+parcel.rock()+","+parcel.footX()+","+parcel.footZ() : "0,,,";
                    ports.write(key+cx+","+cz+","+s.season().snow()+","+cell.windInput()+","+s.windSnow()+","
                            +AlpineSlopeTransfers.center(s.windI())+","+AlpineSlopeTransfers.center(s.windJ())+","
                            +cell.slideInput()+","+s.slideSnow()+","+cell.water().melt()+","+cell.water().sublimation()+","
                            +cell.water().residual()+","+AlpineSlopeTransfers.center(dst.i())+","+AlpineSlopeTransfers.center(dst.j())+","
                            +(dst.grade()>0.44)+","+source+"\n");
                    samples++;
                }
                if (glacierPoints==0) empty++;
                for (int i=0; i<ICE.size(); i++) {
                    String witness = ",,";
                    if (i<4) {
                        var found = V6ObservationSearch.searchSituation(engine,ICE.get(i),0,0,1536,
                                new V6ObservationSearch.Bounds(-1024,-1024,1023,1023),()->false).match();
                        if (found.isPresent() != (witnesses[i]>0))
                            throw new AssertionError("Search disagrees with center nodes for "+ICE.get(i));
                        if (found.isPresent()) {
                            var hit = found.get();
                            var p = engine.projectColumn(hit.targetX(),hit.targetZ());
                            if (net(p)<=0 || !p.situationId().endsWith("/"+ICE.get(i))) throw new AssertionError("False ice location");
                            witness = hit.targetX()+","+hit.targetZ()+","+net(p);
                            hits++;
                        }
                    }
                    stats.write(profile+","+seed+","+ICE.get(i)+","+grid[i]+","+positive[i]+","
                            +(grid[i]-positive[i])+","+witnesses[i]+","+witness+"\n");
                }
                var oldSite = engine.projectColumn(-480,-64);
                System.out.printf(Locale.ROOT,"profile=%d seed=%d glacier_points=%d old_site=%s/%d%n",
                        profile,seed,glacierPoints,oldSite.situationId(),net(oldSite));
            }
        }
        if (samples!=61440 || hits==0) throw new AssertionError("Incomplete matrix");
        System.out.printf("V6_ALPINE_AUDIT_OK samples=%d located=%d no_glacier_grids=%d%n",samples,hits,empty);
    }
}
