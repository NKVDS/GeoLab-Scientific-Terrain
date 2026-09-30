package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Directional, compact-support excavation. Dimensions are educational proxies,
 * not a calibrated ice mechanics law. No material deposition or water writes. */
public final class CirqueFloorIncision {
    public static final CausalGraph.Key<ScientificTerrainV3.Cut> PARENT=new CausalGraph.Key<>("geolab:cirque_cut",ScientificTerrainV3.Cut.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Double> JOINTS=new CausalGraph.Key<>("geolab:joint_density",Double.class,CausalGraph.Unit.RATIO);
    public static final CausalGraph.Key<Double> STRIKE=new CausalGraph.Key<>("geolab:joint_strike",Double.class,CausalGraph.Unit.RADIANS);
    public static final CausalGraph.Key<Double> ICE=new CausalGraph.Key<>("geolab:ancient_ice",Double.class,CausalGraph.Unit.RATIO);
    public static final CausalGraph.Key<Slot> SLOT=new CausalGraph.Key<>("geolab:floor_slot",Slot.class,CausalGraph.Unit.NONE);
    private record Survey(Slot slot,GlacialAbrasionField field){}
    private static final CausalGraph.Key<Survey> SURVEY=new CausalGraph.Key<>("geolab:floor_abrasion_survey",Survey.class,CausalGraph.Unit.NONE);
    private static final CausalGraph.Key<GlacialAbrasionField> FIELD=new CausalGraph.Key<>("geolab:floor_abrasion_field",GlacialAbrasionField.class,CausalGraph.Unit.NONE);
    public record Realization(GlacialAbrasionField field,CausalGraph.Result causal){}
    private static final CausalGraph REALIZER=new CausalGraph(List.of(new CausalGraph.Spec(
            "geolab:accommodate_floor_abrasion",CausalGraph.Scale.LOCAL,CausalGraph.Kind.PROCESS,4,
            Map.of("survey",SURVEY),Map.of("field",FIELD),Map.of(),Set.of(CausalGraph.Channel.BEDROCK),70000,c->{
        var survey=c.read("survey",Survey.class);var field=survey.field;c.charge(field.columnCount());
        double volume=field.removedVolume();
        if(volume==0)return new CausalGraph.Absent("no_surviving_local_abrasion_support",field.columnCount());
        return new CausalGraph.Accepted(Map.of("field",field),List.of(new CausalGraph.Effect(
                CausalGraph.Channel.BEDROCK,survey.slot.bounds(),-volume)),field.columnCount());
    })));
    public static Realization realize(long seed,Slot slot,Overdeepening.Heights host){
        var field=slot.accommodate(host);var ref=new CausalGraph.Ref(slot.id()+"/survey","survey");
        var event=new CausalGraph.Event(slot.id()+"/abrasion","geolab:accommodate_floor_abrasion",slot.parent().id(),
                Map.of("survey",ref),Map.of(),slot.bounds(),1);
        var causal=REALIZER.evaluate(seed,1,List.of(event),Map.of(ref,new CausalGraph.External(SURVEY,new Survey(slot,field))));
        return new Realization(field,causal);
    }
    public record Slot(String id,ScientificTerrainV3.Cut parent,double x,double z,double axis,double length,double width,double depth){
        public Slot {
            if(id==null||id.isBlank()||parent==null||!Double.isFinite(x)||!Double.isFinite(z)||!Double.isFinite(axis)
                    ||!Double.isFinite(length)||!Double.isFinite(width)||!Double.isFinite(depth)
                    ||length<=0||width<=0||depth<=0)throw new IllegalArgumentException("Invalid floor abrasion proposal");
        }
        /** Proposal upper bound, not the spatially accommodated final bed. */
        public double removal(double px,double pz,double host){
            double dx=px-x,dz=pz-z;
            double u=(Math.cos(axis)*dx+Math.sin(axis)*dz)/length,v=(-Math.sin(axis)*dx+Math.cos(axis)*dz)/width;
            double weight=GlacialAbrasionProfile.weight(u,v,parent.morphology(),2);if(weight==0)return 0;
            // A later/deeper crossing valley may already have removed this host.
            // Do not carve a second slot into that unrelated lower bed.
            double survival=Math.max(0,Math.min(1,(host-parent.floor()+8)/6));
            return Math.min(depth*weight*survival,Math.max(0,host+48));
        }
        public CausalGraph.Bounds bounds(){
            double ex=Math.hypot(length*Math.cos(axis),width*Math.sin(axis));
            double ez=Math.hypot(length*Math.sin(axis),width*Math.cos(axis));
            return new CausalGraph.Bounds(x-ex,parent.floor()-depth-3,z-ez,x+ex,parent.floor()+3,z+ez);
        }
        public GlacialAbrasionField accommodate(Overdeepening.Heights host){
            var b=bounds();int x0=(int)Math.ceil(b.minX()),z0=(int)Math.ceil(b.minZ());
            return GlacialAbrasionField.compile(x0,z0,(int)Math.floor(b.maxX())-x0+1,
                    (int)Math.floor(b.maxZ())-z0+1,.85,(px,pz)->removal(px,pz,host.at(px,pz)));
        }
    }
    private CirqueFloorIncision(){}
    public static CausalGraph.Spec spec(){
        return new CausalGraph.Spec("geolab:directional_floor_incision",CausalGraph.Scale.LOCAL,CausalGraph.Kind.FACT,3,
                Map.of("parent",PARENT,"joints",JOINTS,"strike",STRIKE,"ice",ICE),Map.of("slot",SLOT),
                Map.of("selection_weight",new CausalGraph.Parameter(CausalGraph.Unit.RATIO,0,1),
                       "depth_factor",new CausalGraph.Parameter(CausalGraph.Unit.NONE,.5,1.5)),
                Set.of(),8,c->{
            var parent=c.read("parent",ScientificTerrainV3.Cut.class);
            double joints=c.read("joints",Double.class),strike=c.read("strike",Double.class),ice=c.read("ice",Double.class);
            double weight=c.parameter("selection_weight"),factor=c.parameter("depth_factor");
            if(joints<.25||ice<.35)return new CausalGraph.Absent("insufficient_fractured_ice_bed",1);
            if(c.random("occupancy",0)>=weight)return new CausalGraph.Absent("no_localized_floor_incision",1);
            // The incision is a down-valley feature first. Bedrock strike can
            // bias the path, but must not turn it across the basin outlet: the
            // old 65% strike blend made unrelated cross-shaped cuts possible.
            double axis=.5*Math.atan2(.20*Math.sin(2*strike)+.80*Math.sin(2*parent.axis()),
                    .20*Math.cos(2*strike)+.80*Math.cos(2*parent.axis()));
            if(Math.cos(axis-parent.axis())<0)axis+=Math.PI;
            double footprint=parent.radius()*Math.min(1,parent.ellipticity());
            double offset=(c.random("offset",0)-.5)*footprint*.24;
            // A local abrasion hollow is not a fracture-width saw cut. Width
            // follows surviving basin scale; deeper proposals asymptotically
            // consume the available cross-section instead of growing without it.
            double length=footprint*.62,width=footprint*(.30+.12*(1-joints));
            double budget=(8+16*ice*joints)*factor,capacity=width*.75;
            double depth=capacity*(-Math.expm1(-budget/capacity));
            Slot slot=new Slot(c.eventId(),parent,parent.x()-Math.sin(axis)*offset,parent.z()+Math.cos(axis)*offset,axis,length,width,depth);
            // Proposal-stage output only. The spatially surveyed field below
            // owns realized erosion; the old analytic ellipse volume is neither
            // this inherited shape nor the surviving host and cannot be a debit.
            return new CausalGraph.Accepted(Map.of("slot",slot),List.of(),2);
        });
    }
}
