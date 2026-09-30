package com.geolab.worldgen.v3;

import java.util.BitSet;

public final class BasinMorphologyObservationTest {
    private static int assertions;
    private static final int N=17, CENTER=8*N+8;
    public static void main(String[] args){
        double[] rock=bowl(),surface=rock.clone();
        BitSet evidence=new BitSet(N*N);evidence.set(0,N*N);
        var history=new BasinMorphologyObservation.History("test:ice","test:valley",.8,100,0,7);
        var original=observe(surface,rock,history,evidence,1);
        check(original.bedrockTarn()&&original.overdeepened(),"rock-controlled ice basin");
        check(original.broadCoreColumns()>=4&&original.coherentExcavatedColumns()>=16,"broad excavated bed");
        check(original.exposedRockColumns()==original.wetColumns(),"exposed substrate");
        check(!observe(surface,rock,null,evidence,1).overdeepened(),"missing history is not invented");
        check(!observe(surface,rock,null,evidence,1).bedrockTarn(),"missing glacial parent not a tarn");
        var noIce=new BasinMorphologyObservation.History("test:ice","test:valley",.1,100,0,7);
        check(!observe(surface,rock,noIce,evidence,1).overdeepened(),"weak glacial evidence");
        var lowReference=new BasinMorphologyObservation.History("test:ice","test:valley",.8,100,0,-5);
        check(!observe(surface,rock,lowReference,evidence,1).overdeepened(),"basin above downstream reference");
        check(!observe(surface,rock,history,new BitSet(),1).overdeepened(),"low rock without actual ice excavation");
        BitSet pixel=new BitSet();pixel.set(CENTER);
        check(!observe(surface,rock,history,pixel,1).overdeepened(),"one deep point does not describe basin");
        BitSet slot=new BitSet();for(int z=1;z<N-1;z++){slot.set(z*N+8);slot.set(z*N+9);}
        check(!observe(surface,rock,history,slot,1).overdeepened(),"two-column fracture slot is not broad basin");
        BitSet scattered=new BitSet();for(int z=1;z<N-1;z+=2)for(int x=1;x<N-1;x+=2)scattered.set(z*N+x);
        check(!observe(surface,rock,history,scattered,1).overdeepened(),"disconnected low pixels");
        // Loose sediment controls the entire rim, without changing underlying
        // glacial origin. No BASIN-fill enum is involved in this rejection.
        double[] dam=surface.clone();for(int z=0;z<N;z++)for(int x=0;x<N;x++)
            if(x==0||z==0||x==N-1||z==N-1)dam[z*N+x]+=4;
        var dammed=observe(dam,rock,history,evidence,1);
        check(!dammed.bedrockTarn()&&dammed.overdeepened(),"sediment-controlled lake retains separate origin");
        check(dammed.surfaceSpill()-dammed.bedrockSpill()==4,"measured controlling rise");
        // A non-controlling deposit on just one high edge cannot be mistaken
        // for a dam across every escape path.
        dam=surface.clone();dam[8]+=4;
        check(observe(dam,rock,history,evidence,1).bedrockTarn(),"one decorated rim pixel does not control escape");
        double[] filled=surface.clone();for(int i=0;i<filled.length;i++)filled[i]=Math.max(filled[i],8);
        var infilled=observe(filled,rock,history,evidence,1);
        check(!infilled.bedrockTarn()&&infilled.overdeepened(),"sediment hides floor but not inherited origin");
        var dry=observe(surface,rock,history,evidence,0);
        check(!dry.bedrockTarn()&&dry.overdeepened(),"dry snapshot retains subsurface origin without lake label");
        double[] deep=surface.clone();deep[CENTER]=-40;
        check(!observe(deep,deep,lowReference,pixel,1).overdeepened(),"deep water alone remains insufficient");
        double[] flat=new double[N*N];java.util.Arrays.fill(flat,12);
        check(!observe(flat,flat,history,evidence,1).bedrockTarn(),"no impoundment on open flat bed");
        double[] elevatedRock=rock.clone();elevatedRock[CENTER]+=1;
        rejects(()->observe(surface,elevatedRock,history,evidence,1),"substrate cannot exceed final solid surface");
        BitSet outside=(BitSet)evidence.clone();outside.set(N*N);
        rejects(()->observe(surface,rock,history,outside,1),"out of domain evidence");
        rejects(()->new BasinMorphologyObservation.History("","p",.8,0,0,1),"no anonymous history");
        rejects(()->new BasinMorphologyObservation.History("e","p",Double.NaN,0,0,1),"no NaN climate");
        // Vertical datum changes must not change the classification.
        for(int shift:new int[]{-200,-1,1,200}){
            double[] translated=rock.clone();for(int i=0;i<translated.length;i++)translated[i]+=shift;
            var moved=new BasinMorphologyObservation.History("test:ice","test:valley",.8,100,0,7+shift);
            var o=observe(translated,translated,moved,evidence,1);
            check(o.bedrockTarn()==original.bedrockTarn()&&o.overdeepened()==original.overdeepened(),"datum invariance");
            check(o.coherentExcavatedColumns()==original.coherentExcavatedColumns(),"same connected footprint");
        }
        System.out.println("BASIN_MORPHOLOGY_OBSERVATION_TEST_OK assertions="+assertions);
    }
    private static double[] bowl(){double[] a=new double[N*N];for(int z=0;z<N;z++)for(int x=0;x<N;x++)a[z*N+x]=Math.min(10,.25*((x-8)*(x-8)+(z-8)*(z-8)));return a;}
    private static BasinMorphologyObservation.Observation observe(double[] surface,double[] rock,
            BasinMorphologyObservation.History h,BitSet evidence,double recharge){
        var s=new StaticBasinSolver.Grid(N,N,-8,-8,1,surface);
        var r=new StaticBasinSolver.Grid(N,N,-8,-8,1,rock);
        var result=StaticBasinSolver.solve(s,CENTER,s.boundaryCells(),new StaticBasinSolver.WaterBudget(recharge,0,0));
        return BasinMorphologyObservation.observe(s,r,CENTER,s.boundaryCells(),result,h,evidence);
    }
    private static void rejects(Runnable r,String why){try{r.run();}catch(IllegalArgumentException expected){assertions++;return;}throw new AssertionError(why);}
    private static void check(boolean ok,String why){assertions++;if(!ok)throw new AssertionError(why);}
}
