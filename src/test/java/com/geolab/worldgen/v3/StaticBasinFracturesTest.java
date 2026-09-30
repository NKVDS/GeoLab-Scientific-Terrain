package com.geolab.worldgen.v3;

import java.util.Arrays;
import static com.geolab.worldgen.v3.StaticFractureNetwork.*;
import static com.geolab.worldgen.v3.StaticBasinFractures.Decision;

public final class StaticBasinFracturesTest {
    private static int checks;
    private static Geometry network(double inletConductivity){
        return plan("geolab:coupled_head_test",new Voxel(0,101,0),new Voxel(40,89,0),(x,z)->{
            double surface=x<5?100:x>35?88:118;
            return new Host(surface,surface-7,0,.8,x<5?inletConductivity:1.4,false);
        },new Settings(1,8192,7781));
    }
    private static StaticBasinFractures.Result solve(StaticBasinSolver.Grid grid,Geometry candidate,double recharge){
        var result=StaticBasinFractures.solve(grid,grid.index(4,4),grid.boundaryCells(),recharge,candidate);
        var basin=result.basin();double flux=result.underground()==null?0:result.underground().flux();
        near(flux,basin.groundwaterOutflow(),"realized fracture flux equals basin debit even for dry/rejected routes");
        near(basin.groundwaterOutflow()+basin.surfaceOutflow(),recharge,"closed static water balance");
        return result;
    }
    public static void main(String[] args){
        double[] bed=new double[81];Arrays.fill(bed,100);
        for(int z=0;z<9;z++)for(int x=0;x<9;x++)if(x==0||z==0||x==8||z==8)bed[z*9+x]=115;
        var grid=new StaticBasinSolver.Grid(9,9,-4,-4,1,bed);
        var normal=network(1.4);check(normal.status()==Status.CONNECTED,"normal synthetic route connected");
        double recharge=normal.conductance()*(110-normal.receivingHead());
        var wet=solve(grid,normal,recharge);
        check(wet.decision()==Decision.SATURATED&&wet.geometry()==normal&&wet.underground().wet(),"valid saturated candidate retained");
        near(wet.basin().waterLevel(),110,"accepted continuous head is not rounded or replaced");
        var old=StaticBasinSolver.solve(grid,grid.index(4,4),grid.boundaryCells(),new StaticBasinSolver.WaterBudget(recharge,normal.conductance(),normal.receivingHead()));
        check(Double.doubleToLongBits(old.waterLevel())==Double.doubleToLongBits(wet.basin().waterLevel()),"valid old lake head preserved bitwise");
        check(normal.fill(old.waterLevel(),old.groundwaterOutflow()).voxels().equals(wet.underground().voxels()),"valid old filled geometry preserved");
        var dry=solve(grid,normal,0);
        check(dry.decision()==Decision.DRY&&!dry.underground().wet()&&dry.geometry()==normal,"zero recharge preserves honest dry fracture counterexample");
        var exposed=solve(grid,normal,normal.conductance()*(101.5-normal.receivingHead()));
        check(exposed.decision()==Decision.REJECTED_INLET&&exposed.geometry()==null&&exposed.underground()==null,"quantized exposed inlet still rejected");
        near(exposed.basin().waterLevel(),115,"withdrawn inlet requires a fresh no-leak lake solve");
        var noStandingWater=solve(grid,normal,normal.conductance()*(99-normal.receivingHead()));
        check(noStandingWater.decision()==Decision.REJECTED_UNSATURATED_RECHARGE,"unmodeled unsaturated loss cannot survive as phantom groundwater");
        var weakInlet=network(.03);check(weakInlet.status()==Status.CONNECTED,"low-conductivity inlet still has actual geometric route");
        double inadequate=103,weakRecharge=weakInlet.conductance()*(inadequate-weakInlet.receivingHead());
        check(inadequate>weakInlet.source().y()+1&&!weakInlet.supportsWetHead(inadequate),"submerged source does not prove all interior nodes support a saturated head");
        try{weakInlet.fill(inadequate,weakRecharge);throw new AssertionError("strict low-head fill no longer rejects unsupported path");}
        catch(IllegalStateException expected){checks++;System.out.println("EXPECTED_UNSUPPORTED_PATH "+expected.getMessage());}
        var withdrawn=solve(grid,weakInlet,weakRecharge);
        check(withdrawn.decision()==Decision.REJECTED_HEAD&&withdrawn.geometry()==null&&withdrawn.underground()==null,"inadequate path withdraws optional drain instead of silently filling air");
        near(withdrawn.basin().waterLevel(),115,"rejected saturated path restores no-leak level");
        var absent=solve(grid,null,4);
        check(absent.decision()==Decision.NO_CANDIDATE&&absent.geometry()==null,"no candidate does not create a pipe");
        for(int i=0;i<bed.length;i++)check(grid.bed(i)==bed[i],"coupling never excavates or changes host bed");
        System.out.println("STATIC_BASIN_FRACTURES_TEST_OK checks="+checks);
    }
    private static void near(double a,double b,String why){check(Math.abs(a-b)<1e-7*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),why);}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
}
