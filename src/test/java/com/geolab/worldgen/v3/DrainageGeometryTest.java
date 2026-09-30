package com.geolab.worldgen.v3;

import java.util.SplittableRandom;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

public final class DrainageGeometryTest {
    private static int assertions;
    public static void main(String[] args) {
        for (long seed : new long[]{12, 91827, -515}) {
            FiveScaleAtlas atlas = new FiveScaleAtlas(seed, new Grid(-3,-3,7,7,WORLD_CELL));
            DrainageGeometry g = new DrainageGeometry(atlas);
            SplittableRandom r = new SplittableRandom(seed);
            double lowest=1e9, highest=-1e9;
            for (int level=0; level<=3; level++) for (int n=0;n<600;n++) {
                Cell c=g.graph().atBlock(level,r.nextInt(-WORLD_CELL,WORLD_CELL),r.nextInt(-WORLD_CELL,WORLD_CELL));
                Flow f=g.graph().flow(c);
                double h=g.junctionHeight(c), out=g.outletHeight(c);
                check(h+1e-7>=out,"junction below own outlet");
                lowest=Math.min(lowest,h); highest=Math.max(highest,h);
                if(f.downstream()!=null) {
                    double next=g.junctionHeight(f.downstream());
                    check(out+1e-7>=next,"cross-boundary valley flows uphill");
                    var own=g.paths(c).getFirst();
                    var receiving=g.paths(f.downstream()).stream().filter(p->p.id()==own.id()).findFirst().orElseThrow();
                    int last=own.samples()-1, lastOther=receiving.samples()-1;
                    near(own.x(last),receiving.x(lastOther),"same portal X");
                    near(own.z(last),receiving.z(lastOther),"same portal Z");
                    near(own.bed(last),receiving.bed(lastOther),"same physical portal height");
                    near(own.width(),receiving.width(),"same valley width across boundary");
                }
                for(var p:g.paths(c)) {
                    near(p.bed(0),h,"all tributaries meet common junction");
                    for(int i=1;i<p.samples();i++) {
                        double sign=Math.signum(p.bed(p.samples()-1)-p.bed(0));
                        check(sign*(p.bed(i)-p.bed(i-1))>=-1e-8,"path grade reverses");
                    }
                }
            }
            check(highest-lowest>25,"local relief not collapsed to microscopic rank increments");
            check(highest<230 && lowest>0,"grades fit world vertical budget");
        }
        System.out.println("DRAINAGE_GEOMETRY_TEST_OK assertions="+assertions);
    }
    private static void near(double a,double b,String m){check(Math.abs(a-b)<1e-6,m+" "+a+" != "+b);}
    private static void check(boolean v,String m){assertions++;if(!v)throw new AssertionError(m);}
}
