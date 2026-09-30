package com.geolab.worldgen.exhibit;
import com.geolab.worldgen.AlpineRegionPlanner;
import java.util.List;
public final class AlpineExhibitCandidateFactoryTest {
  private static int assertions;
  public static void main(String[] args) {
    WorldRecipe recipe = new WorldRecipe(1,991L,"alpine/1","modules","criteria/1","partition/1","parent",-2048,6144,1,1000,100000,List.of(new WorldRecipe.DomainSpec("bare-rock",10)));
    AlpineRegionPlanner planner = new AlpineRegionPlanner(991L,"typical_landscape"); int special=0;
    for(int z=0;z<2;z++) for(int x=0;x<5;x++) { var c=AlpineExhibitCandidateFactory.candidate(recipe,"bare-rock",planner.plan(x,z));
      check(c.planId().equals("bare-rock/"+x+"/"+z),"stable plan identity"); check(c.outcome().contextFingerprint().length()==64,"bound digest");
      check(c.outcome().demand().values().stream().allMatch(v->v>0),"positive demand"); if(c.outcome().special()){special++;check(c.outcome().witnessId()!=null,"special witness");} else check(c.outcome().witnessId()==null,"ordinary witness"); }
    check(special==4,"2:3 special ratio"); System.out.println("AlpineExhibitCandidateFactoryTest assertions="+assertions+" special="+special);
  }
  private static void check(boolean v,String m){assertions++;if(!v)throw new AssertionError(m);}
}
