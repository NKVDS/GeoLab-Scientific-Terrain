package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Static scenario proposal -> connected antecedent erosion. No sediment is
 * credited here: final disjoint column chronology owns actual exported volume. */
public final class InheritedSpurPlan {
    private record Context(long seed,ScientificTerrainV3.Site site,SpurDissection.Heights original,SpurDissection.Heights iceHost) {}
    public record Accepted(SpurDissection.Candidate candidate,SpurConnection.Result connection) {}
    public record Plan(List<Accepted> accepted,CausalGraph.Result causal){public Plan{accepted=List.copyOf(accepted);}}
    private static final CausalGraph.Key<Context> CONTEXT=new CausalGraph.Key<>("geolab:inherited_spur_context",Context.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<SpurDissection.Plan> PROPOSALS=new CausalGraph.Key<>("geolab:inherited_spur_proposals",SpurDissection.Plan.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Accepted> ACCEPTED=new CausalGraph.Key<>("geolab:connected_spur_antecedent",Accepted.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(
        new CausalGraph.Spec("geolab:propose_spur_antecedents",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.FACT,0,Map.of("context",CONTEXT),Map.of("proposals",PROPOSALS),Map.of(),Set.of(),20000,c->{
            c.charge(20000);var context=c.read("context",Context.class);
            if(context.site.outlets().size()>4)throw new IllegalArgumentException("Spur site exceeds bounded parent count");
            var proposed=SpurDissection.propose(context.seed,context.site,context.original);
            return new CausalGraph.Accepted(Map.of("proposals",proposed),List.of(),20000);
        }),
        new CausalGraph.Spec("geolab:connect_inherited_spur_flanks",CausalGraph.Scale.LOCAL,CausalGraph.Kind.PROCESS,1,
                Map.of("context",CONTEXT,"proposals",PROPOSALS),Map.of("accepted",ACCEPTED),Map.of("index",new CausalGraph.Parameter(CausalGraph.Unit.NONE,0,1)),Set.of(CausalGraph.Channel.BEDROCK),100000,c->{
            c.charge(100000);var context=c.read("context",Context.class);var proposed=c.read("proposals",SpurDissection.Plan.class);int index=(int)c.parameter("index");
            if(index>=proposed.candidates().size())return new CausalGraph.Absent("no_eligible_antecedent",100000);
            var candidate=proposed.candidates().get(index);
            var connection=SpurConnection.measure(candidate,(x,z)->Math.min(context.iceHost.at(x,z),context.original.at(x,z)-candidate.removal(x,z)));
            if(!connection.connected())return new CausalGraph.Absent(connection.reason(),100000);
            var accepted=new Accepted(candidate,connection);
            // Zero is a bounds-only audit marker, NOT the removed volume.
            // ErosionChronology measures actual composed column differences.
            return new CausalGraph.Accepted(Map.of("accepted",accepted),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,candidate.bounds(),0)),100000);
        })));
    private InheritedSpurPlan(){}
    public static Plan compile(long seed,ScientificTerrainV3.Site site,SpurDissection.Heights original,SpurDissection.Heights iceHost){
        String id="geolab:site/"+site.key().x()+"/"+site.key().z()+"/spur_antecedents";
        var bounds=new CausalGraph.Bounds(site.key().x()*768.0-768,-64,site.key().z()*768.0-768,(site.key().x()+2)*768.0,320,(site.key().z()+2)*768.0);
        var ref=new CausalGraph.Ref(id+"/external","context");var facts=Map.of(ref,new CausalGraph.External(CONTEXT,new Context(seed,site,original,iceHost)));
        var events=new ArrayList<CausalGraph.Event>();events.add(new CausalGraph.Event(id,"geolab:propose_spur_antecedents",id,Map.of("context",ref),Map.of(),bounds,1));
        for(int i=0;i<2;i++)events.add(new CausalGraph.Event(id+"/child/"+i,"geolab:connect_inherited_spur_flanks",id,Map.of("context",ref,"proposals",new CausalGraph.Ref(id,"proposals")),Map.of("index",(double)i),bounds,1));
        var result=COMPILER.evaluate(seed,1,events,facts);var accepted=new ArrayList<Accepted>();
        for(var event:result.events())if(event.outcome() instanceof CausalGraph.Accepted a&&a.facts().get("accepted") instanceof Accepted p)accepted.add(p);
        return new Plan(accepted,result);
    }
}
