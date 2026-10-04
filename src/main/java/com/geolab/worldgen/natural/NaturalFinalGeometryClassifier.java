package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Narrow implemented-object classifier, separate from macro host relief and
 * module proposals. Unavailable morphology evidence is UNKNOWN, not ordinary. */
public final class NaturalFinalGeometryClassifier implements SpatialMetrePlanCompiler.FinalGeometryClassifier {
    public static final String VERSION="natural-final-wet-solid-owner-v3";
    private final List<String> unresolved;
    private final Map<String,List<String>> unresolvedBySlot;
    public NaturalFinalGeometryClassifier(List<String> unresolved){this(unresolved,Map.of());}
    public NaturalFinalGeometryClassifier(List<String> unresolved,Map<String,List<String>> unresolvedBySlot){
        this.unresolved=List.copyOf(unresolved);
        var frozen=new TreeMap<String,List<String>>();
        unresolvedBySlot.forEach((slot,reasons)->frozen.put(slot,List.copyOf(reasons)));
        this.unresolvedBySlot=Map.copyOf(frozen);
    }
    @Override public String version(){return VERSION;}
    @Override public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int maximumColumns){
        long n=(long)g.dry().bounds().width()*g.dry().bounds().depth();
        if(n>maximumColumns)return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"natural:budget-unknown",g,"Complete final-column survey exceeds its declared budget");
        if(!unresolved.isEmpty())return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"natural:morphology-unknown",g,String.join("; ",unresolved));
        var local=unresolvedBySlot.getOrDefault(g.slotId(),List.of());
        if(!local.isEmpty())return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"natural:morphology-unknown",g,String.join("; ",local));
        var witness = g.witness();
        if (witness != null) {
            if (!witness.geometryFingerprint().equals(NaturalLandformWitness.geometryFingerprint(g.dry(), g.water(), g.materials())))
                return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"natural:witness-mismatch",g,"Measured landform witness is stale");
            if (!witness.lineage().fingerprint().equals(g.lineage().fingerprint()))
                return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"natural:witness-mismatch",g,"Measured landform witness uses another event lineage");
            String family = witnessedFamily(witness);
            if (family != null)
                return result(SpatialMetrePlanCompiler.FinalRole.SPECIAL,"natural:" + family,g,
                        "Measured final geometry satisfies executed " + family + " process witness; geometry=" + witness.evidenceFingerprint());
            if (witness.wetColumns() >= 32 || witness.depositedColumns() >= 8)
                return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,"natural:canonical-owner-unknown",g,
                        "Measured wet/deposit geometry has no complete canonical physical focus");
        }
        long wet=0,deposit=0;
        var b=g.dry().bounds();
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
            int ax=b.minX()+x,az=b.minZ()+z;
            double surface=g.materials().finalSurfaceY(g.dry(),ax,az);
            if(Math.floor(surface)>Math.floor(g.dry().stagedHeight(ax,az)))deposit++;
            if(g.water()!=null&&g.water().stagedColumn(ax,az).waterFirstAirY().isPresent())wet++;
        }
        if(wet>=32||deposit>=8)return result(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,
                "natural:canonical-owner-unknown",g,
                "Observed wet/deposit columns lack a complete canonical physical focus and sole accounting owner; no repeated slot witness is allowed");
        return result(SpatialMetrePlanCompiler.FinalRole.ORDINARY,"natural:ordinary-host-valley",g,
                "Complete final one-metre solid/wet observation; wet="+wet+"; deposited="+deposit+
                "; generic altitude and whole-support relief do not classify special morphology; not a global landform absence certificate");
    }
    /** Process stage plus measured final shape; never reads producerId or slot intent. */
    private static String witnessedFamily(NaturalLandformWitness witness) {
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.FLUVIAL_DRIVER,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.FLUVIAL_DRY,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.SURFACE_FLOW)
                && witness.wetColumns() > 0 && witness.changedColumns() > 0) return "fluvial";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.BASIN_DRY,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.BASIN_WATER_DIAGNOSTIC,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.LAKE_HISTORY,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.WATER)
                && witness.wetColumns() > 0) return "lake";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.PERMAFROST_CREEP_HISTORY,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.TRANSPORT,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT)
                && witness.depositedColumns() > 0 && witness.reliefMetres() > 0) return "relict-tongue";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.DETACHMENT,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.TRANSPORT,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT)
                && witness.depositedColumns() > 0) return "debris";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.ANCIENT_ICE_EXECUTION,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_EROSION,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_TRANSPORT)
                && witness.changedColumns() > 0 && witness.reliefMetres() > 0) return "ancient-ice";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.CROWN,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.RIDGE)
                && witness.changedColumns() > 0 && witness.reliefMetres() > 0) return "peak-ridge";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.CATCHMENT,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.VALLEY,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.FINAL_DRY)
                && witness.changedColumns() > 0 && witness.reliefMetres() > 0) return "mountain-valley";
        if (witness.has(com.geolab.worldgen.metre.MetreGenerationEvents.Stage.DATUM,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.HOST,
                com.geolab.worldgen.metre.MetreGenerationEvents.Stage.REGIONAL_ORGANISATION)) return "regional";
        return null;
    }
    private SpatialMetrePlanCompiler.FinalClassification result(SpatialMetrePlanCompiler.FinalRole role,String family,
            SpatialMetrePlanCompiler.Geometry g,String scope){
        return new SpatialMetrePlanCompiler.FinalClassification(role,family,NaturalDigests.digest(version(),
                g.dry().witness().patchFingerprint(),g.materials().fingerprint(),
                g.water()==null?"dry":g.water().witness().fingerprint(),scope),scope);
    }
}
