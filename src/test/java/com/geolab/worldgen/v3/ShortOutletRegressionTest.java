package com.geolab.worldgen.v3;

/** Full production atlas, not a finite fixture: the reported 0% world-load crash. */
public final class ShortOutletRegressionTest {
    public static void main(String[] args){
        long seed=-831572445785207772L;
        int independentFloors=0;
        for(String profile:new String[]{"typical_landscape","horn_peak","u_valley","talus_rock_glacier","ridge_labyrinth","cirque_lake"}){
            var model=new ScientificTerrainV3(seed,profile);
            var site=model.site(1,-1);
            var cut=site.cuts().stream().filter(c->c.id().equals("geolab:site/1/-1/cut/0")).findFirst().orElseThrow();
            var outlet=site.outlets().stream().filter(o->o.x0()==cut.x()&&o.z0()==cut.z()).findFirst().orElseThrow();
            double span=Math.hypot(outlet.x1()-outlet.x0(),outlet.z1()-outlet.z0());
            check(Math.abs(span-.711295306974)<1e-9,"original failing inherited route");
            for(var kind:Overdeepening.Kind.values()){
                var candidate=Overdeepening.candidateIfApplicable(cut.id()+"/overdeepening",cut,outlet,kind,
                        site.conditions().ancientIce(),site.conditions().rockResistance(),
                        (x,z)->{throw new AssertionError("ineligible source sampled host");});
                check(candidate.isEmpty(),"all three morphologies are inapplicable");
            }
            var plan=model.overdeepenings(1,-1);
            check(plan.basins().stream().noneMatch(b->b.shape().parent().id().equals(cut.id())),"no unsupported excavation");
            check(plan==model.overdeepenings(1,-1),"absence cached normally");
            check(model.site(1,-1).cuts().contains(cut)&&model.site(1,-1).outlets().contains(outlet),"base parent and route preserved");
            var material=model.materials(1,-1);
            if(material.erosion().iceSupply()>0){
                var floor=material.bedHistories().stream().flatMap(p->p.snapshot().stream())
                        .filter(h->h.cut().id().equals(cut.id())).findFirst().orElseThrow();
                check(floor.cut().equals(cut)&&floor.frame().x()==cut.x()&&floor.frame().z()==cut.z(),"short route does not disqualify an independently supported glacial floor");
                independentFloors++;
                System.out.printf("SHORT_OUTLET_FLOOR_CONTEXT_OK profile=%s id=%s original_span=%.12f%n",profile,floor.id(),span);
            }
            // Exercise the downstream chunk-facing path, including material and lake planning.
            int cx=(int)Math.round(cut.x()),cz=(int)Math.round(cut.z());
            for(int[] delta:new int[][]{{0,0},{-1,0},{1,0},{0,-1},{0,1}}){
                var column=model.sample(cx+delta[0],cz+delta[1]);
                check(Double.isFinite(column.surface()),"ordinary final column still generated");
            }
            System.out.printf("SHORT_OUTLET_PROFILE_OK profile=%s seed=%d owner=1,-1 span=%.12f final_columns=5%n",profile,seed,span);
        }
        check(independentFloors>0,"reported short-flow seed exercises independent floor ancestry");
        System.out.println("SHORT_OUTLET_REGRESSION_TEST_OK profiles=6 kinds=3 full_production_atlas=true independent_floor_contexts="+independentFloors);
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
}
