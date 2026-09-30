package com.geolab.worldgen.v3;

import java.util.BitSet;

/** Bounded coupling of a basin budget to a fully saturated fracture proxy.
 * Candidate geometry is planned upstream. No unsaturated-flow solver is implied:
 * an unrepresentable optional drain is withdrawn and the basin is solved again,
 * never silently charged for groundwater that has no realized receiving route. */
public final class StaticBasinFractures {
    private StaticBasinFractures() {}
    public enum Decision { NO_CANDIDATE, UNCONNECTED, DRY, SATURATED,
        REJECTED_INLET, REJECTED_HEAD, REJECTED_UNSATURATED_RECHARGE }
    public record Result(StaticBasinSolver.Result basin,StaticFractureNetwork.Geometry geometry,
                         StaticFractureNetwork.Filled underground,Decision decision) {}
    public static Result solve(StaticBasinSolver.Grid grid,int start,BitSet outlets,double recharge,
                               StaticFractureNetwork.Geometry candidate){
        double receiver=candidate==null?grid.bed(start)-12:candidate.receivingHead();
        var basin=StaticBasinSolver.solve(grid,start,outlets,new StaticBasinSolver.WaterBudget(recharge,
                candidate==null?0:candidate.conductance(),receiver));
        if(candidate==null)return new Result(basin,null,null,Decision.NO_CANDIDATE);
        if(candidate.status()!=StaticFractureNetwork.Status.CONNECTED)return new Result(basin,candidate,null,Decision.UNCONNECTED);
        Decision rejection=null;
        if(basin.hasLake()){
            var origin=grid.position(0);long dx=(long)candidate.source().x()-origin.x(),dz=(long)candidate.source().z()-origin.z();
            if(dx<0||dz<0||dx%grid.step()!=0||dz%grid.step()!=0||dx/grid.step()>=grid.width()||dz/grid.step()>=grid.height())
                throw new IllegalArgumentException("Fracture inlet outside basin lattice");
            int inlet=grid.index((int)(dx/grid.step()),(int)(dz/grid.step()));
            var blocks=StaticBasinSolver.realizeBlocks(grid,basin);
            if(!blocks.wet(inlet)||blocks.firstAirY()<=candidate.source().y())rejection=Decision.REJECTED_INLET;
            else if(!candidate.supportsWetHead(basin.waterLevel()))rejection=Decision.REJECTED_HEAD;
        }else if(basin.groundwaterOutflow()>0){
            // The lumped basin law can absorb recharge without standing water,
            // but this optional voxel-network module does not model that mode.
            rejection=Decision.REJECTED_UNSATURATED_RECHARGE;
        }
        if(rejection!=null){
            basin=StaticBasinSolver.solve(grid,start,outlets,new StaticBasinSolver.WaterBudget(recharge,0,receiver));
            return new Result(basin,null,null,rejection);
        }
        double head=basin.hasLake()?basin.waterLevel():candidate.source().y();
        var filled=candidate.fill(head,basin.groundwaterOutflow());
        if(Math.abs(filled.flux()-basin.groundwaterOutflow())>1e-7*Math.max(1,recharge))
            throw new IllegalStateException("Basin and realized fracture flux disagree");
        return new Result(basin,candidate,filled,filled.wet()?Decision.SATURATED:Decision.DRY);
    }
}
