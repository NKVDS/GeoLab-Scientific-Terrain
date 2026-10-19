package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** Real seeded V3 publication, independent parent conservation and negative
 * receiving/provenance cases. Does not certify game chunks or fluid ticks. */
public final class RegionalLakeContractsTest {
    private static int checks;
    public static void main(String[] args) {
        long seed=440088799599254137L;var region=new NaturalMetrePlanSource.RegionKey(0,0);var bounds=NaturalMetrePlanSource.support(region);
        var options=NaturalExtensionRegistry.regionalAlpineDefaults();check(options.isRegionalAlpineLake(),"new worlds choose V3");
        check(ScientificGenerationOptions.fromProfile(options.profile()).equals(options),"V3 saved profile roundtrip");
        var source=new RegionalAlpinePlanSource(options);var d=source.diagnose(seed,region);
        var report=Objects.requireNonNull(d.planningReport(),"staged regional planning report");
        check(report.staged()&&report.route().equals("regional-lake-materials-staged"),"V3 uses the typed staged route");
        check(report.trace().stream().noneMatch(t->t.kind()==com.geolab.worldgen.contract.PlanningWorkGraph.TraceKind.COMPONENT
                &&t.id().equals("regional-plan")),"staged route has no opaque regional-plan component");
        for(var id:List.of(RegionalRecipeCompiler.HISTORY,RegionalRecipeCompiler.SETTLED,
                RegionalRecipeCompiler.PARENT_WATER,RegionalRecipeCompiler.FINAL_DOMAINS,RegionalRecipeCompiler.FROZEN))
            check(report.trace().stream().filter(t->t.kind()==com.geolab.worldgen.contract.PlanningWorkGraph.TraceKind.COMPONENT
                    &&t.id().equals(id)).count()==1,"staged component executes exactly once: "+id);
        check(report.counts().activatedNodes()==8+options.enabled().size(),"staged activation includes only selected controls and five products");
        check(report.counts().executedNodes()==report.counts().activatedNodes(),"staged products execute once after admission");
        check(source.prepare(seed)==d.prepared(),"immutable prepared snapshot reused");
        check(d.selectedAudits().size()==8&&d.selectedAudits().values().stream().allMatch(RegionalTerrainValidator.Audit::accepted),"complete independently admitted physical-domain partition");
        check(!d.lakeClosures().isEmpty(),"real production seed must publish standing lake water");
        var compiled=d.prepared().frozen().compile(d.prepared().candidates());check(compiled.result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"approved production publication");
        var columns=NativeMetreColumnSource.bind(compiled.world(),compiled.contract(),compiled.provider(),compiled.bindings());
        long lakeColumns=0,blocks=0,rainColumns=0;double input=0,surface=0,ground=0;
        var owned=new HashSet<Long>();
        for(var r:d.lakeClosures()) {
            var g=d.prepared().candidates().stream().filter(r::binds).findFirst().orElseThrow();
            check(g.dry().bounds().width()==512&&g.dry().bounds().depth()==512,"physical process published whole across former storage strips");
            for(var rain:r.rain())check(owned.add(((long)rain.x()<<32)^(rain.z()&0xffffffffL)),"rainfall has one physical owner");
            rainColumns+=r.rain().size();input+=g.water().witness().netRecharge();surface+=r.surfaceDischarge();ground+=r.groundwaterDischarge();
            check(close(g.water().witness().netRecharge(),r.surfaceDischarge()+r.groundwaterDischarge()),"lake supply equals two received output phases");
            check(r.floorHead()==r.receiver().receivingHead()&&r.floorHead()!=g.dry().lineage().orElseThrow().environment().reference().seaLevelY(),"actual local floor drain instead of a sea-level dam toe");
            var b=g.dry().bounds();var wet=g.water().solution().waterCells();
            for(int i=wet.nextSetBit(0);i>=0;i=wet.nextSetBit(i+1)) {
                int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();var planned=g.water().stagedColumn(x,z);
                if(planned.waterFirstAirY().isEmpty())continue;var actual=columns.column(x,z);
                check(actual.waterFirstAirY().equals(planned.waterFirstAirY()),"approved native lake column matches solved final bed");lakeColumns++;blocks+=planned.waterFirstAirY().orElseThrow()-planned.solidTopY()-1;
            }
            reject(()->RegionalLakeClosure.inspect(g,null,RegionalLakeControls.observe(g.water(),null,List.of()),r.floorConductance()*2,r.receiver()),"stale floor conductance rejected");
            reject(()->RegionalLakeClosure.inspect(g,null,RegionalLakeControls.observe(g.water(),null,List.of()),r.floorConductance(),new RegionalLakeClosure.Receiver(r.receiver().boundary(),r.receiver().outside(),r.receiver().boundaryBed(),r.floorHead()+1)),"forged receiver head rejected");
        }
        check(lakeColumns>0&&blocks>0&&close(input,surface+ground),"actual standing water and conserved lake account");
        var original=RegionalParentDrainage.discover(seed,bounds);var refined=original.rebudget(d.lakeClosures());
        var reversed=new ArrayList<>(d.lakeClosures());Collections.reverse(reversed);
        check(refined.fingerprint().equals(original.rebudget(reversed).fingerprint()),"process request order does not change water accounting");
        var duplicates=new ArrayList<>(d.lakeClosures());duplicates.add(d.lakeClosures().getFirst());reject(()->original.rebudget(duplicates),"duplicate rainfall claim rejected");
        for(var r:d.lakeClosures()) {
            r.requireInternalReturn(original,bounds);
            reject(()->r.requireInternalReturn(original,new StagedMetrePatch.Bounds(r.receiver().boundary().x(),r.receiver().boundary().z(),1,1)),"cropped receiving interval cannot be certified");
        }
        int shared=0;
        var neighbour=RegionalParentDrainage.discover(seed,NaturalMetrePlanSource.support(new NaturalMetrePlanSource.RegionKey(0,-1)));
        for(var t:refined.transfers().values()) {
            var b=refined.physicalSupport(t);
            if(b.minX()<bounds.minX()||b.minZ()<bounds.minZ()||(long)b.minX()+b.width()>(long)bounds.minX()+bounds.width()||(long)b.minZ()+b.depth()>(long)bounds.minZ()+bounds.depth()) {
                check(t.equals(original.transfers().get(t.id())),"exact water and ancestry restored before publication boundaries: "+t+" original="+original.transfers().get(t.id()));
                if(neighbour.transfers().containsKey(t.id())){check(t.equals(neighbour.transfers().get(t.id())),"adjacent region sees the same physical transfer");shared++;}
            }
        }
        check(shared>0,"real shared boundary transfers exercised");
        double before=original.budgets().values().stream().mapToDouble(RegionalParentDrainage.NodeBudget::retainedCubicMetres).sum();
        double after=refined.budgets().values().stream().mapToDouble(RegionalParentDrainage.NodeBudget::retainedCubicMetres).sum();check(close(before,after),"complete parent inventory preserved after local drain return");
        exclusions(seed,region);
        System.out.println("REGIONAL_LAKE_CONTRACTS_OK checks="+checks+" lakes="+d.lakeClosures().size()+" lakeColumns="+lakeColumns+" lakeBlocks="+blocks+" rainColumns="+rainColumns+" qIn="+input+" qSurface="+surface+" qGround="+ground+" sharedBoundaryTransfers="+shared+" gameplay=false");
        d.withheld().forEach(System.out::println);
    }
    private static void exclusions(long seed,NaturalMetrePlanSource.RegionKey region) {
        for(boolean rivers:List.of(false,true)) {
            var selected=NaturalExtensionRegistry.options(rivers?Map.of("geolab:fluvial",ScientificGenerationOptions.ModuleSelection.defaults()):Map.of());
            var options=ScientificGenerationOptions.regionalAlpineLake(selected.naturalSelections(),selected.definitionsFingerprint());
            var d=new RegionalAlpinePlanSource(options).diagnose(seed,region);
            check(d.lakeClosures().isEmpty(),"disabled lakes allocate no rain or receiving receipts");
            check(d.prepared().candidates().stream().allMatch(g->rivers?g.water()!=null&&g.water().parents().isEmpty():g.water()==null&&g.dry().witness().removedCubicMetres()==0),"disabled modules do not manufacture ice, deposits or lakes");
            check(d.prepared().frozen().compile(d.prepared().candidates()).result().status()==ExhibitSelection.Status.FEASIBLE_FOR_POOL,"explicit exclusions still publish their scientifically supported topic");
        }
    }
    private static boolean close(double a,double b){return Math.abs(a-b)<=1e-8*Math.max(1e-12,Math.max(Math.abs(a),Math.abs(b)));}
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static void reject(Runnable action,String message){checks++;try{action.run();}catch(IllegalArgumentException|IllegalStateException expected){return;}throw new AssertionError(message);}
}
