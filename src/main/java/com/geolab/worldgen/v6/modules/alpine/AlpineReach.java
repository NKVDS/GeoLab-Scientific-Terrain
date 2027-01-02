// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.CatchmentRelief;
import com.geolab.worldgen.v6.prebatch.CatchmentRelief.Axis;
import com.geolab.worldgen.v6.prebatch.CatchmentRelief.Inlet;
import com.geolab.worldgen.v6.prebatch.CatchmentRelief.Section;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.modules.alpine.AlpineRunoff.Supply;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.AlpinePointContext;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;
import static com.geolab.worldgen.v6.modules.alpine.AlpineSituation.*;
import static com.geolab.worldgen.v6.spi.V6ColumnProfile.NO_WATER;

/** Form, water and depositional facies are distinct judgments on one inherited valley. */
public final class AlpineReach {
    private AlpineReach() {}

    public enum Feed {
        DRY("干谷"), SEASONAL("季节性集水"), CONVERGENCE("坡面汇水"), MELT("融雪补给"),
        CONTACT("透水层下缘出露"), TRIBUTARY("支谷来水");
        public final String label;
        Feed(String label) { this.label=label; }
    }
    public record Evidence(Supply supply,Feed feed,boolean frozen,boolean gaining,boolean junction,
                           double concentration,double exposed) {}
    record Bed(AlpineSituation site,ScientificDepositType material,int depth,int incision,int water,
               V6ColumnProfile.SurfaceWaterKind phase,int level,boolean moist) {}

    private record Head(Supply supply,boolean melt,boolean porous,double threshold) {}

    // Contributing width, fall, recharge and substrate set the scale at which
    // a hollow can develop a channel. These are relative indices, not discharge.
    private static Head head(FoundationFieldBus bus,CatchmentRelief relief,Axis axis,Inlet branch) {
        int s=branch==null ? axis.divide() : (int)Math.round(branch.station(branch.reach()));
        double elevation=branch==null ? relief.axis(axis.transverse(),s).elevationM()
                : branch.mouth().elevationM()+branch.rise();
        int t=branch==null ? (int)Math.round(relief.centre(axis.transverse(),s))
                : (int)Math.round(branch.mouth().centre()+branch.side()*branch.reach());
        int x=relief.x(s,t),z=relief.z(s,t);
        var c=bus.climateAt(x,z);
        var rock=bus.lithologyAt(x,(int)Math.round(elevation),z);
        double summer=AlpineRunoff.summer(c,elevation);
        boolean melt=summer>0 && summer<c.seasonalAmpC()*1.6 && c.annualPrecipMm()>360
                && c.moistureIndexIm()>-32;
        boolean porous=rock.permeabilityLog10()>-13.1;
        var grade=AlpineRunoff.source(c,elevation,melt);
        double resistance=smoothRamp(80,215,rock.ucsMpa());
        double yield=smoothRamp(-28,65,c.moistureIndexIm());
        double threshold=(0.68+0.57*resistance)*(porous ? 1.65 : 1)*(1.3-0.76*yield);
        return new Head(grade,melt,porous,threshold);
    }

    private static double collection(double upstream,double breadth,double slope) {
        // Scale the landscape measure to the map's resolution. A flat or narrow
        // catchment needs a longer contributing hollow than a steep broad one.
        return Math.sqrt(Math.max(0,upstream)*breadth)*Math.sqrt(Math.max(0,slope))
                /com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.CELL_STEP_M;
    }

