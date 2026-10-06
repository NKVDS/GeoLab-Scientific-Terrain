package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** Falsification of local science, parent inheritance and composition scopes. */
public final class RegionalTerrainValidatorTest {
    private static int assertions;
    public static void main(String[] args) {
        var validator = new RegionalTerrainValidator(); var b = new StagedMetrePatch.Bounds(-8, -8, 17, 17);
        var common = basin(17, 5.7e-9); var host = common.hostPatch(b, 289);
        var stone = SpatialMetreMaterialLedger.forPatch(host, List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone", "inherited", 289, 289)));
        var g = new SpatialMetrePlanCompiler.Geometry("local", "host", host, null, stone);
        var parent = parent(common, RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK, List.of());
        var inherited = RegionalTerrainValidator.Evidence.inherited();
        var audit = validator.inspect(parent, g, inherited, 289);
        check(audit.accepted(), "inherited local host needs no tectonic/magmatic execution");
        check(audit.frequency() == RegionalTerrainValidator.Frequency.COMMON, "host is common, irrespective of relief");
        check(validator.inspect(parent, g, inherited, 288).verdict() == RegionalTerrainValidator.Verdict.UNKNOWN, "survey exhaustion never certifies safety");
        check(validator.inspect(parent(common, RegionalTerrainValidator.Topic.HOT_DESERT, List.of()), g, inherited, 289)
                .parentFailures().contains("PARENT_TOPIC_CONFLICT"), "a cold child cannot enter a hot desert parent");
        check(validator.inspect(parent(basin(18, 5.7e-9), RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK, List.of()), g, inherited, 289)
                .parentFailures().contains("PARENT_ENVIRONMENT_CONFLICT"), "foreign seed/environment rejected");
        var warmCommon = basin(17,5.7e-9,1,30); var warmHost = warmCommon.hostPatch(b,289);
        var warmMaterials = SpatialMetreMaterialLedger.forPatch(warmHost,stone.entries());
        check(validator.inspect(parent(warmCommon,RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,List.of()),
                new SpatialMetrePlanCompiler.Geometry("local","warm",warmHost,null,warmMaterials),inherited,289)
                .parentFailures().contains("PARENT_CLIMATE_CONFLICT"), "a cold topic label cannot override actual parent climate");
        var imaginary = new com.geolab.worldgen.exhibit.ExhibitSelection.Resource("imaginary",com.geolab.worldgen.exhibit.ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        var deposit = SpatialMetreMaterialLedger.sampleDeposit(host,"unfunded",imaginary,SpatialMetreMaterialLedger.DepositMaterial.COBBLESTONE,
                .2,(x,z)->host.stagedHeight(x,z)+(x==0&&z==0?1:0),289);
        var unfunded = new SpatialMetreMaterialLedger(b,host.witness().patchFingerprint(),stone.entries(),List.of(deposit));
        check(validator.inspect(parent,new SpatialMetrePlanCompiler.Geometry("local","unfunded",host,null,unfunded),inherited,289)
                .localFailures().contains("UNFUNDED_LOCAL_DEPOSIT"), "deposition cannot create source stock");
        var changed = common.stageContinuousProcess((x,z) -> new StagedMetrePatch.DryColumn(common.height(x,z),
                common.height(x,z) - (x == 0 && z == 0 ? 1 : 0)), "unsupported-cut", b, 289, MetreGenerationEvents.Stage.GEOMORPHIC_DRY);
        var cutMaterials = SpatialMetreMaterialLedger.forPatch(changed, stone.entries());
        var cut = new SpatialMetrePlanCompiler.Geometry("local", "cut", changed, null, cutMaterials);
        check(validator.inspect(parent, cut, inherited, 289).unresolved().contains("LOCAL_DRY_PROCESS_RECEIPT"), "stage names alone do not prove a process");
        var fabricated = new com.geolab.worldgen.SeededV4SolidAssembler.Result(changed,cutMaterials,List.of(),Optional.empty(),Optional.empty(),Optional.empty(),
                com.geolab.worldgen.SeededV4SolidAssembler.SolidModule.DEBRIS,List.of(),changed.lineage(),List.of(),List.of());
        check(validator.inspect(parent,cut,new RegionalTerrainValidator.Evidence(null,fabricated,null,List.of()),289)
                .unresolved().contains("LOCAL_DRY_PROCESS_RECEIPT"), "a successful module enum cannot replace actual typed compiler output");
        check(validator.inspect(parent(common, RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,
                List.of(new StagedMetrePatch.Bounds(0,0,1,1))), cut, inherited, 289).unresolved()
                .contains("LOCAL_CHANGE_REQUIRES_PARENT_BOUNDARY_OR_CORRIDOR_RECEIPT"), "parent drainage/directional corridor is protected");
        var custom = SpatialMetreMaterialLedger.forPatch(host, List.of(new SpatialMetreMaterialLedger.Entry("geolab:invented_rock", "invented", 289, 289)));
        check(validator.inspect(parent, new SpatialMetrePlanCompiler.Geometry("local", "custom", host, null, custom), inherited, 289)
                .localFailures().contains("UNSUPPORTED_VANILLA_SUBSTRATE_PROXY"), "no custom blocks or silent material remap");
        var lakeOptions = new ScientificGenerationOptions(4, Set.of(ScientificGenerationOptions.Module.LAKES));
        var waterCommon = basin(17, 5.7e-9, 33);
        var waterBounds = new StagedMetrePatch.Bounds(-180,-180,361,361); int waterColumns = 361*361;
        var waterHost = waterCommon.hostPatch(waterBounds,waterColumns);
        var waterParent = parent(waterCommon,RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,List.of());
        var wet = SeededV4WetAssembler.assemble(waterCommon, waterHost, lakeOptions, waterCommon.seed(), "local", "lake");
        check(wet.selectedFinalGeometry().water() != null, "fixture must contain actual quantized water");
        var wetEvidence = new RegionalTerrainValidator.Evidence(null, null, wet, List.of());
        var lakeAudit = validator.inspect(waterParent, wet.selectedFinalGeometry(), wetEvidence, waterColumns);
        check(lakeAudit.accepted(), "complete local recharge and bedrock basin accepted without global history: " + lakeAudit.reasons());
        check(lakeAudit.damType().equals("BEDROCK_RIM"), "bedrock rim is an explicit local dam type");
        var controls = RegionalLakeControls.observe(wet.selectedFinalGeometry().water(),null,List.of());
        var composedLake = RegionalChecks.inspect(new RegionalChecks.Context(waterParent,wet.selectedFinalGeometry(),wetEvidence,null,controls,waterColumns));
        check(composedLake.audit().accepted() && composedLake.executed().containsAll(List.of(RegionalChecks.Check.LAKE_RECHARGE,RegionalChecks.Check.DAM_CONTROL)),
                "V2 composes independent recharge and actual bedrock-control checks: " + composedLake.audit().reasons());
        var staleControls = new RegionalLakeControls.Receipt(controls.dryFingerprint(),controls.materialFingerprint(),controls.addedConductance()+1,controls.controls(),List.of(),"invented");
        check(RegionalChecks.inspect(new RegionalChecks.Context(waterParent,wet.selectedFinalGeometry(),wetEvidence,null,staleControls,waterColumns)).audit().localFailures().contains("STALE_DAM_CONTROL_RECEIPT"),
                "caller-supplied dam conductivity cannot replace reobserved controls");
        check(lakeAudit.frequency() == RegionalTerrainValidator.Frequency.UNCLASSIFIED, "a lake alone does not certify rarity");
        check(validator.inspect(waterParent, wet.selectedFinalGeometry(), inherited, waterColumns).unresolved()
                .contains("LOCAL_BASIN_RECHARGE_RECEIPT"), "missing lake recharge withheld");
        var budget = wet.lakeWaterBudget().orElseThrow();
        var wrong = new SeededV4WetAssembler.WaterBudgetEvidence(budget.modelId(), budget.fingerprint(), budget.sink(),
                budget.contributingCells(), budget.contributingAreaSquareMetres(), budget.modeledSeconds(),
                budget.precipitationVolumeCubicMetres(), budget.runoffVolumeCubicMetres() * 2,
                budget.escapeLevelY(), budget.closedReliefMetres());
        var forged = new SeededV4WetAssembler.Result(wet.selectedFinalGeometry(), wet.additionalSources(), wet.lakeBatchDiagnostic(),
                Optional.of(wrong), wet.fluvialFlow(), wet.fluvialBatchDiagnostic(), wet.withheldReasons());
        check(validator.inspect(waterParent, wet.selectedFinalGeometry(), new RegionalTerrainValidator.Evidence(null,null,forged,List.of()), waterColumns)
                .localFailures().contains("INDEPENDENT_RECHARGE_BALANCE"), "lake budget independently recomputed from inherited climate");
        var overflowCommon = basin(17, 6e-9,33); var overflowHost = overflowCommon.hostPatch(waterBounds,waterColumns);
        var overflow = SeededV4WetAssembler.assemble(overflowCommon,overflowHost,lakeOptions,17,"local","overflow");
        check(overflow.selectedFinalGeometry().water() != null, "overflow fixture contains water");
        check(validator.inspect(parent(overflowCommon,RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,List.of()),
                overflow.selectedFinalGeometry(),new RegionalTerrainValidator.Evidence(null,null,overflow,List.of()),waterColumns)
                .unresolved().contains("DOWNSTREAM_OVERFLOW_PARENT_RECEIPT"), "unknown downstream receipt is a local dependency, not global history");
        var zeroRare = RegionalTerrainValidator.composition(List.of(audit, lakeAudit));
        check(zeroRare.common() == 1 && zeroRare.unclassified() == 1 && zeroRare.rare() == 0, "unknown rarity reported, never relabeled");
        check(zeroRare.targetDeviationNumerator() == null, "unknown frequency cannot shrink the denominator and claim a ratio");
        var rare = new RegionalTerrainValidator.Audit(RegionalTerrainValidator.Verdict.ACCEPTED,List.of(),List.of(),List.of(),"NONE",RegionalTerrainValidator.Frequency.RARE);
        var closest = RegionalTerrainValidator.composition(List.of(audit,audit,audit,audit,rare,rare,rare));
        check(closest.targetDeviationNumerator() == 1 && closest.plans() == 7, "3:2 is approximate across complete plans, no block denominator");
        System.out.println("RegionalTerrainValidatorTest assertions=" + assertions + " local_lake=true global_history_required=false gameplay=false");
    }
    private static RegionalTerrainValidator.Parent parent(MetreRegionalEnvironment common, RegionalTerrainValidator.Topic topic,
                                                           List<StagedMetrePatch.Bounds> corridors) {
        return new RegionalTerrainValidator.Parent(topic, common, 512, corridors);
    }
    private static MetreRegionalEnvironment basin(long seed, double rain) {
        return basin(seed,rain,1);
    }
    private static MetreRegionalEnvironment basin(long seed, double rain, double scale) {
        return basin(seed,rain,scale,6);
    }
    private static MetreRegionalEnvironment basin(long seed, double rain, double scale, double seaTemperature) {
        var grid = scale == 1 ? new MetreRegionalEnvironment.Grid(-9,-9,19,19,1)
                : new MetreRegionalEnvironment.Grid(-182,-182,183,183,2);
        MetreRegionalEnvironment.ContinuousFields fields = (x,z) -> {
            double r = Math.hypot(x,z)/scale, y = r <= 4 ? .4*r*r : r <= 5 ? 6.4+(r-4)*5.6 : 12-(r-5)*.5;
            return new MetreRegionalEnvironment.Control(y+1024,.7,.3,0,.2,0,.5,seaTemperature,.006,rain,.5,0);
        };
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for(int z=0;z<grid.depth();z++)for(int x=0;x<grid.width();x++)controls.add(fields.at(grid.minX()+x*grid.stepMetres(),grid.minZ()+z*grid.stepMetres()));
        return MetreRegionalEnvironment.freezeContinuous(seed,"test-alpine", "basin/"+rain+"/"+scale+"/"+seaTemperature,
                MetreRegionalEnvironment.Reference.scientific(),grid,controls,4096,fields);
    }
    private static void check(boolean value,String message){assertions++;if(!value)throw new AssertionError(message);}
}
