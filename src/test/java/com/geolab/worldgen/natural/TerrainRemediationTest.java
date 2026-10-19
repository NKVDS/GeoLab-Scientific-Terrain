package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.metre.PlanningIntegerFieldMemo;
import com.geolab.client.model.ScientificTerrainSelectionModel;
import java.util.*;

/** Numeric inherited-field and bounded routing checks, not gameplay acceptance. */
public final class TerrainRemediationTest {
    private static int checks;
    public static void main(String[] args) {
        profile();route();relief();parent();riverMemo();
        System.out.println("TERRAIN_REMEDIATION_OK checks="+checks);
    }
    private static void profile() {
        var defaults=NaturalExtensionRegistry.defaults();
        var old=ScientificGenerationOptions.regionalAlpineDedicatedRocks(defaults.naturalSelections(),defaults.definitionsFingerprint());
        var next=ScientificGenerationOptions.regionalAlpineRemediation(defaults.naturalSelections(),defaults.definitionsFingerprint());
        check(!old.isTerrainRemediation()&&next.usesDedicatedRocks()&&next.isRegionalAlpineMaterials(),"explicit new model");
        check(!old.fingerprint().equals(next.fingerprint()),"distinct saved identity");
        check(ScientificGenerationOptions.fromProfile(old.profile()).equals(old),"old codec retains old model");
        check(ScientificGenerationOptions.fromProfile(next.profile()).equals(next),"new codec");
        var model=new ScientificTerrainSelectionModel(old,NaturalExtensionRegistry.registry(),defaults.naturalSelections());
        var draft=model.copy();draft.setTerrainRemediation(true);
        check(!model.options().isTerrainRemediation(),"cancel isolates parent");
        draft.setNaturalEnabled("geolab:lakes",false);
        check(draft.options().isTerrainRemediation(),"module toggle preserves layout");
        draft.setSelection("geolab:fluvial",ScientificGenerationOptions.ModuleSelection.defaults());
        check(draft.options().isTerrainRemediation(),"parameter edit preserves layout");
        draft.setTerrainRemediation(false);check(draft.options().usesDedicatedRocks()&&!draft.options().isTerrainRemediation(),"explicit revert");
    }
    private static void route() {
        var b=new StagedMetrePatch.Bounds(-4,-5,9,11);
        var path=DownhillMetreRoute.survey(b,new Point(-3,-3),new Point(3,3),p->100-p.x()-2*p.z());
        check(path.get(0).equals(new Point(-3,-3))&&path.getLast().equals(new Point(3,3)),"same account endpoints");
        var seen=new HashSet<Point>();
        for(int i=0;i<path.size();i++) {
            Point p=path.get(i);check(seen.add(p),"acyclic path");
            if(i>0){Point a=path.get(i-1);check(Math.abs(p.x()-a.x())+Math.abs(p.z()-a.z())==1,"D4");check(100-a.x()-2*a.z()>100-p.x()-2*p.z(),"strict actual descent");}
        }
        var bent=List.of(new Point(-2,0),new Point(-2,1),new Point(-1,1),new Point(0,1),new Point(1,1),new Point(2,1),new Point(2,0));
        var found=DownhillMetreRoute.survey(new StagedMetrePatch.Bounds(-3,-1,7,4),bent.getFirst(),bent.getLast(),p->{int k=bent.indexOf(p);return k<0?200:100-k;});
        check(found.equals(bent),"natural low corridor is not straight accounting edge");
        rejects(()->DownhillMetreRoute.survey(b,new Point(-3,-3),new Point(3,3),p->0),"flat receiver withheld");
        rejects(()->DownhillMetreRoute.survey(b,new Point(-3,-3),new Point(3,3),p->Double.NaN),"nonfinite refused");
        rejects(()->DownhillMetreRoute.survey(new StagedMetrePatch.Bounds(0,0,200,200),new Point(0,0),new Point(1,0),p->-p.x()),"work budget refused");
    }
    private static void relief() {
        double oldSum=0,newSum=0;
        for(long seed=73;seed<=76;seed++) {
            var old=new NaturalTerrainField(seed);var next=new NaturalTerrainField(seed,true,true);
            check(!old.fingerprint().equals(next.fingerprint()),"field identity includes layout");
            for(int size:new int[]{512,1024,4096}) {
                double oldMin=Double.POSITIVE_INFINITY,oldMax=Double.NEGATIVE_INFINITY;
                double nextMin=oldMin,nextMax=oldMax,maxSlope=0;
                for(int z=-size/2;z<=size/2;z+=32)for(int x=-size/2;x<=size/2;x+=32){
                    double a=old.height(x,z),c=next.height(x,z);
                    oldMin=Math.min(oldMin,a);oldMax=Math.max(oldMax,a);nextMin=Math.min(nextMin,c);nextMax=Math.max(nextMax,c);
                    var gradient=next.gradient(x,z);maxSlope=Math.max(maxSlope,Math.hypot(gradient.x(),gradient.z()));
                    check(Math.abs(c-(next.at(x,z).groundAltitudeMetres()-1024))<1e-9,"visible height and controls agree");
                }
                System.out.println("TERRAIN_RELIEF seed="+seed+" span_m="+size+" legacy_relief_m="+(oldMax-oldMin)+" candidate_relief_m="+(nextMax-nextMin)+" candidate_max_slope="+maxSlope);
                if(size==512){oldSum+=oldMax-oldMin;newSum+=nextMax-nextMin;}
            }
            for(double x:new double[]{-2048.0001,-1024,-.0001,0,1024,2048}) {
                double z=-333.25,epsilon=.001;var g=next.gradient(x,z);
                check(Math.abs(g.x()-(next.height(x+epsilon,z)-next.height(x-epsilon,z))/(2*epsilon))<1e-6,"analytic continuous gradient");
                check(Math.abs(next.height(x+epsilon,z)-next.height(x-epsilon,z))<.01,"no publication-boundary jump");
            }
        }
        check(newSum>oldSum*1.5,"survey aggregate local relief improves, not merely absolute altitude");
    }
    private static void parent() {
        var bounds=new StagedMetrePatch.Bounds(-32,-32,64,64);
        var d=RegionalParentDrainage.discover(73,bounds,true,true);
        var host=new NaturalTerrainField(73,true,true);
        for(int z=-128;z<=128;z+=8)for(int x=-128;x<=128;x+=8)
            check(Double.doubleToRawLongBits(d.height(x,z))==Double.doubleToRawLongBits((host.height(x,z)+1024)-1024),"no accounting-edge excavation");
        int admitted=0,withheld=0,curved=0;
        for(var transfer:d.intersecting(bounds))try {
            var path=d.route(transfer);admitted++;if(path.size()>129)curved++;
            check(path.getFirst().equals(new Point((int)transfer.upstream().xMetres(128),(int)transfer.upstream().zMetres(128))),"upstream retained");
            for(int k=1;k<path.size();k++)check(d.height(path.get(k-1).x(),path.get(k-1).z())>d.height(path.get(k).x(),path.get(k).z()),"parent route descent");
        }catch(IllegalStateException unknown){withheld++;}
        System.out.println("TERRAIN_ROUTE_SURVEY seed=73 transfers="+d.transfers().size()+" local_admitted="+admitted+" local_withheld="+withheld+" local_curved="+curved+" water_approval=false");
    }
    private static void riverMemo() {
        String integer=System.getProperty("geolab.experimentalPlanningIntegerMemo");
        String river=System.getProperty("geolab.planningRiverMemo");
        int solved=0,withheld=0;
        try {
            System.setProperty("geolab.experimentalPlanningIntegerMemo","true");
            var bounds=new StagedMetrePatch.Bounds(-32,-32,64,64);
            for(boolean remediation:new boolean[]{false,true}) {
            var d=RegionalParentDrainage.discover(73,bounds,true,remediation);
            int compared=0;
            for(var transfer:d.transfers().values().stream().filter(t->t.upstreamDischarge()>0)
                    .sorted(Comparator.comparingDouble(t->d.height(t.upstream().xMetres(128),t.upstream().zMetres(128)))).toList()) {
                System.setProperty("geolab.planningRiverMemo","false");
                com.geolab.worldgen.metre.MetreSurfaceFlowCompiler.Result off=null;
                String refused=null;
                try{off=d.compile(transfer);}catch(IllegalArgumentException|IllegalStateException unknown){refused=unknown.getClass().getName()+":"+unknown.getMessage();}
                System.setProperty("geolab.planningRiverMemo","true");
                if(refused!=null) {
                    String onRefused=null;
                    try{d.compile(transfer);}catch(IllegalArgumentException|IllegalStateException unknown){onRefused=unknown.getClass().getName()+":"+unknown.getMessage();}
                    check(refused.equals(onRefused),"same UNKNOWN outcome");withheld++;
                    System.out.println("RIVER_MEMO_WITHHELD remediation="+remediation+" reason="+refused);
                } else {
                    var on=d.compile(transfer);
                    check(d.verifies(off)&&d.verifies(on),"both preserve parent receipts and conservation");
                    check(off.fingerprint().equals(on.fingerprint()),"same flow identity");
                    check(off.dry().witness().equals(on.dry().witness()),"same host witness");
                    check(off.materials().fingerprint().equals(on.materials().fingerprint()),"same material ledger");
                    check(off.reaches().equals(on.reaches()),"same route, supply and delivery");
                    var b=off.dry().bounds();
                    check(b.equals(on.dry().bounds()),"same support");
                    for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++) {
                        var p=new Point(x,z);
                        check(off.firstAir(x,z)==on.firstAir(x,z),"same first air");
                        check(Double.doubleToRawLongBits(off.head(p))==Double.doubleToRawLongBits(on.head(p)),"same head raw bits");
                        check(Double.doubleToRawLongBits(off.energyHead(p))==Double.doubleToRawLongBits(on.energyHead(p)),"same energy raw bits");
                        check(off.visibleColumn(x,z).equals(on.visibleColumn(x,z)),"same visible water");
                    }
                    solved++;
                }
                check(PlanningIntegerFieldMemo.globalRetainedBytes()==0&&PlanningIntegerFieldMemo.globalActiveScopes()==0,"river scope released");
                if(++compared>=7)break;
            }
            check(compared>0,"nonvacuous transfer comparison for each layout");
            }
            check(solved>0,"nonvacuous successful river comparison");
            System.out.println("RIVER_MEMO_EQUIVALENCE solved="+solved+" withheld="+withheld);
        } finally {
            if(integer==null)System.clearProperty("geolab.experimentalPlanningIntegerMemo");else System.setProperty("geolab.experimentalPlanningIntegerMemo",integer);
            if(river==null)System.clearProperty("geolab.planningRiverMemo");else System.setProperty("geolab.planningRiverMemo",river);
        }
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void rejects(Runnable work,String message){boolean failed=false;try{work.run();}catch(IllegalArgumentException|IllegalStateException expected){failed=true;}check(failed,message);}
}
