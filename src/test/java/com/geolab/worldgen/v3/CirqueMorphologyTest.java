package com.geolab.worldgen.v3;

import java.util.HashSet;

public final class CirqueMorphologyTest {
    private static int assertions;
    public static void main(String[] args) {
        var distinct=new HashSet<CirqueMorphology.Shape>();int open=0,retained=0,left=0,right=0;
        for(int i=0;i<128;i++) {
            double draw=i/127.0,ice=.35+.65*draw,rock=.2+.8*(1-draw);
            var shape=CirqueMorphology.inherited(rock,ice,.8,i*.23,draw,(i*37%128)/127.0,draw);
            distinct.add(shape);if(shape.sillRise()==0)open++;else retained++;
            if(shape.leftWidth()>shape.rightWidth())left++;else right++;
            double axis=i*.07;
            var c=new ScientificTerrainV3.Cut("test:basin/"+i,20,-30,120,50,axis,.9,2,shape);
            double low=c.value(c.x()+Math.cos(axis)*50*shape.lowPoint(),c.z()+Math.sin(axis)*50*shape.lowPoint());
            check(Math.abs(low-c.floor())<1e-9,"inherited low point is continuous bed minimum");
            for(double u=-2;u<=2;u+=.04)for(double v=-1.5;v<=1.5;v+=.07){
                double h=shape.height(u,v,50,.9,2);check(Double.isFinite(h)&&h>=0,"finite erosion envelope above bed minimum");
                double px=c.x()+50*(Math.cos(axis)*u-Math.sin(axis)*v),pz=c.z()+50*(Math.sin(axis)*u+Math.cos(axis)*v);
                check(Math.abs(c.value(px,pz)-c.floor()-h)<1e-8,"rotation covariant directed basin");
            }
            double x=shape.lowPoint(),e=1e-4;
            check(shape.height(x+.25,0,50,.9,2)>shape.height(x,0,50,.9,2)+.1,"no constant-radius flat tray");
            double l=(shape.height(x,0,50,.9,2)-shape.height(x-e,0,50,.9,2))/e;
            double r=(shape.height(x+e,0,50,.9,2)-shape.height(x,0,50,.9,2))/e;
            check(Math.abs(l-r)<.02,"no step in basin longitudinal minimum");
        }
        check(distinct.size()==128&&open>0&&retained>0&&left>0&&right>0,"different parent relations and open counterexamples");
        System.out.printf("CIRQUE_MORPHOLOGY_TEST_OK assertions=%d shapes=%d open=%d retained=%d left=%d right=%d NOT_VISUAL_APPROVAL%n",assertions,distinct.size(),open,retained,left,right);
    }
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
