package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;
import com.geolab.worldgen.v5.S2DrainageSurvey.*;
import com.geolab.worldgen.v5.S2InheritedAxisSections.*;

public final class S2InheritedAxisSectionsTest {
    private static int checks;
    private static final long BUDGET = 2_000_000;
    public static void main(String[] args) throws Exception {
        Network n = fixture();
        var axis = S2InheritedValleyAxis.compile(n, BUDGET, () -> false).axes().getFirst();
        String id = axis.id();
        var indices = List.of(0, axis.headToTerminal().size() / 2, axis.headToTerminal().size() - 1);
        var result = sample(n, id, indices, 128, 4, 2, BUDGET, () -> false);
        check(result.status() == Status.COMPLETE, "real inherited network rejected: " + result.status());
        check(result.sections().size() == 3, "stations lost");
        check(result.equals(sample(n,id,indices,128,4,2,BUDGET,()->false)), "nondeterministic");
        var relief = new S2InheritedRelief(73);
        for (var section : result.sections()) {
            var centre = axis.headToTerminal().get(section.stationIndex());
            check(section.axisId().equals(id) && section.centre().equals(centre), "station moved or axis tag lost");
            var a = axis.headToTerminal().get(Math.max(0, section.stationIndex() - 2));
            var b = axis.headToTerminal().get(Math.min(axis.headToTerminal().size() - 1, section.stationIndex() + 2));
            check(section.tangentGridX() == (b.x()-a.x())/4 && section.tangentGridZ() == (b.z()-a.z())/4, "wrong clipped chord");
            double length = StrictMath.hypot(section.tangentGridX(), section.tangentGridZ());
            double nx = -section.tangentGridZ()/length, nz = section.tangentGridX()/length;
            check(Math.abs(nx*section.tangentGridX()+nz*section.tangentGridZ()) < 1e-12, "not perpendicular");
            var profile = section.profile();
            check(profile.bedMetres().size()==65 && profile.sourceIdentity().equals(n.sourceIdentity()), "profile metadata");
            for(int i=0;i<65;i++) {
                double lateral=(i-32)*4.0;
                check(profile.lateralMetres().get(i)==lateral,"unequal spacing");
                check(profile.bedMetres().get(i)==relief.elevation(centre.x()+nx*lateral,centre.z()+nz*lateral),"not actual inherited field");
            }
        }
        check(!result.fingerprint().equals(sample(n,id,indices,128,4,1,BUDGET,()->false).fingerprint()),"radius missing from fingerprint");
        check(!result.fingerprint().equals(sample(n,id,List.of(0),128,4,2,BUDGET,()->false).fingerprint()),"stations missing from fingerprint");
        atomic(sample(null,id,indices,128,4,2,BUDGET,()->false),Status.REJECTED);
        var wrong=new Network(S2RunoffHistory.VERSION+"/seed=73",n.terminal(),n.downstream(),n.terminalKind(),n.nodes(),n.boundary(),n.sampledPoints(),n.fingerprint());
        atomic(sample(wrong,id,indices,128,4,2,BUDGET,()->false),Status.REJECTED);
        atomic(S2InheritedAxisSections.sample(n,74,id,indices,128,4,2,BUDGET,()->false),Status.REJECTED);
        var changed=new ArrayList<Node>();
        for(var v:n.nodes()) changed.add(new Node(v.point(),v.surfaceY()+1,v.receiver(),v.donors(),v.contributingAreaSquareMetres(),v.strahlerOrder(),v.mainDonor()));
        var forged=resign(n,changed);
        check(S2InheritedValleyAxis.compile(forged,BUDGET,()->false).status()==S2InheritedValleyAxis.Status.COMPLETE,"forgery not coherent");
        atomic(sample(forged,id,indices,128,4,2,BUDGET,()->false),Status.REJECTED);
        for(var invalid:List.of(List.of(-1),List.of(axis.headToTerminal().size()),List.of(0,0),List.<Integer>of()))
            atomic(sample(n,id,invalid,128,4,2,BUDGET,()->false),Status.REJECTED);
        atomic(sample(n,"missing",indices,128,4,2,BUDGET,()->false),Status.REJECTED);
        atomic(sample(n,id,indices,128,4,0,BUDGET,()->false),Status.REJECTED);
        atomic(sample(n,id,indices,128,3,2,BUDGET,()->false),Status.REJECTED);
        atomic(sample(n,id,indices,512,4,2,BUDGET,()->false),Status.REJECTED);
        atomic(sample(n,id,Collections.nCopies(129,0),128,4,2,BUDGET,()->false),Status.REJECTED);
        atomic(sample(n,id,indices,128,4,2,BUDGET,null),Status.REJECTED);
        for(long limit:new long[]{-1,0,1,S2InheritedAxisSections.MAX_WORK+1}) atomic(sample(n,id,indices,128,4,2,limit,()->false),Status.WORK_BUDGET);
        atomic(sample(n,id,indices,128,4,2,BUDGET,()->true),Status.CANCELLED);
        int[] calls={0}; sample(n,id,indices,128,4,2,BUDGET,()->{calls[0]++;return false;});
        int[] late={0}; atomic(sample(n,id,indices,128,4,2,BUDGET,()->++late[0]==calls[0]-2),Status.CANCELLED);
        Thread.currentThread().interrupt();
        try { atomic(sample(n,id,indices,128,4,2,BUDGET,()->false),Status.CANCELLED); check(Thread.currentThread().isInterrupted(),"interrupt cleared"); }
        finally { Thread.interrupted(); }
        var head=axis.headToTerminal().getFirst();
        var singleton=S2DrainageSurvey.seededInherited(73).upstreamOf(new Point((int)head.x()/4,(int)head.z()/4),new Limits(64,4),()->false);
        check(singleton.nodes().size()==1,"head not singleton");
        String singleId=S2InheritedValleyAxis.compile(singleton,BUDGET,()->false).axes().getFirst().id();
        atomic(sample(singleton,singleId,List.of(0),128,4,2,BUDGET,()->false),Status.REJECTED);
        try { result.sections().clear(); throw new AssertionError("mutable"); } catch(UnsupportedOperationException expected) { checks++; }
        check(result.equals(sample(n,id,indices,128,4,2,BUDGET,()->false)),"failure contaminated retry");
        System.out.println("S2InheritedAxisSectionsTest checks="+checks+", real nodes="+n.nodes().size()+", sections="+result.sections().size()+"; descriptive inherited geometry only");
    }
    private static Network fixture() {
        for(int z=100;z<=180;z+=20)for(int x=100;x<=180;x+=20)try {
            var n=S2DrainageSurvey.seededInherited(73).upstreamOf(new Point(x,z),new Limits(8192,2048),()->false);
            var a=S2InheritedValleyAxis.compile(n,BUDGET,()->false);
            if(a.status()==S2InheritedValleyAxis.Status.COMPLETE&&a.axes().getFirst().headToTerminal().size()>=3)return n;
        } catch(S2DrainageSurvey.Incomplete expected) { /* Next bounded observation. */ }
        throw new AssertionError("No real inherited fixture within bounded search");
    }
    private static Network resign(Network n,List<Node> nodes) throws Exception {
        var d=MessageDigest.getInstance("SHA-256");
        for(String s:List.of(S2DrainageSurvey.VERSION,n.sourceIdentity(),n.terminal().toString(),n.terminalKind().toString(),"nodes="+nodes.size()))add(d,s);
        for(var node:nodes)add(d,node.toString()); add(d,"boundary="+n.boundary().size()); for(var b:n.boundary())add(d,b.toString());
        return new Network(n.sourceIdentity(),n.terminal(),n.downstream(),n.terminalKind(),nodes,n.boundary(),n.sampledPoints(),HexFormat.of().formatHex(d.digest()));
    }
    private static void add(MessageDigest d,String s) { byte[] b=s.getBytes(StandardCharsets.UTF_8);d.update(ByteBuffer.allocate(4).putInt(b.length).array());d.update(b); }
    private static Result sample(Network n,String id,List<Integer> stations,double width,double spacing,int radius,long budget,BooleanSupplier cancelled) { return S2InheritedAxisSections.sample(n,73,id,stations,width,spacing,radius,budget,cancelled); }
    private static void atomic(Result r,Status status) { check(r.status()==status,"expected "+status+", got "+r.status());check(r.sections().isEmpty()&&r.fingerprint()==null&&r.sourceIdentity()==null&&r.networkFingerprint()==null&&r.axisFingerprint()==null&&r.axisId()==null&&r.tangentRadiusNodes()==0,"partial result"); }
    private static void check(boolean value,String message) { checks++;if(!value)throw new AssertionError(message); }
}