    public static Evidence evidence(FoundationFieldBus bus,CatchmentRelief relief,Section p) {
        var a=p.axis();
        var branch=p.lateral() ? p.inlet() : null;
        var source=head(bus,relief,a,branch);
        double angle=branch==null ? (relief.axis(a.transverse(),a.divide()).elevationM()-a.baseM())/p.length()
                : branch.rise()/branch.reach();
        // Near a divide only the widening hollow drains here. Giving the
        // first metre the whole interfluve would fabricate a large source.
        double breadth=Math.min(p.catchmentWidth(),p.upstream()*opening(p));
        double gathered=collection(p.upstream(),breadth,angle);
        double support=gathered/source.threshold;
        int s=branch==null ? a.s() : (int)Math.round(branch.station(p.along()));
        int t=(int)Math.round(branch==null ? a.centre() : branch.mouth().centre()+branch.side()*p.along());
        int x=relief.x(s,t),z=relief.z(s,t);
        var climate=bus.climateAt(x,z);
        boolean thaw=AlpineRunoff.summer(climate,p.gradeM())>0;
        var bottom=bus.lithologyAt(x,(int)Math.round(p.gradeM()),z);
        boolean contact=source.porous && bottom.permeabilityLog10()<-14 && support>0.52 && thaw;
        var supply=source.supply;
        boolean melt=source.melt;
        if (!supply.sustained() && thaw && climate.moistureIndexIm()>-18) {
            supply=AlpineRunoff.source(climate,p.gradeM(),false);
            melt=false;
        }
        Feed feed=contact ? Feed.CONTACT : melt ? Feed.MELT : Feed.CONVERGENCE;
        boolean junction=false;
        if (branch==null) {
            // Visit the finite set of intervening saddles once, in downstream order.
            // A potential side valley counts only if its source can reach this mouth.
            int dir=Integer.compare(a.low(),a.divide());
            int cursor=a.divide();
            while ((long)(s-cursor)*dir>=0) {
                var saddle=relief.saddle(a.transverse(),cursor);
                var inlet=relief.inlet(a.transverse(),cursor);
                if (inlet!=null && (inlet.mouth().s()-a.divide())*dir>=0
                        && (s-inlet.mouth().s())*dir>=0) {
                    var other=head(bus,relief,inlet.mouth(),inlet);
                    double amount=collection(inlet.reach(),saddle.right()-saddle.left(),inlet.rise()/inlet.reach());
                    if (other.supply.sustained() && amount>=other.threshold) {
                        if (!supply.sustained() || support<1) feed=Feed.TRIBUTARY;
                        supply=supply.merge(other.supply);
                        support=Math.max(support,amount/other.threshold);
                        if (p.junction()>0 && inlet.equals(p.inlet())) junction=true;
                    }
                }
                int next=dir>0 ? saddle.right() : saddle.left()-1;
                if ((next-cursor)*dir<=0) throw new IllegalStateException("Non-advancing catchment transect");
                cursor=next;
            }
        }
        if (!supply.sustained()) feed=supply==Supply.DRY ? Feed.DRY : Feed.SEASONAL;
        double exposure=supply.sustained() && thaw ? smoothRamp(onset(contact),1.28,support) : 0;
        if (exposure==0 && supply.sustained() && thaw) {
            supply=Supply.PULSE;
            feed=Feed.SEASONAL;
        }
        return new Evidence(supply,feed,!thaw,contact,junction,support,exposure);
    }

    private static double opening(Section p) {
        return Math.sqrt(p.catchmentWidth()/p.length());
    }

    private static double onset(boolean spring) { return spring ? 0.45 : 0.72; }

    // Invert the contributing-width test to locate the recharge section.
    // From there the water table intersects the descending, pre-existing bed.
    // The first exposed block can be well downstream of the first recharge.
    private static int emergence(CatchmentRelief relief,Section p,Evidence e,int normal) {
        if (e.exposed()==0 || e.exposed()==1 || e.feed()==Feed.TRIBUTARY) return normal;
        double f=onset(e.gaining())/e.concentration();
        double transition=p.catchmentWidth()/opening(p);
        double distance=p.upstream()<=transition ? p.upstream()*f :
                Math.max(p.upstream()*f*f,Math.sqrt(p.upstream()*transition)*f);
        int s,t;
        if (p.lateral()) {
            var branch=p.inlet();
            double r=branch.reach()-distance;
            s=(int)Math.round(branch.station(r));
            t=(int)Math.round(branch.mouth().centre()+branch.side()*r);
        } else {
            var a=p.axis();
            s=a.divide()+Integer.signum(a.low()-a.divide())*(int)Math.round(distance);
            t=(int)Math.round(relief.centre(a.transverse(),s));
        }
        var start=relief.at(relief.x(s,t),relief.z(s,t));
        if (start==null) return normal;
        int span=(int)Math.ceil(start.width());
        double bottom=start.valleyM();
        for (int i=-span;i<=span;i++) {
            int a=p.lateral()?s+i:s,b=p.lateral()?t:t+i;
            var q=relief.at(relief.x(a,b),relief.z(a,b));
            if (q!=null && q.floor() && q.lateral()==p.lateral()) bottom=Math.min(bottom,q.valleyM());
        }
        double fall=Math.max(0,start.gradeM()-p.gradeM());
        return Math.min(normal,V6WorldIdentity.toWorldY(bottom-fall*(e.gaining()?0.08:0.22)));
    }

