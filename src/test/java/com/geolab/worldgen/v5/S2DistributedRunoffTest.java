package com.geolab.worldgen.v5;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;

public final class S2DistributedRunoffTest {
    static int checks;
    static final S2BedrockRunoffHistory.Source HILL=(x,z)-> {
        double bed=200-(x-.23)*(x-.23)-1.7*(z+.37)*(z+.37)+.11*x*z;
        return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed,.1),bed-2);
    };
    public static void main(String[]args) {
        // On a plane, the weighted actual displacements must follow the analytic gradient.
        double maxOld=0,maxNew=0;
        for(int angle=0;angle<360;angle++) {
            double a=Math.toRadians(angle+.173),vx=Math.cos(a),vz=Math.sin(a);double[] drops=new double[8];
            int best=0;double steepest=0;
            for(int d=0;d<8;d++) {drops[d]=4*(vx*S2DistributedRunoff.DX[d]+vz*S2DistributedRunoff.DZ[d]);
                double grade=drops[d]/(4*Math.hypot(S2DistributedRunoff.DX[d],S2DistributedRunoff.DZ[d]));
                if(grade>steepest){steepest=grade;best=d;}}
            var f=S2DistributedRunoff.fractions(drops);double sum=0,x=0,z=0;
            for(int d=0;d<8;d++){sum+=f[d];x+=f[d]*S2DistributedRunoff.DX[d];z+=f[d]*S2DistributedRunoff.DZ[d];
                check(f[d]>=0&&(drops[d]>0||f[d]==0),"strict downhill fractions");}
            near(sum,1,3e-16,"water fractions sum to one");
            double error=Math.abs(Math.atan2(vx*z-vz*x,vx*x+vz*z));maxNew=Math.max(maxNew,error);
            maxOld=Math.max(maxOld,Math.abs(Math.atan2(vx*S2DistributedRunoff.DZ[best]-vz*S2DistributedRunoff.DX[best],
                    vx*S2DistributedRunoff.DX[best]+vz*S2DistributedRunoff.DZ[best])));
            check(error<1e-14,"planar routing orientation");
        }
        var p=evolve(HILL,-4,-4,9,9);var big=evolve(HILL,-8,-8,17,17);
        var hillCalls=new HashMap<S2RunoffHistory.Point,Integer>();
        var reused=evolve((x,z)->{hillCalls.merge(new S2RunoffHistory.Point(x,z),1,Integer::sum);return HILL.sample(x,z);},
                -4,-4,9,9);
        check(reused.equals(p),"materialized surface reuse preserves the full patch");
        for(int z=-16;z<=16;z++)for(int x=-16;x<=16;x++)
            check(hillCalls.getOrDefault(new S2RunoffHistory.Point(x,z),0)==1,
                    "materialized surface coordinate sampled exactly once");
        var mirrored=evolve((x,z)->HILL.sample(-x,z),-4,-4,9,9);
        int split=0,cuts=0;double delta=0,boundary=0;
        var memo=new HashMap<S2RunoffHistory.Point,Double>();
        for(int z=-4;z<=4;z++)for(int x=-4;x<=4;x++) {
            var n=p.node(x,z);check(n.equals(big.node(x,z)),"window independence");
            check(n.cutMetres()>=0&&n.cutMetres()<=2&&n.finalCoverMetres()>=0,"finite material");
            double change=-n.cutMetres()*16+(n.finalCoverMetres()-n.frozen().coverMetres())*10.4;
            near(change,n.incomingSolid()-n.outgoingSolid(),1e-10,"node balance");delta+=change;
            if(n.upstreamComplete())near(n.observedAreaSquareMetres(),upstream(x,z,memo),1e-10,"independent weighted upstream area");
            if(n.outgoing().size()>1)split++;if(n.cutMetres()>0)cuts++;
            double rock=0;
            for(var e:n.outgoing()) {
                rock+=e.detachedRockCubicMetres();var t=big.node(e.receiver().gridX(),e.receiver().gridZ());
                check(t.incoming().contains(e),"paired event");
                check(n.bedrockY()+n.finalCoverMetres()>=t.bedrockY()+t.finalCoverMetres(),"no edge reversal");
                if(outside(e.receiver()))boundary-=e.solidCubicMetres();
            }
            near(rock,n.cutMetres()*16,1e-12,"rock event partition");
            for(var e:n.incoming())if(outside(e.source()))boundary+=e.solidCubicMetres();
            near(n.bedrockY(),mirrored.node(-x,z).bedrockY(),1e-12,"mirror bed");
            near(n.finalCoverMetres(),mirrored.node(-x,z).finalCoverMetres(),1e-12,"mirror cover");
        }
        check(split>0&&cuts>0,"real split and bed lowering");near(delta,boundary,1e-9,"open boundary material closure");
        for(var n:evolve((x,z)->new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(100-x-.12345*z,0),90-x-.12345*z),-4,-4,9,9).nodes())
            check(!n.upstreamComplete()&&n.outgoing().isEmpty(),"infinite slope uncertified");
        for(var n:evolve((x,z)->new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(100,0),90),-4,-4,9,9).nodes())
            check(n.outgoing().isEmpty()&&n.cutMetres()==0,"flat does not invent discharge");
        for(var n:evolve((x,z)->{var c=HILL.sample(x,z).terrain();return new S2BedrockRunoffHistory.Frozen(
                new S2RockfallHistory.Column(c.bedrockY(),0),c.bedrockY());},-4,-4,9,9).nodes())
            check(n.outgoing().isEmpty(),"exhausted material");
        S2BedrockRunoffHistory.Source longHill=(x,z)-> {
            double bed=1000-.05*(x-.23)*(x-.23)-.001*(z+.37)*(z+.37);
            return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed,0),bed-2);
        };
        var extendedPatch=evolve(longHill,20,0,1,1);var extended=extendedPatch.node(20,0);
        check(extended.upstreamComplete()&&extended.cutMetres()>0,"real headwaters beyond eight hops are closed and incised");
        var longHillCalls=new HashMap<S2RunoffHistory.Point,Integer>();
        var reusedExtended=evolve((x,z)->{longHillCalls.merge(new S2RunoffHistory.Point(x,z),1,Integer::sum);
            return longHill.sample(x,z);},20,0,1,1);
        check(reusedExtended.equals(extendedPatch),"outside-rectangle upstream reuse preserves the full patch");
        check(longHillCalls.keySet().stream().anyMatch(q->q.gridX()<8||q.gridX()>32||q.gridZ()<-12||q.gridZ()>12),
                "real upstream dependencies still sample outside the materialized rectangle");
        check(!S2BedrockRunoffHistory.evolve(longHill,20,0,1,1,()->false).node(20,0).upstreamComplete(),
                "fixture must exceed legacy upstream support");
        check(!evolve(longHill,200,0,1,1).node(200,0).upstreamComplete(),"depth ceiling cannot invent a closed basin");
        var edge=evolve((x,z)-> {
            check(Math.abs((long)x)<=7_500_128 && Math.abs((long)z)<=7_500_128,"upstream support halo respected");
            double bed=100+x+.12345*z;
            return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed,0),bed-2);
        },7_500_000,0,1,1).node(7_500_000,0);
        check(!edge.upstreamComplete() && edge.cutMetres()==0,"unsupported world-edge upstream stays unknown");
        final int materialized=(3+24)*(3+24);final int[] samples={0};final boolean[] cancelledInHeight={false};
        S2BedrockRunoffHistory.Source cancellationSource=(x,z)->{samples[0]++;return HILL.sample(x,z);};
        try{S2DistributedRunoff.evolve(cancellationSource,0,0,3,3,()-> {
            if(samples[0]!=materialized)return false;
            boolean inHeight=StackWalker.getInstance().walk(frames->frames.anyMatch(frame->
                    frame.getClassName().equals(S2DistributedRunoff.class.getName()+"$Drainage")
                            &&frame.getMethodName().equals("height")));
            cancelledInHeight[0]|=inHeight;return inHeight;
        });throw new AssertionError("cancel ignored");}
        catch(CancellationException expected){checks++;}
        check(cancelledInHeight[0]&&samples[0]==materialized,"cached drainage height polls before surface access");
        check(evolve(HILL,-4,-4,9,9).equals(p),"retry");
        System.out.println("S2DistributedRunoffTest checks="+checks+" split_nodes="+split+" incised="+cuts
                +" planar_max_angle_degrees old="+Math.toDegrees(maxOld)+" new="+Math.toDegrees(maxNew));
    }
    // Independent recursive DAG traversal without the production's eight-round recurrence.
    static double upstream(int x,int z,Map<S2RunoffHistory.Point,Double> memo) {
        var key=new S2RunoffHistory.Point(x,z);var found=memo.get(key);if(found!=null)return found;
        check(Math.abs(x)<64&&Math.abs(z)<64,"recursive upstream support");double area=16;
        for(int d=0;d<8;d++) {
            int nx=x+S2DistributedRunoff.DX[d],nz=z+S2DistributedRunoff.DZ[d];double[] drops=new double[8];
            double top=height(nx,nz);
            for(int j=0;j<8;j++)drops[j]=top-height(nx+S2DistributedRunoff.DX[j],nz+S2DistributedRunoff.DZ[j]);
            // Use the tested edge routing, but independently traverse the whole upstream DAG.
            var weights=S2DistributedRunoff.fractions(drops);
            if(weights[7-d]>0)area+=weights[7-d]*upstream(nx,nz,memo);
        }
        memo.put(key,area);return area;
    }
    static double height(int x,int z){var c=HILL.sample(x,z).terrain();return c.bedrockY()+c.coverMetres();}
    static boolean outside(S2RunoffHistory.Point p){return Math.abs(p.gridX())>4||Math.abs(p.gridZ())>4;}
    static S2DistributedRunoff.Patch evolve(S2BedrockRunoffHistory.Source s,int x,int z,int w,int d){return S2DistributedRunoff.evolve(s,x,z,w,d,()->false);}
    static void near(double a,double b,double t,String s){check(Math.abs(a-b)<=t,s+" "+a+" != "+b);}
    static void check(boolean ok,String s){checks++;if(!ok)throw new AssertionError(s);}
}
