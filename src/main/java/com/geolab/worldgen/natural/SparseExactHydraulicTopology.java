package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact lower-star merge forest. Equal-height connected plateaus are processed
 * atomically; geometry topology does not allocate finite water at saddles. */
public final class SparseExactHydraulicTopology {
    public static final String EXECUTOR="exact-roof-atomic-plateau-lower-star-forest-v1";
    private SparseExactHydraulicTopology() { }
    public record Limits(int maximumBasins,long maximumWork) {
        public Limits {if(maximumBasins<1||maximumWork<1)throw new IllegalArgumentException("Positive topology limits required");}
    }
    public record Basin(String id,ExactRational birthY,List<String> children,ExactRational localRetainedM3) {
        public Basin {children=List.copyOf(children);}
        public boolean unresolvedSaddleInventory(){return children.size()>1&&!localRetainedM3.isZero();}
    }
    public record Outcome(Optional<Forest> forest,String reason,long workConsumed) {
        public Forest requireComplete(){return forest.orElseThrow(()->new IllegalStateException("UNKNOWN exact hydraulic topology: "+reason));}
    }
    public static final class Forest {
        private final String domain,fingerprint;
        private final Map<String,Basin> basins;
        private final Map<String,String> nodeBasin,faceBasin;
        private final List<String> roots;
        private Forest(String domain,Map<String,Basin> basins,Map<String,String> nodeBasin,Map<String,String> faceBasin,List<String> roots) {
            this.domain=domain;this.basins=Collections.unmodifiableMap(new TreeMap<>(basins));
            this.nodeBasin=Collections.unmodifiableMap(new TreeMap<>(nodeBasin));this.faceBasin=Collections.unmodifiableMap(new TreeMap<>(faceBasin));this.roots=List.copyOf(roots);
            fingerprint=NaturalDigests.digest(EXECUTOR,domain);
        }
        public String domainFingerprint(){return domain;}
        public String fingerprint(){return fingerprint;}
        public Map<String,Basin> basins(){return basins;}
        public Map<String,String> nodeBasin(){return nodeBasin;}
        public Map<String,String> faceBasin(){return faceBasin;}
        public List<String> roots(){return roots;}
        public boolean waterAllocated(){return false;}
        public boolean exteriorHydraulicsResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
    }
    private static final class Union {
        final int[] parent,rank;final Work work;
        Union(int n,Work work){this.work=work;parent=new int[n];rank=new int[n];Arrays.fill(parent,-1);}
        int find(int i){work.add(1);while(parent[i]!=i){work.add(1);parent[i]=parent[parent[i]];i=parent[i];}return i;}
        void join(int i,int j){i=find(i);j=find(j);if(i==j)return;if(rank[i]<rank[j]){int t=i;i=j;j=t;}parent[j]=i;if(rank[i]==rank[j])rank[i]++;}
    }
    static Outcome compile(String domain,Map<String,SparseConservativeHydraulicDomain.Node> input,
            List<SparseConservativeHydraulicDomain.Face> faces,int bits,Limits limits) {
        Objects.requireNonNull(limits);PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        try {
            work.add(1L+input.size()+faces.size());var nodes=new ArrayList<>(input.values());int n=nodes.size();
            var byId=new HashMap<String,Integer>();var adjacency=new ArrayList<List<Integer>>();var heights=new ArrayList<Q>();
            for(int i=0;i<n;i++){work.add(1);byId.put(nodes.get(i).id(),i);adjacency.add(new ArrayList<>());heights.add(q(nodes.get(i).roofY()));}
            for(var face:faces)for(int i=0;i<3;i++) {
                work.add(1);Integer left=byId.get(face.nodes().get(i)),right=byId.get(face.nodes().get((i+1)%3));
                if(left==null||right==null||left.equals(right))throw new Refusal("FOREIGN_OR_DEGENERATE_FACE");
                adjacency.get(left).add(right);adjacency.get(right).add(left);
            }
            var order=new ArrayList<Integer>();for(int i=0;i<n;i++){work.add(1);order.add(i);}
            order.sort((i,j)->{work.add(1);int c=heights.get(i).compareTo(heights.get(j));return c==0?nodes.get(i).id().compareTo(nodes.get(j).id()):c;});
            var union=new Union(n,work);var owner=new String[n];var nodeBasin=new TreeMap<String,String>();
            var basinBirth=new TreeMap<String,Q>();var basinChildren=new TreeMap<String,List<String>>();
            for(int start=0;start<n;) {
                int end=start+1;while(end<n){work.add(1);if(!heights.get(order.get(start)).equals(heights.get(order.get(end))))break;end++;}
                // Capture all lower-component identities BEFORE any same-level
                // union can change a representative or expose a partial plateau.
                var lower=new HashMap<Integer,Set<String>>();
                for(int k=start;k<end;k++) {
                    int i=order.get(k);var children=new TreeSet<String>();
                    for(int j:adjacency.get(i)){work.add(1);if(union.parent[j]>=0)children.add(Objects.requireNonNull(owner[union.find(j)]));}
                    lower.put(i,children);
                }
                for(int k=start;k<end;k++){work.add(1);int i=order.get(k);union.parent[i]=i;}
                for(int k=start;k<end;k++){int i=order.get(k);for(int j:adjacency.get(i)){work.add(1);if(union.parent[j]>=0)union.join(i,j);}}
                var groups=new LinkedHashMap<Integer,List<Integer>>();
                for(int k=start;k<end;k++){int i=order.get(k);groups.computeIfAbsent(union.find(i),key->new ArrayList<>()).add(i);}
                for(var group:groups.entrySet()) {
                    var children=new TreeSet<String>();for(int i:group.getValue()){work.add(1L+lower.get(i).size());children.addAll(lower.get(i));}
                    String id;
                    if(children.size()==1)id=children.getFirst();
                    else {
                        if(basinBirth.size()>=limits.maximumBasins())throw new Refusal("BASIN_LIMIT");
                        id=(children.isEmpty()?"minimum/":"merge/")+nodes.get(group.getValue().getFirst()).id();
                        basinBirth.put(id,heights.get(group.getValue().getFirst()));basinChildren.put(id,List.copyOf(children));
                    }
                    owner[group.getKey()]=id;
                    for(int i:group.getValue()){work.add(1);nodeBasin.put(nodes.get(i).id(),id);}
                }
                start=end;
            }
            var a=new Arithmetic(bits,work::add,true,false,true);var local=new TreeMap<String,Q>();
            for(var node:nodes){work.add(1);local.merge(nodeBasin.get(node.id()),q(node.retainedM3()),a::add);}
            var basins=new TreeMap<String,Basin>();
            for(var entry:basinBirth.entrySet()){work.add(1);basins.put(entry.getKey(),new Basin(entry.getKey(),exact(entry.getValue()),basinChildren.get(entry.getKey()),exact(local.getOrDefault(entry.getKey(),ZERO))));}
            var faceBasin=new TreeMap<String,String>();
            for(var face:faces) {
                String minimum=face.nodes().getFirst();for(var id:face.nodes()){work.add(1);int c=heights.get(byId.get(id)).compareTo(heights.get(byId.get(minimum)));if(c<0||c==0&&id.compareTo(minimum)<0)minimum=id;}
                if(faceBasin.put(face.id(),nodeBasin.get(minimum))!=null)throw new Refusal("DUPLICATE_FACE");
            }
            var roots=new TreeSet<String>();for(int i=0;i<n;i++){work.add(1);roots.add(owner[union.find(i)]);}
            work.add(1L+basins.size()+nodeBasin.size()+faceBasin.size()+roots.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Forest(domain,basins,nodeBasin,faceBasin,List.copyOf(roots))),"NONE",work.used);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
    }
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
