package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import java.math.BigInteger;
import java.util.*;
import java.util.function.LongConsumer;

/** Shared exact mapping from solver-reached original edges to UNSOLVED squares. */
final class JointHydraulicSupportExpansion {
    private JointHydraulicSupportExpansion() { }
    static final class Refusal extends RuntimeException {
        final String reason;
        Refusal(String reason){super(reason);this.reason=reason;}
    }
    private record Square(long x,long z) implements Comparable<Square> {
        public int compareTo(Square s){int c=Long.compare(z,s.z);return c==0?Long.compare(x,s.x):c;}
    }
    static List<NaturalJointGeologicalSupport.Tile> expand(List<NaturalJointGeologicalSupport.Tile> support,
            SparseBasinBoundaryFeedback.Feedback feedback,int spacing,NaturalJointGeologicalSupport.Limits limits,LongConsumer work) {
        work.accept(1);long count=0;var names=new HashSet<String>();
        if(support.isEmpty()||support.size()>limits.maximumTiles())throw new Refusal("TILE_LIMIT");
        for(var tile:support) {
            work.accept(1);count=Math.addExact(count,Math.multiplyExact((long)tile.width(),tile.depth()));
            if(count>limits.maximumSquares())throw new Refusal("SQUARE_LIMIT");
            if(!names.add(tile.id()))throw new Refusal("DUPLICATE_TILE");
        }
        var squares=new TreeSet<Square>();
        for(var tile:support)for(long z=tile.minZ();z<tile.minZ()+tile.depth();z++)for(long x=tile.minX();x<tile.minX()+tile.width();x++) {
            work.accept(1);if(!squares.add(new Square(x,z)))throw new Refusal("OVERLAPPING_SQUARES");
        }
        var requests=new TreeSet<Square>();
        for(var edge:feedback.edges()) {
            work.accept(1);var a=corner(edge.a(),spacing,work);var b=corner(edge.b(),spacing,work);
            long dx=Math.subtractExact(a.x(),b.x()),dz=Math.subtractExact(a.z(),b.z());Square left,right;
            if(dz==0&&(dx==1||dx==-1)) {
                long x=Math.min(a.x(),b.x());left=new Square(x,a.z());right=new Square(x,Math.subtractExact(a.z(),1));
            }else if(dx==0&&(dz==1||dz==-1)) {
                long z=Math.min(a.z(),b.z());left=new Square(a.x(),z);right=new Square(Math.subtractExact(a.x(),1),z);
            }else throw new Refusal("NON_PRIMAL_BOUNDARY_EDGE");
            boolean inLeft=squares.contains(left),inRight=squares.contains(right);
            if(inLeft==inRight)throw new Refusal("BOUNDARY_SUPPORT_MISMATCH");
            requests.add(inLeft?right:left);
        }
        if(requests.isEmpty())throw new Refusal("EXPANSION_WITHOUT_PROGRESS");
        if((long)support.size()+requests.size()>limits.maximumTiles())throw new Refusal("TILE_LIMIT");
        if(count+requests.size()>limits.maximumSquares())throw new Refusal("SQUARE_LIMIT");
        work.accept(support.size());var expanded=new ArrayList<>(support);
        for(var square:requests) {
            work.accept(1);String id="hydraulic-square/"+square.x()+"/"+square.z();
            while(!names.add(id)){work.accept(1);id="_"+id;}
            expanded.add(new NaturalJointGeologicalSupport.Tile(id,square.x(),square.z(),1,1));
        }
        work.accept(expanded.size());return List.copyOf(expanded);
    }
    private static NaturalSparseParentPlan.NodeKey corner(SparseConservativeHydraulicDomain.Node node,int spacing,LongConsumer work) {
        long x=lattice(node.x(),spacing,work),z=lattice(node.z(),spacing,work);
        var key=new NaturalSparseParentPlan.NodeKey(x,z,NaturalSparseParentPlan.NodeKind.CORNER);
        if(!key.id().equals(node.id()))throw new Refusal("NON_ORIGINAL_BOUNDARY_NODE");return key;
    }
    private static long lattice(ExactRational value,int spacing,LongConsumer work) {
        work.accept(1L+(value.numerator().bitLength()+(long)value.denominator().bitLength())/64);
        if(!value.denominator().equals(BigInteger.ONE))throw new Refusal("NON_INTEGRAL_BOUNDARY_COORDINATE");
        var division=value.numerator().divideAndRemainder(BigInteger.valueOf(spacing));
        if(division[1].signum()!=0)throw new Refusal("NON_LATTICE_BOUNDARY_COORDINATE");
        return division[0].longValueExact();
    }
}
