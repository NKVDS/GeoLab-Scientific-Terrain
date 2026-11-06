package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HexFormat;

public final class S2SeededSectionHistoryTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var selected=S2InheritedAxisOccupancyTest.pinnedSeeded().sections().getFirst().profile();
        var sampled=new S2IceSectionProfile(73).sample(selected.coordinates());
        check(sampled.bedMetres().equals(selected.bedMetres()),"actual continuous seed geometry");
        var profile=sampled.toMeshProfile(77.78010446459373,false,1e11,
                sampled.sourceIdentity()+"; hypothetical off-axis ice; fixed one-metre removable rock hypothesis",1);
        var thickness=Collections.nCopies(profile.bedMetres().size(),1.);
        var epoch=new S2SectionErosionHistory.Epoch(1,100,.25,"one-year uncalibrated conditional erosion");
        var physics=new S2SectionErosionHistory.Flow(1e-24,1,1e-5,"hypothetical constant off-axis forcing");
        var limits=new S2SectionErosionHistory.Limits(10000,128,2_000_000);
        var result=S2SectionErosionHistory.evolve(profile,thickness,Collections.nCopies(3,epoch),physics,limits,()->false);
        check(result.status()==S2SectionErosionFeedback.Status.COMPLETE,"seeded history: "+result.detail());
        var history=result.completed();
        check(history.steps().size()==3 && history.last().remainingCubicMetres()<history.initial().remainingCubicMetres(),"three finite-stock erosion epochs");
        double removed=0,detached=0;
        for(int i=0;i<history.steps().size();i++) {
            var step=history.steps().get(i); var update=step.feedback();
            check(update.geometryRemovedCubicMetres()>0,"positive actual geometry change at epoch "+i);
            check(update.remap().profile().evidence().contains("uncalibrated-pre-ice-hypothesis"),"provenance qualification retained");
            check(step.after().dryCubicMetres()>0,"dry rock is retained outside ice");
            check(update.finalFlow().relativeForceImbalance()<=1e-5 && update.finalFlow().relativeLocalResidual()<=1e-5,"new flow residuals");
            if(i>0) {
                var previous=history.steps().get(i-1).feedback();
                check(update.ledger().geometryFingerprint().equals(S2IceSectionMesh.build(previous.remap().profile()).geometryFingerprint()),"ledger consumes last evolved mesh");
                String speedDigest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                        previous.finalFlow().speedMetresPerSecond().toString().getBytes(StandardCharsets.UTF_8)));
                check(update.ledger().speedDigest().equals(speedDigest),"ledger consumes last RECOMPUTED flow");
                check(!step.before().wetEdgeCubicMetres().equals(history.steps().get(i-1).before().wetEdgeCubicMetres()),"new spatial stock, not reused original edge numbers");
            }
            detached+=update.ledger().solidBalance().detachedCubicMetres(); removed+=update.geometryRemovedCubicMetres();
        }
        near(history.initial().remainingCubicMetres(),history.last().remainingCubicMetres()+removed,1e-12);
        near(detached,history.detachedCubicMetres(),1e-12);
        near(history.initialIceCubicMetres(),history.finalIceCubicMetres(),7e-10);
        var repeat=S2SectionErosionHistory.evolve(profile,thickness,Collections.nCopies(3,epoch),physics,limits,()->false);
        check(repeat.status()==S2SectionErosionFeedback.Status.COMPLETE && history.steps().equals(repeat.completed().steps()),"deterministic seed replay");
        int[] polls={0};
        var cancelled=S2SectionErosionHistory.evolve(profile,thickness,Collections.nCopies(3,epoch),physics,limits,()->++polls[0]>100);
        check(cancelled.status()==S2SectionErosionFeedback.Status.CANCELLED && cancelled.completed()==null,"in-flight cancellation atomic");
        System.out.println("S2SeededSectionHistoryTest checks="+checks+" seed=73 epochs=3 initial_rock_m3="+history.initial().remainingCubicMetres()
                +" remaining_rock_m3="+history.last().remainingCubicMetres()+" detached_m3="+detached+" geometry_removed_m3="+removed
                +" ice_residual_m3="+(history.finalIceCubicMetres()-history.initialIceCubicMetres())+" flow_visits="+result.completedFlowVisits()
                +"; explicit off-axis ice and rock hypotheses, no natural glacier/horn claim");
    }
    private static void near(double a,double b,double t){check(Math.abs(a-b)<=t*Math.max(Math.abs(a),Math.abs(b)),a+" vs "+b);}
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
}
