// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Independent cross-climate audit of final columns, including the water just outside each sample. */
public final class V6HydrographyAudit {
    private static final int[] DX={1,0,-1,0}, DZ={0,1,0,-1};
    private static final String[] LAND={"DEEPLY_INCISED_RANGE","ELEVATED_ALPINE_PLATEAU","FAULT_BLOCK_ESCARPMENT"};
    private static final V6ModuleRegistry MODULES=new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    private record Climate(String zone,int latitude,String moisture,String season) {}
    private static final Climate[] CLIMATES={
            new Climate("Do",45,"Im-A","f"), new Climate("C",28,"Im-A","w"),
            new Climate("B",29,"Im-D_E","w"), new Climate("Dc",43,"Im-C","w"),
            new Climate("E",65,"Im-B","f"), new Climate("F",70,"Im-B","f"),
            new Climate("A",9,"Im-A","f")};

    private static int survey(PrintWriter output,Climate c,String land,long seed,int cx,int cz,int format,int size) {
        var draft=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,
                c.zone,c.latitude,c.moisture,c.season,land);
        var engine=new V6PipelineEngine(draft.resolveIdentity(seed,MODULES,format),MODULES);
        int flow=0, still=0, ice=0, traces=0, fracture=0, crest=0;
        int badBank=0, uneven=0, openRoof=0, vegetation=0, isolated=0;
        for (int i=cx;i<cx+size;i++) for (int j=cz;j<cz+size;j++) {
            for (var p:engine.projectChunkColumns(i,j)) {
                String id=p.situationId();
                if (id.endsWith("_horn") || id.endsWith("knife_edged_arete")) {
                    crest++;
                    if (p.groundCover()!=V6ColumnProfile.Cover.NONE) vegetation++;
                }
                if (id.endsWith("ephemeral_bed") || id.endsWith("underflow") || id.endsWith("seasonal_basin")) traces++;
                int y=p.groundwaterY();
                if (y!=V6ColumnProfile.NO_WATER) {
                    fracture++;
                    boolean exposed=y>=p.bedrockTopY()-1;
                    for (int d=0;d<4;d++) {
                        var n=engine.projectColumn(p.worldX()+DX[d],p.worldZ()+DZ[d]);
                        if (n.bedrockTopY()<y) exposed=true;
                    }
                    if (exposed && ++openRoof<=3) log("exposed fracture",seed,p);
                }
                if (!p.hasSurfaceWater()) continue;
                if (p.hasFlowingWater()) flow++;
                if (p.hasStandingWater()) still++;
                if (p.surfaceWaterKind()==V6ColumnProfile.SurfaceWaterKind.ICE_COVERED) ice++;
                int head=p.waterSurfaceY(), bank=Integer.MAX_VALUE, neighbors=0;
                boolean mixed=false;
                for (int d=0;d<4;d++) {
                    var n=engine.projectColumn(p.worldX()+DX[d],p.worldZ()+DZ[d]);
                    if (!n.hasSurfaceWater()) {
                        bank=Math.min(bank,n.solidOrIceTopY());
                        continue;
                    }
                    if (p.hasStandingWater() && n.hasStandingWater() && n.waterSurfaceY()!=p.waterSurfaceY())
                        mixed=true;
                    head=Math.max(head,n.waterSurfaceY());
                    neighbors++;
                }
                if (head>bank && ++badBank<=3) log("head="+head+" bank="+bank,seed,p);
                if (mixed && ++uneven<=3) log("uneven standing water",seed,p);
                if (p.hasFlowingWater() && neighbors==0 && ++isolated<=3) log("isolated flow",seed,p);
            }
        }
        output.printf(Locale.ROOT,"%d,%s,%d,%s,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                seed,c.zone,c.latitude,c.moisture,c.season,land,cx*16,cz*16,256*size*size,flow,still,ice,traces,fracture,crest,
                badBank,uneven,openRoof,vegetation,isolated);
        output.flush();
        int failures=badBank+uneven+openRoof+vegetation+isolated;
        System.out.println("SAMPLE seed="+seed+" zone="+c.zone+" land="+land+" flow="+flow+" still="+still+" issues="+failures);
        return failures;
    }

    private static void log(String issue,long seed,V6ColumnProfile p) {
        System.out.println(issue+" seed="+seed+" x="+p.worldX()+" z="+p.worldZ()+" y="+p.topY()+" "+p.situationId());
    }

    public static void main(String[] args) throws Exception {
        if (args.length<1 || args.length>3) throw new IllegalArgumentException("New CSV path [format [side in chunks]]");
        int format=args.length>1 ? Integer.parseInt(args[1]) : 16;
        int size=args.length>2 ? Integer.parseInt(args[2]) : 32;
        if (size<1 || size>128) throw new IllegalArgumentException("Expected 1..128 chunks");
        int failures=0;
        try (var output=new PrintWriter(Files.newBufferedWriter(Path.of(args[0]),StandardOpenOption.CREATE_NEW))) {
            output.println("seed,zone,latitude,moisture,season,skeleton,x,z,columns,flow,still,lake_ice,traces,fractures,crests,low_bank,uneven_lake,exposed_fracture,vegetated_crest,isolated_flow");
            for (int i=0;i<LAND.length;i++) for (int k=0;k<CLIMATES.length;k++) {
                long seed=53173L+LAND.length*k+i;
                failures+=survey(output,CLIMATES[k],LAND[i],seed,16*(i-2),16*(k%3-1),format,size);
            }
            if (output.checkError()) throw new java.io.IOException("Could not write audit");
        }
        if (failures!=0) throw new AssertionError("Hydrography audit issues="+failures);
        System.out.println("HYDROGRAPHY_AUDIT_OK samples="+(LAND.length*CLIMATES.length));
    }
}
