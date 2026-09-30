package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** A bounded witness of final exposed material, not a morphology classifier.
 * Searches integer columns nearest the body centre first. An incomplete survey
 * is explicitly unknown, never evidence that an entire body was destroyed.
 * Does not change geometry, refund sediment, or attach specialized ridge tags. */
public final class MaterialExposure {
    private MaterialExposure() {}
    public static final int MAX_COLUMNS=20_000,MAX_SAMPLES=256;
    public enum Status { VISIBLE, NOT_EXPOSED, BUDGET_EXHAUSTED, OUT_OF_WORLD }
    @FunctionalInterface public interface Sampler {Sample at(int x,int z);}
    public record Body(String id,double x,double z,double radius,Cover cover,Deposit deposit,SmallRock rock) {
        public Body {
            if(id==null||id.isBlank()||!Double.isFinite(x)||!Double.isFinite(z)||!Double.isFinite(radius)||radius<=0
                    ||cover==null||(deposit==null)==(rock==null))throw new IllegalArgumentException("Invalid material exposure body");
            if(deposit!=null&&(!id.equals(deposit.id())||cover!=deposit.cover())
                    ||rock!=null&&(!id.equals(rock.id())||!rock.erratic()||cover!=Cover.ERRATIC))
                throw new IllegalArgumentException("Mismatched material exposure ancestry");
            double cx=deposit!=null?deposit.x():rock.x(),cz=deposit!=null?deposit.z():rock.z();
            double length=deposit!=null?deposit.length():rock.length(),width=deposit!=null?deposit.width():rock.width();
            if(x!=cx||z!=cz||length<=0||width<=0||radius!=Math.hypot(length,width))
                throw new IllegalArgumentException("Mismatched material exposure footprint");
        }
        public static Body of(Deposit d){return new Body(d.id(),d.x(),d.z(),Math.hypot(d.length(),d.width()),d.cover(),d,null);}
        public static Body of(SmallRock r){return new Body(r.id(),r.x(),r.z(),Math.hypot(r.length(),r.width()),Cover.ERRATIC,null,r);}
        double addition(int x,int z){return deposit!=null?deposit.addition(x,z):rock.addition(x,z);}
    }
    public record Observation(String id,Status status,int x,int z,double height,int samples) {
        public boolean visible(){return status==Status.VISIBLE;}
    }
    public record Compiled(Observation observation,CausalGraph.Result causal) {}
    private record Request(Body body,Sampler sampler) {}
    private record Column(int x,int z,double distance) {}
    private static final int WORK=MAX_COLUMNS+MAX_SAMPLES;
    private static final String SPEC="geolab:observe_material_exposure";
    private static final CausalGraph.Key<Request> REQUEST=new CausalGraph.Key<>("geolab:material_exposure_request",Request.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<Observation> OBSERVED=new CausalGraph.Key<>("geolab:material_exposure",Observation.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(new CausalGraph.Spec(SPEC,CausalGraph.Scale.LOCAL,
            CausalGraph.Kind.OBSERVATION,9,Map.of("request",REQUEST),Map.of("observation",OBSERVED),Map.of(),Set.of(),WORK,c->{
        c.charge(WORK);var r=c.read("request",Request.class);
        return new CausalGraph.Accepted(Map.of("observation",observe(r.body,r.sampler)),List.of(),WORK);
    })));
    public static Compiled compile(long seed,Body body,Sampler sampler){
        var id=body.id()+"/material_exposure";var ref=new CausalGraph.Ref(id+"/input","request");
        var event=new CausalGraph.Event(id,SPEC,body.id(),Map.of("request",ref),Map.of(),
                new CausalGraph.Bounds(body.x()-body.radius(),-64,body.z()-body.radius(),body.x()+body.radius(),320,body.z()+body.radius()),1);
        var result=COMPILER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(REQUEST,new Request(body,sampler))));
        return new Compiled((Observation)result.facts().get(new CausalGraph.Ref(id,"observation")).value(),result);
    }
    /** Uses the snow-free final substrate; a top cut or water invalidates the witness. */
    public static boolean ownsTop(Sample sample,String id,Cover cover){
        int top=(int)Math.floor(sample.surface());
        if(sample.wet()||sample.materials().isEmpty()
                ||sample.passages().stream().anyMatch(p->p.minY()<=top&&p.maxY()>=top))return false;
        var layer=sample.materials().getLast();
        return layer.maxY()==top&&layer.sourceId().equals(id)&&layer.cover()==cover;
    }
    public static Observation observe(Body body,Sampler sampler){
        if(sampler==null)throw new IllegalArgumentException("Missing final material sampler");
        double r=body.radius();
        if(Math.abs(body.x())+r>=30_000_000||Math.abs(body.z())+r>=30_000_000)
            return absent(body,Status.OUT_OF_WORLD,0);
        if(r>70)return absent(body,Status.BUDGET_EXHAUSTED,0);
        int x0=(int)Math.floor(body.x()-r),x1=(int)Math.ceil(body.x()+r),z0=(int)Math.floor(body.z()-r),z1=(int)Math.ceil(body.z()+r);
        if((long)(x1-x0+1)*(z1-z0+1)>MAX_COLUMNS)return absent(body,Status.BUDGET_EXHAUSTED,0);
        var columns=new ArrayList<Column>();
        for(int z=z0;z<=z1;z++)for(int x=x0;x<=x1;x++)if(body.addition(x,z)>0)
            columns.add(new Column(x,z,Math.pow(x-body.x(),2)+Math.pow(z-body.z(),2)));
        columns.sort(Comparator.comparingDouble(Column::distance).thenComparingInt(Column::z).thenComparingInt(Column::x));
        int samples=0;
        for(var column:columns){
            if(samples==MAX_SAMPLES)return absent(body,Status.BUDGET_EXHAUSTED,samples);
            var actual=sampler.at(column.x(),column.z());samples++;
            if(actual==null)throw new IllegalArgumentException("Missing final material column");
            if(ownsTop(actual,body.id(),body.cover()))return new Observation(body.id(),Status.VISIBLE,column.x(),column.z(),actual.surface(),samples);
        }
        return absent(body,Status.NOT_EXPOSED,samples);
    }
    private static Observation absent(Body b,Status status,int samples){return new Observation(b.id(),status,0,0,0,samples);}
}