    // An inherited tongue can enter a cold valley. Loss of confinement and
    // local ablation progressively limit it where an open receiving channel exists.
    static int retainedIce(FoundationFieldBus bus,Section p, AlpinePointContext c,
                           AlpineSlopeTransfers.Cover cover, int thickness) {
        if (thickness<=0 || p==null || AlpineRunoff.summer(c.climate(),p.gradeM())<=0) return thickness;
        double deficit=Math.max(0,cover.iceDemandMm()-cover.persistedMm());
        double supply=cover.snowfallMm()+cover.avalancheMm();
        double support=smoothRamp(0,1,c.skel().supraElaIceSupply());
        double ablation=deficit/Math.max(1,deficit+supply*(0.25+support));
        double rise=Math.max(0,c.rawBedElevationM()-p.gradeM());
        double shoulder=Math.sqrt(p.width()*Math.max(1,thickness))*(1+p.slope());
        double lifted=smoothRamp(0,shoulder,rise)*(1-p.confinement()*0.3);
        double open=p.weight()*(1-lifted);
        double loss=smoothRamp(0.02,0.46,ablation)*open;
        // Snow retained on the flank and ice supplied from above can outlast
        // the local snowline. On the warm low bed, no unsupported sheet remains.
        double edge=smoothRamp(0,p.width()*(1+support),p.edge());
        double supportLimit=lerp(1,edge,open*smoothRamp(0,0.20,ablation));
        // Test the proposed tongue against the thaw-season flow on the
        // surveyed bed. A losing margin without net accumulation can end
        // along that channel. Snow-fed ice and frozen beds remain eligible.
        if (deficit>0 && open>0 && p.thalweg()<p.width()+p.radius()) {
            var relief=RegionalLandscape.from(bus).relief();
            var feed=evidence(bus,relief,p);
            if (feed.supply().sustained() && feed.exposed()>0) {
                double stage=V6WorldIdentity.toTrueElevationMetres(
                        emergence(relief,p,feed,V6WorldIdentity.toWorldY(p.gradeM())));
                double height=Math.max(0,c.rawBedElevationM()-stage);
                double runout=Math.sqrt(thickness*p.width())*(1+support);
                double offset=Math.max(0,p.thalweg()-p.radius());
                double separation=Math.hypot(offset,height);
                double lateral=1-smoothRamp(0,runout,separation);
                supportLimit=Math.min(supportLimit,1-open*lateral);
            }
        }
        return (int)Math.round(thickness*Math.min(supportLimit,1-loss));
    }

    private static boolean submergedLip(FoundationFieldBus bus,CatchmentRelief relief,
                                        int x,int z,Section p,int head) {
        int upstream=p.lateral() ? p.inlet().side() : Integer.compare(p.axis().divide(),p.axis().low());
        for (int sign=-1;sign<=1;sign+=2) {
            int s=relief.station(x,z)+(p.lateral()?0:upstream*sign);
            int t=relief.transverse(x,z)+(p.lateral()?upstream*sign:0);
            var q=relief.at(relief.x(s,t),relief.z(s,t));
            if (q==null || !q.floor() || q.lateral()!=p.lateral()) return false;
            var feed=evidence(bus,relief,q);
            if (feed.exposed()==0) return false;
            int h=emergence(relief,q,feed,V6WorldIdentity.toWorldY(q.gradeM()));
            if (h<=V6WorldIdentity.toWorldY(q.valleyM()) || (h-head)*sign<0 || Math.abs(h-head)>1)
                return false;
        }
        return true;
    }

    private static boolean split(CatchmentRelief relief,int x,int z,Section p,int head) {
        if (p.lateral() || Math.abs(p.bar())<=p.radius()*2) return false;
        // A second thalweg only qualifies with two wet lows separated
        // by a real exposed bar at this station.
        int station=relief.station(x,z),centre=(int)Math.round(p.axis().centre());
        int span=(int)Math.ceil(p.width());
        boolean water=false,separator=false;
        for (int t=centre-span;t<=centre+span;t++) {
            var side=relief.at(relief.x(station,t),relief.z(station,t));
            if (side==null || !side.floor() || side.lateral()) continue;
            if (V6WorldIdentity.toWorldY(side.valleyM())<head) {
                if (separator) return true;
                water=true;
            } else if (water) separator=true;
        }
        return false;
    }

