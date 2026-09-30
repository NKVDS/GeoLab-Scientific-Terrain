package com.geolab.worldgen.v3;

import java.util.List;
import java.util.ArrayList;

/** Capacity-limited roundoff regression; not a whole-world infill acceptance. */
public final class AccommodationFillTest {
    private static int assertions;
    public static void main(String[] args){
        int accepted=0;
        for(int i=0;i<64;i++){
            double ceiling=112+i*.137;
            var body=AccommodationFill.propose("geolab:test/fill/"+i,"geolab:test/basin",AccommodationFill.Kind.BASIN,
                    0,0,.17,12,10,ceiling,0,30,(x,z)->100+.007*x*x,(x,z)->true);
            var source=new ScientificTerrainV3.Deposit("geolab:test/source",60,0,0,30,20,35,ScientificTerrainV3.Cover.ROCK);
            var candidate=new AccommodationFill.Candidate(body,source,ScientificTerrainV3.sampledVolume(source),
                    route(60,200,100));
            var result=AccommodationFill.compile(77,candidate,1,1).fill();
            check(result!=null,"capacity-limited fill accepted without roundtrip fraction overflow");accepted++;
            near(result.body().volume(),body.volume(),"full capacity preserved");
            near(result.bulkVolume(),result.body().volume(),"accepted budget matches geometry");
            near(result.solidVolume(),ScientificTerrainV3.sampledVolume(result.source()),"source scar matches solid budget");
            var partial=AccommodationFill.compile(77,candidate,1,1,.6);
            check(partial.fill()!=null,"finite historical partial episode can settle");
            near(partial.fill().bulkVolume(),result.bulkVolume()*.6,"episode completion limits actual geometry");
            near(partial.fill().solidVolume(),ScientificTerrainV3.sampledVolume(partial.fill().source()),"partial episode debits only actual source");
            near(partial.causal().events().getFirst().event().parameters().get("allocation_fraction"),.6,"private history input recorded in event");
            // Body intentionally owns a private lattice and has identity, not
            // value, equality. Compare the actual event, source and all columns.
            var repeated=AccommodationFill.compile(77,candidate,1,1,.6);
            check(partial.causal().events().getFirst().event().equals(repeated.causal().events().getFirst().event())
                    &&partial.fill().source().equals(repeated.fill().source())&&partial.fill().route().equals(repeated.fill().route()),"static history/source reproducible without game time");
            var support=partial.fill().body().bounds();
            for(int z=(int)support.minZ();z<=support.maxZ();z++)for(int x=(int)support.minX();x<=support.maxX();x++)
                check(Double.doubleToLongBits(partial.fill().body().addition(x,z))==Double.doubleToLongBits(repeated.fill().body().addition(x,z)),"all static fill columns bit-reproducible");
            check(AccommodationFill.compile(77,candidate,1,1,0).fill()==null,"zero completed transport cannot fabricate fill");
            for(int z=-12;z<=12;z++)for(int x=-14;x<=14;x++){
                double h=100+.007*x*x,addition=result.body().addition(x,z);
                check(addition>=0&&h+addition<=Math.max(h,ceiling)+1e-9,"integer column cannot exceed accommodation");
            }
            check(AccommodationFill.compile(77,candidate,0,1).fill()==null,"no source suitability gives no fill");
            check(AccommodationFill.compile(77,candidate,1,0).fill()==null,"unselected variant stays absent");
        }
        var b=AccommodationFill.propose("geolab:test/valid","geolab:test/parent",AccommodationFill.Kind.BASIN,0,0,0,12,10,120,0,30,(x,z)->100,(x,z)->true);
        var s=new ScientificTerrainV3.Deposit("geolab:test/source",60,0,0,30,20,35,ScientificTerrainV3.Cover.ROCK);
        double volume=ScientificTerrainV3.sampledVolume(s);
        invalid(()->new AccommodationFill.Point(Double.NaN,0,100));
        invalid(()->new AccommodationFill.Candidate(b,s,volume*2,route(60,200,100)));
        invalid(()->new AccommodationFill.Candidate(b,s,Double.NaN,route(60,200,100)));
        invalid(()->new AccommodationFill.Candidate(b,s,volume,List.of(new AccommodationFill.Point(60,0,200),new AccommodationFill.Point(30,0,150),new AccommodationFill.Point(0,0,100))));
        invalid(()->AccommodationFill.propose("geolab:test/bad","geolab:test/parent",AccommodationFill.Kind.BASIN,0,0,0,Double.NaN,10,120,0,30,(x,z)->100,(x,z)->true));
        invalid(()->AccommodationFill.propose("geolab:test/bad","geolab:test/parent",AccommodationFill.Kind.BASIN,0,0,0,12,10,120,0,30,(x,z)->Double.NaN,(x,z)->true));
        var candidate=new AccommodationFill.Candidate(b,s,volume,route(60,200,100));
        invalid(()->AccommodationFill.compile(77,candidate,1,1,Double.NaN));
        invalid(()->AccommodationFill.compile(77,candidate,1,1,1.01));
        for(int seed=0;seed<32;seed++)check(AccommodationFill.selected(seed,b.id(),1,.3)==(AccommodationFill.compile(seed,candidate,1,.3).fill()!=null),"cheap preselection is the exact same event draw");
        var uphill=new ArrayList<>(route(60,200,100));var old=uphill.get(30);uphill.set(30,new AccommodationFill.Point(old.x(),old.z(),uphill.get(29).height()+2));
        check(AccommodationFill.compile(77,new AccommodationFill.Candidate(b,s,volume,uphill),1,1).fill()==null,"one-block uphill barrier rejects transport");
        var tapered=AccommodationFill.proposeWeighted("geolab:test/taper","geolab:test/parent",AccommodationFill.Kind.TROUGH,0,0,0,32,24,110,0,20,
                (x,z)->100,(x,z)->{double t=Math.max(0,Math.min(1,(Math.abs(z)-5)/12));return t*t*(3-2*t);});
        for(int x=-20;x<=20;x++)for(int z=-5;z<=5;z++)near(tapered.addition(x,z),0,"reserved channel stays unfilled");
        check(tapered.addition(0,6)>0&&tapered.addition(0,6)<.3,"channel margin starts thin instead of a vertical strip");
        check(tapered.addition(0,10)>tapered.addition(0,6),"channel apron thickens smoothly outward");
        invalid(()->AccommodationFill.proposeWeighted("geolab:test/bad","geolab:test/parent",AccommodationFill.Kind.TROUGH,0,0,0,12,10,120,0,30,(x,z)->100,(x,z)->1.1));
        System.out.println("ACCOMMODATION_FILL_TEST_OK assertions="+assertions+" capacity_cases="+accepted);
    }
    private static List<AccommodationFill.Point> route(int distance,double start,double end){var r=new ArrayList<AccommodationFill.Point>();for(int i=0;i<=distance;i++)r.add(new AccommodationFill.Point(distance-i,0,start+(end-start)*i/distance));return r;}
    private static void invalid(Runnable r){boolean caught=false;try{r.run();}catch(IllegalArgumentException e){caught=true;}check(caught,"invalid input rejected");}
    private static void near(double a,double b,String why){check(Math.abs(a-b)<=1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),why);}
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
