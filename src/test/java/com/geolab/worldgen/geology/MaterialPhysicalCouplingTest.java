package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.*;
import java.util.*;

/** Independent interval work budget and final-surface runoff, not gameplay proof. */
public final class MaterialPhysicalCouplingTest {
    private static int checks;
    private static void check(boolean c,String why){checks++;if(!c)throw new AssertionError(why);}
    public static void main(String[] args){
        long seed=84;var field=new GeologicalField(seed,GeologicalField.Mode.SEDIMENTARY_STRUCTURE);
        var bounds=new StagedMetrePatch.Bounds(0,0,256,16);
        MetreRegionalEnvironment.ContinuousFields fields=new MetreRegionalEnvironment.ContinuousFields(){
            public Optional<GeologicalField> geology(){return Optional.of(field);}
            public MetreRegionalEnvironment.Control at(double x,double z){return new MetreRegionalEnvironment.Control(3024,.9,.2,0,.9,0,0,6,.006,1e-8,.7,0);}
        };
        var grid=new MetreRegionalEnvironment.Grid(-16,-16,19,4,16);var controls=new ArrayList<MetreRegionalEnvironment.Control>();
        for(int i=0;i<76;i++)controls.add(fields.at(0,0));
        var common=MetreRegionalEnvironment.freezeContinuous(seed,"work-interval",field.fingerprint(),MetreRegionalEnvironment.Reference.scientific(),grid,controls,100,fields);
        // At integer Y=2000 the exposed interval is [200,2000): units are
        // independently returned by the frozen geological column, not the work stepper.
        var spans=field.column(100,0,200,1999);double specific=50000,total=0;
        for(var span:spans)total+=((long)span.maxY()-span.minY()+1)*specific*(1+span.material().properties().resistance());
        check(spans.stream().map(s->s.material().unitId()).distinct().count()>1,"Work fixture misses a rock interface");
        double supply=total*.6,remaining=supply,expected=0;
        for(int i=spans.size()-1;i>=0;i--){
            var span=spans.get(i);double length=(long)span.maxY()-span.minY()+1,cost=specific*(1+span.material().properties().resistance());
            double depth=Math.min(length,remaining/cost);expected+=depth;remaining-=depth*cost;if(depth<length)break;
        }
        var cut=GeologicalErosion.spend(common,100,0,2000,supply,specific,1800);
        check(Math.abs(cut.depthMetres()-expected)<1e-8,"Cut ignores the reached layer resistance");
        check(Math.abs(cut.spentJPerM2()+cut.unspentJPerM2()-supply)<1e-6,"Work supply is not closed");
        var bounded=GeologicalErosion.spend(common,100,0,2000,total*1.5,specific,1800);
        check(Math.abs(bounded.depthMetres()-1800)<1e-8&&Math.abs(bounded.unspentJPerM2()-total*.5)<.001,"Extent limit converts spare work into unsupported erosion");
        var dry=common.hostPatch(bounds,4096);
        var materials=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("geolab:geological-substrate",field.fingerprint(),4096,4096)));
        var properties=field.sample(100.5,2000.5,.5).properties();double permeability=Math.min(1,properties.conductivityMPerS()/1e-7);
        double q=MaterialRunoff.discharge(dry,materials,100,0),expectedQ=1e-8*.7*(1-.5*permeability);
        check(Math.abs(q-expectedQ)<1e-18,"Runoff uses an inherited surface proxy after geology changes");
        check(Math.abs(q-1e-8*.7*(1-.5*.9))>1e-12,"Runoff fixture fails to distinguish actual and inherited material");
        check(materials.seasonalSummary().orElseThrow().snowColumns()==0,"Warm event has snow beneath rain");
        System.out.println("MATERIAL_PHYSICAL_COUPLING_OK checks="+checks+" rockIntervals="+spans.size()+" workJPerM2="+supply+" finalRainQ="+q+" actual_game=false");
    }
}
