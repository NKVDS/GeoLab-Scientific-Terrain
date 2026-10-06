package com.geolab.worldgen.natural;

import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** Actual highest escape controls, never every shoreline deposit. Permeability
 * values are declared vanilla-material teaching proxies, not laboratory data. */
public final class RegionalLakeControls {
    public static final String VERSION="regional-final-lake-controls-v1";
    public enum Kind { BEDROCK, MORAINE, DEBRIS, UNKNOWN_DEPOSIT }
    public record Control(int x,int z,Kind kind,String depositId,String sourceId,String historyFingerprint,
                          double porosity,double conductivity,double seepageLength,double conductance,double receivingHead) {}
    public record Receipt(String dryFingerprint,String materialFingerprint,double addedConductance,
                          List<Control> controls,List<String> unresolved,String fingerprint) {
        public Receipt{controls=List.copyOf(controls);unresolved=List.copyOf(unresolved);}
        public boolean complete(){return !controls.isEmpty()&&unresolved.isEmpty();}
    }
    private record Origin(Kind kind,String history) {}
    public static Receipt observe(StagedMetreHydrology water,SeededV4SolidAssembler.Result solid,List<MetreErosionInventory.Source> sources) {
        var origins=new HashMap<String,Origin>();
        if(solid!=null&&water.finalBedMaterials().orElseThrow().fingerprint().equals(solid.materials().fingerprint())) {
            solid.ancientIce().ifPresent(nativeIce->nativeIce.settlements().forEach(settlement->{
                if(Set.of(MetreInheritedDepositCompiler.Kind.LATERAL_MORAINE,MetreInheritedDepositCompiler.Kind.TERMINAL_MORAINE,MetreInheritedDepositCompiler.Kind.RECESSIONAL_MORAINE).contains(settlement.kind())) {
                    // Actual native till debits have a component ID for each
                    // executed fabric class; the settlement owns the body ID.
                    for(int grain=0;grain<=3;grain++) {
                        String id=settlement.id()+"/fabric/"+grain;
                        if(nativeIce.materials().deposits().stream().anyMatch(d->d.id().equals(id)))origins.put(id,new Origin(Kind.MORAINE,nativeIce.materialTrace().fingerprint()));
                    }
                }
            }));
            solid.debris().ifPresent(debris->debris.settlements().forEach(settlement->origins.put(settlement.id(),new Origin(Kind.DEBRIS,debris.eventTree().orElseThrow().fingerprint()))));
        }
        return observe(water,origins,sources);
    }
    /** Reuses executed native lake-floor settlements and their actual stock,
     * not an independently supplied dam label or an arbitrary shore column. */
    public static Receipt observeNativeFloor(StagedMetreHydrology water,MetreLakeFloorCompiler.Result floor) {
        water.requireMaterials(floor.materials());
        if(!floor.dry().witness().patchFingerprint().equals(water.dry().witness().patchFingerprint()))throw new IllegalArgumentException("Stale native dam floor");
        var origins=new HashMap<String,Origin>();
        for(var settlement:floor.settlements()) {
            Kind kind=switch(settlement.proposedKind()){case MORAINE_CONTROL->Kind.MORAINE;case DEBRIS_CONTROL->Kind.DEBRIS;default->Kind.UNKNOWN_DEPOSIT;};
            origins.put(settlement.id(),new Origin(kind,settlement.historyEvidence()));
        }
        return observe(water,origins,floor.inventory().sources());
    }
    private static Receipt observe(StagedMetreHydrology water,Map<String,Origin> origins,List<MetreErosionInventory.Source> sources) {
        if(water.parents().size()!=1)throw new IllegalArgumentException("One locally owned basin required for dam receipts");
        var dry=water.dry();var materials=water.finalBedMaterials().orElseThrow();
        var controls=new ArrayList<Control>();var missing=new ArrayList<String>();double added=0;
        var sourceById=new HashMap<String,MetreErosionInventory.Source>();sources.forEach(s->sourceById.put(s.resource().sourceId(),s));
        var debits=new HashMap<String,SpatialMetreMaterialLedger.DepositDebit>();materials.deposits().forEach(d->debits.put(d.id(),d));
        for(var solution:water.solutions()) {
            var seen=new HashSet<String>();
            double toe=solution.outletPath().isEmpty()?solution.spillLevel():materials.finalSurfaceY(dry,solution.outletPath().get(solution.outletPath().size()-1).x(),solution.outletPath().get(solution.outletPath().size()-1).z());
            for(var point:solution.outletPath()) {
                double bed=materials.finalSurfaceY(dry,point.x(),point.z());
                if(Double.compare(bed,solution.spillLevel())!=0||!seen.add(point.x()+"/"+point.z()))continue;
                var layers=materials.layersAt(point.x(),point.z());
                if(layers.isEmpty()) {controls.add(new Control(point.x(),point.z(),Kind.BEDROCK,"","",dry.lineage().orElseThrow().environment().fingerprint(),0,1e-10,20,0,toe));continue;}
                var layer=layers.get(layers.size()-1);var debit=debits.get(layer.depositId());
                var origin=origins.get(layer.depositId());Kind kind=origin==null?Kind.UNKNOWN_DEPOSIT:origin.kind();String history=origin==null?"":origin.history();
                var source=sourceById.get(layer.source().sourceId());
                if(debit==null||source==null||kind==Kind.UNKNOWN_DEPOSIT||debit.solidCubicMetres()>source.solidCubicMetres())missing.add("ACTUAL_DAM_TYPE_SOURCE_HISTORY_RECEIPT:"+layer.depositId());
                double porosity=debit==null?0:debit.voidFraction();
                double k=layer.sediment()==null?conductivity(layer.material())*(.5+porosity):layer.sediment().conductivityMPerS();
                double length=0;for(var cell:solution.outletPath())if(materials.layersAt(cell.x(),cell.z()).stream().anyMatch(l->l.depositId().equals(layer.depositId())))length++;
                length=Math.max(1,length);double conductance=k/length;
                controls.add(new Control(point.x(),point.z(),kind,layer.depositId(),layer.source().sourceId(),history,porosity,k,length,conductance,toe));
            }
            // Successive controls on one escape path are resistances in
            // series, not independently credited parallel one-metre dams.
            double resistance=0;var bodies=new HashSet<String>();for(var control:controls)if(control.conductance()>0&&bodies.add(control.depositId()))resistance+=1/control.conductance();
            if(resistance>0&&solution.waterLevel()>toe)added=1/resistance;
        }
        if(controls.isEmpty())missing.add("LOWEST_ESCAPE_CONTROL_NOT_OBSERVED");
        String fp=NaturalDigests.digest(VERSION,dry.witness().patchFingerprint(),materials.fingerprint(),controls.toString(),Double.toHexString(added),"Darcy:one-square-metre-path-area;series-bodies-once;length=actual-deposited-escape-path;declared-proxy");
        return new Receipt(dry.witness().patchFingerprint(),materials.fingerprint(),added,controls,missing,fp);
    }
    /** Combine active linear Darcy paths at their actual local receiving head.
     * Through-dam seepage never uses sea level as a fictitious dam toe. */
    public static com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget budget(Receipt receipt,double recharge,double floorConductance,double floorHead) {
        double total=floorConductance+receipt.addedConductance();
        double toe=receipt.controls().stream().filter(c->c.conductance()>0).mapToDouble(Control::receivingHead).findFirst().orElse(floorHead);
        double head=total==0?floorHead:(floorConductance*floorHead+receipt.addedConductance()*toe)/total;
        return new com.geolab.worldgen.v3.StaticBasinSolver.WaterBudget(recharge,total,head);
    }
    public static double conductivity(SpatialMetreMaterialLedger.DepositMaterial material) {
        return switch(material){case CLAY->1e-10;case COBBLESTONE->1e-4;case ANDESITE->1e-5;case COARSE_DIRT->1e-6;
            default->throw new IllegalArgumentException("Scientific sediment needs physical conductivity, not a vanilla block lookup");};
    }
    private RegionalLakeControls(){}
}
