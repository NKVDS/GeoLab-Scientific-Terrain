package com.geolab.worldgen.natural;

import java.math.BigInteger;
import java.util.*;

/** Synthetic lower-star topology controls, not a natural closure claim. */
public final class SparseExactHydraulicTopologyTest {
    private static int checks;
    public static void main(String[] args) {
        var nodes=new TreeMap<String,SparseConservativeHydraulicDomain.Node>();
        nodes.put("a",node("a",0,0,integer(0),integer(2)));
        nodes.put("b",node("b",1,0,integer(1),integer(0)));
        nodes.put("c",node("c",1,1,integer(0),integer(3)));
        nodes.put("d",node("d",0,1,integer(1),integer(0)));
        var faces=List.of(new SparseConservativeHydraulicDomain.Face("abd",List.of("a","b","d")),new SparseConservativeHydraulicDomain.Face("bcd",List.of("b","c","d")));
        var limits=new SparseExactHydraulicTopology.Limits(100,1_000_000);
        var plateau=SparseExactHydraulicTopology.compile("synthetic-flat-saddle",nodes,faces,8192,limits).requireComplete();
        check(plateau.basins().size()==3&&plateau.roots().size()==1,"two minima plus one atomic plateau merge");
        check(plateau.nodeBasin().get("b").equals(plateau.nodeBasin().get("d")),"edge-connected equal-height saddle activates atomically");
        check(plateau.basins().get(plateau.roots().getFirst()).children().size()==2,"both minima merged once, no arbitrary sequential saddle");
        validateFlood(nodes,faces,plateau);
        var scale=BigInteger.ONE.shiftLeft(60);var justAbove=new ExactRational(scale.add(BigInteger.ONE),scale);
        nodes.put("b",node("b",1,0,justAbove,integer(7)));
        var near=SparseExactHydraulicTopology.compile("synthetic-sub-ulp",nodes,faces,8192,limits).requireComplete();
        check(justAbove.numerator().doubleValue()/justAbove.denominator().doubleValue()==1d,"counterexample is indistinguishable in binary64");
        var root=near.basins().get(near.roots().getFirst());
        check(root.birthY().equals(integer(1))&&root.id().equals("merge/d")&&!root.id().equals(plateau.roots().getFirst())&&near.nodeBasin().get("b").equals(root.id()),"higher sub-ULP vertex attaches AFTER exact saddle; rounded heights would create the WRONG merge identity");
        check(root.localRetainedM3().equals(integer(7))&&root.unresolvedSaddleInventory(),"positive merge-region stock not arbitrarily donated to a child pool");
        validateFlood(nodes,faces,near);
        for(String id:nodes.keySet())nodes.put(id,node(id,0,0,integer(-2000),integer(1)));
        var flat=SparseExactHydraulicTopology.compile("synthetic-all-flat",nodes,faces,8192,limits).requireComplete();
        check(flat.basins().size()==1&&flat.basins().get(flat.roots().getFirst()).children().isEmpty(),"connected flat plateau births ONE basin");
        check(flat.basins().get(flat.roots().getFirst()).localRetainedM3().equals(integer(4)),"one original water stock per node");
        validateFlood(nodes,faces,flat);
        nodes.put("e",node("e",3,0,integer(-2000),integer(0)));nodes.put("f",node("f",4,0,integer(-2000),integer(0)));nodes.put("g",node("g",3,1,integer(-2000),integer(0)));
        var disconnected=new ArrayList<>(faces);disconnected.add(new SparseConservativeHydraulicDomain.Face("efg",List.of("e","f","g")));
        var forest=SparseExactHydraulicTopology.compile("synthetic-disconnected",nodes,disconnected,8192,limits).requireComplete();
        check(forest.roots().size()==2,"disconnected equal-height plateaus never become one lake");validateFlood(nodes,disconnected,forest);
        var reverse=new LinkedHashMap<String,SparseConservativeHydraulicDomain.Node>();var keys=new ArrayList<>(nodes.keySet());Collections.reverse(keys);for(var id:keys)reverse.put(id,nodes.get(id));Collections.reverse(disconnected);
        var reordered=SparseExactHydraulicTopology.compile("synthetic-disconnected",reverse,disconnected,8192,limits).requireComplete();
        check(snapshot(forest).equals(snapshot(reordered)),"input node/face order cannot change simultaneous plateau forest");
        System.out.println("SPARSE_EXACT_HYDRAULIC_TOPOLOGY_OK checks="+checks+" independent_flood_each_level=true plateau=true sub_ulp=true disconnected=true permutations=true saddle_inventory_unallocated=true accepted_history=false native=false");
    }
    public static void validateFlood(Map<String,SparseConservativeHydraulicDomain.Node> nodes,List<SparseConservativeHydraulicDomain.Face> faces,SparseExactHydraulicTopology.Forest forest) {
        var adjacency=new HashMap<String,Set<String>>();for(var id:nodes.keySet())adjacency.put(id,new HashSet<>());
        for(var face:faces)for(int i=0;i<3;i++){String a=face.nodes().get(i),b=face.nodes().get((i+1)%3);adjacency.get(a).add(b);adjacency.get(b).add(a);}
        var parents=new HashMap<String,String>();for(var b:forest.basins().values())for(var child:b.children())check(parents.put(child,b.id())==null,"each basin has at most one parent");
        var heads=new TreeSet<ExactRational>(SparseExactHydraulicTopologyTest::compare);for(var node:nodes.values())heads.add(node.roofY());
        for(var head:heads) {
            var component=new HashMap<String,Integer>();int next=0;
            for(var node:nodes.values())if(compare(node.roofY(),head)<=0&&!component.containsKey(node.id())) {
                var queue=new ArrayDeque<String>();queue.add(node.id());component.put(node.id(),next);
                while(!queue.isEmpty())for(var id:adjacency.get(queue.remove()))if(compare(nodes.get(id).roofY(),head)<=0&&!component.containsKey(id)){component.put(id,next);queue.add(id);}
                next++;
            }
            var treeToFlood=new HashMap<String,Integer>();var floodToTree=new HashMap<Integer,String>();
            for(var entry:component.entrySet()) {
                String basin=forest.nodeBasin().get(entry.getKey());
                while(parents.containsKey(basin)&&compare(forest.basins().get(parents.get(basin)).birthY(),head)<=0)basin=parents.get(basin);
                var c=treeToFlood.putIfAbsent(basin,entry.getValue());check(c==null||c.equals(entry.getValue()),"forest never joins independently disconnected flooded components");
                var b=floodToTree.putIfAbsent(entry.getValue(),basin);check(b==null||b.equals(basin),"forest never splits an independently connected flooded component");
            }
            check(treeToFlood.size()==next,"independent flooded component count at EVERY exact critical head");
        }
    }
    private static SparseConservativeHydraulicDomain.Node node(String id,int x,int z,ExactRational roof,ExactRational water){return new SparseConservativeHydraulicDomain.Node(id,integer(x),integer(z),roof,water);}
    private static ExactRational integer(long n){return new ExactRational(BigInteger.valueOf(n),BigInteger.ONE);}
    private static int compare(ExactRational a,ExactRational b){return a.numerator().multiply(b.denominator()).compareTo(b.numerator().multiply(a.denominator()));}
    public static String snapshot(SparseExactHydraulicTopology.Forest forest){return forest.fingerprint()+":"+forest.basins()+":"+forest.nodeBasin()+":"+forest.faceBasin()+":"+forest.roots();}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
}
