package com.geolab.worldgen.v5;

import java.util.Collections;
import java.util.List;

public final class S2SectionErosionHistoryTest {
    private static int checks;
    private static final S2SectionErosionHistory.Flow FLOW = new S2SectionErosionHistory.Flow(1e-24,25,1e-5,"explicit synthetic constant forcing");
    private static final S2SectionErosionHistory.Limits LIMITS = new S2SectionErosionHistory.Limits(1000,128,2_000_000);
    public static void main(String[] args) {
        var profile = new S2IceSectionMesh.Profile(List.of(-6.,-2.,1.,5.),List.of(6.,1.,-2.,6.),4,false,1e8,"synthetic finite column",1);
        var epoch = new S2SectionErosionHistory.Epoch(1,100,.4,"uncalibrated one-year interval");
        var epochs = Collections.nCopies(3,epoch);
        var result = run(profile,List.of(2.,2.,2.,2.),epochs,LIMITS,()->false);
        check(result.status()==S2SectionErosionFeedback.Status.COMPLETE,"history completes: "+result.detail());
        var c=result.completed();
        check(c.steps().size()==3 && result.completedEpochs()==3,"all epochs retained");
        check(result.completedFlowVisits() <= LIMITS.totalFlowVisits(),"global work limit");
        double previous=c.initial().remainingCubicMetres(), total=0;
        for(int i=0;i<c.steps().size();i++) {
            var step=c.steps().get(i);
            check(step.startYear()==i && step.endYear()==i+1,"continuous explicit time");
            near(step.before().totalCubicMetres(),previous,1e-12);
            check(step.after().totalCubicMetres()<step.before().totalCubicMetres(),"remaining spatial stock declines");
            near(step.before().totalCubicMetres(),step.after().totalCubicMetres()+step.feedback().geometryRemovedCubicMetres(),1e-12);
            for(int j=0;j<step.feedback().ledger().edges().size();j++)
                check(step.feedback().ledger().edges().get(j).initialCubicMetres()==step.before().wetEdgeCubicMetres().get(j),"only current spatial stock debited");
            if(i>0) {
                check(c.steps().get(i-1).feedback().finalFlowPlan().vertices()
                        .equals(S2IceSectionMesh.build(c.steps().get(i-1).feedback().remap().profile()).vertices()),"previous updated flow geometry retained");
                check(!step.before().wetEdgeCubicMetres().equals(c.steps().get(i-1).before().wetEdgeCubicMetres()),"not old edge inventory");
            }
            previous=step.after().totalCubicMetres(); total+=step.feedback().geometryRemovedCubicMetres();
        }
        near(c.initial().remainingCubicMetres(),c.last().remainingCubicMetres()+total,1e-12);
        check(c.last().floorMetres().equals(c.initial().floorMetres()),"no replenished lower surface");
        near(c.initialIceCubicMetres(),c.finalIceCubicMetres(),7e-10);
        var repeat=run(profile,List.of(2.,2.,2.,2.),epochs,LIMITS,()->false);
        check(c.steps().equals(repeat.completed().steps()),"deterministic history replay");
        var zero=run(profile,List.of(0.,0.,0.,0.),epochs,LIMITS,()->false);
        check(zero.status()==S2SectionErosionFeedback.Status.COMPLETE && zero.completed().detachedCubicMetres()==0,"zero rock cannot erode");
        var stopped=run(profile,List.of(2.,2.,2.,2.),epochs,LIMITS,()->true);
        failed(stopped,S2SectionErosionFeedback.Status.CANCELLED);
        failed(run(profile,List.of(2.,2.,2.,2.),epochs,new S2SectionErosionHistory.Limits(1000,128,1),()->false),S2SectionErosionFeedback.Status.WORK_BUDGET);
        // Enough work for the initial solve and first update, but not the next solve.
        long firstVisits=c.steps().get(0).feedback().finalFlow().elementVisits();
        long initialVisits=result.completedFlowVisits()-c.steps().stream().mapToLong(s->s.feedback().finalFlow().elementVisits()).sum();
        var limited=run(profile,List.of(2.,2.,2.,2.),epochs,new S2SectionErosionHistory.Limits(1000,128,initialVisits+firstVisits+1),()->false);
        failed(limited,S2SectionErosionFeedback.Status.WORK_BUDGET);
        check(limited.completedEpochs()==1,"late failure retains counters only");
        var severe=new S2SectionErosionHistory.Epoch(1,1e12,.4,"synthetic local-exhaustion control only");
        var exhausted=run(profile,List.of(.001,.001,.001,.001),List.of(epoch,severe),LIMITS,()->false);
        failed(exhausted,S2SectionErosionFeedback.Status.REJECTED);
        check(exhausted.detail().contains("floor"),"local floor explicitly rejects, not redistributed funding: "+exhausted.detail());
        failed(run(profile,List.of(2.,2.,2.,2.),Collections.nCopies(9,epoch),LIMITS,()->false),S2SectionErosionFeedback.Status.REJECTED);
        System.out.println("S2SectionErosionHistoryTest checks="+checks+" epochs=3 detached_m3="+c.detachedCubicMetres()+" flow_visits="+result.completedFlowVisits());
    }
    private static S2SectionErosionHistory.Result run(S2IceSectionMesh.Profile p,List<Double> thickness,List<S2SectionErosionHistory.Epoch> epochs,
            S2SectionErosionHistory.Limits limits,java.util.function.BooleanSupplier cancelled) {
        return S2SectionErosionHistory.evolve(p,thickness,epochs,FLOW,limits,cancelled);
    }
    private static void failed(S2SectionErosionHistory.Result r,S2SectionErosionFeedback.Status status){check(r.status()==status && r.completed()==null,"atomic "+status+": "+r.detail());}
    private static void near(double a,double b,double t){check(Math.abs(a-b)<=t*Math.max(Math.abs(a),Math.abs(b)),a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
