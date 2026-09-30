package com.geolab.worldgen.v3;

import java.util.*;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;
import static com.geolab.worldgen.v3.TalusAccumulation.*;

public final class TalusMorphologyTest {
    private static int checks;
    public static void main(String[] args){
        var sources=sources(16,20,24);var base=body();
        Heights host=(x,z)->300-x*(.9+z*.001)+.001*x*x*(1+z/60);
        var geometry=TalusMorphology.apron(sources,base,100,host);
        var reversed=new ArrayList<>(sources);Collections.reverse(reversed);
        check(geometry.equals(TalusMorphology.apron(reversed,base,100,host)),"source enumeration cannot change shape");
        var shaped=with(base,geometry);var feeders=feeders(sources,host);
        var candidate=new Candidate("geolab:test/apron","geolab:test",Kind.APRON,feeders,shaped);
        var accepted=compile(42,candidate).accepted();check(accepted!=null,"shaped supply can settle");
        check(accepted.body().morphology().equals(geometry),"budget scaling preserves module parameters");
        check(TalusMorphology.matches(geometry,accepted.feeders(),accepted.body()),"scaled source ratios remain true");
        near(accepted.solid(),accepted.bulk()*(1-POROSITY),"actual voxel-column bulk reconciles");
        near(accepted.solid(),accepted.feeders().stream().mapToDouble(f->sampledVolume(f.source())).sum(),"actual source debit reconciles");
        Heights bed=(x,z)->host.at(x,z)-accepted.feeders().stream().mapToDouble(f->f.source().addition(x,z)).sum();
        Heights top=(x,z)->bed.at(x,z)+accepted.body().addition(x,z);
        check(observe(accepted,host,bed,top).visible(),"new shape genuinely satisfies existing final-observation contract");
        check(!observe(accepted,host,bed,(x,z)->bed.at(x,z)).visible(),"erased apron cannot retain label");
        for(int iz=-120;iz<=120;iz++)for(int ix=-120;ix<=120;ix++){
            double u=ix/100.,v=iz/100.,w=geometry.weight(u,v);
            check(Double.isFinite(w)&&w>=0&&w<=1,"bounded nonnegative profile");
            if(Math.abs(u)>=1||Math.abs(v)>=1)check(w==0,"support unchanged for broad phase");
            near(shaped.addition(100+u*base.length(),v*base.width()),base.thickness()*w,"production consumes identical local profile");
        }
        check(geometry.weight(.95,.9)==0&&base.addition(100+.95*base.length(),.9*base.width())>0,"no inherited rectangular corner fill");
        check(Math.abs(geometry.weight(-1e-8,.3)-geometry.weight(1e-8,.3))<1e-7,"front/back meet without step");
        var otherSupply=TalusMorphology.apron(sources(24,20,16),base,100,host);
        check(Math.abs(geometry.weight(0,-.5)-otherSupply.weight(0,-.5))>.05,"supply distribution changes actual body");
        var otherSlope=TalusMorphology.apron(sources,base,100,(x,z)->300-.8*x);
        check(Math.abs(geometry.weight(.85,0)-otherSlope.weight(.85,0))>.001,"recipient slope changes actual toe");
        var signatures=new HashSet<String>();
        for(int i=0;i<32;i++){
            final double gradient=.0002+i*.00004;
            var g=TalusMorphology.apron(sources(12+i*.3,20,26-i*.2),base,100,
                    (x,z)->300-.9*x+gradient*x*x*(1+z/60));
            signatures.add(g.weight(.7,-.4)+"/"+g.weight(.7,.4));
        }
        check(signatures.size()==32,"independent source/host facts produce distinct actual profiles");
        var changed=new ArrayList<>(geometry.lobes());var l=changed.getFirst();
        changed.set(0,new TalusMorphology.Lobe("geolab:invented_source",l.center(),l.rear(),l.front(),l.width(),l.supplyRatio()));
        invalid(()->new Candidate("geolab:test/apron","geolab:test",Kind.APRON,feeders,with(base,new TalusMorphology.Shape(changed))));
        changed.set(0,new TalusMorphology.Lobe(l.sourceId(),l.center()+.01,l.rear(),l.front(),l.width(),l.supplyRatio()));
        invalid(()->new Candidate("geolab:test/apron","geolab:test",Kind.APRON,feeders,with(base,new TalusMorphology.Shape(changed))));
        changed.set(0,new TalusMorphology.Lobe(l.sourceId(),l.center(),l.rear(),l.front(),l.width(),l.supplyRatio()*.9));
        invalid(()->new Candidate("geolab:test/apron","geolab:test",Kind.APRON,feeders,with(base,new TalusMorphology.Shape(changed))));
        invalid(()->new Deposit("geolab:test/wrong",0,0,0,22,52,8,Cover.TILL,DepositShape.ELLIPTIC,geometry));
        invalid(()->new TalusMorphology.Lobe("geolab:test",.8,.8,.8,.3,1));
        invalid(()->new TalusMorphology.Lobe("geolab:test",0,.8,.8,.3,Double.NaN));
        check(compile(42,candidate).equals(compile(42,candidate)),"event facts and geometry reproducible");
        System.out.println("TALUS_MORPHOLOGY_TEST_OK assertions="+checks+" lobes="+geometry.lobes());
    }
    private static Deposit body(){return new Deposit("geolab:test/apron/body",100,0,0,22,52,8,Cover.SCREE,DepositShape.SCREE_APRON);}
    private static Deposit with(Deposit b,TalusMorphology.Shape g){return new Deposit(b.id(),b.x(),b.z(),b.axis(),b.length(),b.width(),b.thickness(),b.cover(),b.shape(),g);}
    private static List<Deposit> sources(double... depths){var list=new ArrayList<Deposit>();for(int i=0;i<3;i++)list.add(new Deposit("geolab:test/source/"+i,0,(i-1)*28,0,10,8,depths[i],Cover.ROCK));return list;}
    private static List<Feeder> feeders(List<Deposit> sources,Heights h){var list=new ArrayList<Feeder>();for(var s:sources){var r=new ArrayList<Point>();for(int x=0;x<=100;x++)r.add(new Point(x,s.z(),h.at(x,s.z())));list.add(new Feeder(s,r));}return list;}
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),why);}
    private static void invalid(Runnable r){boolean bad=false;try{r.run();}catch(IllegalArgumentException e){bad=true;}check(bad,"invalid module/source contract rejected");}
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
}
