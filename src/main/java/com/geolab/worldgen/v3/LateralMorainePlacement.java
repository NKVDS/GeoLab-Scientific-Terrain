package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Read-only valley-side survey, after glacial erosion and before material
 * allocation. Relief/slope limits are bounded display-scale suitability proxies,
 * not reconstructed ice-surface elevations or a glacial chronology. */
public final class LateralMorainePlacement {
    @FunctionalInterface public interface Heights { double at(double x,double z); }
    public record Section(double x,double z,double channelX,double channelZ,double channel,double inner,double center,double outer) {
        public Section {
            for(double v:new double[]{x,z,channelX,channelZ,channel,inner,center,outer})
                if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite moraine host");
        }
        public boolean suitable(double width) {
            double rise=outer-inner;
            return inner-channel>=3 && center-channel>=5 && outer-channel<=75
                    && center>inner && outer>center && rise/(2*width)>=.08 && rise/(2*width)<=1.5;
        }
    }
    /** The sampled strip is retained in the private geometry for auditing.
     * side is -1/+1 relative to the inherited downstream tangent. */
    public record Strip(int side,List<Section> sections) implements DepositGeometry {
        public Strip {
            sections=List.copyOf(sections);
            if(Math.abs(side)!=1||sections.size()!=5)throw new IllegalArgumentException("Invalid moraine strip");
        }
        public DepositShape shape(){return DepositShape.MORAINIC_RIDGE;}
        public double weight(double u,double v) {
            if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
            return Math.pow(1-u*u,2)*Math.pow(1-v*v,2)*(1-.25*side*v);
        }
    }
    private record Trial(Deposit body,double distance,List<Section> sections) {
        private Trial {sections=List.copyOf(sections);}
        boolean suitable() {
            if(!sections.stream().allMatch(s->s.suitable(body.width())))return false;
            // A cliff across the strip is not a continuous valley-side host.
            for(int i=1;i<sections.size();i++) {
                Section a=sections.get(i-1),b=sections.get(i);
                if(Math.abs(a.center-b.center)/Math.hypot(a.x-b.x,a.z-b.z)>.9)return false;
            }
            return true;
        }
    }
    private record Survey(List<Trial> trials) { private Survey {trials=List.copyOf(trials);} }
    public record Plan(Optional<Deposit> body,CausalGraph.Result causal) {}
    private static final CausalGraph.Key<Survey> SURVEY=new CausalGraph.Key<>("geolab:lateral_moraine_survey",Survey.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Deposit> PLACEMENT=new CausalGraph.Key<>("geolab:lateral_moraine_placement",Deposit.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    private LateralMorainePlacement() {}

    public static boolean requested(Deposit d) {
        return d.cover()==Cover.TILL && d.shape()==DepositShape.SCREE_APRON;
    }
    public static Plan plan(long seed,Deposit requested,Outlet route,Heights host) {
        if(!requested(requested)||host==null||route==null)throw new IllegalArgumentException("Lateral till proposal needs an explicit parent route and host");
        List<Trial> trials=new ArrayList<>();
        survey(requested,route,host,trials);
        var ref=new CausalGraph.Ref(requested.id()+"/survey","survey");
        var support=new CausalGraph.Bounds(requested.x()-240,-64,requested.z()-240,requested.x()+240,320,requested.z()+240);
        var event=new CausalGraph.Event(requested.id()+"/valley_side","geolab:observe_lateral_moraine_host",requested.id(),
                Map.of("survey",ref),Map.of(),support,1);
        var causal=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(SURVEY,new Survey(trials))));
        var outcome=causal.events().getFirst().outcome();
        Optional<Deposit> body=outcome instanceof CausalGraph.Accepted a?Optional.of((Deposit)a.facts().get("placement")):Optional.empty();
        return new Plan(body,causal);
    }
    private static void survey(Deposit proposal,Outlet route,Heights host,List<Trial> trials) {
        double span=Math.hypot(route.x1()-route.x0(),route.z1()-route.z0());
        double margin=(proposal.length()+8)/span;
        if(!Double.isFinite(margin)||margin>=.45)return;
        double end=1-margin;
        if(proposal.morphology() instanceof MoraineHistory.SideRequest r)
            end=Math.min(end,(r.reach()-proposal.length()-2)/span);
        if(end<margin)return; // Never extend a side record beyond its parent ice reach.
        double t=margin,best=Double.POSITIVE_INFINITY;
        for(int j=0;j<=32;j++) {
            double at=margin+(end-margin)*j/32;
            var p=route.point(at);double d=Math.hypot(p[0]-proposal.x(),p[1]-proposal.z());
            if(d<best){best=d;t=at;}
        }
        var anchor=route.point(t);var before=route.point(t-.001);var after=route.point(t+.001);
        double tx=after[0]-before[0],tz=after[1]-before[1],norm=Math.hypot(tx,tz);
        tx/=norm;tz/=norm;
        int preferred=proposal.morphology() instanceof MoraineHistory.SideRequest r?r.side():0;
        for(int side:new int[]{-1,1})for(int band=0;band<7;band++) {
            if(preferred!=0&&side!=preferred)continue;
            double offset=side*route.width()*(.65+.20*band);
            double x=anchor[0]-tz*offset,z=anchor[1]+tx*offset;
            double distance=Math.hypot(x-proposal.x(),z-proposal.z());
            if(distance>160)continue; // retains existing owner-neighborhood support
            List<Section> sections=new ArrayList<>();
            for(int k=0;k<5;k++) {
                double along=proposal.length()*(k/2.0-1);
                double px=x+tx*along,pz=z+tz*along;
                var channel=route.point(t+along/span);
                double nx=-tz*side*proposal.width(),nz=tx*side*proposal.width();
                sections.add(new Section(px,pz,channel[0],channel[1],host.at(channel[0],channel[1]),host.at(px-nx,pz-nz),
                        host.at(px,pz),host.at(px+nx,pz+nz)));
            }
            var strip=new Strip(side,sections);
            var d=new Deposit(proposal.id(),x,z,Math.atan2(tz,tx),proposal.length(),proposal.width(),proposal.thickness(),
                    Cover.TILL,DepositShape.MORAINIC_RIDGE,strip);
            trials.add(new Trial(d,distance,sections));
        }
    }
    public static CausalGraph.Spec spec() {
        return new CausalGraph.Spec("geolab:observe_lateral_moraine_host",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.OBSERVATION,5,
                Map.of("survey",SURVEY),Map.of("placement",PLACEMENT),Map.of(),Set.of(),100,c->{
            var survey=c.read("survey",Survey.class);int work=Math.max(1,survey.trials.size()*5);c.charge(work);
            var chosen=survey.trials.stream().filter(Trial::suitable).min(Comparator.comparingDouble(Trial::distance));
            if(chosen.isEmpty())return new CausalGraph.Absent("no_supported_valley_side_strip",work);
            // Observation grants no material and writes no terrain or water.
            return new CausalGraph.Accepted(Map.of("placement",chosen.get().body),List.of(),work);
        });
    }
}
