package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.SmallRock;

/** Independent local proposals sharing an inherited valley, not a compulsory pair.
 * Historical-flow and rock/ice thresholds are uncalibrated teaching proxies.
 * Retained bedrock remains capped by foundation; erratics still require the
 * production MaterialLedger debit. This module grants neither extra material nor water.
 */
public final class GlacialRockAssemblage {
    public record Morphology(double crest,double lateralSkew,double roundness,double facet) {
        public Morphology {
            if(!Double.isFinite(crest)||!Double.isFinite(lateralSkew)||!Double.isFinite(roundness)||!Double.isFinite(facet)
                    ||crest<0||crest>.5||Math.abs(lateralSkew)>.25||roundness<.4||roundness>1||facet<0||facet>.3)
                throw new IllegalArgumentException("Invalid private rock morphology");
        }
        public double weight(double u,double v,boolean erratic){
            if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
            if(erratic){
                // Different rounded/faceted outlines and nonhorizontal crown;
                // still a compact, solid block, not a loose debris fan.
                double edge=Math.max(Math.max(Math.abs(u),Math.abs(v)),(Math.abs(u)+Math.abs(v))/(1.25+.5*roundness));
                if(edge>=1)return 0;
                return Math.pow(1-edge*edge,roundness)*(1+facet*u-lateralSkew*v);
            }
            double t=u<=crest?(u+1)/(1+crest):(1-u)/(1-crest);
            double along=t*t*(3-2*t);
            double shifted=v-lateralSkew*(1-v*v)*Math.sin(Math.PI*(u+1)/2);
            double side=Math.max(0,1-shifted*shifted);
            return along*side*side;
        }
    }
    public record Plan(List<SmallRock> remnants,List<SmallRock> erratics) {
        public Plan {remnants=List.copyOf(remnants);erratics=List.copyOf(erratics);}
        public List<SmallRock> all(){var out=new ArrayList<>(remnants);out.addAll(erratics);return List.copyOf(out);}
    }
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    @FunctionalInterface public interface Wet {boolean at(int x,int z,double surface);}
    public record Observation(boolean visible,int columns,double contribution,int x,int z,double height) {}
    /** Conservative surviving-body witness. The counterfactual omits only this
     * retained-rock proposal, keeping the other early-stage proposals. Later
     * cuts, burial and water may disqualify a proposed object; no new host is
     * created to rescue its catalog label. This is not a full history replay. */
    public static Observation observe(SmallRock rock,Heights without,Heights with,
                                      Heights bedrock,Heights surface,Wet wet){
        if(rock.erratic())throw new IllegalArgumentException("Expected retained bedrock");
        int n=(int)Math.ceil(Math.hypot(rock.length(),rock.width())),count=0,bx=0,bz=0;double best=0,bh=0;
        for(int z=(int)Math.floor(rock.z())-n;z<=(int)Math.ceil(rock.z())+n;z++)
            for(int x=(int)Math.floor(rock.x())-n;x<=(int)Math.ceil(rock.x())+n;x++){
                if(rock.addition(x,z)<1)continue;
                double absent=without.at(x,z),present=with.at(x,z),early=present-absent;
                if(early<1)continue;
                double b=bedrock.at(x,z),top=surface.at(x,z);
                double remains=Math.min(early,b-absent);
                if(remains<1||Math.floor(b)-Math.floor(absent)<1||Math.floor(top)!=Math.floor(b)||wet.at(x,z,top))continue;
                count++;if(remains>best){best=remains;bx=x;bz=z;bh=top;}
            }
        return new Observation(count>=8&&best>=2,count,best,bx,bz,bh);
    }
    private GlacialRockAssemblage() {}
    public static Morphology morphology(String id){
        long h=hash(id);
        return new Morphology(.1+.35*unit(h),.4*(unit(h+1)-.5),.45+.5*unit(h+2),.08+.18*unit(h+3));
    }
    public static Plan propose(long seed,String parent,DrainageGeometry.Hit valley,FiveScaleAtlas.Conditions c){
        double norm=Math.hypot(valley.tangentX(),valley.tangentZ());
        if(!Double.isFinite(norm)||norm<.5||c.ancientIce()<.35)return new Plan(List.of(),List.of());
        double tx=valley.tangentX()/norm,tz=valley.tangentZ()/norm,axis=Math.atan2(tz,tx);
        var remnants=new ArrayList<SmallRock>();var erratics=new ArrayList<SmallRock>();
        long rock=seed^hash(parent+"/retained_bedrock"),transport=seed^hash(parent+"/transported_blocks");
        if(c.rockResistance()>.2&&unit(rock)<.30+.40*c.ancientIce()){
            double along=-55+110*unit(rock+1),across=(unit(rock+2)<.5?-1:1)*(24+24*unit(rock+3));
            double length=8+15*unit(rock+4),width=length*(.38+.30*unit(rock+5));
            remnants.add(new SmallRock(parent+"/retained_bedrock",valley.x()+tx*along-tz*across,valley.z()+tz*along+tx*across,
                    axis,length,width,2.5+5*c.rockResistance()*unit(rock+6),false));
        }
        if(unit(transport)<.20+.45*c.ancientIce()){
            int count=unit(transport+1)<.22?2:1;
            double groupAlong=-70+140*unit(transport+2),groupAcross=(unit(transport+3)<.5?-1:1)*(20+40*unit(transport+4));
            for(int i=0;i<count;i++){
                long member=transport+37L*(i+1);
                double along=groupAlong+(i==0?0:12+14*unit(member)),across=groupAcross+(i==0?0:(unit(member+1)-.5)*18);
                double length=1.8+4.2*unit(member+2),width=length*(.48+.45*unit(member+3));
                double x=valley.x()+tx*along-tz*across,z=valley.z()+tz*along+tx*across;
                // Independent proposals may be adjacent, never embedded inside
                // a deliberately retained remnant as a fixed decorative partner.
                if(remnants.stream().anyMatch(r->Math.hypot(r.x()-x,r.z()-z)<Math.hypot(r.length(),r.width())+Math.hypot(length,width)+3))continue;
                erratics.add(new SmallRock(parent+"/transported_blocks/"+i,x,z,axis+(unit(member+4)-.5)*1.6,
                        length,width,1.5+4*unit(member+5),true));
            }
        }
        return new Plan(remnants,erratics);
    }
    private static long hash(String s){long h=0xcbf29ce484222325L;for(int i=0;i<s.length();i++)h=(h^s.charAt(i))*0x100000001b3L;return h;}
    private static double unit(long h){h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return((h^(h>>>31))>>>11)*0x1.0p-53;}
}
