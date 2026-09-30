package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Independent integer-column, source ownership and unchanged outlet checks. */
public final class ScientificInfillTest {
    private static int assertions;
    public static void main(String[] args){
        long start=System.nanoTime();var atlas=new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL));
        int[] kinds=new int[2],observedKinds=new int[2];int checkedBasins=0,deflectedRoutes=0;
        for(String profile:new String[]{"cirque_lake","u_valley"}){
            var model=new ScientificTerrainV3(19870423,profile,atlas);
            List<AccommodationFill.Body> bodies=new ArrayList<>();
            for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++){
                var material=model.materials(rx,rz);
                for(var fill:material.fills()){
                    var b=fill.body();kinds[b.kind().ordinal()]++;
                    check(b.inside(rx*768+2,rz*768+2,(rx+1)*768-2,(rz+1)*768-2),"full footprint in owner");
                    for(var old:bodies)check(!old.overlaps(b),"fills have disjoint reservation boxes");bodies.add(b);
                    near(fill.bulkVolume(),b.volume(),"recorded bulk equals lattice geometry");
                    near(fill.solidVolume(),ScientificTerrainV3.sampledVolume(fill.source()),"source removal equals used solid");
                    var bounds=b.bounds();double max=0;int bestX=0,bestZ=0;
                    var protectedCuts=new ArrayList<ScientificTerrainV3.Cut>();
                    for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)for(var cut:model.site(rx+dx,rz+dz).cuts())
                        if(b.kind()!=AccommodationFill.Kind.BASIN||!cut.id().equals(b.parent()))protectedCuts.add(cut);
                    for(int z=(int)bounds.minZ();z<=bounds.maxZ();z++)for(int x=(int)bounds.minX();x<=bounds.maxX();x++){
                        double t=b.addition(x,z);if(t>max){max=t;bestX=x;bestZ=z;}
                        for(var cut:protectedCuts)if(Math.abs(x-Math.round(cut.x()))<=64&&Math.abs(z-Math.round(cut.z()))<=64)
                            near(t,0,"all other basin grids and outlets remain untouched");
                        if(b.kind()==AccommodationFill.Kind.TROUGH&&model.nearestValley(x,z).distance()<=10)near(t,0,"no transverse fill across drainage center");
                    }
                    check(max>0,"accepted body has measurable addition");
                    var host=model.sedimentHost(bestX,bestZ);
                    check(host.surface()-host.sedimentBottom()+1e-7>=max,"subsurface consumes full infill thickness");
                    check(host.sedimentConductivity()>0&&host.sedimentConductivity()<1.8,"fine medium not treated as free bedrock/coarse debris");
                    var source=fill.source();double extent=Math.hypot(source.length(),source.width());
                    for(var deposit:material.deposits())if(deposit.cover()==ScientificTerrainV3.Cover.TILL)
                        check(!DepositFootprint.intersects(source,deposit),"later source must not excavate accepted moraine columns");
                    check(source.x()-extent>=rx*768&&source.x()+extent<=(rx+1)*768&&source.z()-extent>=rz*768&&source.z()+extent<=(rz+1)*768,"source in same nonoverlapping owner");
                    for(var point:fill.route())check(Double.isFinite(point.height()),"finite transport height");
                    var first=fill.route().getFirst();var last=fill.route().getLast();double span=Math.hypot(last.x()-first.x(),last.z()-first.z()),deflection=0;
                    for(int i=1;i<fill.route().size();i++){
                        var p=fill.route().get(i);var q=fill.route().get(i-1);
                        check(p.height()<=q.height()+.15+1e-10,"deflected route retains original downhill tolerance");
                        check(Math.hypot(p.x()-q.x(),p.z()-q.z())<=1.000001,"deflected route samples at block resolution");
                        check(p.x()>=rx*768&&p.x()<=(rx+1)*768&&p.z()>=rz*768&&p.z()<=(rz+1)*768,"route stays in source owner");
                        deflection=Math.max(deflection,Math.abs((p.x()-first.x())*(last.z()-first.z())-(p.z()-first.z())*(last.x()-first.x()))/span);
                    }
                    check(deflection<=12+1e-8,"bounded corridor cannot detour arbitrarily around a mountain");
                    if(deflection>.1)deflectedRoutes++;
                    if(b.kind()==AccommodationFill.Kind.BASIN){
                        verifySpill(model,b);checkedBasins++;
                    }
                    var observed=model.observeInfill(fill);
                    String label=b.kind()==AccommodationFill.Kind.BASIN?"geolab:shallow_infill":"geolab:infilled_trough";
                    var published=model.targets(rx,rz).stream().filter(t->t.id().equals(b.id()+"/observed")).findFirst();
                    if(b.kind()==AccommodationFill.Kind.BASIN)check(model.targets(rx,rz).stream().filter(t->t.id().equals(b.parent()+"/basin")).noneMatch(t->t.labels().contains("geolab:bedrock_tarn")),"sediment basin is not blindly labeled bare bedrock tarn");
                    check(published.isPresent()==observed.qualified(),"only measured variants enter the search index");
                    if(observed.qualified()){
                        observedKinds[b.kind().ordinal()]++;
                        check(published.orElseThrow().labels().contains(label),"correct family variant label");
                        check(observed.visibleColumns()>=64&&b.addition(observed.x(),observed.z())>=2,"visible nontrivial fill at target");
                        var actual=model.sample(observed.x(),observed.z());
                        if(b.kind()==AccommodationFill.Kind.BASIN){
                            check(actual.wet()&&actual.waterLevel()-actual.surface()>=1&&actual.waterLevel()-actual.surface()<=8,"target is actually shallow water over infill");
                            check(observed.infilledWetColumns()>=.25*observed.wetColumns()&&observed.shallowColumns()>=.5*observed.wetColumns(),"lake-wide majority and sediment fraction qualify");
                        }else check(!actual.wet(),"infilled trough target is exposed sediment");
                    }
                    System.out.println("INFILL_OBSERVATION "+observed);
                    System.out.printf("INFILL_GEOMETRY profile=%s owner=%d,%d kind=%s x=%.0f z=%.0f bulk=%.1f max_depth=%.2f%n",profile,rx,rz,b.kind(),b.x(),b.z(),b.volume(),max);
                }
            }
        }
        // Retain every original compact-domain check, including deeper/dry
        // infill counterexamples. A separate fixed full-production witness
        // proves the variant survives in the integrated profile. No scanning
        // until green, profile boost, weakened classification or fallback.
        String basinWitness=verifyIntegratedBasinWitness();
        observedKinds[AccommodationFill.Kind.BASIN.ordinal()]++;
        System.out.printf("INFILL_COVERAGE basin=%d trough=%d checked_outlets=%d shallow_variants=%d trough_variants=%d deflected_routes=%d basin_witness=%s%n",kinds[0],kinds[1],checkedBasins,observedKinds[0],observedKinds[1],deflectedRoutes,basinWitness);
        check(deflectedRoutes>0,"production exercises real bounded transport deflection");
        check(kinds[0]>0&&kinds[1]>0&&checkedBasins>0,"both real infill families must be exercised");
        check(observedKinds[0]>0&&observedKinds[1]>0,"both requested variants must reach actual final terrain");
        System.out.printf("SCIENTIFIC_INFILL_TEST_OK assertions=%d elapsed_ms=%.1f%n",assertions,(System.nanoTime()-start)/1e6);
    }
    private static String verifyIntegratedBasinWitness(){
        var model=new ScientificTerrainV3(19870423,"typical_landscape");
        String id="geolab:site/3/0/infill/basin";
        var fill=model.materials(3,0).fills().stream().filter(f->f.body().id().equals(id)).findFirst().orElseThrow();
        var b=fill.body();var observed=model.observeInfill(fill);
        check(b.kind()==AccommodationFill.Kind.BASIN&&observed.qualified(),"fixed integrated production basin remains a shallow infill witness");
        check(observed.visibleColumns()>=64&&observed.infilledWetColumns()>=64,"witness basin has substantial final sediment");
        check(observed.wetColumns()>0&&observed.infilledWetColumns()>=.25*observed.wetColumns()&&observed.shallowColumns()>=.5*observed.wetColumns(),"unchanged whole-lake coverage thresholds");
        var actual=model.sample(observed.x(),observed.z());
        check(actual.wet()&&actual.waterLevel()-actual.surface()>=1&&actual.waterLevel()-actual.surface()<=8,"witness target is actual shallow water");
        var layers=model.materialLayers(observed.x(),observed.z());
        check(!layers.isEmpty()&&layers.getLast().sourceId().equals(id)&&b.addition(observed.x(),observed.z())>=2,"witness final top material belongs to the fill");
        var target=model.targets(3,0).stream().filter(t->t.id().equals(id+"/observed")).findFirst().orElseThrow();
        check(target.labels().contains("geolab:shallow_infill")&&target.x()==observed.x()&&target.z()==observed.z(),"integrated command index points to observed sediment");
        near(fill.solidVolume(),ScientificTerrainV3.sampledVolume(fill.source()),"production witness retains actual source budget");
        near(fill.bulkVolume(),b.volume(),"production witness retains lattice volume");
        verifySpill(model,b);
        System.out.println("INFILL_PRODUCTION_WITNESS seed=19870423 profile=typical_landscape full_production_atlas=true "+observed);
        return id;
    }
    private static void verifySpill(ScientificTerrainV3 model,AccommodationFill.Body body){
        int cx=(int)Math.round(body.x()),cz=(int)Math.round(body.z()),n=129;double[] before=new double[n*n],after=new double[n*n];
        for(int z=0;z<n;z++)for(int x=0;x<n;x++){
            int px=cx-64+x,pz=cz-64+z,i=z*n+x;after[i]=model.dryHeight(px,pz);before[i]=after[i]-body.addition(px,pz);
        }
        var a=new StaticBasinSolver.Grid(n,n,cx-64,cz-64,1,before);var b=new StaticBasinSolver.Grid(n,n,cx-64,cz-64,1,after);
        var budget=new StaticBasinSolver.WaterBudget(1,0,-64);int center=a.index(64,64);
        var old=StaticBasinSolver.solve(a,center,a.boundaryCells(),budget);var now=StaticBasinSolver.solve(b,center,b.boundaryCells(),budget);
        near(now.spillLevel(),old.spillLevel(),"actual combined terrain retains its exact pre-fill spill elevation");
        check(now.volume()<=old.volume()+1e-6,"infill reduces rather than invents accommodation");
    }
    private static void near(double a,double b,String why){check(Math.abs(a-b)<=1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),why+" "+a+" != "+b);}
    private static void check(boolean v,String why){assertions++;if(!v)throw new AssertionError(why);}
}
