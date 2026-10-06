package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalMaterial.*;
import com.geolab.worldgen.geology.GeologicalMaterial.Properties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Executed bounded teaching geology. No thermal/mineral survey or elastic propagation solver claim.
 * Initial layers are sourced, compacted and cemented before the fracture opens.
 * A present erosion surface clips this same historical 3D field; it never changes its identity. */
public final class GeologicalHistory {
    public static final String VERSION = "scientific-geology-cross-section-v1";
    public enum Background { SEDIMENTARY, INTRUSIVE, METAMORPHIC, ANCIENT_VOLCANIC }
    public record Parent(String id, Set<Background> allowed, boolean modernVolcanism,
            double maximumOpeningMetres, double strikeRadians) {
        public Parent { text(id); allowed = Collections.unmodifiableSet(EnumSet.copyOf(allowed)); finite(maximumOpeningMetres, strikeRadians);
            if (allowed.isEmpty() || maximumOpeningMetres < 0) throw new IllegalArgumentException("Invalid geological parent"); }
    }
    public record Point(double x, double y, double z) { public Point { finite(x,y,z); } }
    public record Box(double minX,double maxX,double minY,double maxY,double minZ,double maxZ) {
        public Box { finite(minX,maxX,minY,maxY,minZ,maxZ);
            if (minX >= maxX || minY >= maxY || minZ >= maxZ) throw new IllegalArgumentException("Empty historical body"); }
        public boolean contains(Point p) { return p.x>=minX&&p.x<maxX&&p.y>=minY&&p.y<maxY&&p.z>=minZ&&p.z<maxZ; }
        public double volume() { return (maxX-minX)*(maxY-minY)*(maxZ-minZ); }
    }
    public record Sedimentation(String sourceId, String cementSourceId, double solidSupplyM3,
            double cementSolidM3, double initialPorosity, double finalPorosity,
            double depositedBulkM3, double consolidatedBulkM3, double grainDensityKgM3,
            String paleoEnvironment, int depositionOrder, int lithificationOrder) {
        public Sedimentation { text(sourceId); text(cementSourceId); text(paleoEnvironment);
            finite(solidSupplyM3,cementSolidM3,initialPorosity,finalPorosity,depositedBulkM3,consolidatedBulkM3,grainDensityKgM3);
            if (solidSupplyM3<=0||cementSolidM3<0||initialPorosity<0||initialPorosity>=1||finalPorosity<0
                    ||finalPorosity>=initialPorosity||grainDensityKgM3<=0||depositionOrder<0||lithificationOrder<=depositionOrder)
                throw new IllegalArgumentException("Invalid sedimentation/lithification result"); }
    }
    public record Layer(String id, double baseY, double topY, GeologicalMaterial material,
            Sedimentation result, double historicalAreaM2) {
        public Layer { text(id); Objects.requireNonNull(material); Objects.requireNonNull(result);
            finite(baseY,topY,historicalAreaM2); if(baseY>=topY||historicalAreaM2<=0)throw new IllegalArgumentException("Invalid historical layer"); }
    }
    public record MagmaSupply(String id, double massKg, double densityKgM3, double silicaWeightFraction) {
        public MagmaSupply { text(id); finite(massKg,densityKgM3,silicaWeightFraction);
            if(massKg<=0||densityKgM3<=0||silicaWeightFraction<.45||silicaWeightFraction>.78)throw new IllegalArgumentException("Unsupported magma composition/supply"); }
    }
    /** Prescribed tensile opening: wall sweeping volumes are measured from the actual two faces.
     * Rigid side blocks move +/-opening/2; end shear is an unresolved mechanical boundary.
     * No removed country rock becomes sediment credit. This is kinematics, not a stress prediction. */
    public record Accommodation(double leftDisplacementX, double rightDisplacementX,
            double sweptLeftM3, double sweptRightM3, String mechanism) {
        public Accommodation { finite(leftDisplacementX,rightDisplacementX,sweptLeftM3,sweptRightM3); text(mechanism); }
    }
    /** Equal diffusivity finite hot slab in infinite cool country: analytic heat equation.
     * Conserves sensible excess heat per face area; excludes latent heat, fluids and end effects.
     * Contact mineral labels are conditional teaching proxies, never a mineral assemblage prediction. */
    public record Cooling(double magmaC,double countryC,double diffusivityM2S,double elapsedSeconds,
            double contactProxyThresholdC,String model) {
        public Cooling { finite(magmaC,countryC,diffusivityM2S,elapsedSeconds,contactProxyThresholdC); text(model);
            if(magmaC<=countryC||diffusivityM2S<=0||elapsedSeconds<=0||contactProxyThresholdC<=countryC)
                throw new IllegalArgumentException("Invalid finite slab cooling conditions"); }
        public double temperature(double normalDistanceFromCentre,double halfWidth,double seconds) {
            if(seconds<=0||halfWidth<=0)throw new IllegalArgumentException("Invalid cooling query");
            double s=Math.sqrt(4*diffusivityM2S*seconds);
            return countryC+(magmaC-countryC)*.5*(erf((normalDistanceFromCentre+halfWidth)/s)-erf((normalDistanceFromCentre-halfWidth)/s));
        }
        public double maximumCountryTemperature(double distanceFromWall,double halfWidth) {
            if(distanceFromWall<0)throw new IllegalArgumentException("Not country rock");
            double best=countryC,scale=halfWidth*halfWidth/diffusivityM2S;
            for(int i=-16;i<=20;i++)best=Math.max(best,temperature(halfWidth+distanceFromWall,halfWidth,scale*Math.pow(2,i)));
            return best;
        }
        private static double erf(double x) {
            double sign=x<0?-1:1,t=1/(1+.3275911*Math.abs(x));
            return sign*(1-(((((1.061405429*t-1.453152027)*t)+1.421413741)*t-.284496736)*t+.254829592)*t*Math.exp(-x*x));
        }
    }
    public record Intrusion(String id,Box body,MagmaSupply supply,Accommodation accommodation,Cooling cooling,
            int emplacementOrder,int coolingOrder,GeologicalMaterial rock) {
        public Intrusion { text(id); Objects.requireNonNull(body); Objects.requireNonNull(supply); Objects.requireNonNull(accommodation);
            Objects.requireNonNull(cooling); Objects.requireNonNull(rock);
            if(emplacementOrder<0||coolingOrder<=emplacementOrder)throw new IllegalArgumentException("Invalid intrusive chronology"); }
        double halfWidth(){return (body.maxX-body.minX)/2;}
        double centreX(){return (body.minX+body.maxX)/2;}
        boolean inSheetPlane(Point p){return p.y>=body.minY&&p.y<body.maxY&&p.z>=body.minZ&&p.z<body.maxZ;}
        public Point priorCountryPoint(Point p) {
            if(body.contains(p))throw new IllegalArgumentException("Magma occupies new opening, not surviving country rock");
            if(!inSheetPlane(p))return p;
            return new Point(p.x-(p.x<centreX()?accommodation.leftDisplacementX:accommodation.rightDisplacementX),p.y,p.z);
        }
    }
    public record RockInterval(int minY,int maxY,GeologicalMaterial material) {
        public RockInterval { if(minY>maxY)throw new IllegalArgumentException("Empty rock interval"); Objects.requireNonNull(material); }
    }
    public record Audit(Set<String> checks,List<String> failures) {
        public Audit { checks=Set.copyOf(checks); failures=List.copyOf(failures); }
        public boolean accepted(){return failures.isEmpty();}
    }
    private final Parent parent;
    private final List<Layer> layers;
    private final List<Intrusion> intrusions;
    private final double paleoSurfaceY;
    private final String fingerprint;
    private final Audit audit;
    private final GeologicalFrame frame;
    private final List<RegionalMetamorphism> metamorphism;
    public record Unconformity(String id,int order,String erodedUnit,double beforeTopY,double afterTopY,
            double removedSolidKgPerM2,String inheritedReceiver) {
        public Unconformity {text(id);text(erodedUnit);text(inheritedReceiver);finite(beforeTopY,afterTopY,removedSolidKgPerM2);
            if(order<0||beforeTopY<=afterTopY||removedSolidKgPerM2<=0)throw new IllegalArgumentException("No executed unconformity removal");}
    }
    private final List<Unconformity> unconformities;
    public GeologicalHistory(Parent parent,List<Layer> layers,List<Intrusion> intrusions,double paleoSurfaceY) {
        this(parent,layers,intrusions,paleoSurfaceY,GeologicalFrame.unchanged(),List.of(),List.of());
    }
    public GeologicalHistory(Parent parent,List<Layer> layers,List<Intrusion> intrusions,double paleoSurfaceY,
            GeologicalFrame frame,List<RegionalMetamorphism> metamorphism,List<Unconformity> unconformities) {
        this.parent=Objects.requireNonNull(parent);this.layers=List.copyOf(layers);this.intrusions=List.copyOf(intrusions);
        this.frame=Objects.requireNonNull(frame);this.metamorphism=List.copyOf(metamorphism);this.unconformities=List.copyOf(unconformities);
        finite(paleoSurfaceY);this.paleoSurfaceY=paleoSurfaceY;
        this.audit=GeologicalChecks.inspect(this);
        if(!audit.accepted())throw new IllegalArgumentException("Geological history rejected: "+audit.failures());
        String old=digest(VERSION,parent.toString(),this.layers.toString(),this.intrusions.toString(),Double.toString(paleoSurfaceY));
        fingerprint=frame.changes().isEmpty()&&metamorphism.isEmpty()&&unconformities.isEmpty()?old:
                digest("geological-structure-v2",old,frame.fingerprint(),this.metamorphism.toString(),this.unconformities.toString());
    }
    public Parent parent(){return parent;} public List<Layer> layers(){return layers;} public List<Intrusion> intrusions(){return intrusions;}
    public double paleoSurfaceY(){return paleoSurfaceY;} public String fingerprint(){return fingerprint;} public Audit audit(){return audit;}
    public GeologicalFrame frame(){return frame;}public List<RegionalMetamorphism> metamorphism(){return metamorphism;}public List<Unconformity> unconformities(){return unconformities;}
    public double presentPaleoSurfaceY(double x,double z){return frame.presentY(x,paleoSurfaceY,z,0);}
    public GeologicalMaterial sample(double x,double y,double z) {
        Point present=new Point(x,y,z),p=frame.atEpoch(present,0);GeologicalMaterial intrusive=null;int originOrder=0;
        for(int i=intrusions.size()-1;i>=0;i--){var body=intrusions.get(i);var atBody=frame.atEpoch(present,body.emplacementOrder);
            if(body.body.contains(atBody)){intrusive=body.rock;originOrder=body.coolingOrder;break;}}
        Point country=p;
        if(intrusive==null)for(int i=intrusions.size()-1;i>=0;i--)country=intrusions.get(i).priorCountryPoint(country);
        GeologicalMaterial m=intrusive==null?hostAt(country.y):intrusive;
        if(intrusive==null)for(var layer:layers)if(layer.material.origin().equals(m.origin()))originOrder=layer.result.lithificationOrder;
        for(var body:intrusions)if(body.inSheetPlane(p)) {
            if(intrusive!=null)break;
            double distance=Math.abs(p.x-body.centreX())-body.halfWidth();
            if(distance<0)continue;
            // Gaussian heat-kernel upper bound; distant columns need no thermal time survey.
            double bound=2*body.halfWidth()*(body.cooling.magmaC-body.cooling.countryC)
                    /Math.sqrt(2*Math.PI*Math.E)/(body.cooling.contactProxyThresholdC-body.cooling.countryC);
            if(distance>bound)continue;
            // The slab model only claims an inner face, away from unresolved tip/end cooling.
            double edge=Math.min(Math.min(p.y-body.body.minY,body.body.maxY-p.y),Math.min(p.z-body.body.minZ,body.body.maxZ-p.z));
            if(edge<4*body.halfWidth())continue;
            if(body.cooling.maximumCountryTemperature(distance,body.halfWidth())>=body.cooling.contactProxyThresholdC) {
                Lithology changed=switch(m.lithology()){case MUDSTONE->Lithology.HORNFELS_PROXY;case SANDSTONE->Lithology.QUARTZITE_PROXY;case CARBONATE_ROCK->Lithology.MARBLE_PROXY;default->null;};
                if(changed!=null)m=new GeologicalMaterial(m.unitId()+"/contact/"+body.id,changed,m.origin(),
                        new Properties(m.properties().grainDensityKgM3(),m.properties().porosity(),2e-10,.82,.2,"isochoric-slab-contact-teaching-v2"),
                        m.structure(),"finite-slab-heating/"+body.id+"/host="+m.unitId());
            }
        }
        for(var episode:metamorphism)if(episode.order()>originOrder){var next=episode.apply(m,frame.atEpoch(present,episode.order()));if(next!=m){m=next;originOrder=episode.order();}}
        var structure=frame.presentNormal(m.structure(),frame.atEpoch(present,originOrder),originOrder);
        if(!structure.equals(m.structure()))m=new GeologicalMaterial(m.unitId(),m.lithology(),m.origin(),m.properties(),structure,m.alteration());
        return m;
    }
    private GeologicalMaterial hostAt(double y) {
        for(int i=layers.size()-1;i>=0;i--){var layer=layers.get(i);double top=layer.topY;
            for(var u:unconformities)if(u.erodedUnit.equals(layer.id))top=Math.min(top,u.afterTopY);
            if(y>=layer.baseY&&y<top)return layer.material;}
        throw new IllegalArgumentException("Outside inherited historical sequence; no stone fallback");
    }
    public List<RockInterval> column(int x,int z,int minY,int topY) {
        if(minY>topY)throw new IllegalArgumentException("Empty geological column");
        var cuts=new TreeSet<Integer>();cuts.add(minY);cuts.add(Math.addExact(topY,1));
        for(var layer:layers){cut(cuts,frame.presentY(x+.5,layer.baseY,z+.5,0),minY,topY);cut(cuts,frame.presentY(x+.5,layer.topY,z+.5,0),minY,topY);}
        for(var u:unconformities)cut(cuts,frame.presentY(x+.5,u.afterTopY,z+.5,u.order),minY,topY);
        for(var d:intrusions){cut(cuts,frame.presentY(x+.5,d.body.minY,z+.5,d.emplacementOrder),minY,topY);cut(cuts,frame.presentY(x+.5,d.body.maxY,z+.5,d.emplacementOrder),minY,topY);
            cut(cuts,frame.presentY(x+.5,d.body.minY+4*d.halfWidth(),z+.5,d.emplacementOrder),minY,topY);cut(cuts,frame.presentY(x+.5,d.body.maxY-4*d.halfWidth(),z+.5,d.emplacementOrder),minY,topY);}
        for(var m:metamorphism){cut(cuts,frame.presentY(x+.5,m.affected().minY(),z+.5,m.order()),minY,topY);cut(cuts,frame.presentY(x+.5,m.affected().maxY(),z+.5,m.order()),minY,topY);}
        var result=new ArrayList<RockInterval>();Integer previous=null;
        for(int next:cuts){if(previous!=null){var m=sample(x+.5,previous+.5,z+.5);
            if(!result.isEmpty()&&result.get(result.size()-1).material.equals(m)){var old=result.remove(result.size()-1);result.add(new RockInterval(old.minY,next-1,m));}
            else result.add(new RockInterval(previous,next-1,m));}previous=next;}
        return List.copyOf(result);
    }
    static void cut(Set<Integer> cuts,double y,int minY,int maxY){double block=Math.ceil(y-.5);if(block>minY&&block<=maxY)cuts.add((int)block);}
    public static GeologicalHistory crossSection(long seed,long provinceX,long provinceZ) {
        String prefix="geology/"+seed;
        var parent=new Parent(prefix+"/declared-alpine-background",EnumSet.of(Background.SEDIMENTARY,Background.INTRUSIVE),false,32,0);
        var layers=new ArrayList<Layer>();double area=60_000_000d*60_000_000d;
        // Finite declared ancient basin. Below/above the displayed slice remains historical, not compressed into 8192m.
        Lithology[] types={Lithology.SANDSTONE,Lithology.MUDSTONE,Lithology.CARBONATE_ROCK,Lithology.SANDSTONE,Lithology.MUDSTONE};
        for(int i=0;i<types.length;i++){
            double base=-18000+i*5600,top=base+5600,porosity=types[i]==Lithology.SANDSTONE?.08:.04;
            String id=prefix+"/stratum/"+i;double total=(top-base)*area*(1-porosity),cement=total*.01,clasts=total-cement;
            var result=new Sedimentation(id+"/sediment-input",id+"/cement-input",clasts,cement,.38,porosity,
                    clasts/(1-.38),(clasts+cement)/(1-porosity),types[i]==Lithology.CARBONATE_ROCK?2700:2650,
                    types[i]==Lithology.CARBONATE_ROCK?"declared-ancient-carbonate-shelf":"declared-ancient-clastic-basin",i*2,i*2+1);
            var rock=new GeologicalMaterial(id,types[i],id+"/deposition-and-lithification",new Properties(result.grainDensityKgM3,porosity,
                    types[i]==Lithology.MUDSTONE?1e-11:2e-8,types[i]==Lithology.MUDSTONE?.45:.7,.28,"regional-rock-teaching-v1"),
                    new Structure(0,1,0,false,.0002,id+"/bedding-and-subgrid-joints"),"unmodified");
            layers.add(new Layer(id,base,top,rock,result,area));
        }
        // Absolute 4096m provinces, unrelated to chunk or 512m publishing boundaries.
        long draw=Long.parseUnsignedLong(digest(Long.toString(seed),"dike-offset").substring(0,16),16);
        double x=provinceX*4096d+1024+Long.remainderUnsigned(draw,2048),z=provinceZ*4096d+2048;
        var box=new Box(x-6,x+6,-10000,8000,z-1500,z+1500);String id=prefix+"/dike/"+provinceX+"/"+provinceZ;
        double mass=box.volume()*2650;
        var supply=new MagmaSupply(id+"/finite-magma",mass*1.1,2400,.71);
        double face=(box.maxY-box.minY)*(box.maxZ-box.minZ);
        var opening=new Accommodation(-6,6,6*face,6*face,"prescribed-tensile-fracture-opening/edge-shear-unresolved");
        var cooling=new Cooling(950,150,1e-6,3.15576e13,450,"finite-sensible-heat-equal-diffusivity-slab-v1");
        var rock=new GeologicalMaterial(id,Lithology.GRANITIC_INTRUSIVE,id+"/emplaced-and-cooled",new Properties(2650,0,1e-10,.85,.18,"regional-rock-teaching-v1"),
                new Structure(1,0,0,false,.0001,id+"/sheet-normal-and-cooling"),"cold-solid/chilled-margin-submetre");
        return new GeologicalHistory(parent,layers,List.of(new Intrusion(id,box,supply,opening,cooling,10,11,rock)),10000);
    }
    public static GeologicalHistory structured(long seed,long provinceX,long provinceZ,boolean metamorphic) {
        return structured(seed,provinceX,provinceZ,metamorphic,true);
    }
    public static GeologicalHistory structured(long seed,long provinceX,long provinceZ,boolean metamorphic,boolean includeIntrusions) {
        var initial=crossSection(seed,provinceX,provinceZ);String prefix="geology/"+seed;
        var layers=List.of(sedimentLayer(prefix+"/layered/0",-18000,-1000,Lithology.SANDSTONE,0),
                sedimentLayer(prefix+"/layered/1",-1000,1400,Lithology.MUDSTONE,2),
                sedimentLayer(prefix+"/layered/2",1000,3400,Lithology.SANDSTONE,6),
                sedimentLayer(prefix+"/layered/3",3400,10000,Lithology.CARBONATE_ROCK,8));
        var eroded=layers.get(1);double removed=400*(1-eroded.material.properties().porosity())*eroded.material.properties().grainDensityKgM3();
        var u=new Unconformity(prefix+"/erosional-hiatus",4,eroded.id,1400,1000,removed,"inherited-ancient-basin-export");
        var frame=new GeologicalFrame(List.of(new GeologicalFrame.Fold(prefix+"/fold",12,120,2048,0),
                new GeologicalFrame.Fault(prefix+"/fault",16,1536,96,3,.001)));
        var policy=new Parent(initial.parent.id,metamorphic?EnumSet.of(Background.SEDIMENTARY,Background.INTRUSIVE,Background.METAMORPHIC):initial.parent.allowed,
                false,initial.parent.maximumOpeningMetres,0);
        List<RegionalMetamorphism> episodes=List.of();
        if(metamorphic){var origins=new TreeSet<String>();layers.forEach(l->origins.add(l.material.origin()));initial.intrusions.forEach(d->origins.add(d.rock.origin()));
            episodes=List.of(new RegionalMetamorphism(prefix+"/regional-burial",14,new Box(-30000000,30000000,-20000,12000,-30000000,30000000),
                    480,.48,18000,3.15576e13,.2,new Structure(0,1,0,true,.0002,"declared-regional-compressive-strain"),origins));}
        return new GeologicalHistory(policy,layers,includeIntrusions?initial.intrusions:List.of(),10000,frame,episodes,List.of(u));
    }
    private static Layer sedimentLayer(String id,double base,double top,Lithology type,int age) {
        double area=60_000_000d*60_000_000d,porosity=type==Lithology.SANDSTONE?.08:.04,density=type==Lithology.CARBONATE_ROCK?2700:2650;
        double total=(top-base)*area*(1-porosity),cement=total*.01,clasts=total-cement;
        var result=new Sedimentation(id+"/sediment-input",id+"/cement-input",clasts,cement,.38,porosity,clasts/(1-.38),(clasts+cement)/(1-porosity),density,"declared-ancient-basin",age,age+1);
        var rock=new GeologicalMaterial(id,type,id+"/deposition-and-lithification",new Properties(density,porosity,type==Lithology.MUDSTONE?1e-11:2e-8,type==Lithology.MUDSTONE?.45:.7,.28,"regional-rock-teaching-v1"),
                new Structure(0,1,0,false,.0002,id+"/bedding"),"unmodified");
        return new Layer(id,base,top,rock,result,area);
    }
    public static String digest(String... strings) {
        try {var d=MessageDigest.getInstance("SHA-256");for(String s:strings){byte[] b=s.getBytes(StandardCharsets.UTF_8);d.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);}return HexFormat.of().formatHex(d.digest());}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}
