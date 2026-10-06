package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.*;
import java.util.*;

/** Small reusable checks selected by topic and observed features. Facts are
 * surveyed once per immutable candidate. There is no global-history or world
 * ratio check in this local registry, and no user-disable exemptions yet. */
public final class RegionalChecks {
    public static final String VERSION="regional-composable-checks-v1";
    public enum Check { BINDING, COLD_CLIMATE, ALPINE_PARENT, VANILLA_MATERIALS, MATERIAL_SOURCE, SEASONAL_COVER, RUNOFF_CHANNEL, LAKE_RECHARGE, DAM_CONTROL }
    public record Context(RegionalTerrainValidator.Parent parent,SpatialMetrePlanCompiler.Geometry geometry,
                          RegionalTerrainValidator.Evidence evidence,RegionalParentDrainage drainage,
                          RegionalLakeControls.Receipt lakeControls,int maximumColumns,RegionalLakeClosure.Receipt lakeClosure) {
        public Context(RegionalTerrainValidator.Parent p,SpatialMetrePlanCompiler.Geometry g,RegionalTerrainValidator.Evidence e,
                RegionalParentDrainage d,RegionalLakeControls.Receipt controls,int n){this(p,g,e,d,controls,n,null);}
    }
    public record Result(RegionalTerrainValidator.Audit audit,List<Check> executed) {public Result{executed=List.copyOf(executed);}}
    private record Facts(boolean cold,boolean hostMatches,boolean withinAllowance,boolean changed,
                         boolean boundaryChanged,boolean protectedChanged,boolean liquid,boolean drainageNodesMatch) {}
    public static List<Check> required(Context c) {
        var checks=new LinkedHashSet<>(List.of(Check.BINDING));
        if(c.parent().topic()==RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK)checks.addAll(List.of(Check.COLD_CLIMATE,Check.ALPINE_PARENT,Check.VANILLA_MATERIALS));
        if(!c.geometry().materials().deposits().isEmpty()||!c.evidence().sources().isEmpty())checks.add(Check.MATERIAL_SOURCE);
        if(c.geometry().materials().geology().isPresent())checks.add(Check.SEASONAL_COVER);
        var water=c.geometry().water();if(water!=null) {
            if(water.surfaceFlow().isPresent())checks.add(Check.RUNOFF_CHANNEL);
            if(!water.parents().isEmpty())checks.addAll(List.of(Check.LAKE_RECHARGE,Check.DAM_CONTROL));
        }
        return List.copyOf(checks);
    }
    public static Result inspect(Context c) {
        Objects.requireNonNull(c);var g=c.geometry();var local=new ArrayList<String>();var parent=new ArrayList<String>();var unknown=new ArrayList<String>();
        var checks=new ArrayList<Check>();checks.add(Check.BINDING);
        var e=c.parent().environment();var b=g.dry().bounds();long n=(long)b.width()*b.depth();
        if(c.maximumColumns()<1||n>c.maximumColumns())unknown.add("LOCAL_SURVEY_BUDGET");
        if(g.lineage()==null||!g.lineage().environment().fingerprint().equals(e.fingerprint()))parent.add("PARENT_ENVIRONMENT_CONFLICT");
        if(g.materials()==null||!g.materials().binds(g.dry()))local.add("FINAL_MATERIAL_BINDING");
        if(c.parent().topic()!=RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK)parent.add("PARENT_TOPIC_CONFLICT");
        if(!local.isEmpty()||!parent.isEmpty()||!unknown.isEmpty())return finish(local,parent,unknown,"NONE",false,checks);
        try {
            e.requireSupport(b);if(g.water()!=null)g.water().requireMaterials(g.materials());
            var facts=survey(c);
            for(var check:required(c)) {
                if(check==Check.BINDING)continue;checks.add(check);
                switch(check) {
                    case COLD_CLIMATE->{if(!facts.cold())parent.add("PARENT_CLIMATE_CONFLICT");if(!facts.liquid())unknown.add("WARM_SEASON_LIQUID_PHASE");}
                    case ALPINE_PARENT->{
                        if(!facts.hostMatches())parent.add("INHERITED_HOST_REPLACED");if(!facts.withinAllowance())parent.add("PARENT_RELIEF_ALLOWANCE");
                        if(!facts.drainageNodesMatch())parent.add("UPPER_DRAINAGE_NODE_CHANGED_REQUIRES_PARENT_REPLAN");
                        if(facts.boundaryChanged()||facts.protectedChanged())unknown.add("CHILD_CHANGE_REQUIRES_PARENT_PROCESS_HANDOFF");
                        if(facts.changed()&&!RegionalTerrainValidator.certifiedDry(g,c.evidence()))unknown.add("LOCAL_DRY_PROCESS_RECEIPT");
                    }
                    case VANILLA_MATERIALS->{if(g.materials().geology().isPresent()) {
                        var geology=g.materials().geology().orElseThrow();
                        if(e.geology().isEmpty()||!e.geology().orElseThrow().fingerprint().equals(geology.fingerprint()))local.add("FOREIGN_GEOLOGICAL_HISTORY");
                        for(var x:new int[]{b.minX(),b.minX()+b.width()-1})for(var z:new int[]{b.minZ(),b.minZ()+b.depth()-1}){
                            if(!geology.history(x,z).audit().accepted())local.add("GEOLOGICAL_HISTORY_REJECTED");
                            geology.requireExposure(x,g.dry().stagedHeight(x,z),z);
                        }
                    }else if(e.geology().isPresent()||g.materials().entries().stream().anyMatch(m->!m.materialId().equals("minecraft:stone")))local.add("UNSUPPORTED_VANILLA_SUBSTRATE_PROXY");}
                    case MATERIAL_SOURCE->materials(c,local,parent,unknown);
                    case SEASONAL_COVER->{
                        // All receipts are derived by the bound immutable recipe, never
                        // submitted as an exemption or generated after water approval.
                        for(int dz=0;dz<b.depth();dz++)for(int dx=0;dx<b.width();dx++){
                            int x=b.minX()+dx,z=b.minZ()+dz;var snow=g.materials().seasonalAt(x,z).orElseThrow();
                            if(!snow.epoch().equals(com.geolab.worldgen.geology.SeasonalSurfaceCover.EPOCH)||snow.poreIceWaterM3()!=0)
                                local.add("SEASONAL_PHASE_RECIPE_CONFLICT");
                            if(snow.snowLayers()>0&&g.water()!=null&&g.water().stagedColumn(x,z).waterFirstAirY().isPresent())
                                local.add("SNOW_AND_LIQUID_PHASE_CONFLICT");
                        }
                    }
                    case RUNOFF_CHANNEL->{
                        var flow=g.water().surfaceFlow().orElseThrow();
                        if(c.drainage()==null||!c.drainage().verifies(flow))unknown.add("UPSTREAM_AND_RECEIVER_PARENT_TRANSFER_RECEIPT");
                        if(!g.water().parents().isEmpty()&&c.lakeClosure()==null)unknown.add("COMBINED_LAKE_AND_PARENT_FLOW_RECEIPT");
                        for(var reach:flow.reaches())if(reach.input()<0||reach.delivered()<0||Math.abs(reach.input()-reach.lost()-reach.delivered())>1e-8*Math.max(1e-12,reach.input()))local.add("FLOW_CONSERVATION");
                    }
                    case LAKE_RECHARGE->lake(c,local,unknown);
                    case DAM_CONTROL->{if(c.lakeControls()==null||!c.lakeControls().complete())unknown.addAll(c.lakeControls()==null?List.of("ACTUAL_DAM_CONTROLS_RECEIPT"):c.lakeControls().unresolved());
                        else {
                            var actual=RegionalLakeControls.observe(g.water(),c.evidence().solid(),c.evidence().sources());
                            if(!actual.complete())unknown.addAll(actual.unresolved());
                            if(!c.lakeControls().dryFingerprint().equals(g.dry().witness().patchFingerprint())||!c.lakeControls().materialFingerprint().equals(g.materials().fingerprint())||!actual.controls().equals(c.lakeControls().controls())||Math.abs(actual.addedConductance()-c.lakeControls().addedConductance())>1e-10*Math.max(1e-12,actual.addedConductance()))local.add("STALE_DAM_CONTROL_RECEIPT");
                        }}
                    default->throw new IllegalStateException("Unexpected check");
                }
            }
            String dam=c.lakeControls()==null?"NONE":c.lakeControls().controls().stream().map(control->control.kind().name()).distinct().sorted().reduce((a,d)->a+"+"+d).orElse("UNKNOWN");
            return finish(local,parent,unknown,dam,facts.changed()||!g.materials().deposits().isEmpty()||g.water()!=null,checks);
        }catch(IllegalArgumentException|IllegalStateException failure){local.add("LOCAL_WITNESS_INVALID: "+failure.getMessage());return finish(local,parent,unknown,"UNKNOWN",true,checks);}
    }
    private static Facts survey(Context c) {
        var g=c.geometry();var e=c.parent().environment();var b=g.dry().bounds();boolean cold=true,host=true,allow=true,changed=false,boundary=false,protectedChange=false,liquid=true,drainage=true;
        for(int dz=0;dz<b.depth();dz++)for(int dx=0;dx<b.width();dx++) {
            int x=b.minX()+dx,z=b.minZ()+dz;var conditions=e.sample(x,z);double h=conditions.groundY(),cut=h-g.dry().stagedHeight(x,z),surface=g.materials().finalSurfaceY(g.dry(),x,z);e.requireNatural(surface);
            cold&=conditions.temperatureC()<=6;host&=Double.compare(h,g.dry().stagedHostHeight(x,z))==0;allow&=cut>=0&&cut<=c.parent().maximumLocalCutMetres();changed|=cut!=0;
            // Background seasonal cover is inherited climate forcing. Local relief
            // changes are measured at the mineral bed; the occupied snow is checked
            // separately and cannot share a current liquid-water column.
            double mineral=g.materials().mineralSurfaceY(g.dry(),x,z);
            boolean altered=Double.compare(mineral,h)!=0;
            if(c.drainage()!=null&&Math.floorMod((long)x-RegionalParentDrainage.SPACING/2,RegionalParentDrainage.SPACING)==0&&Math.floorMod((long)z-RegionalParentDrainage.SPACING/2,RegionalParentDrainage.SPACING)==0)drainage&=!altered;
            boundary|=altered&&(dx==0||dz==0||dx==b.width()-1||dz==b.depth()-1);
            for(var p:c.parent().protectedCorridors())if(contains(p,x,z))protectedChange|=altered;
            if(g.water()!=null&&g.water().stagedColumn(x,z).waterFirstAirY().isPresent())liquid&=e.sampleAtHeight(x,surface,z).temperatureC()+RegionalParentDrainage.WARM_SEASON_OFFSET_C>0;
        }
        return new Facts(cold,host,allow,changed,boundary,protectedChange,liquid,drainage);
    }
    private static void materials(Context c,List<String> local,List<String> parent,List<String> unknown) {
        var g=c.geometry();var e=c.parent().environment();
        if(!g.materials().deposits().isEmpty()&&!RegionalTerrainValidator.certifiedMaterials(g,c.evidence()))unknown.add("LOCAL_TRANSPORT_PROCESS_RECEIPT");
        var stock=c.evidence().sources().isEmpty()?Map.<com.geolab.worldgen.exhibit.ExhibitSelection.Resource,Long>of():new MetreErosionInventory(c.evidence().sources()).supplies();
        for(var debit:g.materials().demand().entrySet())if(debit.getValue()>stock.getOrDefault(debit.getKey(),0L))local.add("UNFUNDED_LOCAL_DEPOSIT");
        for(var source:c.evidence().sources()) {
            var patch=source.patch();if(patch.lineage().isEmpty()||!patch.lineage().orElseThrow().environment().fingerprint().equals(e.fingerprint()))parent.add("FOREIGN_MATERIAL_SOURCE");
            if(patch.lineage().isPresent()&&patch.lineage().orElseThrow().current().stage()==MetreGenerationEvents.Stage.DETACHMENT&&g.lineage().nodes().stream().noneMatch(node->node.id().equals(patch.lineage().orElseThrow().focus())))local.add("SOURCE_EVENT_NOT_IN_FINAL_HISTORY");
            var b=patch.bounds();if(!contains(g.dry().bounds(),b.minX(),b.minZ())||!contains(g.dry().bounds(),b.minX()+b.width()-1,b.minZ()+b.depth()-1)){unknown.add("EXTERNAL_MATERIAL_SOURCE_RECEIPT");continue;}
            for(int z=b.minZ();z<(long)b.minZ()+b.depth();z++)for(int x=b.minX();x<(long)b.minX()+b.width();x++)if(Double.compare(patch.stagedHeight(x,z),g.dry().stagedHeight(x,z))!=0)local.add("SOURCE_REMOVAL_NOT_IN_FINAL_DRY");
        }
    }
    private static void lake(Context c,List<String> local,List<String> unknown) {
        var g=c.geometry();var wet=c.evidence().wet();
        if(wet==null||wet.lakeWaterBudget().isEmpty()||g.water().parents().size()!=1){unknown.add("LOCAL_BASIN_RECHARGE_RECEIPT");return;}
        var budget=wet.lakeWaterBudget().orElseThrow();var p=g.water().parent();
        if(wet.selectedFinalGeometry().water()==null||!g.water().witness().fingerprint().equals(wet.selectedFinalGeometry().water().witness().fingerprint())||budget.modeledSeconds()!=3600)local.add("FINAL_LAKE_WATER_RECEIPT_BINDING");
        // Independent topographic accounting is reused from the shared v1
        // auditor on a bare-control clone with the same exact final bed.
        var failures=new ArrayList<String>();var unresolved=new ArrayList<String>();
        if(c.lakeClosure()==null)RegionalTerrainValidator.inspectRecharge(c.parent().environment(),g,wet,budget,p,failures,unresolved);
        else if(!c.lakeClosure().binds(g)||!c.lakeClosure().matches(budget))failures.add("IMMUTABLE_COMPLETE_RECHARGE_RECEIPT_CONFLICT");
        local.addAll(failures);unknown.addAll(unresolved);
        double baseline=c.lakeClosure()==null?1e-10*(.5+c.parent().environment().sample(p.seedX(),p.seedZ()).permeability())*budget.contributingCells()/20:c.lakeClosure().floorConductance();
        double floorHead=c.lakeClosure()==null?c.parent().environment().reference().seaLevelY():c.lakeClosure().floorHead();
        var expected=c.lakeControls()==null?new com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget(p.budget().netRecharge(),baseline,floorHead):RegionalLakeControls.budget(c.lakeControls(),p.budget().netRecharge(),baseline,floorHead);
        if(Math.abs(p.budget().leakConductance()-expected.leakConductance())>1e-8*Math.max(1e-12,expected.leakConductance())||Math.abs(p.budget().receivingHead()-expected.receivingHead())>1e-8*Math.max(1,Math.abs(expected.receivingHead())))local.add("FINAL_DAM_PERMEABILITY_RECOMPUTE");
        if(c.lakeClosure()!=null) {
            if(!c.lakeClosure().binds(g))local.add("STALE_PHYSICAL_LAKE_CLOSURE");
            else {
                if(!c.lakeClosure().receiver().equals(RegionalLakeClosure.receiver(g.water()))||Double.compare(baseline,RegionalLakeClosure.floorConductance(g.water(),c.lakeClosure().receiver()))!=0)local.add("PHYSICAL_LAKE_RECEIVER_CONFLICT");
                if(c.drainage()!=null)c.lakeClosure().requireParent(c.drainage());
            }
        } else if(g.water().witness().surfaceOutflow()>0)unknown.add("LAKE_OVERFLOW_RECEIVER_HANDOFF");
    }
    private static boolean contains(StagedMetrePatch.Bounds b,int x,int z){return x>=b.minX()&&z>=b.minZ()&&(long)x<(long)b.minX()+b.width()&&(long)z<(long)b.minZ()+b.depth();}
    private static Result finish(List<String> local,List<String> parent,List<String> unknown,String dam,boolean feature,List<Check> checks) {
        var verdict=!local.isEmpty()||!parent.isEmpty()?RegionalTerrainValidator.Verdict.REJECTED:!unknown.isEmpty()?RegionalTerrainValidator.Verdict.UNKNOWN:RegionalTerrainValidator.Verdict.ACCEPTED;
        return new Result(new RegionalTerrainValidator.Audit(verdict,local.stream().distinct().toList(),parent.stream().distinct().toList(),unknown.stream().distinct().toList(),dam,feature?RegionalTerrainValidator.Frequency.UNCLASSIFIED:RegionalTerrainValidator.Frequency.COMMON),checks);
    }
    private RegionalChecks(){}
}
