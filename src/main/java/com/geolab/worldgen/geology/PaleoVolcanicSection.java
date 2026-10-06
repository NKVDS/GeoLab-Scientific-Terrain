package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import static com.geolab.worldgen.geology.GeologicalMaterial.*;
import com.geolab.worldgen.geology.GeologicalMaterial.Properties;
import java.util.*;

/** Finite ancient emplacement on frozen paleo terrain, at 8m horizontal / 1m vertical resolution.
 * Static slope-directed aa lobes, hot ash-flow and cold ash-fall are teaching models;
 * not fluid dynamics, mineral reactions, or permission for a modern volcano. */
public final class PaleoVolcanicSection {
    public static final String VERSION="paleo-flow-ash-burial-v1";
    public static final int CELL_METRES=8,PROVINCE_METRES=4096,COUNTRY_TOP=1200;
    public record Cell(int x,int z) implements Comparable<Cell>{
        public int compareTo(Cell b){int c=Integer.compare(z,b.z);return c==0?Integer.compare(x,b.x):c;}
    }
    public record PaleoSurface(String id,int order,long provinceX,long provinceZ) {
        public PaleoSurface {text(id);if(order<0)throw new IllegalArgumentException("Invalid paleo epoch");}
        public int bed(Cell c){return (int)Math.floor(800-300*Math.cos(2*Math.PI*(c.x+4-provinceX*4096d-1024)/4096)
                +40*Math.sin(2*Math.PI*(c.z+4-provinceZ*4096d)/4096));}
        public String fingerprint(){return digest("independent-paleo-surface-v1",toString(),"8m-cells/metre-Y/eroded-country-top=1200");}
    }
    public enum Facies { AA_BASE,AA_INTERIOR,AA_TOP,ASH_FLOW_WELDED_PROXY,ASH_FALL_CEMENTED }
    public record Unit(int minY,int maxY,GeologicalMaterial rock,int order,Facies facies,double cementKg) {
        public Unit {Objects.requireNonNull(rock);Objects.requireNonNull(facies);finite(cementKg);
            if(minY>maxY||order<0||cementKg<0)throw new IllegalArgumentException("Invalid volcanic unit");}
        public double bulkM3(){return ((long)maxY-minY+1)*64;}
        public double solidM3(){return bulkM3()*(1-rock.properties().porosity());}
        public double massKg(){return solidM3()*rock.properties().grainDensityKgM3();}
    }
    public record Step(int ordinal,Cell cell,int beforeTopY,int afterTopY) {}
    public record Pulse(String id,int order,MagmaSupply magma,List<Step> steps,double solidifiedMagmaKg,
            String surfaceFingerprint,Cooling cooling) {
        public Pulse {text(id);Objects.requireNonNull(magma);Objects.requireNonNull(cooling);steps=List.copyOf(steps);text(surfaceFingerprint);finite(solidifiedMagmaKg);
            if(order<0||solidifiedMagmaKg<=0||steps.isEmpty())throw new IllegalArgumentException("No volcanic mass");}
    }
    /** Numeric conditions for a conditional welding proxy. Threshold/duration are explicit
     * uncalibrated recipe parameters, not universal tuff criteria. */
    public record AshConditions(Cooling hotFlowCooling,Cooling coldFallCooling,double holdingSeconds,
            double weldingProxyC,double initialPorosity) {
        public AshConditions {Objects.requireNonNull(hotFlowCooling);Objects.requireNonNull(coldFallCooling);finite(holdingSeconds,weldingProxyC,initialPorosity);
            if(holdingSeconds<=0||weldingProxyC<=0||initialPorosity<=0||initialPorosity>=1)throw new IllegalArgumentException("Invalid ash conditions");}
    }
    public record AshResult(String id,int order,MagmaSupply magma,double emittedAshKg,double volatileExportKg,
            double cementInputKg,double looseBulkM3,double lithifiedBulkM3,AshConditions conditions) {
        public AshResult {text(id);Objects.requireNonNull(magma);Objects.requireNonNull(conditions);finite(emittedAshKg,volatileExportKg,cementInputKg,looseBulkM3,lithifiedBulkM3);
            if(order<0||emittedAshKg<=0||volatileExportKg<0||cementInputKg<0||looseBulkM3<=0||lithifiedBulkM3<=0)throw new IllegalArgumentException("Invalid ash account");}
    }
    public record BurialResult(String sourceId,int order,double additionalBulkM3,double sedimentSolidM3,
            double cementSolidM3,double initialBulkM3,double consolidatedBulkM3) {
        public BurialResult {text(sourceId);finite(additionalBulkM3,sedimentSolidM3,cementSolidM3,initialBulkM3,consolidatedBulkM3);
            if(order<0||additionalBulkM3<=0||sedimentSolidM3<=0||cementSolidM3<=0||initialBulkM3<=0||consolidatedBulkM3<=0)throw new IllegalArgumentException("Invalid burial source");}
    }
    private final PaleoSurface surface;
    private final Map<Cell,List<Unit>> units;
    private final List<Pulse> pulses;
    private final AshResult ash;
    private final BurialResult burial;
    private final double inheritedErodedCountryKg;
    private final String fingerprint;
    private final GeologicalMaterial burialRock;
    private final Map<String,Integer> originOrders;
    public PaleoVolcanicSection(PaleoSurface surface,Map<Cell,List<Unit>> units,List<Pulse> pulses,AshResult ash,
            BurialResult burial,double eroded,GeologicalMaterial burialRock){
        this.surface=Objects.requireNonNull(surface);var frozen=new TreeMap<Cell,List<Unit>>();units.forEach((c,v)->frozen.put(c,List.copyOf(v)));
        this.units=Collections.unmodifiableMap(frozen);this.pulses=List.copyOf(pulses);this.ash=Objects.requireNonNull(ash);this.burial=Objects.requireNonNull(burial);
        inheritedErodedCountryKg=eroded;this.burialRock=Objects.requireNonNull(burialRock);
        var ages=new HashMap<String,Integer>();ages.put(burialRock.origin(),burial.order);
        frozen.values().forEach(list->list.forEach(u->{var age=ages.putIfAbsent(u.rock.origin(),u.order);
            if(age!=null&&age!=u.order)throw new IllegalArgumentException("Conflicting origin epochs");}));originOrders=Map.copyOf(ages);
        var failures=inspect();if(!failures.isEmpty())throw new IllegalArgumentException("Ancient volcanic section rejected: "+failures);
        fingerprint=digest(VERSION,surface.fingerprint(),this.units.toString(),this.pulses.toString(),ash.toString(),burial.toString(),Double.toString(eroded),burialRock.toString());
    }
    public PaleoSurface surface(){return surface;}public Map<Cell,List<Unit>> units(){return units;}public List<Pulse> pulses(){return pulses;}
    public AshResult ash(){return ash;}public BurialResult burial(){return burial;}public String fingerprint(){return fingerprint;}
    public double inheritedErodedCountryKg(){return inheritedErodedCountryKg;}public GeologicalMaterial burialRock(){return burialRock;}
    private static Cell cell(double x,double z){return new Cell(Math.toIntExact((long)Math.floor(x/8)*8),Math.toIntExact((long)Math.floor(z/8)*8));}
    public GeologicalMaterial materialAt(Point p){
        var c=cell(p.x(),p.z());int top=surface.bed(c);
        for(var u:units.getOrDefault(c,List.of())){if(p.y()>=u.minY&&p.y()<u.maxY+1d)return u.rock;top=u.maxY;}
        return p.y()>=top+1&&p.y()<COUNTRY_TOP?burialRock:null;
    }
    public int originOrder(String origin){var age=originOrders.get(origin);if(age==null)throw new IllegalArgumentException("Unknown volcanic origin");return age;}
    public List<Double> boundaries(double x,double z){var c=cell(x,z);var cuts=new ArrayList<Double>();cuts.add(surface.bed(c)+1d);cuts.add((double)COUNTRY_TOP);
        for(var u:units.getOrDefault(c,List.of())){cuts.add((double)u.minY);cuts.add(u.maxY+1d);}return cuts;}
    public List<String> inspect(){
        var failures=new ArrayList<String>();var rebuilt=new HashMap<Cell,Integer>();var credits=new HashMap<String,MagmaSupply>();var spent=new HashMap<String,Double>();
        record Expected(int y,int age,Facies facies) {}
        var expected=new HashMap<Cell,List<Expected>>();
        int previousAge=surface.order;
        for(var p:pulses){if(p.order<=previousAge||!p.surfaceFingerprint.equals(surface.fingerprint()))failures.add("Wrong paleo state/epoch");previousAge=p.order;
            Step previous=null;int ordinal=0;
            for(var step:p.steps){int before=rebuilt.getOrDefault(step.cell,surface.bed(step.cell));
                if(step.ordinal!=ordinal++||before!=step.beforeTopY||step.afterTopY-step.beforeTopY!=3||!inside(step.cell))failures.add("Lava has no exact receiving bed");
                if(previous!=null&&!step.cell.equals(previous.cell)&&(Math.abs(step.cell.x-previous.cell.x)+Math.abs(step.cell.z-previous.cell.z)!=8||step.beforeTopY>previous.afterTopY))
                    failures.add("Lava moved against its ancient head");
                rebuilt.put(step.cell,step.afterTopY);previous=step;
                var bands=expected.computeIfAbsent(step.cell,k->new ArrayList<>());
                for(int band=0;band<3;band++)bands.add(new Expected(before+1+band,p.order,band==0?Facies.AA_BASE:band==1?Facies.AA_INTERIOR:Facies.AA_TOP));
            }
            credit(credits,spent,p.magma,p.solidifiedMagmaKg,failures);
            if(p.magma.silicaWeightFraction()>=.52)failures.add("Aa template only supports basaltic composition");
        }
        double ashMass=0,cement=0,loose=0,bulk=0;var actualLava=new HashMap<String,Double>();var lavaThickness=new HashMap<String,Map<Cell,Integer>>();
        for(var entry:units.entrySet()){
            if(!inside(entry.getKey()))failures.add("Volcanic unit outside inherited receiver");
            int top=surface.bed(entry.getKey()),age=surface.order,index=0;
            for(var u:entry.getValue()){
                if(u.minY!=top+1||u.order<age||u.maxY>=COUNTRY_TOP)failures.add("Gapped/overlapping/reversed ancient units");top=u.maxY;age=u.order;
                if(u.order<ash.order){
                    var bands=expected.getOrDefault(entry.getKey(),List.of());
                    if(index>=bands.size()||u.minY!=u.maxY||!bands.get(index).equals(new Expected(u.minY,u.order,u.facies)))failures.add("Unit geometry differs from actual lava steps");index++;
                    var pulse=pulses.stream().filter(p->p.order==u.order).findFirst().orElse(null);
                    if(pulse==null){failures.add("Unit without executed pulse");continue;}
                    actualLava.merge(pulse.id,u.massKg(),Double::sum);lavaThickness.computeIfAbsent(pulse.id,k->new HashMap<>()).merge(entry.getKey(),u.maxY-u.minY+1,Integer::sum);
                    if(u.cementKg!=0||u.rock.lithology()!=(u.facies==Facies.AA_BASE?Lithology.BASALT_BRECCIA_PROXY:Lithology.BASALT)
                            ||!u.rock.origin().equals(pulse.id+"/erupted-and-cooled"))failures.add("Flow facies/source mismatch");
                }else if(u.order==ash.order){
                    ashMass+=u.massKg()-u.cementKg;cement+=u.cementKg;bulk+=u.bulkM3();loose+=(u.massKg()-u.cementKg)/u.rock.properties().grainDensityKgM3()/(1-ash.conditions.initialPorosity);
                    boolean hot=u.facies==Facies.ASH_FLOW_WELDED_PROXY;var cooling=hot?ash.conditions.hotFlowCooling:ash.conditions.coldFallCooling;
                    double half=(u.maxY-u.minY+1)/2d;
                    if(u.rock.lithology()!=Lithology.CONSOLIDATED_TUFF||!u.rock.origin().equals(ash.id+"/exploded-deposited-and-lithified"))failures.add("Unsupported ash proxy");
                    if(hot&&(u.cementKg!=0||cooling.temperature(0,half,ash.conditions.holdingSeconds)<ash.conditions.weldingProxyC))failures.add("Cold/thin ash has no thermal support for welding proxy");
                    if(!hot&&(u.facies!=Facies.ASH_FALL_CEMENTED||u.cementKg<=0))failures.add("Cold fall has no external cement");
                    if(cooling.temperature(0,half,cooling.elapsedSeconds())>cooling.countryC()+5)failures.add("Ancient ash still hot");
                }else failures.add("Unknown volcanic epoch");
            }
            if(index!=expected.getOrDefault(entry.getKey(),List.of()).size())failures.add("Missing executed lava bands");
        }
        if(expected.keySet().stream().anyMatch(c->!units.containsKey(c)))failures.add("Executed lava has no frozen occupancy");
        for(var p:pulses){
            if(!GeologicalChecks.close(actualLava.getOrDefault(p.id,0d),p.solidifiedMagmaKg))failures.add("Lava mass differs from frozen lobes");
            double half=lavaThickness.getOrDefault(p.id,Map.of()).values().stream().mapToInt(i->i).max().orElse(0)/2d;
            if(half<=0||p.cooling.temperature(0,Math.max(.5,half),p.cooling.elapsedSeconds())>p.cooling.countryC()+5)failures.add("Pulse not cooled before later emplacement");
        }
        credit(credits,spent,ash.magma,ash.emittedAshKg+ash.volatileExportKg,failures);
        for(var e:spent.entrySet())if(e.getValue()>credits.get(e.getKey()).massKg()*(1+1e-12))failures.add("Magma source reused/overdrawn");
        if(ash.order<=previousAge||ash.magma.silicaWeightFraction()<=.66||!GeologicalChecks.close(ashMass,ash.emittedAshKg)
                ||!GeologicalChecks.close(cement,ash.cementInputKg)||!GeologicalChecks.close(bulk,ash.lithifiedBulkM3)
                ||!GeologicalChecks.close(loose,ash.looseBulkM3)||ash.looseBulkM3<=ash.lithifiedBulkM3)failures.add("Ash source/consolidation account mismatch");
        double[] measured=basinVolumes();
        if(burial.order<=ash.order||!GeologicalChecks.close(burial.additionalBulkM3,measured[0])||!GeologicalChecks.close(inheritedErodedCountryKg,measured[1])
                ||!GeologicalChecks.close(burial.consolidatedBulkM3,burial.additionalBulkM3)
                ||!GeologicalChecks.close(burial.sedimentSolidM3+burial.cementSolidM3,burial.additionalBulkM3*(1-burialRock.properties().porosity()))
                ||!GeologicalChecks.close(burial.initialBulkM3*.62,burial.sedimentSolidM3))failures.add("Burial/ancient erosion not closed");
        return List.copyOf(failures);
    }
    private boolean inside(Cell c){long ox=surface.provinceX*4096,oz=surface.provinceZ*4096;return c.x>=ox&&c.x<ox+4096&&c.z>=oz&&c.z<oz+4096&&Math.floorMod(c.x,8)==0&&Math.floorMod(c.z,8)==0;}
    private double[] basinVolumes(){
        double fill=0,eroded=0;int ox=Math.toIntExact(surface.provinceX*4096),oz=Math.toIntExact(surface.provinceZ*4096);
        for(int z=oz;z<oz+4096;z+=8)for(int x=ox;x<ox+4096;x+=8){var c=new Cell(x,z);int ground=surface.bed(c),top=ground;
            var list=units.get(c);if(list!=null&&!list.isEmpty())top=list.get(list.size()-1).maxY;
            fill+=(COUNTRY_TOP-top)*64d;eroded+=(COUNTRY_TOP-ground)*64d*.96*2650;
        }return new double[]{fill,eroded};
    }
    private static void credit(Map<String,MagmaSupply> credits,Map<String,Double> spent,MagmaSupply source,double mass,List<String> failures){
        var old=credits.putIfAbsent(source.id(),source);if(old!=null&&!old.equals(source))failures.add("Conflicting finite magma source");spent.merge(source.id(),mass,Double::sum);
    }
    public static PaleoVolcanicSection execute(long seed,long px,long pz,GeologicalMaterial cover){
        String id="geology/"+seed+"/ancient-volcanic/"+px+"/"+pz;
        var surface=new PaleoSurface(id+"/pre-eruption-eroded-surface",4,px,pz);var units=new TreeMap<Cell,List<Unit>>();var tops=new HashMap<Cell,Integer>();
        var pulses=new ArrayList<Pulse>();int ox=Math.toIntExact(px*4096),oz=Math.toIntExact(pz*4096);
        for(int episode=0;episode<2;episode++){
            int order=6+episode;String pulseId=id+"/basalt-pulse/"+episode;var steps=new ArrayList<Step>();double mass=0;
            var at=new Cell(ox+1600+episode*64,oz+960+episode*64);
            for(int lobe=0;lobe<120;lobe++){
                int before=tops.getOrDefault(at,surface.bed(at));String unit=pulseId+"/lobe/"+lobe;var list=units.computeIfAbsent(at,k->new ArrayList<>());
                for(int band=0;band<3;band++){
                    double porosity=band==1?.02:band==0?.20:.30;Lithology type=band==0?Lithology.BASALT_BRECCIA_PROXY:Lithology.BASALT;
                    var rock=new GeologicalMaterial(unit+"/"+band,type,pulseId+"/erupted-and-cooled",new Properties(2950,porosity,band==1?1e-10:1e-6,band==1?.9:.6,.25,"aa-lobe-teaching-v1"),
                            new Structure(0,1,0,false,band==1?.0002:.0008,unit+"/top-bottom-cooling-normal"),band==0?"primary-aa-basal-autobreccia":band==1?"dense-lobe-interior":"primary-aa-porous-fragmented-top");
                    var u=new Unit(before+1+band,before+1+band,rock,order,band==0?Facies.AA_BASE:band==1?Facies.AA_INTERIOR:Facies.AA_TOP,0);list.add(u);mass+=u.massKg();
                }
                int after=before+3;tops.put(at,after);steps.add(new Step(lobe,at,before,after));Cell next=at;int best=after;
                for(var candidate:List.of(new Cell(at.x-8,at.z),new Cell(at.x+8,at.z),new Cell(at.x,at.z-8),new Cell(at.x,at.z+8))){int head=tops.getOrDefault(candidate,surface.bed(candidate));if(head<best){next=candidate;best=head;}}
                if(next.x<ox||next.x>=ox+4096||next.z<oz||next.z>=oz+4096)throw new IllegalArgumentException("Ancient lava crosses unsupported receiver");at=next;
            }
            var cooling=new Cooling(1100,15,1e-6,3.15576e11,450,"finite-sensible-heat-lobe-slab/no-latent-heat");
            pulses.add(new Pulse(pulseId,order,new MagmaSupply(pulseId+"/finite-basaltic-magma",mass*1.1,2600,.49),steps,mass,surface.fingerprint(),cooling));
        }
        String ashId=id+"/explosive-felsic-pulse";double ashMass=0,cement=0,loose=0,bulk=0;
        for(int z=oz+800;z<=oz+1120;z+=8)for(int x=ox+1440;x<=ox+1760;x+=8){double r=Math.hypot(x+4-ox-1600,z+4-oz-960);if(r>160)continue;
            var at=new Cell(x,z);int before=tops.getOrDefault(at,surface.bed(at));boolean hot=r<64;int thickness=hot?12:r<96?2:1;double porosity=hot?.12:.30;
            var rock=new GeologicalMaterial(ashId+(hot?"/hot-ash-flow":"/cold-fall-cemented"),Lithology.CONSOLIDATED_TUFF,ashId+"/exploded-deposited-and-lithified",
                    new Properties(2300,porosity,hot?1e-10:2e-8,.65,.2,"ash-consolidation-teaching-v1"),new Structure(0,1,0,false,.0002,ashId+"/emplacement-and-burial"),
                    hot?"conditional-welded-ash-flow-proxy":"cold-fall-cemented/explicit-external-cement");
            double finalMass=thickness*64*(1-porosity)*2300,cementMass=hot?0:finalMass*.02;
            var u=new Unit(before+1,before+thickness,rock,8,hot?Facies.ASH_FLOW_WELDED_PROXY:Facies.ASH_FALL_CEMENTED,cementMass);
            units.computeIfAbsent(at,k->new ArrayList<>()).add(u);tops.put(at,u.maxY);ashMass+=finalMass-cementMass;cement+=cementMass;
            loose+=(finalMass-cementMass)/2300/.4;bulk+=u.bulkM3();
        }
        var conditions=new AshConditions(new Cooling(850,15,1e-6,3.15576e12,700,"finite-hot-ash-sheet-sensible-heat"),
                new Cooling(250,15,1e-6,3.15576e12,700,"cold-fall-no-welding"),86400,700,.60);
        var ash=new AshResult(ashId,8,new MagmaSupply(ashId+"/finite-volatile-bearing-magma",ashMass/.96*1.1,2400,.72),ashMass,ashMass/.96-ashMass,cement,loose,bulk,conditions);
        double fill=0,eroded=0;
        for(int z=oz;z<oz+4096;z+=8)for(int x=ox;x<ox+4096;x+=8){var c=new Cell(x,z);int ground=surface.bed(c),top=tops.getOrDefault(c,ground);fill+=(COUNTRY_TOP-top)*64d;eroded+=(COUNTRY_TOP-ground)*64d*.96*2650;}
        if(fill<=0)throw new IllegalArgumentException("No accommodation for post-eruptive burial");double solids=fill*(1-cover.properties().porosity());
        var burial=new BurialResult(id+"/supplemental-basin-sediment-and-cement",11,fill,solids*.99,solids*.01,solids*.99/.62,fill);
        var buried=new GeologicalMaterial(cover.unitId()+"/lower-paleo-fill",cover.lithology(),cover.origin(),cover.properties(),cover.structure(),"actual-paleo-burial-fill/"+burial.sourceId);
        return new PaleoVolcanicSection(surface,units,pulses,ash,burial,eroded,buried);
    }
}
