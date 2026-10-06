package com.geolab.worldgen.natural;

import com.geolab.worldgen.*;
import com.geolab.worldgen.geology.*;
import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.util.*;

/** Explicit experiment, never a silent migration of saved V1/V2/V3/global worlds. */
public final class RegionalMaterialsPlanSource {
    private final ScientificGenerationOptions options;
    public RegionalMaterialsPlanSource(ScientificGenerationOptions options){
        this.options=Objects.requireNonNull(options);if(!options.isRegionalAlpineMaterials())throw new IllegalArgumentException("Geological recipe required");
    }
    public RegionalAlpinePlanSource.Diagnostics diagnose(long seed,NaturalMetrePlanSource.RegionKey region) {
        if(!options.enabled().isEmpty())throw new IllegalArgumentException("Geological experiment: optional landform coupling is not admitted yet");
        var b=NaturalMetrePlanSource.support(region);var field=new GeologicalEnvironment(seed,null);
        var common=field.freeze(seed,b,options.modelId()+"/"+options.fingerprint()+"/"+region);
        var parent=new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,common,512,List.of());
        var geometries=new ArrayList<SpatialMetrePlanCompiler.Geometry>();var slots=new ArrayList<SpatialMetrePlanCompiler.Slot>();
        var audits=new TreeMap<String,RegionalTerrainValidator.Audit>();
        for(var w:NaturalMetrePlanSource.observationWindows(region)){
            int n=Math.multiplyExact(w.bounds().width(),w.bounds().depth());var host=common.hostPatch(w.bounds(),n);
            var materials=SpatialMetreMaterialLedger.forPatch(host,List.of(new SpatialMetreMaterialLedger.Entry("geolab:executed-geological-substrate",field.fingerprint(),n,n)));
            var g=new SpatialMetrePlanCompiler.Geometry(w.id(),"geological-exposure",host,null,materials);
            var audit=RegionalChecks.inspect(new RegionalChecks.Context(parent,g,RegionalTerrainValidator.Evidence.inherited(),null,null,n)).audit();
            if(!audit.accepted())throw new IllegalArgumentException(audit.reasons().toString());
            geometries.add(g);slots.add(new SpatialMetrePlanCompiler.Slot(w.id(),w.bounds()));audits.put(w.id(),audit);
        }
        var p=new SpatialMetrePlanCompiler.Parent(options.modelId()+"/"+region,b,field.fingerprint(),"dry-exposure-no-water-claim",slots,ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var classifier=new SpatialMetrePlanCompiler.FinalGeometryClassifier(){
            public String version(){return GeologicalHistory.VERSION;}
            public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g,int maximumColumns){return new SpatialMetrePlanCompiler.FinalClassification(
                    SpatialMetrePlanCompiler.FinalRole.ORDINARY,"geological:unclassified-frequency",g.materials().fingerprint(),"Executed geology and inherited exposure; no global rarity assertion");}
        };
        var frozen=SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common,100_000,field.fingerprint(),new SpatialMetrePlanCompiler.Criteria(24,32),List.of(p),List.of(),classifier,options.modelId());
        return new RegionalAlpinePlanSource.Diagnostics(new ScientificSpatialPublicationFactory.Prepared(frozen,geometries,
                new ApprovedMetreCatalogue.Settings(16,Math.multiplyExact(b.width(),b.depth()),64)),audits,
                RegionalTerrainValidator.composition(audits.values()),List.of("experimental-geology; optional coupling pending; actual game acceptance pending"));
    }
}
