package com.geolab.worldgen.v3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
public final class FinalSolidSurfaceTest {
    private static int checks;
    public static void main(String[] args){
        var regression=FinalSolidSurface.resolve(130,-60,List.of(new FinalSolidSurface.Opening(117,131)));
        check(regression.nominalY()==130&&regression.supportY()==116&&regression.lowered(),"actual saved wet-floor opening, not missing peak rock");
        check(FinalSolidSurface.resolve(130,-60,List.of(new FinalSolidSurface.Opening(117,118))).supportY()==130,"buried disconnected passage does not lower surface");
        var random=new Random(831);
        for(int i=0;i<5000;i++){
            int nominal=random.nextInt(260)+1;var bands=new ArrayList<FinalSolidSurface.Opening>();
            for(int j=0;j<8;j++){int a=random.nextInt(350)-70;bands.add(new FinalSolidSurface.Opening(a,a+random.nextInt(90)));}
            int actual=nominal;
            while(actual>-60){boolean open=false;for(var b:bands)if(actual>=b.minY()&&actual<=b.maxY())open=true;if(!open)break;actual--;}
            var result=FinalSolidSurface.resolve(nominal,-60,bands);
            check(result.supportY()==actual&&result.nominalY()==nominal,"equals explicit density-column scan without creating solid");
            Collections.reverse(bands);check(result.equals(FinalSolidSurface.resolve(nominal,-60,bands)),"order independent adjacent/overlapping spans");
        }
        check(FinalSolidSurface.resolve(130,-60,List.of(new FinalSolidSurface.Opening(Integer.MIN_VALUE,200))).supportY()==-60,"structural bottom and integer overflow guard");
        System.out.println("FINAL_SOLID_SURFACE_TEST_OK checks="+checks);
    }
    private static void check(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
}
