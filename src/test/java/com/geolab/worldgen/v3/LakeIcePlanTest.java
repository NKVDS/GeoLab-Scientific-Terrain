package com.geolab.worldgen.v3;

import java.util.BitSet;
import java.util.EnumMap;
import java.util.Random;
import java.util.HashSet;
import static com.geolab.worldgen.v3.LakeIcePlan.*;

public final class LakeIcePlanTest {
    private static int checks;
    private record Fixture(StaticBasinSolver.Grid grid,StaticBasinSolver.Result solved,StaticBasinSolver.BlockWater water) {}
    public static void main(String[] args) {
        var f=basin(45,-80,-100,1);var counts=new EnumMap<Mode,Integer>(Mode.class);
        var forms=new HashSet<BitSet>();int windChanges=0;
        for(int seed=0;seed<160;seed++) {
            var a=plan(seed,"geolab:test_ice",f.grid,f.water,f.solved.waterLevel(),.7,.8,new BitSet()).snapshot();
            var b=plan(seed,"geolab:test_ice",f.grid,f.water,f.solved.waterLevel(),.7,.8,new BitSet()).snapshot();
            check(a.equals(b),"deterministic snapshot including work accounting");
            verify(f,a,new BitSet());counts.merge(a.mode(),1,Integer::sum);forms.add(a.ice());
            var opposite=plan(seed,"geolab:test_ice",f.grid,f.water,f.solved.waterLevel(),.7+Math.PI,.8,new BitSet()).snapshot();
            if(!a.ice().equals(opposite.ice()))windChanges++;
            var copy=a.ice();copy.flip(0,f.grid.size());check(a.equals(b),"caller cannot mutate planned ice");
        }
        check(counts.size()==3,"open water, shore-attached ice and separated local patch all exercised");
        check(forms.size()>20&&windChanges>0,"seed and inherited wind affect realized locations, not only names");
        for(double supply:new double[]{0,.1,.5,1})for(int seed=0;seed<8;seed++) {
            var snapshot=plan(seed,"geolab:test_ice",f.grid,f.water,f.solved.waterLevel(),0,supply,new BitSet()).snapshot();
            check(snapshot.count()<=(int)Math.floor(f.water.columns().cardinality()*(.01+.07*supply)),"sparse supply cap");
            if(supply==0)check(snapshot.count()==0,"zero supply never freezes");
        }
        var forbidden=f.water.columns();var before=(BitSet)forbidden.clone();
        for(int seed=0;seed<8;seed++)check(plan(seed,"geolab:test_ice",f.grid,f.water,f.solved.waterLevel(),0,1,forbidden).snapshot().count()==0,"all protected water remains open");
        check(forbidden.equals(before),"protected mask not mutated");
        // Two isolated eligible shore cells: frontier may underspend its cap,
        // but cannot jump the protected water to stamp a second component.
        forbidden.clear(f.grid.index(1,1));forbidden.clear(f.grid.index(43,43));boolean narrow=false;
        for(int seed=0;seed<32;seed++) {
            var snapshot=plan(seed,"geolab:test_ice",f.grid,f.water,f.solved.waterLevel(),0,1,forbidden).snapshot();
            verify(f,snapshot,forbidden);
            if(snapshot.count()>0){check(snapshot.count()==1&&snapshot.targetCells()>1,"disconnected host permits underspending, never a teleport");narrow=true;}
        }
        check(narrow,"isolated-component counterexample not vacuous");
        shoreOracle();
        var large=basin(256,0,0,1);Snapshot measured=null;long start=System.nanoTime();
        for(int seed=0;seed<32;seed++) {
            var s=plan(seed,"geolab:large_ice",large.grid,large.water,large.solved.waterLevel(),.2,1,new BitSet()).snapshot();
            if(s.count()>0){measured=s;break;}
        }
        check(measured!=null,"maximum-grid performance fixture actually selected ice");verify(large,measured,new BitSet());
        check(measured.shoreVisits()<=large.water.columns().cardinality(),"shore traversal linear work bound");
        check(measured.frontierOffers()<=4*measured.count(),"frontier work proportional to placed ice, not all-candidate rescans");
        rejects(()->plan(1,"geolab:test_ice",f.grid,f.water,Double.NaN,0,1,new BitSet()),"wet NaN head");
        rejects(()->plan(1,"geolab:test_ice",f.grid,f.water,20,0,1.1,new BitSet()),"invalid supply");
        var coarse=basin(9,0,0,2);
        rejects(()->plan(1,"geolab:test_ice",coarse.grid,coarse.water,20,0,1,new BitSet()),"coarse grid cannot claim face-connected block ice");
        var outside=new BitSet();outside.set(f.grid.size());
        rejects(()->plan(1,"geolab:test_ice",f.grid,f.water,20,0,1,outside),"out-of-domain protection");
        System.out.printf("LAKE_ICE_PLAN_TEST_OK checks=%d modes=%s forms=%d wind_changes=%d large_wet=%d ice=%d shore_visits=%d frontier_offers=%d large_elapsed_ms=%.1f%n",checks,counts,forms.size(),windChanges,measured.waterCells(),measured.count(),measured.shoreVisits(),measured.frontierOffers(),(System.nanoTime()-start)/1e6);
    }
    private static Fixture basin(int n,int ox,int oz,int step) {
        double[] bed=new double[n*n];
        for(int z=0;z<n;z++)for(int x=0;x<n;x++)bed[z*n+x]=(x==0||z==0||x==n-1||z==n-1)?30:10+.2*Math.sin(x*.2)+.3*Math.cos(z*.15);
        var grid=new StaticBasinSolver.Grid(n,n,ox,oz,step,bed);
        var solved=StaticBasinSolver.solve(grid,n/2*n+n/2,grid.boundaryCells(),new StaticBasinSolver.WaterBudget(20,0,0));
        var water=StaticBasinSolver.realizeBlocks(grid,solved);check(water.hasWater(),"fixture has real block water");return new Fixture(grid,solved,water);
    }
    private static void verify(Fixture f,Snapshot snapshot,BitSet forbidden) {
        var ice=snapshot.ice();var wet=f.water.columns();var invalid=(BitSet)ice.clone();invalid.andNot(wet);
        check(invalid.isEmpty(),"ice only on realized water");invalid=(BitSet)ice.clone();invalid.and(forbidden);check(invalid.isEmpty(),"active routes never iced");
        check(snapshot.count()<wet.cardinality(),"no automatic whole-lake cover");
        check(snapshot.shoreVisits()<=wet.cardinality()&&snapshot.frontierOffers()<=4*snapshot.count(),"bounded work");
        if(ice.isEmpty()){check(snapshot.mode()==Mode.OPEN_WATER&&snapshot.root()==-1,"open state has no false root");return;}
        BitSet reached=new BitSet();int[] queue=new int[ice.cardinality()];int tail=1;queue[0]=snapshot.root();reached.set(queue[0]);
        for(int head=0;head<tail;head++)for(int neighbor:neighbors(queue[head],f.grid.width(),f.grid.height()))if(ice.get(neighbor)&&!reached.get(neighbor)){reached.set(neighbor);queue[tail++]=neighbor;}
        check(reached.equals(ice),"single approved patch is face connected, not score-bonus scattered");
        var shore=shoreDistances(f.grid,wet);
        if(snapshot.mode()==Mode.SHORE_ICE)check(shore.distance()[snapshot.root()]==1,"shore ice attached to actual dry shore");
        else for(int i=ice.nextSetBit(0);i>=0;i=ice.nextSetBit(i+1))check(shore.distance()[i]>=3,"surface patch retains an open-water margin");
    }
    private static void shoreOracle() {
        var f=basin(17,0,0,1);var random=new Random(9821);
        for(int trial=0;trial<24;trial++) {
            var wet=new BitSet(f.grid.size());for(int i=0;i<f.grid.size();i++)if(random.nextDouble()<.75)wet.set(i);
            var distances=shoreDistances(f.grid,wet);check(distances.visits()==wet.cardinality(),"each wet cell queued once");
            for(int i=wet.nextSetBit(0);i>=0;i=wet.nextSetBit(i+1)) {
                int expected=Integer.MAX_VALUE;
                for(int dry=0;dry<f.grid.size();dry++)if(!wet.get(dry))expected=Math.min(expected,Math.abs(i%17-dry%17)+Math.abs(i/17-dry/17));
                check(distances.distance()[i]==expected,"independent nearest-dry Manhattan oracle");
            }
        }
        var full=new BitSet(f.grid.size());full.set(0,f.grid.size());var edge=shoreDistances(f.grid,full);
        check(edge.visits()==0&&edge.distance()[0]==Integer.MAX_VALUE,"sample boundary is not invented shoreline");
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void rejects(Runnable action,String message){try{action.run();}catch(IllegalArgumentException expected){checks++;return;}throw new AssertionError(message);}
}
