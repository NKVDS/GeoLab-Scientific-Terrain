package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Broad, flow-oriented ice excavation, before deposits and lake solving.
 * Ice/resistance coefficients are teaching proxies, not reconstructed pressure
 * or a calibrated erosion law. No water level enters the excavation recipe.
 */
public final class Overdeepening {
    private static final double MIN_FLOW_SPAN = 1;
    public enum Kind { BROAD, FLOW_ELONGATED, ASYMMETRIC }
    /** Conservative broad-phase query shared with terrain sampling. A stale
     * smaller preview radius would clip the accepted event at a square edge. */
    public static boolean mayAffect(ScientificTerrainV3.Cut parent,double x,double z){
        double reach=Math.min(90,parent.radius()*Math.min(1,parent.ellipticity())*1.5);
        return Math.abs(x-parent.x())<=reach&&Math.abs(z-parent.z())<=reach;
    }
    @FunctionalInterface public interface Heights { double at(double x,double z); }
    public record Shape(String id,ScientificTerrainV3.Cut parent,ScientificTerrainV3.Outlet outlet,
                        Kind kind,double axis,double length,double width,double depth,double skew) {
        public Shape {
            if(id==null||id.isBlank()||parent==null||outlet==null||kind==null)
                throw new IllegalArgumentException("Missing overdeepening provenance");
            finite(parent.x(),parent.z(),parent.floor(),parent.radius(),parent.axis(),parent.ellipticity(),
                    outlet.x0(),outlet.z0(),outlet.x1(),outlet.z1(),outlet.h1(),axis,length,width,depth,skew);
            if(parent.radius()<=0||parent.ellipticity()<=0||length<8||width<8||depth<=0||depth>80
                    ||Math.max(length,width)>parent.radius()*Math.min(1,parent.ellipticity())*1.5
                    ||length>90||width>70
                    ||Math.abs(skew)>.5||Math.hypot(parent.x()-outlet.x0(),parent.z()-outlet.z0())>1e-6
                    ||flowSpan(outlet)<MIN_FLOW_SPAN)
                throw new IllegalArgumentException("Overdeepening leaves inherited cirque/flow support");
            double expected=Math.atan2(outlet.z1()-outlet.z0(),outlet.x1()-outlet.x0());
            if(Math.abs(Math.sin(axis-expected))>1e-8||Math.cos(axis-expected)<0)
                throw new IllegalArgumentException("Axis must follow directed parent flow");
            if(kind!=Kind.ASYMMETRIC&&skew!=0||kind==Kind.ASYMMETRIC&&Math.abs(skew)<.15
                    ||kind==Kind.BROAD&&(length/width>1.6||width/length>1.6)
                    ||kind==Kind.FLOW_ELONGATED&&length<width*1.4)
                throw new IllegalArgumentException("Contradictory basin morphology");
        }
        /** Unaccommodated proposal only. Production uses Accepted.removal(),
         * whose spatial field withdraws unsupported erosion without a cliff. */
        public double removal(double x,double z,double host){
            double dx=x-parent.x(),dz=z-parent.z();
            double u=(dx*Math.cos(axis)+dz*Math.sin(axis))/length;
            double v=(-dx*Math.sin(axis)+dz*Math.cos(axis))/width;
            double weight=GlacialAbrasionProfile.weight(u,v,parent.morphology(),3);if(weight==0)return 0;
            // Preserve an unrelated lower crossing valley; do not export this
            // cirque's erosion to a host that has already lost its floor.
            double survival=Math.max(0,Math.min(1,(host-parent.floor()+4)/3));
            double proposed=depth*weight*(1+skew*u)*survival;
            return Math.min(proposed,Math.max(0,host+48));
        }
        public CausalGraph.Bounds bounds(){
            double ex=Math.hypot(length*Math.cos(axis),width*Math.sin(axis));
            double ez=Math.hypot(length*Math.sin(axis),width*Math.cos(axis));
            return new CausalGraph.Bounds(parent.x()-ex,-64,parent.z()-ez,parent.x()+ex,320,parent.z()+ez);
        }
    }
    public record Column(int x,int z,double host){public Column{finite(host);}}
    public record Candidate(Shape shape,List<Column> columns,double ancientIce,double resistance){
        public Candidate {
            if(shape==null)throw new IllegalArgumentException("Missing shape");
            ratio(ancientIce);ratio(resistance);columns=List.copyOf(columns);
            if(Math.abs(shape.depth-(22+46*ancientIce*(1-.55*resistance)))>1e-8)
                throw new IllegalArgumentException("Excavation depth does not inherit ice/resistance");
            var b=shape.bounds();int x0=(int)Math.floor(b.minX()),x1=(int)Math.ceil(b.maxX());
            int z0=(int)Math.floor(b.minZ()),z1=(int)Math.ceil(b.maxZ());
            if((long)(x1-x0+1)*(z1-z0+1)!=columns.size()||columns.size()>65536)
                throw new IllegalArgumentException("Incomplete bounded excavation sample");
            int index=0;
            for(int z=z0;z<=z1;z++)for(int x=x0;x<=x1;x++){
                var c=columns.get(index++);
                if(c.x!=x||c.z!=z)throw new IllegalArgumentException("Duplicate/out-of-order excavation columns");
            }
        }
    }
    public static final class Accepted {
        private final Candidate candidate;
        private final double removedVolume;
        private final int belowReferenceColumns;
        private final GlacialAbrasionField abrasion;
        public Accepted(Candidate candidate,double removedVolume,int belowReferenceColumns){
            this(candidate,removedVolume,belowReferenceColumns,accommodate(candidate));
        }
        private Accepted(Candidate candidate,double removedVolume,int belowReferenceColumns,GlacialAbrasionField abrasion){
            if(candidate==null)throw new IllegalArgumentException("No accepted source");
            finite(removedVolume);
            double actual=volume(candidate,abrasion);int low=lowColumns(candidate,abrasion);
            if(candidate.ancientIce<.45||removedVolume<=0||Math.abs(actual-removedVolume)>1e-7
                    ||belowReferenceColumns!=low)
                throw new IllegalArgumentException("Unproven excavation budget or overdeepened low");
            this.candidate=candidate;this.removedVolume=removedVolume;
            this.belowReferenceColumns=belowReferenceColumns;this.abrasion=abrasion;
        }
        public Candidate candidate(){return candidate;}
        public double removedVolume(){return removedVolume;}
        public int belowReferenceColumns(){return belowReferenceColumns;}
        public Shape shape(){return candidate.shape;}
        public double removal(double x,double z){return abrasion.removal(x,z);}
        @Override public boolean equals(Object value){return value instanceof Accepted a&&candidate.equals(a.candidate)
                &&removedVolume==a.removedVolume&&belowReferenceColumns==a.belowReferenceColumns;}
        @Override public int hashCode(){return java.util.Objects.hash(candidate,removedVolume,belowReferenceColumns);}
    }
    public record Plan(List<Accepted> basins,CausalGraph.Result causal){public Plan{basins=List.copyOf(basins);}}
    public static final CausalGraph.Key<Candidate> CANDIDATE=new CausalGraph.Key<>("geolab:overdeepening_candidate",Candidate.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Accepted> EXCAVATION=new CausalGraph.Key<>("geolab:overdeepening",Accepted.class,CausalGraph.Unit.NONE);
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    private Overdeepening(){}

    /** Absence, not a malformed Shape: sub-block inherited routes do not
     * resolve a directed excavation axis. Keep the ordinary cirque/outlet.
     * This gate runs before Shape construction and all expensive host samples.
     * Other invalid inputs still fail validation; no exceptions are swallowed.
     */
    public static Optional<Candidate> candidateIfApplicable(String id,ScientificTerrainV3.Cut parent,
            ScientificTerrainV3.Outlet outlet,Kind kind,double ice,double rock,Heights host){
        if(id==null||id.isBlank()||parent==null||outlet==null||kind==null||host==null)
            throw new IllegalArgumentException("Missing overdeepening provenance or host");
        ratio(ice);ratio(rock);
        if(flowSpan(outlet)<MIN_FLOW_SPAN)return Optional.empty();
        return Optional.of(candidate(id,parent,outlet,kind,ice,rock,host));
    }

    private static double flowSpan(ScientificTerrainV3.Outlet outlet){
        finite(outlet.x0(),outlet.z0(),outlet.x1(),outlet.z1());
        double span=Math.hypot(outlet.x1()-outlet.x0(),outlet.z1()-outlet.z0());
        finite(span);
        return span;
    }

    public static Candidate candidate(String id,ScientificTerrainV3.Cut parent,ScientificTerrainV3.Outlet outlet,
                                      Kind kind,double ice,double rock,Heights host){
        ratio(ice);ratio(rock);
        double radius=parent.radius()*Math.min(1,parent.ellipticity());
        double axis=Math.atan2(outlet.z1()-outlet.z0(),outlet.x1()-outlet.x0());
        // Broad excavation shares the basin-scale bed, not a .78-radius inner
        // circular hole in a flat tray. Axis/support come from the parent and
        // outflow; the ordinary cirque already has a continuous curved bed.
        double length=Math.min(90,radius*(1.05+.15*parent.morphology().foreLength()));
        double width=Math.min(70,radius*(kind==Kind.FLOW_ELONGATED?.68:
                .9+.075*(parent.morphology().leftWidth()+parent.morphology().rightWidth())));
        // Magnitude is independent of whether the result will pass a label test.
        // Stronger inherited ice and weaker rock allow deeper broad excavation.
        double depth=22+46*ice*(1-.55*rock);
        Shape shape=new Shape(id,parent,outlet,kind,axis,length,width,depth,kind==Kind.ASYMMETRIC?.38:0);
        var b=shape.bounds();List<Column> columns=new ArrayList<>();
        for(int z=(int)Math.floor(b.minZ());z<=Math.ceil(b.maxZ());z++)
            for(int x=(int)Math.floor(b.minX());x<=Math.ceil(b.maxX());x++)columns.add(new Column(x,z,host.at(x,z)));
        return new Candidate(shape,columns,ice,rock);
    }
    public static Plan compile(long seed,String owner,List<Candidate> candidates,double selectionWeight){
        var facts=new java.util.LinkedHashMap<CausalGraph.Ref,CausalGraph.External>();List<CausalGraph.Event> events=new ArrayList<>();
        for(var candidate:candidates){var shape=candidate.shape;var ref=new CausalGraph.Ref(shape.id+"/proposal","candidate");
            if(facts.put(ref,new CausalGraph.External(CANDIDATE,candidate))!=null)throw new IllegalArgumentException("Repeated overdeepening source");
            events.add(new CausalGraph.Event(shape.id,"geolab:broad_glacial_overdeepening",owner,Map.of("candidate",ref),
                    Map.of("selection_weight",selectionWeight),shape.bounds(),1));
        }
        var result=COMPILER.evaluate(seed,1,events,facts);List<Accepted> accepted=new ArrayList<>();
        for(var event:result.events())if(event.outcome() instanceof CausalGraph.Accepted a)accepted.add((Accepted)a.facts().get("excavation"));
        return new Plan(accepted,result);
    }
    public static CausalGraph.Spec spec(){return new CausalGraph.Spec("geolab:broad_glacial_overdeepening",CausalGraph.Scale.LANDFORM,
            CausalGraph.Kind.PROCESS,4,Map.of("candidate",CANDIDATE),Map.of("excavation",EXCAVATION),
            Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1)),Set.of(CausalGraph.Channel.BEDROCK),65537,c->{
        var p=c.read("candidate",Candidate.class);double weight=c.parameter("selection_weight");
        if(p.ancientIce<.45)return new CausalGraph.Absent("insufficient_inherited_ice_erosion",1);
        if(c.random("occupancy",0)>=weight)return new CausalGraph.Absent("ordinary_cirque_without_broad_overdeepening",1);
        c.charge(p.columns.size());var abrasion=accommodate(p);double removed=volume(p,abrasion);int low=lowColumns(p,abrasion);
        // Process first, classification afterward. A real but shallow surviving
        // excavation is not cancelled merely because it cannot earn S20's name.
        if(removed<=0)return new CausalGraph.Absent("no_surviving_abrasion_support",p.columns.size());
        Accepted a=new Accepted(p,removed,low,abrasion);
        return new CausalGraph.Accepted(Map.of("excavation",a),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,p.shape.bounds(),-removed)),p.columns.size());
    });}
    private static GlacialAbrasionField accommodate(Candidate c){
        if(c==null)throw new IllegalArgumentException("No excavation candidate");
        var b=c.shape.bounds();int x0=(int)Math.ceil(b.minX()),z0=(int)Math.ceil(b.minZ());
        int nx=(int)Math.floor(b.maxX())-x0+1,nz=(int)Math.floor(b.maxZ())-z0+1;
        int sourceX=(int)Math.floor(b.minX()),sourceZ=(int)Math.floor(b.minZ());
        int sourceWidth=(int)Math.ceil(b.maxX())-sourceX+1;
        // A maximum *added* slope of 1.25 block/block is a visual resolution
        // proxy. Inherited headwalls are not flattened. Depth remains a budget:
        // narrow surviving footprints cannot spend all of it.
        return GlacialAbrasionField.compile(x0,z0,nx,nz,1.25,(x,z)->{
            var p=c.columns.get((z-sourceZ)*sourceWidth+x-sourceX);return c.shape.removal(x,z,p.host);
        });
    }
    private static double volume(Candidate c,GlacialAbrasionField field){double sum=0;for(var p:c.columns)sum+=field.removal(p.x,p.z);return sum;}
    private static int lowColumns(Candidate c,GlacialAbrasionField field){int count=0;for(var p:c.columns){double removed=field.removal(p.x,p.z);
        if(removed>=2&&p.host-removed<=c.shape.outlet.h1()-2)count++;}return count;}
    private static void ratio(double v){finite(v);if(v<0||v>1)throw new IllegalArgumentException("Ratio outside range");}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite overdeepening value");}
}
