package com.geolab.worldgen.v3;

import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Counterexamples for retention: a passage is not an arbitrary decorative hole. */
public final class MoraineRemnantsTest {
    private static int checks;
    public static void main(String[] args) {
        var parent=body(0,0,0,new MoraineRemnants.Profile(.22,.12,35,14,List.of()));
        var route=new Outlet("geolab:test_route",0,-60,0,60,100,90,30);
        var split=MoraineRemnants.retain(72,parent,route,(x,z)->80);
        check(split.affectedColumns()>0&&split.retainedVolume()>0&&split.retainedVolume()<split.parentVolume(),"intersecting reachable drainage removes accommodation");
        var retained=split.body().orElseThrow();
        var preserved=MoraineRemnants.retain(72,parent,route,(x,z)->80,false);
        near(preserved.retainedVolume(),preserved.parentVolume(),"potential route alone cannot erase an earlier preserved snapshot");
        check(preserved.affectedColumns()==0,"shared preservation stage has no decorative gap");
        for(int i=0;i<=100;i++) {
            var p=route.point(i/100.0);
            check(retained.addition(p[0],p[1])<1e-10,"route core stays empty");
        }
        var blocked=MoraineRemnants.retain(72,parent,route,(x,z)->130);
        near(blocked.parentVolume(),blocked.retainedVolume(),"high host does not get a decorative cut");
        check(blocked.affectedColumns()==0,"blocked route has no gaps");
        var remote=new Outlet("geolab:test_route",200,-60,200,60,100,90,30);
        var missed=MoraineRemnants.retain(72,parent,remote,(x,z)->80);
        near(missed.parentVolume(),missed.retainedVolume(),"nonintersecting route leaves intact parent");
        check(missed.affectedColumns()==0,"remote route has no gaps");
        var repeat=MoraineRemnants.retain(72,parent,route,(x,z)->80);
        check(repeat.body().equals(split.body()),"coordinate-pure repeat");
        near(repeat.retainedVolume(),split.retainedVolume(),"repeat volume");
        var rotatedParent=body(120,-230,.73,parent.geometry(MoraineRemnants.Profile.class));
        double[] a=transform(0,-60,.73,120,-230),b=transform(0,60,.73,120,-230);
        var rotatedRoute=new Outlet(route.id(),a[0],a[1],b[0],b[1],100,90,30);
        var rotated=MoraineRemnants.retain(72,rotatedParent,rotatedRoute,(x,z)->80).body().orElseThrow();
        for(int z=-55;z<=55;z++)for(int x=-55;x<=55;x++) {
            double original=parent.addition(x,z),r=retained.addition(x,z);
            check(r>=0&&r<=original+1e-9,"retention envelope");
            double[] p=transform(x,z,.73,120,-230);
            near(r,rotated.addition(p[0],p[1]),"rotation/translation preserve shape (not lattice volume)");
        }
        var profile=retained.geometry(MoraineRemnants.Profile.class);
        for(int i=-100;i<=100;i++) {
            double t=i/100.0,e=1e-5;
            check(profile.weight(1,t)==0&&profile.weight(-1,t)==0&&profile.weight(t,1)==0&&profile.weight(t,-1)==0,"compact boundaries");
            check(profile.weight(1-e,t)<1e-7&&profile.weight(-1+e,t)<1e-7&&profile.weight(t,1-e)<1e-7&&profile.weight(t,-1+e)<1e-7,"smooth outer taper");
        }
        var segment=new MoraineRemnants.Segment(-10,0,10,0,2,4);
        for(double y:new double[]{2,4}) {
            double e=1e-5;
            check(Math.abs(segment.retention(0,y+e)-segment.retention(0,y-e))<1e-7,"smooth core/shoulder join");
        }
        var erased=body(0,0,0,new MoraineRemnants.Profile(0,0,35,14,List.of(new MoraineRemnants.Segment(-100,0,100,0,100,110))));
        check(sampledVolume(erased)==0&&MoraineRemnants.witness(erased)==null,"entirely cleared geometry has no false index");
        var witness=MoraineRemnants.witness(retained);
        check(witness!=null&&retained.addition(witness.x(),witness.z())>=1,"retained-part index witness");
        var ribbon=new MoraineRemnants.Profile(.65,.12,45,16,.30,List.of());
        for(int i=-100;i<=100;i++){
            double u=i/100.0,e=1e-5;
            check(ribbon.weight(u,1)==0&&ribbon.weight(u,-1)==0&&ribbon.weight(1,u)==0&&ribbon.weight(-1,u)==0,"bowed ribbon has compact support");
            check(ribbon.weight(u,1-e)<1e-7&&ribbon.weight(u,-1+e)<1e-7&&ribbon.weight(1-e,u)<1e-7,"bowed ribbon tapers at support boundary");
        }
        check(ribbon.weight(.7,.65*.7*.7+.12*.7*(1-.7*.7))>ribbon.weight(.7,0),"crest follows a bowed spine rather than broad straight mound");
        System.out.println("MORAINE_REMNANTS_TEST_OK checks="+checks);
    }
    private static Deposit body(double x,double z,double axis,MoraineRemnants.Profile profile) {
        return new Deposit("geolab:test_moraine",x,z,axis,35,14,6,Cover.TILL,DepositShape.MORAINE_REMNANT,profile);
    }
    private static double[] transform(double x,double z,double angle,double ox,double oz){return new double[]{ox+Math.cos(angle)*x-Math.sin(angle)*z,oz+Math.sin(angle)*x+Math.cos(angle)*z};}
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void near(double a,double b,String message){check(Math.abs(a-b)<=1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message+": "+a+" / "+b);}
}
