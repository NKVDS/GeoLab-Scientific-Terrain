package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalHistory.*;
import java.util.*;

public final class GeologicalStructureTest {
    private static int checks;
    public static void main(String[] args){
        var sediment=structured(73,0,0,false,false);var metamorph=structured(73,0,0,true);
        check(sediment.intrusions().isEmpty()&&!sediment.audit().checks().contains("finite-magma-and-wall-opening"),"sedimentary checkers do not load absent intrusion obligations");
        for(int x:new int[]{-800,0,500,1535,1536,2000,4000}){
            var p=new Point(x,600,2048);var present=sediment.frame().present(p,0);
            check(Math.abs(sediment.frame().atEpoch(present,0).y()-600)<1e-8,"forward/inverse coordinate closure");
            check(sediment.sample(present.x(),present.y(),present.z()).lithology()==GeologicalMaterial.Lithology.MUDSTONE,"folded/faulted country still traces original unit");
            var m=metamorph.sample(present.x(),present.y(),present.z());check(m.lithology()==GeologicalMaterial.Lithology.SCHIST_PROXY&&m.structure().foliated(),"strain-supported muddy regional metamorphic result");
            check(m.clayMineralFraction().isEmpty(),"original clay component does not assert present clay minerals after metamorphism");
            var spans=metamorph.column(x,2048,-2048,3800);int n=-2048;
            for(var r:spans){check(r.minY()==n,"structural intervals join");n=r.maxY()+1;
                for(int y=r.minY();y<=r.maxY();y++)check(r.material().equals(metamorph.sample(x+.5,y+.5,2048.5)),"ray splits use the same deformed historical contacts");}
            check(n==3801,"complete structural column");
        }
        var a=metamorph.frame().present(new Point(100,5000,2048),0);var carbonate=metamorph.sample(a.x(),a.y(),a.z());
        check(carbonate.lithology()==GeologicalMaterial.Lithology.MARBLE_PROXY&&!carbonate.structure().foliated(),"carbonates do not acquire mandatory foliation");
        var fault=metamorph.sample(1536,500,2048);check(fault.structure().connectedApertureMetres()==.001,"fault records a submetre connected aperture, not air blocks");
        var episode=metamorph.metamorphism().get(0);
        reject(()->new GeologicalHistory(sediment.parent(),metamorph.layers(),metamorph.intrusions(),10000,metamorph.frame(),metamorph.metamorphism(),metamorph.unconformities()),"parent denies metamorphism");
        var pressure=new RegionalMetamorphism(episode.id(),episode.order(),episode.affected(),480,5,18000,episode.seconds(),episode.deviatoricStrain(),episode.foliation(),episode.sources());
        reject(()->new GeologicalHistory(metamorph.parent(),metamorph.layers(),metamorph.intrusions(),10000,metamorph.frame(),List.of(pressure),metamorph.unconformities()),"unsupported burial pressure");
        var u=sediment.unconformities().get(0);var falseRemoval=new Unconformity(u.id(),u.order(),u.erodedUnit(),1400,1000,1,"named-eroded");
        reject(()->new GeologicalHistory(sediment.parent(),sediment.layers(),List.of(),10000,sediment.frame(),List.of(),List.of(falseRemoval)),"unwitnessed erosional excuse");
        check(!sediment.fingerprint().equals(metamorph.fingerprint()),"metamorphic conditions invalidate material identity");
        System.out.println("GEOLOGICAL_STRUCTURE_OK checks="+checks+" metamorphic_and_nonfoliated=true actual_game=false");
    }
    private static void check(boolean yes,String m){checks++;if(!yes)throw new AssertionError(m);}
    private static void reject(Runnable r,String m){checks++;try{r.run();throw new AssertionError(m);}catch(IllegalArgumentException expected){}}
}
