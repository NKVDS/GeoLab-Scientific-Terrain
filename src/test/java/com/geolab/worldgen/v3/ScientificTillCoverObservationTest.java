package com.geolab.worldgen.v3;

import java.util.HashMap;
import java.util.Map;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Full production atlas; final model substrate evidence, not actual MC blocks. */
public final class ScientificTillCoverObservationTest {
    private static int checks;
    public static void main(String[] args){
        long started=System.nanoTime();var model=new ScientificTerrainV3(19870423L,"typical_landscape");
        int observed=0,visible=0,columns=0;Map<String,Integer> labels=new HashMap<>();
        var published=new java.util.ArrayList<NearestLandformSearch.Target>();
        for(int[] owner:new int[][]{{-1,-1},{1,0},{0,1},{1,1}}){
            int rx=owner[0],rz=owner[1];var material=model.materials(rx,rz);double balance=material.ledger().residual();
            var readings=model.observeTillCovers(rx,rz);check(readings==model.observeTillCovers(rx,rz),"immutable observation cache reused");
            var targets=model.targets(rx,rz);
            for(var compiled:readings){
                var o=compiled.observation();observed++;columns+=o.sampledColumns();
                check(compiled.causal().events().size()==1,"cover has an atomic final observation event");
                var body=material.deposits().stream().filter(d->d.id().equals(o.id())).findFirst().orElseThrow();
                check(body.shape()==DepositShape.TILL_COVER,"not a ridge reclassified by appearance");
                check(o.status()!=TillCoverObservation.Status.BUDGET_EXHAUSTED,"production body fits exact survey budget");
                var indexed=targets.stream().filter(t->t.id().equals(o.id())).toList();
                if(!o.visible()){check(indexed.isEmpty(),"invisible remnant not advertised through generic fallback");continue;}
                visible++;check(indexed.size()==1,"visible cover indexed exactly once");var t=indexed.getFirst();
                published.add(t);
                check(t.labels().equals(o.labels())&&t.x()==o.x()&&t.z()==o.z(),"target uses measured facets and anchor");
                var actual=model.sample(o.x(),o.z());int top=(int)Math.floor(actual.surface());
                check(!actual.wet()&&!actual.materials().isEmpty(),"anchor is dry final material");
                var layer=actual.materials().getLast();
                check(layer.sourceId().equals(o.id())&&layer.cover()==Cover.TILL&&layer.maxY()==top,"exact body owns final top layer");
                check(actual.passages().stream().noneMatch(p->p.minY()<=top&&p.maxY()>=top),"anchor not removed by explicit opening");
                check(body.addition(o.x(),o.z())>0,"anchor inside actual retained material");
                if(o.thick())check(layer.maxY()-layer.minY()+1>=3,"thick-cover anchor on its measured thick core");
                for(String label:o.labels())labels.merge(label,1,Integer::sum);
                System.out.printf("TILL_COVER_OBSERVED id=%s visible=%d patches=%d max_depth=%d thick_columns=%d sampled=%d labels=%s%n",
                        o.id(),o.exposedColumns(),o.significantPatches(),o.maxThickness(),o.thickColumns(),o.sampledColumns(),o.labels());
            }
            check(material==model.materials(rx,rz)&&balance==material.ledger().residual(),"observation cannot change accepted materials or debit");
        }
        check(observed>=4&&visible>0&&columns>0,"production coverage, not empty passing test");
        for(String tag:new String[]{"geolab:till_cover","geolab:thin_till_cover","geolab:patchy_till_cover","geolab:thick_till_cover"})
            check(labels.getOrDefault(tag,0)>0,"fixed production domain has real observed tag: "+tag);
        // Zero-distance witness: no unseen positive-distance target could be
        // nearer. This tests new tags through the existing search API, not a
        // claim about an incomplete fixture's nearest result from arbitrary x/z.
        var search=new NearestLandformSearch(768);
        for(var t:published)for(String tag:t.labels()){
            var result=search.search(new NearestLandformSearch.Query(t.x(),t.z(),32,tag,16),
                    cell->published.stream().filter(v->search.index(v.x(),v.z()).equals(cell)).toList());
            check(result.status()==NearestLandformSearch.Status.FOUND&&result.distance()==0&&result.target().orElseThrow().id().equals(t.id()),
                    "measured cover tag has an exact zero-distance nearest witness");
        }
        var reordered=new ScientificTerrainV3(19870423L,"typical_landscape");
        reordered.materials(2,1);reordered.materials(0,-1);reordered.materials(1,0);
        var a=model.observeTillCovers(1,0).stream().map(TillCoverObservation.Compiled::observation).toList();
        var b=reordered.observeTillCovers(1,0).stream().map(TillCoverObservation.Compiled::observation).toList();
        check(a.equals(b),"final observations independent of neighboring material-plan load order");
        System.out.printf("SCIENTIFIC_TILL_COVER_OBSERVATION_TEST_OK checks=%d bodies=%d visible=%d columns=%d labels=%s elapsed_ms=%.1f blocks_tested=false%n",
                checks,observed,visible,columns,labels,(System.nanoTime()-started)/1e6);
    }
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