    // Evaluate a cross-section a second time after the water and rock levels
    // are known. Retain sediment only inside available accommodation.
    static Bed decide(FoundationFieldBus bus,CatchmentRelief relief,int x,int z,Section p,Evidence e,
                      int rockY,double resistance,double localSlope,
                      AlpineSlopeTransfers.Cover climate,double scour) {
        int head=V6WorldIdentity.toWorldY(p.gradeM());
        double waterPower=e.supply()==Supply.RIVER ? 1 : e.supply()==Supply.STREAM ? 0.82 : 0.64;
        double sheath=smoothRamp(0.05,0.29,p.slope());
        double confinement=Math.max(p.confinement(),sheath);
        double load=clamp((1-smoothRamp(80,235,resistance))*0.44+0.28*scour
                +0.42*smoothRamp(0,1.5,climate.debrisM())+(e.junction()?0.29:0),0,1);
        boolean core=p.thalweg()<p.radius();
        boolean low=rockY<head;
        if (e.exposed()>0) head=emergence(relief,p,e,head);
        boolean wet=rockY<head && e.exposed()>0;
        int incision=0;
        if (!wet && rockY==head && low && core && e.exposed()>0
                && submergedLip(bus,relief,x,z,p,head)) {
            rockY--;
            incision=1;
            wet=true;
        }
        if (wet) {
            int held=heldHead(relief,x,z,head);
            if (p.junction()>0 || e.exposed()<1) {
                held=contactHead(bus,relief,x,z,held,e.exposed()<1);
            }
            // At a falling lip the last shallow cell may meet the next bed
            // exactly. Resolve that single voxel on the lower side of the step.
            if (held==rockY && held<head && p.slope()>0 && incision==0) {
                rockY--;
                incision=1;
            }
            head=held;
            wet=held>rockY;
        }
        if (wet) {
            boolean pool=p.hollow()>0 && head==V6WorldIdentity.toWorldY(p.axis().baseM());
            boolean split=p.slope()<0.11 && split(relief,x,z,p,head);
            boolean step=false;
            if (p.slope()>0.085 && head-rockY>1) {
                int dir=p.lateral()?p.inlet().side():Integer.compare(p.axis().divide(),p.axis().low());
                int s=relief.station(x,z)+(p.lateral()?0:dir);
                int t=relief.transverse(x,z)+(p.lateral()?dir:0);
                var lip=relief.at(relief.x(s,t),relief.z(s,t));
                step=lip!=null && lip.floor() && V6WorldIdentity.toWorldY(lip.gradeM())>head
                        && V6WorldIdentity.toWorldY(lip.valleyM())>rockY;
            }
            var site=pool ? STRUCTURAL_POOL : step ? STEP_POOL : e.gaining() && e.concentration()<1 ? SPRING
                    : p.lateral() ? VALLEY_TRIBUTARY : split ? RANGE_BRAID : RANGE_RIVER;
            int sediment=Math.min(head-rockY-1,(int)Math.round(load*(1-confinement)*(head-rockY)));
            var phase=pool ? V6ColumnProfile.SurfaceWaterKind.STANDING : V6ColumnProfile.SurfaceWaterKind.FLOWING;
            int level=!pool && head-rockY-sediment==1 && p.thalweg()>p.radius()*0.58 && e.exposed()>=0.5 ? 1 : 0;
            return new Bed(site,sediment==0 ? null : pool ? ScientificDepositType.ALLUVIAL_SILT
                    : ScientificDepositType.ALLUVIAL_GRAVEL,sediment,incision,head,phase,level,false);
        }
        double reach=p.width()*(1-confinement)*(0.75+0.4*p.shelter())*waterPower;
        double energy=waterPower*(1-confinement)*Math.sqrt(p.radius());
        double floodHead=p.gradeM()+V6WorldIdentity.SEA_LEVEL_Y+energy;
        boolean flood=e.exposed()>0 && head>=V6WorldIdentity.toWorldY(p.gradeM()) && !core && p.thalweg()<reach && !low
                && rockY<floodHead && localSlope<0.24 && confinement<0.61;
        double available=flood ? Math.max(0,Math.floor(floodHead)-rockY) : 0;
        double trapping=smoothRamp(0,0.72,load)*(1-smoothRamp(0.05,0.32,localSlope));
        int depth=(int)Math.round(available*trapping*smoothRamp(0,0.45,1-p.thalweg()/Math.max(1,reach)));
        boolean bar=Math.abs(p.bar())>p.radius()*2 && Math.signum(p.across())==Math.signum(p.bar())
                && Math.abs(p.across())<Math.abs(p.bar()) && localSlope<0.22 && rockY<=head+1;
        boolean moist=depth>0 && (e.junction() || e.gaining() || p.thalweg()<p.radius()+reach*0.55)
                && rockY+depth<=head+1;
        if (bar && e.exposed()>0 && depth>0) return dry(GRAVEL_BAR,ScientificDepositType.ALLUVIAL_GRAVEL,depth,false);
        if (flood && depth>0) return dry(moist ? WET_FLOOD_PLAIN : FLOOD_PLAIN,
                ScientificDepositType.ALLUVIAL_SILT,depth,moist);
        if (core && !e.frozen() && e.supply()!=Supply.DRY) {
            int gravel=Math.min(Math.max(0,V6WorldIdentity.toWorldY(p.gradeM())-rockY),(int)Math.round(trapping));
            boolean spring=e.gaining() && e.exposed()>0 && rockY<=head && gravel>0;
            return dry(spring ? SEEP : EPHEMERAL_BED,gravel>0 ? ScientificDepositType.ALLUVIAL_GRAVEL : null,gravel,spring);
        }
        if (!low && !core && localSlope<0.38 && rockY>head && climate.persistedMm()<climate.iceDemandMm()) {
            double stability=(1-smoothRamp(0.05,0.38,localSlope))*(1-0.7*confinement);
            double weathering=(1-smoothRamp(95,235,resistance))*smoothRamp(80,560,climate.heat());
            double lodging=smoothRamp(-0.52,0.58,p.shelter())*(1-smoothRamp(0.1,0.9,scour));
            int soil=(int)Math.round(stability*(weathering+lodging+climate.debrisM()));
            if (soil>0) return dry(VALLEY_MANTLE,ScientificDepositType.WEATHERED_REGOLITH,soil,false);
        }
        return dry(VALLEY_ROCK,null,0,false);
    }

