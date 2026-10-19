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
        /** Exact 3D heat-kernel solution for a finite uniformly hot sphere at fixed reference geometry. */
        public double sphereTemperature(double radiusFromCentre,double radius,double seconds){
            double s=Math.sqrt(4*diffusivityM2S*seconds),r=radiusFromCentre;
            double fraction=r<1e-7?erf(radius/s)-2*radius/(s*Math.sqrt(Math.PI))*Math.exp(-radius*radius/(s*s)):
                    .5*(erf((radius+r)/s)+erf((radius-r)/s))+s/(2*r*Math.sqrt(Math.PI))*(Math.exp(-Math.pow((radius+r)/s,2))-Math.exp(-Math.pow((radius-r)/s,2)));
            return countryC+(magmaC-countryC)*Math.max(0,Math.min(1,fraction));
        }
        public double maximumSphereCountryTemperature(double distanceFromWall,double radius){
            double best=countryC,scale=radius*radius/diffusivityM2S;
            for(int i=-16;i<=20;i++)best=Math.max(best,sphereTemperature(radius+distanceFromWall,radius,scale*Math.pow(2,i)));return best;
        }
        private static double erf(double x) {
            double sign=x<0?-1:1,t=1/(1+.3275911*Math.abs(x));
            return sign*(1-(((((1.061405429*t-1.453152027)*t)+1.421413741)*t-.284496736)*t+.254829592)*t*Math.exp(-x*x));
        }
    }
    public enum IntrusionKind { DIKE_X, SILL_Y, SPHERICAL_STOCK }
    public record Intrusion(String id,Box body,MagmaSupply supply,Accommodation accommodation,Cooling cooling,
            int emplacementOrder,int coolingOrder,GeologicalMaterial rock,IntrusionKind kind) {
        public Intrusion(String id,Box body,MagmaSupply supply,Accommodation accommodation,Cooling cooling,int emplacementOrder,int coolingOrder,GeologicalMaterial rock){
            this(id,body,supply,accommodation,cooling,emplacementOrder,coolingOrder,rock,IntrusionKind.DIKE_X);
        }
        public Intrusion { text(id); Objects.requireNonNull(body); Objects.requireNonNull(supply); Objects.requireNonNull(accommodation);
            Objects.requireNonNull(cooling); Objects.requireNonNull(rock);Objects.requireNonNull(kind);
            if(emplacementOrder<0||coolingOrder<=emplacementOrder)throw new IllegalArgumentException("Invalid intrusive chronology"); }
        double halfWidth(){return kind==IntrusionKind.SILL_Y?(body.maxY-body.minY)/2:(body.maxX-body.minX)/2;}
        double centreX(){return (body.minX+body.maxX)/2;}
        double centreY(){return (body.minY+body.maxY)/2;}
        double centreZ(){return (body.minZ+body.maxZ)/2;}
        public double occupiedVolumeM3(){return kind==IntrusionKind.SPHERICAL_STOCK?4*Math.PI*Math.pow(halfWidth(),3)/3:body.volume();}
        public double halfOpening(double x,double z){return kind==IntrusionKind.SPHERICAL_STOCK?
                Math.sqrt(Math.max(0,halfWidth()*halfWidth()-(x-centreX())*(x-centreX())-(z-centreZ())*(z-centreZ()))):halfWidth();}
        public boolean contains(Point p){return kind==IntrusionKind.SPHERICAL_STOCK?
                Math.pow(p.x-centreX(),2)+Math.pow(p.y-centreY(),2)+Math.pow(p.z-centreZ(),2)<halfWidth()*halfWidth():body.contains(p);}
        boolean inSheetPlane(Point p){return p.y>=body.minY&&p.y<body.maxY&&p.z>=body.minZ&&p.z<body.maxZ;}
        public Point priorCountryPoint(Point p) {
            if(contains(p))throw new IllegalArgumentException("Magma occupies new opening, not surviving country rock");
            if(kind==IntrusionKind.DIKE_X){if(!inSheetPlane(p))return p;
                return new Point(p.x-(p.x<centreX()?accommodation.leftDisplacementX:accommodation.rightDisplacementX),p.y,p.z);}
            if(p.x<body.minX||p.x>=body.maxX||p.z<body.minZ||p.z>=body.maxZ)return p;
            double half=halfOpening(p.x,p.z);if(half==0)return p;
            return new Point(p.x,p.y-(p.y<centreY()?-half:half),p.z);
        }
        public record PhaseVolume(double magmaUsedKg,double liquidUsedM3,double coldSolidM3,double wallReturnedM3) {}
        public PhaseVolume phaseVolume(){double solid=occupiedVolumeM3()*(1-rock.properties().porosity()),mass=solid*rock.properties().grainDensityKgM3(),liquid=mass/supply.densityKgM3;
            return new PhaseVolume(mass,liquid,solid,liquid-occupiedVolumeM3());}
        private record ThermalKey(Cooling cooling,IntrusionKind kind,double halfWidth) {}
        private static final Map<ThermalKey,Double> REACHES=new LinkedHashMap<>();
        public double contactReach(){var key=new ThermalKey(cooling,kind,halfWidth());synchronized(REACHES){var old=REACHES.get(key);if(old!=null)return old;
            double lo=0,hi=8*halfWidth();if(maximumHeat(0)<cooling.contactProxyThresholdC)return 0;
            for(int i=0;i<40;i++){double mid=(lo+hi)/2;if(maximumHeat(mid)>=cooling.contactProxyThresholdC)lo=mid;else hi=mid;}
            REACHES.put(key,lo);if(REACHES.size()>128)REACHES.remove(REACHES.keySet().iterator().next());return lo;}}
        private double maximumHeat(double distance){return kind==IntrusionKind.SPHERICAL_STOCK?cooling.maximumSphereCountryTemperature(distance,halfWidth()):cooling.maximumCountryTemperature(distance,halfWidth());}
        public boolean heatedCountry(Point p){
            if(contains(p))return false;double reach=contactReach();if(reach==0)return false;
            if(kind==IntrusionKind.SPHERICAL_STOCK){double r=Math.sqrt(Math.pow(p.x-centreX(),2)+Math.pow(p.y-centreY(),2)+Math.pow(p.z-centreZ(),2));return r<halfWidth()+reach;}
            if(kind==IntrusionKind.SILL_Y){double edge=Math.min(Math.min(p.x-body.minX,body.maxX-p.x),Math.min(p.z-body.minZ,body.maxZ-p.z));
                return edge>=4*halfWidth()&&Math.abs(p.y-centreY())-halfWidth()<reach;}
            double edge=Math.min(Math.min(p.y-body.minY,body.maxY-p.y),Math.min(p.z-body.minZ,body.maxZ-p.z));
            return edge>=4*halfWidth()&&Math.abs(p.x-centreX())-halfWidth()<reach;
        }
        /** All boundary/thermal changes along the current translated vertical ray. */
        public List<Double> rayCuts(double x,double z){var cuts=new ArrayList<Double>();
            if(kind==IntrusionKind.DIKE_X){if(z>=body.minZ&&z<body.maxZ){cuts.add(body.minY);cuts.add(body.maxY);cuts.add(body.minY+4*halfWidth());cuts.add(body.maxY-4*halfWidth());}}
            else if(kind==IntrusionKind.SILL_Y){if(x>=body.minX&&x<body.maxX&&z>=body.minZ&&z<body.maxZ){cuts.add(body.minY);cuts.add(body.maxY);cuts.add(body.minY-contactReach());cuts.add(body.maxY+contactReach());}}
            else {double h=halfOpening(x,z);if(h>0){cuts.add(centreY()-h);cuts.add(centreY()+h);}
                double rr=halfWidth()+contactReach(),delta=rr*rr-(x-centreX())*(x-centreX())-(z-centreZ())*(z-centreZ());if(delta>0){double hot=Math.sqrt(delta);cuts.add(centreY()-hot);cuts.add(centreY()+hot);}}
            return cuts;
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
    private final PaleoVolcanicSection volcanism;
    private final GeologicalPropertyQuery propertyQuery;
    public GeologicalHistory(Parent parent,List<Layer> layers,List<Intrusion> intrusions,double paleoSurfaceY) {
        this(parent,layers,intrusions,paleoSurfaceY,GeologicalFrame.unchanged(),List.of(),List.of());
    }
    public GeologicalHistory(Parent parent,List<Layer> layers,List<Intrusion> intrusions,double paleoSurfaceY,
            GeologicalFrame frame,List<RegionalMetamorphism> metamorphism,List<Unconformity> unconformities) {
        this(parent,layers,intrusions,paleoSurfaceY,frame,metamorphism,unconformities,null);
    }
    public GeologicalHistory(Parent parent,List<Layer> layers,List<Intrusion> intrusions,double paleoSurfaceY,
            GeologicalFrame frame,List<RegionalMetamorphism> metamorphism,List<Unconformity> unconformities,PaleoVolcanicSection volcanism) {
        this.parent=Objects.requireNonNull(parent);this.layers=List.copyOf(layers);this.intrusions=List.copyOf(intrusions);
        this.frame=Objects.requireNonNull(frame);this.metamorphism=List.copyOf(metamorphism);this.unconformities=List.copyOf(unconformities);
        this.volcanism=volcanism;
        finite(paleoSurfaceY);this.paleoSurfaceY=paleoSurfaceY;
        this.audit=GeologicalChecks.inspect(this);
        if(!audit.accepted())throw new IllegalArgumentException("Geological history rejected: "+audit.failures());
        String old=digest(VERSION,parent.toString(),this.layers.toString(),this.intrusions.toString(),Double.toString(paleoSurfaceY));
        String structured=frame.changes().isEmpty()&&metamorphism.isEmpty()&&unconformities.isEmpty()?old:
                digest("geological-structure-v2",old,frame.fingerprint(),this.metamorphism.toString(),this.unconformities.toString());
        fingerprint=volcanism==null?structured:digest("geological-ancient-volcanic-v4",structured,volcanism.fingerprint());
        propertyQuery=new GeologicalPropertyQuery(this);
    }
    public Parent parent(){return parent;} public List<Layer> layers(){return layers;} public List<Intrusion> intrusions(){return intrusions;}
    public double paleoSurfaceY(){return paleoSurfaceY;} public String fingerprint(){return fingerprint;} public Audit audit(){return audit;}
    public GeologicalFrame frame(){return frame;}public List<RegionalMetamorphism> metamorphism(){return metamorphism;}public List<Unconformity> unconformities(){return unconformities;}
    public Optional<PaleoVolcanicSection> volcanism(){return Optional.ofNullable(volcanism);}
    public double presentPaleoSurfaceY(double x,double z){return frame.presentY(x,paleoSurfaceY,z,0);}
    /** Numeric consumer only; never a material identity, orientation or placement certificate. */
    public record PropertySample(Properties properties,double connectedApertureMetres) { }
    public PropertySample projectedProperties(double x,double y,double z){return propertyQuery.sample(x,y,z);}
    public GeologicalMaterial sample(double x,double y,double z) {
        Point present=new Point(x,y,z),country=frame.atEpoch(present,0);
        GeologicalMaterial m=null;int originOrder=0;var contacts=new ArrayList<Intrusion>();
        // Undo actual younger accommodation before querying an older body.
        for(int i=intrusions.size()-1;i>=0;i--){var d=intrusions.get(i);
            if(d.contains(country)){m=d.rock;originOrder=d.coolingOrder;break;}
            if(d.heatedCountry(country))contacts.add(d);
            country=d.priorCountryPoint(country);
        }
        if(m==null&&volcanism!=null){m=volcanism.materialAt(country);if(m!=null)originOrder=volcanism.originOrder(m.origin());}
        if(m==null){m=hostAt(country.y);for(var l:layers)if(l.material.origin().equals(m.origin()))originOrder=l.result.lithificationOrder;}
        for(int i=contacts.size()-1;i>=0;i--){var d=contacts.get(i);
            Lithology changed=switch(m.lithology()){case MUDSTONE->Lithology.HORNFELS_PROXY;case SANDSTONE->Lithology.QUARTZITE_PROXY;case CARBONATE_ROCK->Lithology.MARBLE_PROXY;default->null;};
            if(changed!=null)m=new GeologicalMaterial(m.unitId()+"/contact/"+d.id,changed,m.origin(),
                    new Properties(m.properties().grainDensityKgM3(),m.properties().porosity(),2e-10,.82,.2,"isochoric-contact-teaching-v3"),
                    m.structure(),"finite-heat-contact/"+d.id+"/host="+m.unitId());
        }
        for(var episode:metamorphism)if(episode.order()>originOrder){
            var atMeta=frame.normalUntil(m.structure(),frame.atEpoch(present,originOrder),originOrder,episode.order());
            var input=new GeologicalMaterial(m.unitId(),m.lithology(),m.origin(),m.properties(),atMeta,m.alteration());
            var next=episode.apply(input,frame.atEpoch(present,episode.order()));
            if(next!=input){m=next;originOrder=episode.order();}
        }
        var structure=frame.presentNormal(m.structure(),frame.atEpoch(present,originOrder),originOrder);
        if(!structure.equals(m.structure())){
            var p=m.properties();
            if(structure.connectedApertureMetres()>m.structure().connectedApertureMetres()){
                double ratio=structure.connectedApertureMetres()/Math.max(1e-5,m.structure().connectedApertureMetres());
                p=new Properties(p.grainDensityKgM3(),p.porosity(),Math.min(.01,p.conductivityMPerS()*Math.pow(ratio,3)),p.resistance(),p.jointDensity(),p.calibration()+"/fault-connectivity-cubic-proxy");
            }
            m=new GeologicalMaterial(m.unitId(),m.lithology(),m.origin(),p,structure,m.alteration());
        }
        return m;
    }
    GeologicalMaterial hostAt(double y) {
        for(int i=layers.size()-1;i>=0;i--){var layer=layers.get(i);double top=layer.topY;
            for(var u:unconformities)if(u.erodedUnit.equals(layer.id))top=Math.min(top,u.afterTopY);
            if(y>=layer.baseY&&y<top)return layer.material;}
        throw new IllegalArgumentException("Outside inherited historical sequence; no stone fallback");
    }
    public List<RockInterval> column(int x,int z,int minY,int topY) {
        if(minY>topY)throw new IllegalArgumentException("Empty geological column");
        var cuts=new TreeSet<Integer>();cuts.add(minY);cuts.add(Math.addExact(topY,1));
        for(double y:GeologicalRayCompiler.boundaries(this,x+.5,z+.5,minY,topY))cut(cuts,y,minY,topY);
        if(volcanism!=null)for(double y:volcanism.boundaries(x+.5,z+.5))cut(cuts,frame.presentY(x+.5,y,z+.5,0),minY,topY);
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
    public static GeologicalHistory intrusiveSystem(long seed,long provinceX,long provinceZ) {
        var base=structured(seed,provinceX,provinceZ,false,false);var first=crossSection(seed,provinceX,provinceZ).intrusions.get(0);
        String prefix="geology/"+seed+"/intrusive-system/"+provinceX+"/"+provinceZ;
        double x=provinceX*4096d+1024,z=provinceZ*4096d+1024,radius=600;
        var sillBox=new Box(x-350,x+350,1000,1016,z-800,z+800);
        var stockBox=new Box(x-radius,x+radius,200-radius,200+radius,z-radius,z+radius);
        double earlyMass=(first.occupiedVolumeM3()+sillBox.volume()+4*Math.PI*Math.pow(radius,3)/3)*2650;
        var early=new MagmaSupply(prefix+"/shared-felsic-pulse",earlyMass*1.15,2400,.71);
        var dike=new Intrusion(first.id,first.body,early,first.accommodation,first.cooling,10,11,first.rock);
        var sill=intrusion(prefix+"/sill",sillBox,IntrusionKind.SILL_Y,early,12);
        var stock=intrusion(prefix+"/stock",stockBox,IntrusionKind.SPHERICAL_STOCK,early,14);
        var lateBox=new Box(x+26,x+38,-2000,4000,z-700,z+700);
        var lateSupply=new MagmaSupply(prefix+"/late-mafic-pulse",lateBox.volume()*2950*1.1,2600,.49);
        var late=intrusion(prefix+"/late-dike",lateBox,IntrusionKind.DIKE_X,lateSupply,18);
        var parent=new Parent(base.parent.id,EnumSet.of(Background.SEDIMENTARY,Background.INTRUSIVE),false,1500,0);
        var frame=new GeologicalFrame(List.of(new GeologicalFrame.Fold("geology/"+seed+"/late-fold",40,120,2048,0),new GeologicalFrame.Fault("geology/"+seed+"/late-fault",44,1536,96,3,.001)));
        return new GeologicalHistory(parent,base.layers,List.of(dike,sill,stock,late),10000,frame,List.of(),base.unconformities);
    }
    private static Intrusion intrusion(String id,Box box,IntrusionKind kind,MagmaSupply supply,int age) {
        double half=kind==IntrusionKind.SILL_Y?(box.maxY-box.minY)/2:(box.maxX-box.minX)/2;
        double volume=kind==IntrusionKind.SPHERICAL_STOCK?4*Math.PI*Math.pow(half,3)/3:box.volume();
        var opening=new Accommodation(-half,half,volume/2,volume/2,kind==IntrusionKind.DIKE_X?"tensile-opening-and-cooling-wall-return":
                "prescribed-roof-floor-lift-and-cooling-wall-return/edge-mechanics-unresolved");
        var type=supply.silicaWeightFraction>.66?Lithology.GRANITIC_INTRUSIVE:supply.silicaWeightFraction>.52?Lithology.INTERMEDIATE_INTRUSIVE:Lithology.MAFIC_INTRUSIVE_PROXY;
        double density=type==Lithology.MAFIC_INTRUSIVE_PROXY?2950:2650;
        var rock=new GeologicalMaterial(id,type,id+"/emplaced-and-cooled",new Properties(density,0,1e-10,.85,.18,"intrusive-rock-teaching-v3"),
                new Structure(kind==IntrusionKind.DIKE_X?1:0,kind==IntrusionKind.DIKE_X?0:1,0,false,.0001,id+"/declared-subgrid-joint-family"),"cold-solid/finite-phase-volume-and-cooling");
        var cooling=new Cooling(type==Lithology.MAFIC_INTRUSIVE_PROXY?1100:950,150,1e-6,3.15576e13,450,
                kind==IntrusionKind.SPHERICAL_STOCK?"finite-sensible-heat-sphere-fixed-reference-geometry-v1":"finite-sensible-heat-slab-fixed-reference-geometry-v1");
        return new Intrusion(id,box,supply,opening,cooling,age,age+1,rock,kind);
    }
    public static GeologicalHistory ancientVolcanic(long seed,long px,long pz) {
        String id="geology/"+seed+"/paleo-country";
        var layers=List.of(sedimentLayer(id+"/0",-18000,-1000,Lithology.SANDSTONE,0),
                sedimentLayer(id+"/1",-1000,PaleoVolcanicSection.COUNTRY_TOP,Lithology.MUDSTONE,2),
                sedimentLayer(id+"/cover",PaleoVolcanicSection.COUNTRY_TOP,10000,Lithology.SANDSTONE,10));
        var paleo=PaleoVolcanicSection.execute(seed,px,pz,layers.get(2).material());
        var parent=new Parent(id+"/parent",EnumSet.of(Background.SEDIMENTARY,Background.ANCIENT_VOLCANIC),false,0,0);
        var frame=new GeologicalFrame(List.of(new GeologicalFrame.Fold("geology/"+seed+"/late-fold",40,120,2048,0),
                new GeologicalFrame.Fault("geology/"+seed+"/late-fault",44,1536,96,3,.001)));
        return new GeologicalHistory(parent,layers,List.of(),10000,frame,List.of(),List.of(),paleo);
    }
    public static String digest(String... strings) {
        try {var d=MessageDigest.getInstance("SHA-256");for(String s:strings){byte[] b=s.getBytes(StandardCharsets.UTF_8);d.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);}return HexFormat.of().formatHex(d.digest());}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}
