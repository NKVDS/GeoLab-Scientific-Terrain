package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.UnaryOperator;
import com.geolab.worldgen.v5.S2DrainageSurvey.*;
import com.geolab.worldgen.v5.S2InheritedValleyAxis.*;

public final class S2InheritedValleyAxisTest {
    private static int checks;
    private static final long BUDGET = 100_000;
    public static void main(String[] args) throws Exception {
        Network sink = fixture(false), port = fixture(true);
        atomic(S2InheritedValleyAxis.compile(null,BUDGET,()->false),Status.REJECTED);
        atomic(S2InheritedValleyAxis.compile(sink,BUDGET,null),Status.REJECTED);
        atomic(S2InheritedValleyAxis.compile(sink,S2InheritedValleyAxis.MAX_WORK+1,()->false),Status.WORK_BUDGET);
        reject(new Network(sink.sourceIdentity(),sink.terminal(),null,sink.terminalKind(),Collections.nCopies(262_145,sink.nodes().getFirst()),List.of(),262_145,sink.fingerprint()));
        reject(new Network(sink.sourceIdentity(),sink.terminal(),null,sink.terminalKind(),sink.nodes(),sink.boundary(),262_145,sink.fingerprint()));
        reject(new Network(sink.sourceIdentity(),sink.terminal(),null,sink.terminalKind(),sink.nodes(),sink.boundary(),sink.nodes().size()-1,sink.fingerprint()));
        reject(new Network(sink.sourceIdentity(),sink.terminal(),null,sink.terminalKind(),sink.nodes(),Collections.nCopies(sink.nodes().size()*8+1,sink.boundary().getFirst()),99,sink.fingerprint()));
        Result result = complete(sink);
        check(result.axes().size() == 4, "lost branches");
        check(result.axes().getFirst().id().equals("root:0,0"), "root ID does not use global terminal coordinates");
        check(result.axes().stream().anyMatch(a -> a.id().equals("branch:0,-8->0,-4")), "branch ID does not use global head/junction coordinates");
        coverage(sink, result);
        Result portResult = complete(port); coverage(port, portResult);
        check(portResult.axes().get(0).headToTerminal().getLast().equals(new Point3(0, 0, 0)), "port gained unsampled downstream");
        check(result.terminalKind() == Terminal.CLOSED_TOPOGRAPHIC_SINK && result.downstream() == null, "sink metadata");
        check(portResult.downstream().equals(port.downstream()), "port metadata");
        check(result.equals(complete(sink)), "nondeterministic result");
        check(!result.fingerprint().equals(portResult.fingerprint()), "terminal metadata omitted from fingerprint");
        immutable(() -> result.axes().clear()); immutable(() -> result.axes().get(0).headToTerminal().clear());
        reject(new Network("", sink.terminal(), null, sink.terminalKind(), sink.nodes(), sink.boundary(), 99, sink.fingerprint()));
        for (String identity : List.of(S2RunoffHistory.VERSION+"/seed=73", "synthetic", S2InheritedRelief.VERSION+"/seed=73/trailing", S2InheritedRelief.VERSION+"/seed=9223372036854775808", S2InheritedRelief.VERSION+"/seed=", S2InheritedRelief.VERSION+"/seed=+73", S2InheritedRelief.VERSION+"/seed=073", S2InheritedRelief.VERSION+"/seed=-0")) {
            Network wrong = new Network(identity,sink.terminal(),null,sink.terminalKind(),sink.nodes(),sink.boundary(),99,"pending");
            reject(resign(wrong,wrong.nodes(),wrong.boundary()));
        }
        for (int[] offset : new int[][] {{7_500_010,0},{-7_500_010,0},{0,7_500_010},{0,-7_500_010}}) reject(shift(sink,offset[0],offset[1]));
        // Member at the limit is valid numerically, but its required external boundary is not.
        Point edgePoint = new Point(7_500_000,0);
        List<Node> edgeNodes = List.of(new Node(edgePoint,0,null,List.of(),16,1,null));
        List<Boundary> edgeBoundary = new ArrayList<>();
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) if(dx!=0||dz!=0) edgeBoundary.add(new Boundary(edgePoint,new Point(edgePoint.gridX()+dx,dz),false));
        Network edgeNetwork = new Network(sink.sourceIdentity(),edgePoint,null,Terminal.CLOSED_TOPOGRAPHIC_SINK,edgeNodes,edgeBoundary,9,"pending");
        reject(resign(edgeNetwork,edgeNodes,edgeBoundary));
        reject(new Network(sink.sourceIdentity(), sink.terminal(), null, sink.terminalKind(), sink.nodes(), sink.boundary(), 99, "forged-receipt"));
        reject(change(sink, new Point(0,-1), n -> new Node(n.point(), n.surfaceY(), n.receiver(), List.of(), n.contributingAreaSquareMetres(), n.strahlerOrder(), n.mainDonor())));
        reject(change(sink, new Point(0,-1), n -> new Node(n.point(), n.surfaceY(), new Point(99,99), n.donors(), n.contributingAreaSquareMetres(), n.strahlerOrder(), n.mainDonor())));
        reject(change(sink, sink.terminal(), n -> new Node(n.point(), n.surfaceY(), n.receiver(), n.donors(), n.contributingAreaSquareMetres(), n.strahlerOrder(), new Point(-1,-1))));
        reject(change(sink, new Point(0,-1), n -> new Node(n.point(), -1, n.receiver(), n.donors(), n.contributingAreaSquareMetres(), n.strahlerOrder(), n.mainDonor())));
        reject(change(sink, new Point(0,-1), n -> new Node(n.point(), Double.NaN, n.receiver(), n.donors(), n.contributingAreaSquareMetres(), n.strahlerOrder(), n.mainDonor())));
        reject(change(sink, new Point(0,-1), n -> new Node(n.point(), n.surfaceY(), n.receiver(), n.donors(), 123, n.strahlerOrder(), n.mainDonor())));
        reject(change(sink, new Point(0,-1), n -> new Node(n.point(), n.surfaceY(), n.receiver(), n.donors(), n.contributingAreaSquareMetres(), 8, n.mainDonor())));
        List<Node> duplicates = new ArrayList<>(sink.nodes()); duplicates.add(sink.nodes().getFirst()); reject(resign(sink, duplicates, sink.boundary()));
        List<Boundary> missing = new ArrayList<>(sink.boundary()); missing.removeFirst(); reject(resign(sink, sink.nodes(), missing));
        List<Boundary> duplicate = new ArrayList<>(sink.boundary()); duplicate.add(duplicate.getFirst()); reject(resign(sink, sink.nodes(), duplicate));
        List<Boundary> falseOutlet = new ArrayList<>(sink.boundary()); Boundary b = falseOutlet.getFirst(); falseOutlet.set(0, new Boundary(b.inside(), b.outside(), true)); reject(resign(sink, sink.nodes(), falseOutlet));
        List<Boundary> distant = new ArrayList<>(sink.boundary()); distant.set(0,new Boundary(b.inside(),new Point(999,999),false)); reject(resign(sink,sink.nodes(),distant));
        reject(new Network(sink.sourceIdentity(),new Point(99,99),null,sink.terminalKind(),sink.nodes(),sink.boundary(),99,sink.fingerprint()));
        reject(new Network(port.sourceIdentity(),port.terminal(),port.downstream(),Terminal.CLOSED_TOPOGRAPHIC_SINK,port.nodes(),port.boundary(),99,port.fingerprint()));
        reject(change(sink,new Point(0,-1), n -> new Node(n.point(),n.surfaceY(),null,n.donors(),n.contributingAreaSquareMetres(),n.strahlerOrder(),n.mainDonor())));
        reject(change(sink,new Point(0,-1), n -> new Node(n.point(),n.surfaceY(),n.point(),n.donors(),n.contributingAreaSquareMetres(),n.strahlerOrder(),n.mainDonor())));
        List<Node> reversed = new ArrayList<>(sink.nodes()); Collections.reverse(reversed);
        reject(new Network(sink.sourceIdentity(), sink.terminal(), null, sink.terminalKind(), reversed, sink.boundary(), 99, sink.fingerprint()));
        Result reordered = complete(resign(sink, reversed, sink.boundary()));
        check(reordered.axes().equals(result.axes()), "node storage order changed axes");
        check(!reordered.fingerprint().equals(result.fingerprint()), "receipt ordering lost from lineage");
        Network changedSurface = change(sink, new Point(0,-2), n -> new Node(n.point(), n.surfaceY()+.25, n.receiver(), n.donors(), n.contributingAreaSquareMetres(), n.strahlerOrder(), n.mainDonor()));
        check(!complete(changedSurface).fingerprint().equals(result.fingerprint()), "geometry not fingerprinted");
        // Coherently re-signed, still-descending heights are accepted: this is not source authentication.
        for (long budget : new long[] {-1,0,1,20,100}) atomic(S2InheritedValleyAxis.compile(sink, budget, () -> false), Status.WORK_BUDGET);
        atomic(S2InheritedValleyAxis.compile(sink, BUDGET, () -> true), Status.CANCELLED);
        int[] calls = {0}; atomic(S2InheritedValleyAxis.compile(sink, BUDGET, () -> ++calls[0] == 200), Status.CANCELLED);
        int[] total = {0}; S2InheritedValleyAxis.compile(sink,BUDGET,()->{total[0]++;return false;});
        int[] late = {0}; atomic(S2InheritedValleyAxis.compile(sink,BUDGET,()->++late[0]==total[0]-1),Status.CANCELLED);
        Thread.currentThread().interrupt();
        try {
            atomic(S2InheritedValleyAxis.compile(sink,BUDGET,()->false),Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(),"interrupt flag was cleared");
        } finally { Thread.interrupted(); }
        check(complete(sink).equals(result), "failed work contaminated next compile");
        deepChain();
        System.out.println("S2InheritedValleyAxisTest checks=" + checks + ", nodes=" + sink.nodes().size() + ", axes=" + result.axes().size());
    }
    private static Point shiftPoint(Point p,int dx,int dz) { return p==null?null:new Point(p.gridX()+dx,p.gridZ()+dz); }
    private static Network shift(Network n,int dx,int dz) throws Exception {
        List<Node> nodes = new ArrayList<>(); List<Boundary> boundaries = new ArrayList<>();
        for(Node v:n.nodes()) nodes.add(new Node(shiftPoint(v.point(),dx,dz),v.surfaceY(),shiftPoint(v.receiver(),dx,dz),v.donors().stream().map(p->shiftPoint(p,dx,dz)).toList(),v.contributingAreaSquareMetres(),v.strahlerOrder(),shiftPoint(v.mainDonor(),dx,dz)));
        for(Boundary b:n.boundary()) boundaries.add(new Boundary(shiftPoint(b.inside(),dx,dz),shiftPoint(b.outside(),dx,dz),b.outlet()));
        Network shifted = new Network(n.sourceIdentity(),shiftPoint(n.terminal(),dx,dz),shiftPoint(n.downstream(),dx,dz),n.terminalKind(),nodes,boundaries,n.sampledPoints(),"pending");
        return resign(shifted,nodes,boundaries);
    }
    private static void deepChain() throws Exception {
        int size=12_000; List<Node> nodes=new ArrayList<>(); List<Boundary> boundary=new ArrayList<>();
        for(int i=0;i<size;i++) {
            Point p=new Point(-17,i-6000); Point receiver=i==0?null:new Point(-17,i-6001), donor=i==size-1?null:new Point(-17,i-5999);
            nodes.add(new Node(p,i,receiver,donor==null?List.of():List.of(donor),(size-i)*16L,1,donor));
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                if(dx==0&&dz==0)continue;
                if(dx!=0||i+dz<0||i+dz>=size)boundary.add(new Boundary(p,new Point(-17+dx,i-6000+dz),false));
            }
        }
        Network n=new Network(S2InheritedRelief.VERSION+"/seed=-9223372036854775808",nodes.getFirst().point(),null,Terminal.CLOSED_TOPOGRAPHIC_SINK,nodes,boundary,100_000,"pending");
        n=resign(n,nodes,boundary); Result r=S2InheritedValleyAxis.compile(n,2_000_000,()->false);
        check(r.status()==Status.COMPLETE&&r.axes().size()==1&&r.axes().getFirst().headToTerminal().size()==size,"deep iterative chain failed");
    }
    private static void coverage(Network net, Result result) {
        Map<String,Integer> edges = new HashMap<>(); Map<String,Axis> axes = new HashMap<>();
        for (Axis a : result.axes()) { check(axes.put(a.id(),a)==null,"duplicate ID"); }
        for (Axis a : result.axes()) {
            List<Point3> points = a.headToTerminal();
            if (a.parentAxisId() == null) check(a.junctionPoint() == null,"root junction");
            else {
                check(a.junctionPoint() == points.getLast(), "child junction not reused");
                check(axes.get(a.parentAxisId()).headToTerminal().stream().anyMatch(p -> p == a.junctionPoint()), "parent junction object not reused");
            }
            for (Point3 p : points) {
                Node n = net.nodes().stream().filter(v -> v.point().gridX()*4.0 == p.x() && v.point().gridZ()*4.0 == p.z()).findFirst().orElseThrow();
                check(n.surfaceY() == p.y(), "surface altered");
            }
            for (int i=1;i<points.size();i++) edges.merge(edge(points.get(i-1),points.get(i)),1,Integer::sum);
        }
        for (Node n : net.nodes()) if (!n.point().equals(net.terminal())) {
            Node to = net.nodes().stream().filter(v -> v.point().equals(n.receiver())).findFirst().orElseThrow();
            check(Objects.equals(edges.remove(edge(point(n),point(to))),1), "internal D8 edge missing or repeated");
        }
        check(edges.isEmpty(), "invented edges");
    }
    private static Point3 point(Node n) { return new Point3(n.point().gridX()*4.0,n.surfaceY(),n.point().gridZ()*4.0); }
    private static String edge(Point3 a,Point3 b) { return a+" -> "+b; }
    private static Network fixture(boolean port) throws Exception {
        Point t = new Point(0,0), a = new Point(0,-1), b = new Point(-1,-1), c = new Point(1,-1), d = new Point(0,-2), e = new Point(-1,-2), f = new Point(-2,-2), g = new Point(2,-2);
        Point outside = port ? new Point(0,1) : null;
        List<Node> nodes = List.of(new Node(t,0,outside,List.of(b,a,c),128,2,a),new Node(a,10,t,List.of(e,d),48,2,e),new Node(b,11,t,List.of(f),32,1,f),new Node(c,12,t,List.of(g),32,1,g),new Node(d,21,a,List.of(),16,1,null),new Node(e,22,a,List.of(),16,1,null),new Node(f,23,b,List.of(),16,1,null),new Node(g,24,c,List.of(),16,1,null));
        Set<Point> members = new HashSet<>(); for(Node n:nodes) members.add(n.point());
        List<Boundary> boundary = new ArrayList<>();
        for(Node n:nodes) for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            if(dx==0&&dz==0)continue; Point q=new Point(n.point().gridX()+dx,n.point().gridZ()+dz);
            if(!members.contains(q)) boundary.add(new Boundary(n.point(),q,n.point().equals(t)&&q.equals(outside)));
        }
        return resign(new Network(S2InheritedRelief.VERSION+"/seed=73",t,outside,port?Terminal.DOWNHILL_OBSERVATION_PORT:Terminal.CLOSED_TOPOGRAPHIC_SINK,nodes,boundary,99,"pending"),nodes,boundary);
    }
    private static Network change(Network n, Point p, UnaryOperator<Node> mutation) throws Exception { List<Node> list=new ArrayList<>(); for(Node node:n.nodes()) list.add(node.point().equals(p)?mutation.apply(node):node); return resign(n,list,n.boundary()); }
    private static Network resign(Network n,List<Node> nodes,List<Boundary> boundaries) throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        for(String s:List.of(S2DrainageSurvey.VERSION,n.sourceIdentity(),n.terminal().toString(),n.terminalKind().toString(),"nodes="+nodes.size())) add(hash,s);
        for(Node node:nodes)add(hash,node.toString()); add(hash,"boundary="+boundaries.size()); for(Boundary b:boundaries)add(hash,b.toString());
        return new Network(n.sourceIdentity(),n.terminal(),n.downstream(),n.terminalKind(),nodes,boundaries,n.sampledPoints(),HexFormat.of().formatHex(hash.digest()));
    }
    private static void add(MessageDigest d,String s) { byte[] bytes=s.getBytes(StandardCharsets.UTF_8); d.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); d.update(bytes); }
    private static Result complete(Network n) { Result r=S2InheritedValleyAxis.compile(n,BUDGET,()->false); check(r.status()==Status.COMPLETE,"expected complete: "+r.status()); return r; }
    private static void reject(Network n) { atomic(S2InheritedValleyAxis.compile(n,BUDGET,()->false),Status.REJECTED); }
    private static void atomic(Result r, Status status) { check(r.status()==status,"wrong status: "+r.status()+", expected "+status); check(r.axes().isEmpty()&&r.fingerprint()==null&&r.sourceIdentity()==null&&r.networkFingerprint()==null&&r.terminal()==null&&r.downstream()==null&&r.terminalKind()==null,"partial result escaped"); }
    private static void immutable(Runnable r) { try { r.run(); throw new AssertionError("mutable"); } catch(UnsupportedOperationException expected) { checks++; } }
    private static void check(boolean value,String message) { checks++; if(!value)throw new AssertionError(message); }
}