    // Include the next contact across each wet face. A falling fluid voxel
    // can reach a second bank after the engine updates its lower neighbour.
    // Recheck the nearest contact with the lower lip and the emerging
    // water table in place. No neighbour invokes this second pass again.
    private static int contactHead(FoundationFieldBus bus,CatchmentRelief relief,int x,int z,int head,
                                   boolean source) {
        int held=head;
        for (int d=0;d<4;d++) {
            int sx=x+(d<2 ? 1-2*d : 0), sz=z+(d>=2 ? 5-2*d : 0);
            var side=relief.at(sx,sz);
            if (side==null || !side.floor()) continue;
            int rock=V6WorldIdentity.toWorldY(side.valleyM());
            if (rock>=held) continue;
            int candidate=V6WorldIdentity.toWorldY(side.gradeM());
            if (source) {
                var other=evidence(bus,relief,side);
                candidate=other.exposed()>0 ? emergence(relief,side,other,candidate) : rock;
            }
            if (candidate<=rock || heldHead(relief,sx,sz,candidate)<rock) held=rock;
        }
        return held;
    }

    static int heldHead(CatchmentRelief relief,int x,int z,int head) {
        int held=head;
        for (int dx=-2;dx<=2;dx++) for (int dz=Math.abs(dx)-2;dz<=2-Math.abs(dx);dz++) {
            if (dx==0 && dz==0) continue;
            var side=relief.at(x+dx,z+dz);
            if (side==null || side.weight()<1) continue;
            int rock=V6WorldIdentity.toWorldY(side.valleyM());
            if (!side.floor() || rock>=V6WorldIdentity.toWorldY(side.gradeM())) held=Math.min(held,rock);
        }
        return held;
    }

    private static Bed dry(AlpineSituation site,ScientificDepositType material,int depth,boolean moist) {
        return new Bed(site,material,depth,0,NO_WATER,V6ColumnProfile.SurfaceWaterKind.NONE,0,moist);
    }
}
