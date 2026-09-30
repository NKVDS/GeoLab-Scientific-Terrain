package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v3.ScientificTerrainV3.*;

/** Sparse wall-foot proposals. Independent lateral/headwall source sectors may
 * be absent. The material compiler must still prove an actual uphill source and
 * debit it; this module cannot make a lake-retaining bank or invent material. */
public final class CirqueWallDebris {
    private CirqueWallDebris() {}
    public static List<Deposit> propose(long seed,Cut cut,FiveScaleAtlas.Conditions c){
        var out=new ArrayList<Deposit>();
        if(c.sedimentSupply()<.2||c.jointDensity()<.2)return List.of();
        for(int sector=0;sector<3;sector++){
            long h=seed^hash(cut.id()+"/wall_debris/"+sector);
            double probability=(.12+.46*c.sedimentSupply()*c.jointDensity())*(sector==2?.65:1);
            if(unit(h)>probability)continue;
            double u=sector==2?-.8-.2*unit(h+1):-.25+.65*unit(h+1);
            double v=sector==2?(unit(h+2)-.5)*.6:(sector==0?-1:1)*(.7+.23*unit(h+2))*cut.ellipticity();
            double x=cut.x()+cut.radius()*(Math.cos(cut.axis())*u-Math.sin(cut.axis())*v);
            double z=cut.z()+cut.radius()*(Math.sin(cut.axis())*u+Math.cos(cut.axis())*v);
            double gx=cut.value(x+1,z)-cut.value(x-1,z),gz=cut.value(x,z+1)-cut.value(x,z-1);
            double downhill=Math.atan2(-gz,-gx);
            double length=10+cut.radius()*.2*c.sedimentSupply()+8*unit(h+3);
            double width=length*(.4+.35*unit(h+4));
            out.add(new Deposit(cut.id()+"/wall_debris/"+sector,x,z,downhill,length,width,
                    1.5+4*c.sedimentSupply()*unit(h+5),c.jointDensity()>.6?Cover.BLOCKS:Cover.SCREE,DepositShape.TALUS_FAN));
        }
        return List.copyOf(out);
    }
    private static long hash(String s){long h=0xcbf29ce484222325L;for(int i=0;i<s.length();i++)h=(h^s.charAt(i))*0x100000001b3L;return h;}
    private static double unit(long h){h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return((h^(h>>>31))>>>11)*0x1.0p-53;}
}
