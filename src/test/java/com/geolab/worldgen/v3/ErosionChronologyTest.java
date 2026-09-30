package com.geolab.worldgen.v3;
public final class ErosionChronologyTest {
    public static void main(String[] args){
        int checks=0;
        for(int original=0;original<=100;original+=5)for(int first=0;first<=original;first+=5)for(int second=0;second<=original;second+=5){
            double inherited=original-Math.max(first,second);
            for(int end=0;end<=inherited;end+=5){var c=new ErosionChronology.Column(original,inherited,end);
                if(c.historicalExport()+c.iceSupply()!=c.total()||c.iceSupply()!=inherited-end)throw new AssertionError("overlap/chronology double credit");checks++;}
        }
        try{new ErosionChronology.Column(100,101,90);throw new AssertionError("accepted additive ancestor");}catch(IllegalArgumentException expected){checks++;}
        try{new ErosionChronology.Column(100,90,91);throw new AssertionError("accepted additive ice");}catch(IllegalArgumentException expected){checks++;}
        try{new ErosionChronology.Budget(1,10,20,40);throw new AssertionError("accepted nonclosing ledger");}catch(IllegalArgumentException expected){checks++;}
        System.out.println("EROSION_CHRONOLOGY_TEST_OK checks="+checks);
    }
}
