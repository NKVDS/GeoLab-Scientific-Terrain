package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Local inherited flank erosion BEFORE the parent's glacial truncation.
 * Two bounded side hollows leave a rock interfluve; they never deposit a cone.
 * This is a scenario proxy for inherited dissection, not a dated river model.
 * Production integration goes through InheritedSpurPlan: raw proposals do
 * not alter terrain until both bounded downhill flank connections pass. */
public final class SpurDissection {
    @FunctionalInterface public interface Heights {double at(double x,double z);}
    public record Candidate(String id,Outlet parent,int station,int side,double x,double z,double tx,double tz,
                            double outward,double halfWidth,double depth,double skew){
        public Candidate {
            if(id==null||parent==null||station<1||station>9||Math.abs(side)!=1)throw new IllegalArgumentException("Missing inherited spur identity");
            for(double v:new double[]{x,z,tx,tz,outward,halfWidth,depth,skew})if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite dissection");
            if(Math.abs(Math.hypot(tx,tz)-1)>1e-6||outward<32||outward>224||halfWidth<16||halfWidth>32||depth<4||depth>24||Math.abs(skew)>.2)throw new IllegalArgumentException("Unbounded dissection");
        }
        public double headX(){return x-tz*side*outward;}
        public double headZ(){return z+tx*side*outward;}
        public double removal(double px,double pz){
            double dx=px-x,dz=pz-z,along=dx*tx+dz*tz,out=(-dx*tz+dz*tx)*side;
            double u=(out-outward)/64;
            if(u<=-1||u>=1.5)return 0;
            // The old tongue narrows valleyward; the two flank channels are
            // neither mirror-perfect nor flat-ended. Shared mother coordinates.
            double center=skew*halfWidth*u,across=(along-center)/halfWidth;
            double spine=.32+.22*(u+1)/2.5;
            // Side catchments extend away from the interfluve. A narrow
            // compact channel on each side made two pill-shaped trenches;
            // broad asymmetric flanks blend back into the inherited hillside.
            double inner=smooth((Math.abs(across)-spine)/.95);
            double outer=1-smooth((Math.abs(across)-1.8)/1.8);
            double envelope=smooth(Math.min((u+1)/.9,(1.5-u)/1.0));
            return depth*envelope*inner*outer*(1+Math.signum(across)*skew*.4);
        }
        public CausalGraph.Bounds bounds(){
            double r=Math.hypot(96,halfWidth*3.9);
            return new CausalGraph.Bounds(headX()-r,-64,headZ()-r,headX()+r,320,headZ()+r);
        }
    }
    public record Plan(List<Candidate> candidates,int considered){public Plan{candidates=List.copyOf(candidates);}}
    private SpurDissection(){}
    public static Plan propose(long seed,Site site,Heights original){
        if(site.conditions().ancientIce()<.35)return new Plan(List.of(),0);
        var candidates=new ArrayList<Candidate>();int considered=0;
        for(var parent:site.outlets()){
            if(Math.hypot(parent.x1()-parent.x0(),parent.z1()-parent.z0())<96)continue;
            for(int station=1;station<=9;station++)for(int side:new int[]{-1,1}){
                considered++;long h=hash(seed^parent.id().hashCode()*31L^station*0x9e3779b97f4a7c15L^side*0x632be59bd9b4e019L);
                if(unit(h)>.16+.2*site.conditions().rockResistance())continue;
                double t=.12+station*.075;var point=parent.point(t);var a=parent.point(t-.01);var b=parent.point(t+.01);
                double norm=Math.hypot(b[0]-a[0],b[1]-a[1]),tx=(b[0]-a[0])/norm,tz=(b[1]-a[1])/norm;
                double scale=parent.width()*(.8+.4*t),halfWidth=Math.clamp(scale*.45,16,32);
                for(double out=40;out<=208;out+=4){
                    double x=point[0]-tz*side*out,z=point[1]+tx*side*out;
                    double before=original.at(x,z),cut=parent.value(x,z);
                    if(before-cut>1||before-cut< -8)continue;
                    double nx=x+tz*side*16,nz=z-tx*side*16;
                    double removed=original.at(nx,nz)-parent.value(nx,nz);
                    double channel=parent.longitudinalHeight(t);
                    if(removed<8||before-channel<32)continue;
                    double depth=Math.clamp(8+.16*(before-channel),10,22);
                    var c=new Candidate(parent.id()+"/inherited_spur/"+station+"/"+side,parent,station,side,point[0],point[1],tx,tz,out,halfWidth,depth,(unit(h+7)-.5)*.3);
                    if(!retainsSpine(c,original))continue;
                    candidates.add(c);break;
                }
            }
        }
        // Stable selection among eligible hosts, not regular spacing or one
        // compulsory item per valley. Overlaps are rejected before publishing.
        candidates.sort(Comparator.comparingLong(c->hash(seed^c.id().hashCode())));
        var accepted=new ArrayList<Candidate>();
        for(var c:candidates){
            if(accepted.stream().anyMatch(p->Math.hypot(c.headX()-p.headX(),c.headZ()-p.headZ())<140))continue;
            accepted.add(c);if(accepted.size()==2)break;
        }
        return new Plan(accepted,considered);
    }
    private static boolean retainsSpine(Candidate c,Heights original){
        for(int j=0;j<3;j++){
            double out=c.outward+j*12,x=c.x-c.tz*c.side*out,z=c.z+c.tx*c.side*out;
            double head=original.at(x,z);
            if(c.removal(x,z)>1e-8||head-c.parent.value(x,z)>3)return false;
            for(int sign:new int[]{-1,1}){
                double px=x+c.tx*c.halfWidth*sign,pz=z+c.tz*c.halfWidth*sign;
                if(head-(original.at(px,pz)-c.removal(px,pz))<3)return false;
            }
        }
        return true;
    }
    public static double removal(Plan plan,double x,double z){double removed=0;for(var c:plan.candidates)removed=Math.max(removed,c.removal(x,z));return removed;}
    private static double smooth(double x){x=Math.clamp(x,0,1);return x*x*(3-2*x);}
    private static long hash(long x){x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;x=(x^(x>>>27))*0x94d049bb133111ebL;return x^(x>>>31);}
    private static double unit(long x){return (hash(x)>>>11)*0x1.0p-53;}
}
