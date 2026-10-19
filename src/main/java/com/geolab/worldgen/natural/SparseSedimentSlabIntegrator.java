package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;

/** Certified integration of S/H times a clipped PL layer. Exact rational
 * clipping and Bernstein moments enclose the finite geometric-series tail.
 * This is a bounded numerical observer, not a new depositional law. */
final class SparseSedimentSlabIntegrator {
    private SparseSedimentSlabIntegrator() { }
    record Q(BigInteger n, BigInteger d) implements Comparable<Q> {
        @Override public int compareTo(Q other) {
            if(d.signum()>0&&other.d.signum()>0) {
                if(d.equals(other.d))return n.compareTo(other.n);
                int sign=n.signum(),otherSign=other.n.signum();
                if(sign!=otherSign)return Integer.compare(sign,otherSign);
                if(sign==0)return 0;
                if(n.bitLength()<=63&&other.n.bitLength()<=63&&d.bitLength()<=63&&other.d.bitLength()<=63) {
                    long left=n.longValue(),right=other.n.longValue(),denominator=d.longValue(),otherDenominator=other.d.longValue();
                    // Compare the complete signed 128-bit products, never rounded doubles.
                    int high=Long.compare(Math.multiplyHigh(left,otherDenominator),Math.multiplyHigh(right,denominator));
                    return high!=0?high:Long.compareUnsigned(left*otherDenominator,right*denominator);
                }
            }
            return n.multiply(other.d).compareTo(other.n.multiply(d));
        }
        int signum() { return n.signum(); }
    }
    static final Q ZERO = new Q(BigInteger.ZERO, BigInteger.ONE);
    static final Q ONE = new Q(BigInteger.ONE, BigInteger.ONE);
    static final class Refusal extends RuntimeException {
        final String reason;
        Refusal(String reason) { super(reason); this.reason = reason; }
    }
    static final class Arithmetic {
        private final int maximumBits;
        private final LongConsumer work;
        private final boolean compactProducts;
        private final boolean reusedSeries;
        private final boolean directReduction;
        private final boolean scaledSeries;
        private final boolean reusedIntegrals;
        Arithmetic(int maximumBits, LongConsumer work) { this(maximumBits,work,true); }
        Arithmetic(int maximumBits, LongConsumer work,boolean compactProducts) {
            this(maximumBits,work,compactProducts,false);
        }
        Arithmetic(int maximumBits, LongConsumer work,boolean compactProducts,boolean reusedSeries) {
            this(maximumBits,work,compactProducts,reusedSeries,false);
        }
        Arithmetic(int maximumBits, LongConsumer work,boolean compactProducts,boolean reusedSeries,boolean directReduction) {
            this(maximumBits,work,compactProducts,reusedSeries,directReduction,false);
        }
        Arithmetic(int maximumBits, LongConsumer work,boolean compactProducts,boolean reusedSeries,boolean directReduction,boolean scaledSeries) {
            this(maximumBits,work,compactProducts,reusedSeries,directReduction,scaledSeries,false);
        }
        Arithmetic(int maximumBits, LongConsumer work,boolean compactProducts,boolean reusedSeries,boolean directReduction,boolean scaledSeries,boolean reusedIntegrals) {
            this.maximumBits = maximumBits; this.work = work;this.compactProducts=compactProducts;this.reusedSeries=reusedSeries;this.directReduction=directReduction;this.scaledSeries=scaledSeries;this.reusedIntegrals=reusedIntegrals;
        }
        void charge(long count) { PlanningCancellation.checkpoint(); work.accept(count); }
        Q of(long n) { charge(1); return reduced(BigInteger.valueOf(n), BigInteger.ONE); }
        Q of(double value) {
            charge(1);
            if (!Double.isFinite(value)) throw new Refusal("NUMERICAL_UNRESOLVED");
            long bits = Double.doubleToRawLongBits(value);
            int exponent = (int) ((bits >>> 52) & 2047);
            long significand = bits & 0x000fffffffffffffL;
            if (exponent == 0) exponent = -1074;
            else { significand |= 1L << 52; exponent -= 1075; }
            BigInteger numerator = BigInteger.valueOf(significand);
            if(significand==0)return ZERO;
            if (bits < 0) numerator = numerator.negate();
            return exponent >= 0 ? reduced(numerator.shiftLeft(exponent), BigInteger.ONE)
                    : reduced(numerator, BigInteger.ONE.shiftLeft(-exponent));
        }
        private Q reduced(BigInteger n, BigInteger d) {
            if (d.signum() == 0) throw new Refusal("NUMERICAL_UNRESOLVED");
            if (d.signum() < 0) { n = n.negate(); d = d.negate(); }
            if(directReduction) {
                if(n.signum()==0)return checked(BigInteger.ZERO,BigInteger.ONE);
                if(d.equals(BigInteger.ONE))return checked(n,d);
                int twos=d.getLowestSetBit();
                if(d.bitLength()==twos+1) {
                    int common=Math.min(n.getLowestSetBit(),twos);
                    return checked(n.shiftRight(common),d.shiftRight(common));
                }
                BigInteger gcd=n.gcd(d);
                return gcd.equals(BigInteger.ONE)?checked(n,d):checked(n.divide(gcd),d.divide(gcd));
            }
            BigInteger gcd = n.gcd(d); n = n.divide(gcd); d = d.divide(gcd);
            return checked(n,d);
        }
        private Q checked(BigInteger n,BigInteger d) {
            charge(1L + (n.bitLength() + (long) d.bitLength()) / 64);
            if (n.bitLength() > maximumBits || d.bitLength() > maximumBits) throw new Refusal("RATIONAL_BITS_EXHAUSTED");
            return n.signum() == 0 ? ZERO : new Q(n, d);
        }
        Q add(Q a, Q b) {
            charge(1);if(a.signum()==0)return b;if(b.signum()==0)return a;
            if(!compactProducts)return reduced(a.n.multiply(b.d).add(b.n.multiply(a.d)),a.d.multiply(b.d));
            if(a.d.equals(b.d))return reduced(a.n.add(b.n),a.d);
            if(a.d.bitLength()+b.d.bitLength()<=256)return reduced(a.n.multiply(b.d).add(b.n.multiply(a.d)),a.d.multiply(b.d));
            BigInteger g=a.d.gcd(b.d),ad=a.d.divide(g),bd=b.d.divide(g);
            return reduced(a.n.multiply(bd).add(b.n.multiply(ad)),ad.multiply(b.d));
        }
        Q sub(Q a, Q b) {
            charge(1);if(b.signum()==0)return a;if(a.equals(b))return ZERO;
            if(!compactProducts)return reduced(a.n.multiply(b.d).subtract(b.n.multiply(a.d)),a.d.multiply(b.d));
            if(a.d.equals(b.d))return reduced(a.n.subtract(b.n),a.d);
            if(a.d.bitLength()+b.d.bitLength()<=256)return reduced(a.n.multiply(b.d).subtract(b.n.multiply(a.d)),a.d.multiply(b.d));
            BigInteger g=a.d.gcd(b.d),ad=a.d.divide(g),bd=b.d.divide(g);
            return reduced(a.n.multiply(bd).subtract(b.n.multiply(ad)),ad.multiply(b.d));
        }
        Q mul(Q a, Q b) {
            charge(1);if(a.signum()==0||b.signum()==0)return ZERO;if(a.equals(ONE))return b;if(b.equals(ONE))return a;
            if(!compactProducts||Math.max(a.n.bitLength()+b.n.bitLength(),a.d.bitLength()+b.d.bitLength())<=256)
                return reduced(a.n.multiply(b.n),a.d.multiply(b.d));
            BigInteger g=a.n.abs().gcd(b.d),h=b.n.abs().gcd(a.d);
            return checked(a.n.divide(g).multiply(b.n.divide(h)),a.d.divide(h).multiply(b.d.divide(g)));
        }
        Q div(Q a, Q b) {
            charge(1);if(b.signum()==0)throw new Refusal("NUMERICAL_UNRESOLVED");if(a.signum()==0)return ZERO;if(b.equals(ONE))return a;if(a.equals(b))return ONE;
            if(!compactProducts||Math.max(a.n.bitLength()+b.d.bitLength(),a.d.bitLength()+b.n.bitLength())<=256)
                return reduced(a.n.multiply(b.d),a.d.multiply(b.n));
            BigInteger g=a.n.abs().gcd(b.n.abs()),h=a.d.gcd(b.d);
            BigInteger n=a.n.divide(g).multiply(b.d.divide(h)),d=a.d.divide(h).multiply(b.n.divide(g));
            return d.signum()<0?checked(n.negate(),d.negate()):checked(n,d);
        }
        Q min(Q a, Q b) { charge(1); return a.compareTo(b) <= 0 ? a : b; }
        Q max(Q a, Q b) { charge(1); return a.compareTo(b) >= 0 ? a : b; }
        Q lerp(Q a, Q b, Q t) { return add(a, mul(sub(b, a), t)); }
        Bound dyadicEnclosure(Bound value,Q widening) {
            if(widening.signum()<=0)throw new Refusal("OUTPUT_PRECISION_UNRESOLVED");
            charge(1L+(widening.n.bitLength()+(long)widening.d.bitLength())/64);
            int exponent=widening.n.bitLength()-widening.d.bitLength();
            int comparison=exponent>=0?widening.n.compareTo(widening.d.shiftLeft(exponent))
                    :widening.n.shiftLeft(-exponent).compareTo(widening.d);
            if(comparison<0)exponent--;
            // Two directed endpoints add strictly less than two grid steps.
            int scale=exponent-1;
            return new Bound(dyadicEndpoint(value.lower,scale,false),dyadicEndpoint(value.upper,scale,true));
        }
        private Q dyadicEndpoint(Q value,int scale,boolean upper) {
            if(value.signum()==0)return ZERO;
            if(Math.abs((long)scale)>=maximumBits)throw new Refusal("RATIONAL_BITS_EXHAUSTED");
            charge(1L+(value.n.bitLength()+(long)value.d.bitLength()+Math.abs((long)scale))/64);
            BigInteger[] qr=scale>=0?value.n.divideAndRemainder(value.d.shiftLeft(scale))
                    :value.n.shiftLeft(-scale).divideAndRemainder(value.d);
            BigInteger integer=qr[0];
            if(qr[1].signum()!=0&&(upper?value.signum()>0:value.signum()<0))
                integer=integer.add(upper?BigInteger.ONE:BigInteger.ONE.negate());
            return scale>=0?reduced(integer.shiftLeft(scale),BigInteger.ONE)
                    :reduced(integer,BigInteger.ONE.shiftLeft(-scale));
        }
        double rounded(Q value, boolean upper) {
            if(value.signum()==0)return 0;
            if(value.d.bitCount()==1&&value.d.bitLength()<=1075&&value.n.abs().bitLength()<=53)
                return Math.scalb(value.n.doubleValue(),1-value.d.bitLength());
            if(compactProducts)return roundedBinary(value,upper);
            double result = new BigDecimal(value.n).divide(new BigDecimal(value.d), MathContext.DECIMAL128).doubleValue();
            if (!Double.isFinite(result)) throw new Refusal("NUMERICAL_UNRESOLVED");
            if (upper ? of(result).compareTo(value) < 0 : of(result).compareTo(value) > 0)
                result = upper ? Math.nextUp(result) : Math.nextDown(result);
            if (!Double.isFinite(result) || (upper ? of(result).compareTo(value) < 0 : of(result).compareTo(value) > 0))
                throw new Refusal("NUMERICAL_UNRESOLVED");
            return result;
        }
        private double roundedBinary(Q value,boolean upper) {
            BigInteger magnitude=value.n.abs(),denominator=value.d;
            charge(1L+(magnitude.bitLength()+(long)denominator.bitLength())/64);
            int exponent=magnitude.bitLength()-denominator.bitLength();
            int comparison=exponent>=0?magnitude.compareTo(denominator.shiftLeft(exponent))
                    :magnitude.shiftLeft(-exponent).compareTo(denominator);
            if(comparison<0)exponent--;
            // Divide by the exact binary ULP, clamped to the subnormal lattice.
            int scale=Math.max(-1074,exponent-52);
            BigInteger[] qr=scale>=0?magnitude.divideAndRemainder(denominator.shiftLeft(scale))
                    :magnitude.shiftLeft(-scale).divideAndRemainder(denominator);
            boolean awayFromZero=value.signum()>0?upper:!upper;
            BigInteger significand=awayFromZero&&qr[1].signum()!=0?qr[0].add(BigInteger.ONE):qr[0];
            double result=Math.scalb(significand.doubleValue(),scale);
            if(!Double.isFinite(result))throw new Refusal("NUMERICAL_UNRESOLVED");
            return value.signum()<0?-result:result;
        }
    }
    record Bound(Q lower, Q upper) {
        static Bound zero() { return new Bound(ZERO, ZERO); }
        Bound plus(Bound other, Arithmetic a) { return new Bound(a.add(lower, other.lower), a.add(upper, other.upper)); }
        Bound times(Q factor, Arithmetic a) { return new Bound(a.mul(lower, factor), a.mul(upper, factor)); }
    }
    record Vertex(Q x, Q z, Q low, Q height, Q solid, Q mass) {
        Q high(Arithmetic a) { return a.add(low, height); }
        Vertex between(Vertex v, Q t, Arithmetic a) {
            return new Vertex(a.lerp(x,v.x,t), a.lerp(z,v.z,t), a.lerp(low,v.low,t),
                    a.lerp(height,v.height,t), a.lerp(solid,v.solid,t), a.lerp(mass,v.mass,t));
        }
    }
    record Result(Q bulk, Bound solid, Bound mass) {
        static Result zero() { return new Result(ZERO, Bound.zero(), Bound.zero()); }
        Result plus(Result b, Arithmetic a) { return new Result(a.add(bulk,b.bulk), solid.plus(b.solid,a), mass.plus(b.mass,a)); }
    }
    record Window(Q minX, Q minZ, Q maxX, Q maxZ, Q minY, Q maxY) { }
    @FunctionalInterface private interface Plane { Q value(Vertex vertex); }
    private static List<Vertex> clip(List<Vertex> input, Plane plane, Arithmetic a) {
        var out = new ArrayList<Vertex>();
        if (input.isEmpty()) return out;
        Vertex previous = input.getLast(); Q p = plane.value(previous);
        for (var current : input) {
            a.charge(1); Q q = plane.value(current);
            if ((p.signum() < 0) != (q.signum() < 0)) {
                Q t = a.div(p, a.sub(p,q));
                if (t.signum() < 0 || t.compareTo(ONE) > 0) throw new Refusal("NUMERICAL_UNRESOLVED");
                append(out,t.signum()==0?previous:t.equals(ONE)?current:previous.between(current,t,a));
            }
            if (q.signum() >= 0) append(out,current);
            previous = current; p = q;
        }
        if(out.size()>1&&out.getFirst().equals(out.getLast()))out.removeLast();
        return out;
    }
    private static void append(List<Vertex> out,Vertex v) {
        if(out.isEmpty()||!out.getLast().equals(v))out.add(v);
    }
    private static List<List<Vertex>> split(List<Vertex> input, Plane plane, Arithmetic a) {
        boolean negative = false, positive = false;
        for (var v : input) { a.charge(1); int s = plane.value(v).signum(); negative |= s < 0; positive |= s > 0; }
        if (!negative || !positive) return List.of(input); // Coincident planes must not duplicate a whole polygon.
        return List.of(clip(input,plane,a), clip(input,v -> a.sub(ZERO,plane.value(v)),a));
    }
    static Q footprintArea(List<Vertex> triangle,Window w,Arithmetic a) {
        List<Vertex> polygon=clip(triangle,v -> a.sub(v.x,w.minX),a);
        polygon=clip(polygon,v -> a.sub(w.maxX,v.x),a);
        polygon=clip(polygon,v -> a.sub(v.z,w.minZ),a);
        polygon=clip(polygon,v -> a.sub(w.maxZ,v.z),a);
        Q result=ZERO;
        for(int i=1;i+1<polygon.size();i++)result=a.add(result,area(List.of(polygon.getFirst(),polygon.get(i),polygon.get(i+1)),a));
        return result;
    }
    static Result integrate(List<Vertex> triangle, Window w, Q solidError, Q massError,
                            int maximumDepth, int maximumTerms, Arithmetic a) {
        if (triangle.size() != 3) throw new IllegalArgumentException("Original triangle required");
        for (var v : triangle) {
            a.charge(1);
            if (v.height.signum() < 0 || v.solid.signum() < 0 || v.mass.signum() < 0
                    || (v.height.signum() == 0 && (v.solid.signum() != 0 || v.mass.signum() != 0)))
                throw new Refusal("SOURCE_MISMATCH");
        }
        List<Vertex> polygon = clip(triangle,v -> a.sub(v.x,w.minX),a);
        polygon = clip(polygon,v -> a.sub(w.maxX,v.x),a);
        polygon = clip(polygon,v -> a.sub(v.z,w.minZ),a);
        polygon = clip(polygon,v -> a.sub(w.maxZ,v.z),a);
        polygon = clip(polygon,v -> a.sub(v.high(a),w.minY),a);
        polygon = clip(polygon,v -> a.sub(w.maxY,v.low),a);
        if (polygon.size() < 3) return Result.zero();
        var parts = new ArrayList<List<Vertex>>();
        for (var lowerPart : split(polygon,v -> a.sub(v.low,w.minY),a))
            parts.addAll(split(lowerPart,v -> a.sub(v.high(a),w.maxY),a));
        int fanCount = 0;
        for (var part : parts)for(int i=1;i+1<part.size();i++)
            if(area(List.of(part.getFirst(),part.get(i),part.get(i+1)),a).signum()>0)fanCount++;
        if (fanCount == 0) return Result.zero();
        Q se = a.div(solidError,a.of(fanCount)), me = a.div(massError,a.of(fanCount));
        Result result = Result.zero();
        for (var part : parts) for (int i=1;i+1<part.size();i++) {
            var vertices = List.of(part.getFirst(),part.get(i),part.get(i+1));
            Q area = area(vertices,a);
            if (area.signum() == 0) continue;
            Q[] h = new Q[3], s = new Q[3], m = new Q[3], c = new Q[3];
            for (int j=0;j<3;j++) {
                var v = vertices.get(j); h[j]=v.height; s[j]=v.solid; m[j]=v.mass;
                c[j]=a.sub(a.min(w.maxY,v.high(a)),a.max(w.minY,v.low));
                if (c[j].signum() < 0 || c[j].compareTo(h[j]) > 0) throw new Refusal("NUMERICAL_UNRESOLVED");
            }
            Q bulk = linear(c,area,a);
            if (bulk.signum() == 0) continue;
            Q density = proportional(s,m,a);
            Q sharedError = density == null || density.signum() == 0 ? se : a.min(se,a.div(me,density));
            Bound solid = source(h,s,c,area,sharedError,0,maximumDepth,maximumTerms,a);
            Bound mass = density == null ? source(h,m,c,area,me,0,maximumDepth,maximumTerms,a) : solid.times(density,a);
            result = result.plus(new Result(bulk,solid,mass),a);
        }
        return result;
    }
    private record GeometryNode(Q x,Q z,Q low,Q height) { }
    private record Position(Q x,Q z) { }
    private record BasisPoint(Q height,Q clipped,Q a,Q b,Q c) { }
    private record Fan(Q area,Q bulk,List<BasisPoint> points) {
        private Fan {points=List.copyOf(points);}
    }
    static final class Prepared {
        private final List<GeometryNode> nodes;
        private final List<Fan> fans;
        private final Q bulk;
        private Prepared(List<GeometryNode> nodes,List<Fan> fans,Q bulk) {
            this.nodes=List.copyOf(nodes);this.fans=List.copyOf(fans);this.bulk=bulk;
        }
        boolean empty() {return fans.isEmpty();}
        Q bulk() {return bulk;}
    }
    static final class HorizontalFootprint {
        private final List<Position> nodes;
        private final List<Vertex> basis;
        private final Q minX,minZ,maxX,maxZ;
        private HorizontalFootprint(List<Position> nodes,List<Vertex> basis,Window w) {
            this.nodes=List.copyOf(nodes);this.basis=List.copyOf(basis);
            minX=w.minX;minZ=w.minZ;maxX=w.maxX;maxZ=w.maxZ;
        }
    }
    static final class ColumnGeometry {
        private final List<GeometryNode> nodes;
        private final HorizontalFootprint footprint;
        private final Q minimumLow,maximumHigh;
        private ColumnGeometry(List<GeometryNode> nodes,HorizontalFootprint footprint,Q minimumLow,Q maximumHigh) {
            this.nodes=List.copyOf(nodes);this.footprint=footprint;this.minimumLow=minimumLow;this.maximumHigh=maximumHigh;
        }
    }
    static final class ColumnExpansion {
        private final ColumnGeometry column;
        private final List<Vertex> polygon;
        private ColumnExpansion(ColumnGeometry column,List<Vertex> polygon) {this.column=column;this.polygon=List.copyOf(polygon);}
    }
    /** Geometry-only compilation after source-group validation. The original
     * nodes are matched even for groups whose later demands are all empty. */
    static ColumnGeometry compileColumnGeometry(HorizontalFootprint footprint,List<Vertex> original,Arithmetic a) {
        if(original.size()!=3)throw new IllegalArgumentException("Original triangle required");
        var nodes=new ArrayList<GeometryNode>();Q minimumLow=null,maximumHigh=null;
        for(int i=0;i<3;i++) {
            a.charge(2);var v=original.get(i);
            if(!footprint.nodes.get(i).equals(new Position(v.x,v.z)))throw new Refusal("FOREIGN_HORIZONTAL_FOOTPRINT");
            if(v.height.signum()<0)throw new Refusal("SOURCE_MISMATCH");
            nodes.add(new GeometryNode(v.x,v.z,v.low,v.height));
            Q high=a.add(v.low,v.height);minimumLow=minimumLow==null?v.low:a.min(minimumLow,v.low);
            maximumHigh=maximumHigh==null?high:a.max(maximumHigh,high);
        }
        a.charge(nodes.size()+1L);return new ColumnGeometry(nodes,footprint,minimumLow,maximumHigh);
    }
    private static void requireColumnWindow(ColumnGeometry column,Window w,Arithmetic a) {
        a.charge(4);var f=column.footprint;
        if(!f.minX.equals(w.minX)||!f.minZ.equals(w.minZ)||!f.maxX.equals(w.maxX)||!f.maxZ.equals(w.maxZ))
            throw new Refusal("FOREIGN_HORIZONTAL_FOOTPRINT");
    }
    static boolean columnDisjoint(ColumnGeometry column,Window w,Arithmetic a) {
        requireColumnWindow(column,w,a);a.charge(2);
        return w.maxY.compareTo(column.minimumLow)<=0||w.minY.compareTo(column.maximumHigh)>=0;
    }
    /** Exact original-barycentric interpolation, reused only within one batch.
     * Delayed until a vertical demand cannot be proved empty. */
    static ColumnExpansion expandColumn(ColumnGeometry column,Arithmetic a) {
        var nodes=column.nodes;var polygon=new ArrayList<Vertex>();
        for(var p:column.footprint.basis) {
            a.charge(1);Q third=a.sub(a.sub(ONE,p.solid),p.mass);
            Q low=a.add(a.add(a.mul(p.solid,nodes.get(0).low),a.mul(p.mass,nodes.get(1).low)),a.mul(third,nodes.get(2).low));
            Q height=a.add(a.add(a.mul(p.solid,nodes.get(0).height),a.mul(p.mass,nodes.get(1).height)),a.mul(third,nodes.get(2).height));
            polygon.add(new Vertex(p.x,p.z,low,height,p.solid,p.mass));
        }
        a.charge(polygon.size()+1L);return new ColumnExpansion(column,polygon);
    }
    /** Affine extrema over ALL exact clipped-polygon vertices. This tightens
     * an original-triangle envelope without sampling, changing contacts or
     * dropping any source. Empty footprints keep the conservative old bound. */
    static ColumnGeometry tightenClippedColumn(ColumnGeometry column,Arithmetic a) {
        var expanded=expandColumn(column,a);Q minimumLow=null,maximumHigh=null;
        for(var v:expanded.polygon) {
            a.charge(1);Q high=a.add(v.low,v.height);
            minimumLow=minimumLow==null?v.low:a.min(minimumLow,v.low);
            maximumHigh=maximumHigh==null?high:a.max(maximumHigh,high);
        }
        a.charge(1);return minimumLow==null?column:new ColumnGeometry(column.nodes,column.footprint,minimumLow,maximumHigh);
    }
    static Prepared prepareColumnSlab(ColumnExpansion expanded,Window w,Arithmetic a) {
        requireColumnWindow(expanded.column,w,a);
        return prepareVertical(expanded.column.nodes,expanded.polygon,w,a);
    }
    /** XZ clipping carries only original barycentric coordinates. No layer,
     * source, vertical demand or mutable solver is retained in this scratch. */
    static HorizontalFootprint prepareHorizontal(List<Vertex> original,Window w,Arithmetic a) {
        if(original.size()!=3)throw new IllegalArgumentException("Original triangle required");
        var nodes=new ArrayList<Position>();var basis=new ArrayList<Vertex>();
        for(int i=0;i<3;i++) {
            a.charge(1);var v=original.get(i);nodes.add(new Position(v.x,v.z));
            basis.add(new Vertex(v.x,v.z,ZERO,ZERO,i==0?ONE:ZERO,i==1?ONE:ZERO));
        }
        List<Vertex> polygon=clip(basis,v->a.sub(v.x,w.minX),a);
        polygon=clip(polygon,v->a.sub(w.maxX,v.x),a);
        polygon=clip(polygon,v->a.sub(v.z,w.minZ),a);
        polygon=clip(polygon,v->a.sub(w.maxZ,v.z),a);
        a.charge(1L+nodes.size()+polygon.size());return new HorizontalFootprint(nodes,polygon,w);
    }
    /** Exact integral of an ORIGINAL nodal affine field on a prepared XZ clip.
     * Signed values are allowed here; this is not a source-stock observer. */
    static Q horizontalIntegral(HorizontalFootprint footprint,List<Q> nodal,Arithmetic a) {
        if(nodal.size()!=3)throw new IllegalArgumentException("Three original nodal values required");
        Q result=ZERO;
        for(int i=1;i+1<footprint.basis.size();i++) {
            var triangle=List.of(footprint.basis.getFirst(),footprint.basis.get(i),footprint.basis.get(i+1));
            Q[] values=new Q[3];
            for(int j=0;j<3;j++) {
                var v=triangle.get(j);Q third=a.sub(a.sub(ONE,v.solid),v.mass);
                values[j]=a.add(a.add(a.mul(v.solid,nodal.get(0)),a.mul(v.mass,nodal.get(1))),a.mul(third,nodal.get(2)));
            }
            result=a.add(result,linear(values,area(triangle,a),a));
        }
        return result;
    }
    static final class ContactField {
        private final List<Vertex> polygon;
        private ContactField(List<Vertex> polygon){this.polygon=List.copyOf(polygon);}
    }
    /** Pure affine contact geometry, not sediment/source fans. Prepared once
     * per horizontal footprint; later slab queries need no barycentric replay. */
    static ContactField prepareContact(HorizontalFootprint footprint,List<Q> nodal,Arithmetic a) {
        if(nodal.size()!=3)throw new IllegalArgumentException("Three original contact values required");
        var polygon=new ArrayList<Vertex>();
        for(var p:footprint.basis) {
            Q third=a.sub(a.sub(ONE,p.solid),p.mass);
            Q value=a.add(a.add(a.mul(p.solid,nodal.get(0)),a.mul(p.mass,nodal.get(1))),a.mul(third,nodal.get(2)));
            polygon.add(new Vertex(p.x,p.z,value,ZERO,ZERO,ZERO));
        }
        a.charge(polygon.size()+1L);return new ContactField(polygon);
    }
    static Q contactArea(ContactField field,Arithmetic a) {
        Q result=ZERO;
        for(int i=1;i+1<field.polygon.size();i++) {
            a.charge(1);result=a.add(result,area(List.of(field.polygon.getFirst(),field.polygon.get(i),field.polygon.get(i+1)),a));
        }
        return result;
    }
    /** clamp(h-low,0,high-low) = (h-low)+ - (h-high)+, exactly.
     * Coincident/empty clips and signed absolute elevations need no tolerance. */
    static Q belowContact(ContactField field,Q low,Q high,Arithmetic a) {
        if(high.compareTo(low)<=0)throw new IllegalArgumentException("Nonempty contact slab required");
        Q result=a.sub(positiveContact(field,low,a),positiveContact(field,high,a));
        if(result.signum()<0)throw new Refusal("NUMERICAL_UNRESOLVED");
        return result;
    }
    /** Reclip the SAME exact affine contact, carrying its original heights.
     * No resampling or independent fit at the new box corners. */
    static ContactField clipContact(ContactField field,Window w,Arithmetic a) {
        var polygon=clip(field.polygon,v->a.sub(v.x,w.minX),a);
        polygon=clip(polygon,v->a.sub(w.maxX,v.x),a);
        polygon=clip(polygon,v->a.sub(v.z,w.minZ),a);
        polygon=clip(polygon,v->a.sub(w.maxZ,v.z),a);
        a.charge(1L+polygon.size());return new ContactField(polygon);
    }
    /** Finite storage above the SAME exact roof, without a rounded head/bed. */
    static Q aboveContact(ContactField field,Q head,Arithmetic a) {
        var polygon=clip(field.polygon,v->a.sub(head,v.low),a);Q result=ZERO;
        for(int i=1;i+1<polygon.size();i++) {
            var triangle=List.of(polygon.getFirst(),polygon.get(i),polygon.get(i+1));
            Q[] heights=new Q[3];for(int j=0;j<3;j++)heights[j]=a.sub(head,triangle.get(j).low);
            result=a.add(result,linear(heights,area(triangle,a),a));
        }
        if(result.signum()<0)throw new Refusal("NUMERICAL_UNRESOLVED");
        return result;
    }
    private static Q positiveContact(ContactField field,Q level,Arithmetic a) {
        var polygon=clip(field.polygon,v->a.sub(v.low,level),a);Q result=ZERO;
        for(int i=1;i+1<polygon.size();i++) {
            var triangle=List.of(polygon.getFirst(),polygon.get(i),polygon.get(i+1));
            Q[] heights=new Q[3];for(int j=0;j<3;j++)heights[j]=a.sub(triangle.get(j).low,level);
            result=a.add(result,linear(heights,area(triangle,a),a));
        }
        return result;
    }
    private record OrderedContacts(ContactField higher,ContactField lower,boolean phaseHigher) { }
    static final class ContactDifference {
        private final List<OrderedContacts> patches;
        private final Q minimum,maximum;
        private ContactDifference(List<OrderedContacts> patches,Q minimum,Q maximum) {
            this.patches=List.copyOf(patches);this.minimum=minimum;this.maximum=maximum;
        }
    }
    record ContactDisplacement(Q phaseOnly,Q sourceOnly) { }
    /** Split on ORIGINAL affine contact ordering before integrating clipped
     * lengths. Taking abs of the final signed integral would lose cancellation. */
    static ContactDifference prepareContactDifference(HorizontalFootprint footprint,List<Q> phase,List<Q> source,Arithmetic a) {
        if(phase.size()!=3||source.size()!=3)throw new IllegalArgumentException("Three original contacts required");
        var polygon=new ArrayList<Vertex>();Q minimum=null,maximum=null;
        for(int i=0;i<3;i++) {
            minimum=minimum==null?a.min(phase.get(i),source.get(i)):a.min(minimum,a.min(phase.get(i),source.get(i)));
            maximum=maximum==null?a.max(phase.get(i),source.get(i)):a.max(maximum,a.max(phase.get(i),source.get(i)));
        }
        for(var p:footprint.basis) {
            a.charge(1);Q third=a.sub(a.sub(ONE,p.solid),p.mass);
            Q left=a.add(a.add(a.mul(p.solid,phase.get(0)),a.mul(p.mass,phase.get(1))),a.mul(third,phase.get(2)));
            Q right=a.add(a.add(a.mul(p.solid,source.get(0)),a.mul(p.mass,source.get(1))),a.mul(third,source.get(2)));
            polygon.add(new Vertex(p.x,p.z,left,right,ZERO,ZERO));
        }
        var patches=new ArrayList<OrderedContacts>();
        for(var part:split(polygon,v->a.sub(v.low,v.height),a)) {
            int sign=0;
            for(var v:part) {
                a.charge(1);int next=v.low.compareTo(v.height);
                if(next!=0) {if(sign!=0&&sign!=next)throw new Refusal("NUMERICAL_UNRESOLVED");sign=next;}
            }
            if(sign==0)continue;
            var higher=new ArrayList<Vertex>();var lower=new ArrayList<Vertex>();
            for(var v:part) {
                a.charge(2);higher.add(new Vertex(v.x,v.z,sign>0?v.low:v.height,ZERO,ZERO,ZERO));
                lower.add(new Vertex(v.x,v.z,sign>0?v.height:v.low,ZERO,ZERO,ZERO));
            }
            a.charge(1L+higher.size()+lower.size());
            patches.add(new OrderedContacts(new ContactField(higher),new ContactField(lower),sign>0));
        }
        a.charge(patches.size()+1L);return new ContactDifference(patches,minimum,maximum);
    }
    static ContactDisplacement contactDisplacement(ContactDifference contacts,Q low,Q high,Arithmetic a) {
        if(high.compareTo(low)<=0)throw new IllegalArgumentException("Nonempty contact slab required");
        a.charge(2);
        if(high.compareTo(contacts.minimum)<=0||low.compareTo(contacts.maximum)>=0)return new ContactDisplacement(ZERO,ZERO);
        Q phaseOnly=ZERO,sourceOnly=ZERO;
        for(var p:contacts.patches) {
            a.charge(1);Q difference=a.sub(belowContact(p.higher,low,high,a),belowContact(p.lower,low,high,a));
            if(difference.signum()<0)throw new Refusal("NUMERICAL_UNRESOLVED");
            if(p.phaseHigher)phaseOnly=a.add(phaseOnly,difference);else sourceOnly=a.add(sourceOnly,difference);
        }
        return new ContactDisplacement(phaseOnly,sourceOnly);
    }
    static Prepared prepareOnFootprint(HorizontalFootprint footprint,List<Vertex> original,Window w,Arithmetic a) {
        if(original.size()!=3)throw new IllegalArgumentException("Original triangle required");
        if(!footprint.minX.equals(w.minX)||!footprint.minZ.equals(w.minZ)||!footprint.maxX.equals(w.maxX)||!footprint.maxZ.equals(w.maxZ))
            throw new Refusal("FOREIGN_HORIZONTAL_FOOTPRINT");
        var nodes=new ArrayList<GeometryNode>();
        for(int i=0;i<3;i++) {
            a.charge(1);var v=original.get(i);
            if(!footprint.nodes.get(i).equals(new Position(v.x,v.z)))throw new Refusal("FOREIGN_HORIZONTAL_FOOTPRINT");
            if(v.height.signum()<0)throw new Refusal("SOURCE_MISMATCH");
            nodes.add(new GeometryNode(v.x,v.z,v.low,v.height));
        }
        Q minimumLow=nodes.getFirst().low,maximumHigh=a.add(nodes.getFirst().low,nodes.getFirst().height);
        for(int i=1;i<3;i++) {minimumLow=a.min(minimumLow,nodes.get(i).low);maximumHigh=a.max(maximumHigh,a.add(nodes.get(i).low,nodes.get(i).height));}
        if(w.maxY.compareTo(minimumLow)<=0||w.minY.compareTo(maximumHigh)>=0)return new Prepared(nodes,List.of(),ZERO);
        var polygon=new ArrayList<Vertex>();
        for(var p:footprint.basis) {
            a.charge(1);Q third=a.sub(a.sub(ONE,p.solid),p.mass);
            Q low=a.add(a.add(a.mul(p.solid,nodes.get(0).low),a.mul(p.mass,nodes.get(1).low)),a.mul(third,nodes.get(2).low));
            Q height=a.add(a.add(a.mul(p.solid,nodes.get(0).height),a.mul(p.mass,nodes.get(1).height)),a.mul(third,nodes.get(2).height));
            polygon.add(new Vertex(p.x,p.z,low,height,p.solid,p.mass));
        }
        return prepareVertical(nodes,polygon,w,a);
    }
    /** Source-independent clip basis. Vertex solid/mass slots carry the first
     * two ORIGINAL barycentric coordinates only inside this private compiler. */
    static Prepared prepare(List<Vertex> original,Window w,Arithmetic a) {
        if(original.size()!=3)throw new IllegalArgumentException("Original triangle required");
        var nodes=new ArrayList<GeometryNode>();var basis=new ArrayList<Vertex>();
        for(int i=0;i<3;i++) {
            a.charge(1);var v=original.get(i);
            if(v.height.signum()<0)throw new Refusal("SOURCE_MISMATCH");
            nodes.add(new GeometryNode(v.x,v.z,v.low,v.height));
            basis.add(new Vertex(v.x,v.z,v.low,v.height,i==0?ONE:ZERO,i==1?ONE:ZERO));
        }
        Q minimumLow=nodes.getFirst().low,maximumHigh=a.add(nodes.getFirst().low,nodes.getFirst().height);
        for(int i=1;i<3;i++) {minimumLow=a.min(minimumLow,nodes.get(i).low);maximumHigh=a.max(maximumHigh,a.add(nodes.get(i).low,nodes.get(i).height));}
        if(w.maxY.compareTo(minimumLow)<=0||w.minY.compareTo(maximumHigh)>=0)
            return new Prepared(nodes,List.of(),ZERO);
        List<Vertex> polygon=clip(basis,v -> a.sub(v.x,w.minX),a);
        polygon=clip(polygon,v -> a.sub(w.maxX,v.x),a);
        polygon=clip(polygon,v -> a.sub(v.z,w.minZ),a);
        polygon=clip(polygon,v -> a.sub(w.maxZ,v.z),a);
        return prepareVertical(nodes,polygon,w,a);
    }
    private static Prepared prepareVertical(List<GeometryNode> nodes,List<Vertex> horizontal,Window w,Arithmetic a) {
        List<Vertex> polygon=horizontal;
        polygon=clip(polygon,v -> a.sub(v.high(a),w.minY),a);
        polygon=clip(polygon,v -> a.sub(w.maxY,v.low),a);
        var fans=new ArrayList<Fan>();Q bulk=ZERO;
        if(polygon.size()>=3)for(var lowPart:split(polygon,v -> a.sub(v.low,w.minY),a))
            for(var part:split(lowPart,v -> a.sub(v.high(a),w.maxY),a))
                for(int i=1;i+1<part.size();i++) {
                    var triangle=List.of(part.getFirst(),part.get(i),part.get(i+1));Q area=area(triangle,a);
                    if(area.signum()==0)continue;
                    var points=new ArrayList<BasisPoint>();Q[] c=new Q[3];
                    for(int j=0;j<3;j++) {
                        var v=triangle.get(j);c[j]=a.sub(a.min(w.maxY,v.high(a)),a.max(w.minY,v.low));
                        Q third=a.sub(a.sub(ONE,v.solid),v.mass);
                        if(c[j].signum()<0||c[j].compareTo(v.height)>0||v.solid.signum()<0||v.mass.signum()<0||third.signum()<0)
                            throw new Refusal("NUMERICAL_UNRESOLVED");
                        points.add(new BasisPoint(v.height,c[j],v.solid,v.mass,third));
                    }
                    Q volume=linear(c,area,a);bulk=a.add(bulk,volume);a.charge(4);
                    fans.add(new Fan(area,volume,points));
                }
        a.charge(1L+fans.size());return new Prepared(nodes,fans,bulk);
    }
    static Result integratePrepared(Prepared geometry,List<Vertex> original,Q solidError,Q massError,
            int maximumDepth,int maximumTerms,Arithmetic a) {
        if(original.size()!=3)throw new IllegalArgumentException("Original source triangle required");
        for(int i=0;i<3;i++) {
            validateSourceVertex(original.get(i),geometry.nodes.get(i),a);
        }
        if(geometry.fans.isEmpty())return Result.zero();
        Q se=a.div(solidError,a.of(geometry.fans.size())),me=a.div(massError,a.of(geometry.fans.size()));
        Bound solid=Bound.zero(),mass=Bound.zero();
        for(var fan:geometry.fans) {
            a.charge(1);if(fan.bulk.signum()==0)continue;
            Q[] h=new Q[3],c=new Q[3],s=new Q[3],m=new Q[3];
            for(int i=0;i<3;i++) {
                var p=fan.points.get(i);h[i]=p.height;c[i]=p.clipped;
                s[i]=a.add(a.add(a.mul(p.a,original.get(0).solid),a.mul(p.b,original.get(1).solid)),a.mul(p.c,original.get(2).solid));
                m[i]=a.add(a.add(a.mul(p.a,original.get(0).mass),a.mul(p.b,original.get(1).mass)),a.mul(p.c,original.get(2).mass));
            }
            Q density=proportional(s,m,a),sharedError=density==null||density.signum()==0?se:a.min(se,a.div(me,density));
            var sb=source(h,s,c,fan.area,sharedError,0,maximumDepth,maximumTerms,a);
            solid=solid.plus(sb,a);mass=mass.plus(density==null?source(h,m,c,fan.area,me,0,maximumDepth,maximumTerms,a):sb.times(density,a),a);
        }
        return new Result(geometry.bulk,solid,mass);
    }
    /** S=sum(S_i*lambda_i), so integral(S*C/H)=sum(S_i*I_i),
     * I_i=integral(lambda_i*C/H). Nonnegative coefficients preserve enclosure;
     * mass uses its OWN coefficients. The basis is mathematical scratch, not
     * three artificial physical source inventories. */
    static List<Result> integratePreparedGroup(Prepared geometry,List<List<Vertex>> sources,Q solidError,Q massError,
            int maximumDepth,int maximumTerms,Arithmetic a) {
        if(sources.isEmpty())throw new IllegalArgumentException("Nonempty source group required");
        Q error=null;boolean[] used=new boolean[3];
        for(var source:sources) {
            if(source.size()!=3)throw new IllegalArgumentException("Original source triangle required");
            Q solid=ZERO,mass=ZERO;
            for(int i=0;i<3;i++) {
                var v=source.get(i);validateSourceVertex(v,geometry.nodes.get(i),a);
                solid=a.add(solid,v.solid);mass=a.add(mass,v.mass);
                used[i]|=v.solid.signum()>0||v.mass.signum()>0;
            }
            if(solid.signum()>0) {Q next=a.div(solidError,solid);error=error==null?next:a.min(error,next);}
            if(mass.signum()>0) {Q next=a.div(massError,mass);error=error==null?next:a.min(error,next);}
        }
        return integrateMomentGroup(geometry,sources,solidError,massError,error,List.of(used[0],used[1],used[2]),maximumDepth,maximumTerms,a,false);
    }
    private static List<Result> integrateMomentGroup(Prepared geometry,List<List<Vertex>> sources,Q solidError,Q massError,Q error,List<Boolean> used,
            int maximumDepth,int maximumTerms,Arithmetic a,boolean compiledExactMoments) {
        return integrateMomentGroup(geometry,sources,solidError,massError,error,used,maximumDepth,maximumTerms,a,compiledExactMoments,false);
    }
    private static List<Result> integrateMomentGroup(Prepared geometry,List<List<Vertex>> sources,Q solidError,Q massError,Q error,List<Boolean> used,
            int maximumDepth,int maximumTerms,Arithmetic a,boolean compiledExactMoments,boolean analyticMarginal) {
        return integrateMomentGroup(geometry,sources,solidError,massError,error,used,maximumDepth,maximumTerms,a,compiledExactMoments,analyticMarginal,false);
    }
    private static List<Result> integrateMomentGroup(Prepared geometry,List<List<Vertex>> sources,Q solidError,Q massError,Q error,List<Boolean> used,
            int maximumDepth,int maximumTerms,Arithmetic a,boolean compiledExactMoments,boolean analyticMarginal,boolean sharedMarginal) {
        var moments=new Bound[]{Bound.zero(),Bound.zero(),Bound.zero()};
        if(error!=null&&!geometry.fans.isEmpty()) {
            if(!compiledExactMoments) {
                boolean affine=true;
                for(var fan:geometry.fans)for(var p:fan.points) {a.charge(1);affine&=p.clipped.equals(p.height);}
                if(affine) {
                    var output=new ArrayList<Result>();
                    for(var source:sources)output.add(integratePrepared(geometry,source,solidError,massError,maximumDepth,maximumTerms,a));
                    a.charge(1L+output.size());return List.copyOf(output);
                }
            }
            Q fanError=a.div(error,a.of(2L*geometry.fans.size()));
            for(var fan:geometry.fans) {
                a.charge(1);if(fan.bulk.signum()==0)continue;
                Q[] h=new Q[3],c=new Q[3];var basis=new Q[3][3];boolean whole=true;
                for(int i=0;i<3;i++) {
                    var p=fan.points.get(i);h[i]=p.height;c[i]=p.clipped;whole&=p.clipped.equals(p.height);
                    basis[0][i]=p.a;basis[1][i]=p.b;basis[2][i]=p.c;
                }
                var shared=sharedMarginal&&!whole?sharedFanMoments(h,basis,c,fan.area,fanError,used,maximumDepth,maximumTerms,a):null;
                for(int i=0;i<3;i++)if(used.get(i)) {
                    Bound value;
                    if(compiledExactMoments&&whole){Q integral=linear(basis[i],fan.area,a);value=new Bound(integral,integral);}
                    else {
                        var raw=shared!=null?shared[i]:source(h,basis[i],c,fan.area,fanError,0,maximumDepth,maximumTerms,a,analyticMarginal);
                        Q widening=analyticMarginal&&raw.lower.signum()>0?a.min(fanError,raw.lower):fanError;
                        value=compiledExactMoments&&raw.lower.equals(raw.upper)?raw:a.dyadicEnclosure(raw,widening);
                    }
                    moments[i]=moments[i].plus(value,a);
                }
            }
        }
        var output=new ArrayList<Result>();a.charge(sources.size());
        for(var source:sources) {
            Bound solid=Bound.zero(),mass=Bound.zero();
            for(int i=0;i<3;i++) {
                a.charge(1);solid=solid.plus(moments[i].times(source.get(i).solid,a),a);
                mass=mass.plus(moments[i].times(source.get(i).mass,a),a);
            }
            if(a.sub(solid.upper,solid.lower).compareTo(solidError)>0||a.sub(mass.upper,mass.lower).compareTo(massError)>0)
                throw new Refusal("OUTPUT_PRECISION_UNRESOLVED");
            output.add(new Result(geometry.bulk,solid,mass));
        }
        a.charge(1L+output.size());return List.copyOf(output);
    }
    /** Private-construction, fixed-policy source capability tied to the exact
     * column nodes. Admission/error coefficients are paid once per footprint,
     * never skipped using a caller-supplied validation flag. */
    static final class CompiledSourceGroup {
        private final List<GeometryNode> nodes;
        private final List<List<Vertex>> sources;
        private final Q solidError,massError,error;
        private final List<Boolean> used;
        private final int maximumBits;
        private CompiledSourceGroup(ColumnGeometry column,List<List<Vertex>> sources,Q solidError,Q massError,Q error,List<Boolean> used,int maximumBits) {
            nodes=column.nodes;this.sources=sources;
            this.solidError=solidError;this.massError=massError;this.error=error;this.used=List.copyOf(used);
            this.maximumBits=maximumBits;
        }
    }
    static CompiledSourceGroup compileSourceGroup(ColumnGeometry column,List<List<Vertex>> sources,Q solidError,Q massError,Arithmetic a) {
        if(sources.isEmpty()||solidError.signum()<=0||massError.signum()<=0)throw new IllegalArgumentException("Positive source-group admission required");
        a.charge(1L+sources.size());var snapshot=new ArrayList<List<Vertex>>();
        for(var source:sources) {
            a.charge(4);if(source.size()!=3)throw new IllegalArgumentException("Original source triangle required");
            snapshot.add(List.copyOf(source));
        }
        var frozen=List.copyOf(snapshot);
        Q error=null;boolean[] used=new boolean[3];
        for(var source:frozen) {
            if(source.size()!=3)throw new IllegalArgumentException("Original source triangle required");
            Q solid=ZERO,mass=ZERO;
            for(int i=0;i<3;i++) {
                var v=source.get(i);validateSourceVertex(v,column.nodes.get(i),a);
                for(var q:List.of(v.x,v.z,v.low,v.height,v.solid,v.mass))a.checked(q.n,q.d);
                solid=a.add(solid,v.solid);mass=a.add(mass,v.mass);used[i]|=v.solid.signum()>0||v.mass.signum()>0;
            }
            if(solid.signum()>0){Q next=a.div(solidError,solid);error=error==null?next:a.min(error,next);}
            if(mass.signum()>0){Q next=a.div(massError,mass);error=error==null?next:a.min(error,next);}
        }
        a.charge(1L+frozen.size());return new CompiledSourceGroup(column,frozen,solidError,massError,error,List.of(used[0],used[1],used[2]),a.maximumBits);
    }
    static List<Result> integrateCompiledGroup(Prepared geometry,CompiledSourceGroup group,int maximumDepth,int maximumTerms,Arithmetic a) {
        a.charge(1);if(!geometry.nodes.equals(group.nodes))throw new Refusal("FOREIGN_SLAB_GEOMETRY");
        if(a.maximumBits!=group.maximumBits)throw new Refusal("FOREIGN_SOURCE_POLICY");
        return integrateMomentGroup(geometry,group.sources,group.solidError,group.massError,group.error,group.used,maximumDepth,maximumTerms,a,true);
    }
    static List<Result> integrateBoundedCompiledGroup(Prepared geometry,CompiledSourceGroup group,int maximumDepth,int maximumTerms,Arithmetic a) {
        a.charge(1);if(!geometry.nodes.equals(group.nodes))throw new Refusal("FOREIGN_SLAB_GEOMETRY");
        if(a.maximumBits!=group.maximumBits)throw new Refusal("FOREIGN_SOURCE_POLICY");
        return integrateMomentGroup(geometry,group.sources,group.solidError,group.massError,group.error,group.used,maximumDepth,maximumTerms,a,true,true);
    }
    static List<Result> integrateSharedCompiledGroup(Prepared geometry,CompiledSourceGroup group,int maximumDepth,int maximumTerms,Arithmetic a) {
        a.charge(1);if(!geometry.nodes.equals(group.nodes))throw new Refusal("FOREIGN_SLAB_GEOMETRY");
        if(a.maximumBits!=group.maximumBits)throw new Refusal("FOREIGN_SOURCE_POLICY");
        return integrateMomentGroup(geometry,group.sources,group.solidError,group.massError,group.error,group.used,maximumDepth,maximumTerms,a,true,true,true);
    }
    static void validateSourceGroup(List<List<Vertex>> sources,Arithmetic a) {
        if(sources.isEmpty()||sources.getFirst().size()!=3)throw new IllegalArgumentException("Nonempty source triangles required");
        var nodes=new ArrayList<GeometryNode>();
        for(var v:sources.getFirst()) {
            a.charge(1);if(v.height.signum()<0)throw new Refusal("SOURCE_MISMATCH");
            nodes.add(new GeometryNode(v.x,v.z,v.low,v.height));
        }
        for(var source:sources) {
            if(source.size()!=3)throw new IllegalArgumentException("Original source triangle required");
            for(int i=0;i<3;i++)validateSourceVertex(source.get(i),nodes.get(i),a);
        }
    }
    private static void validateSourceVertex(Vertex v,GeometryNode n,Arithmetic a) {
        a.charge(1);
        if(!n.equals(new GeometryNode(v.x,v.z,v.low,v.height)))throw new Refusal("FOREIGN_SLAB_GEOMETRY");
        if(v.solid.signum()<0||v.mass.signum()<0||(v.height.signum()==0&&(v.solid.signum()!=0||v.mass.signum()!=0)))
            throw new Refusal("SOURCE_MISMATCH");
    }
    private static Q area(List<Vertex> v, Arithmetic a) {
        Q cross=a.sub(a.mul(a.sub(v.get(1).x,v.get(0).x),a.sub(v.get(2).z,v.get(0).z)),
                a.mul(a.sub(v.get(1).z,v.get(0).z),a.sub(v.get(2).x,v.get(0).x)));
        if (cross.signum() < 0) throw new Refusal("REVERSED_TRIANGLE");
        return a.div(cross,a.of(2));
    }
    private static Q linear(Q[] values,Q area,Arithmetic a) {
        return a.div(a.mul(area,a.add(a.add(values[0],values[1]),values[2])),a.of(3));
    }
    private static Q proportional(Q[] denominator,Q[] numerator,Arithmetic a) {
        Q ratio=null;
        for(int i=0;i<3;i++) {
            a.charge(1);
            if(denominator[i].signum()==0) { if(numerator[i].signum()!=0)return null; }
            else { Q next=a.div(numerator[i],denominator[i]); if(ratio==null)ratio=next; else if(ratio.compareTo(next)!=0)return null; }
        }
        return ratio;
    }
    private static Bound source(Q[] h,Q[] s,Q[] c,Q area,Q error,int depth,int maxDepth,int maxTerms,Arithmetic a) {
        return source(h,s,c,area,error,depth,maxDepth,maxTerms,a,false);
    }
    private static Bound source(Q[] h,Q[] s,Q[] c,Q area,Q error,int depth,int maxDepth,int maxTerms,Arithmetic a,boolean analyticMarginal) {
        a.charge(1);
        if(s[0].signum()==0 && s[1].signum()==0 && s[2].signum()==0)return Bound.zero();
        if(c[0].equals(h[0]) && c[1].equals(h[1]) && c[2].equals(h[2])) { Q q=linear(s,area,a);return new Bound(q,q); }
        Q ratio=proportional(h,s,a);
        if(ratio!=null) { Q q=a.mul(ratio,linear(c,area,a));return new Bound(q,q); }
        Q maximum=a.max(h[0],a.max(h[1],h[2])), minimum=a.min(h[0],a.min(h[1],h[2]));
        if(maximum.signum()<=0)throw new Refusal("SOURCE_MISMATCH");
        if(maximum.equals(minimum)) {
            Q dot=ZERO;
            for(int i=0;i<3;i++)dot=a.add(dot,a.mul(s[i],c[i]));
            Q sumS=a.add(a.add(s[0],s[1]),s[2]),sumC=a.add(a.add(c[0],c[1]),c[2]);
            Q q=a.div(a.mul(area,a.add(a.mul(sumS,sumC),dot)),a.mul(a.of(12),maximum));
            return new Bound(q,q);
        }
        Q[] r={a.sub(ONE,a.div(h[0],maximum)),a.sub(ONE,a.div(h[1],maximum)),a.sub(ONE,a.div(h[2],maximum))};
        if(analyticMarginal) {
            double radialUpper=a.rounded(a.max(r[0],a.max(r[1],r[2])),true);
            double tailUpper=a.rounded(linear(s,area,a),true);
            for(int k=0;k<maxTerms;k++){a.charge(1);tailUpper=upMul(tailUpper,radialUpper);}
            // Executor selection only: failure to prove a cheap uniform
            // tail is not physical rejection or an accepted integral.
            if(tailUpper>a.rounded(error,false))return heightMarginal(h,s,c,area,error,maxDepth,maxTerms,a);
        }
        return sourceSeries(h,s,c,area,error,depth,maxDepth,maxTerms,a,analyticMarginal,maximum,minimum,r);
    }
    private static Bound sourceSeries(Q[] h,Q[] s,Q[] c,Q area,Q error,int depth,int maxDepth,int maxTerms,Arithmetic a,
            boolean analyticMarginal,Q maximum,Q minimum,Q[] r) {
        var radial=IntervalVector.of(r,a);var source=IntervalVector.of(s,a);
        Polynomial product=polynomial(source,a).times(IntervalVector.of(c,a),a),tail=polynomial(source,a);Bound sum=Bound.zero();
        // Exact common scale only. Coefficients, traversal and their directed
        // rounding are unchanged; the candidate has its own admission identity.
        Q scale=a.scaledSeries?a.div(area,maximum):ONE;
        Q allowance=a.scaledSeries?a.div(error,scale):error;
        Q integralArea=a.scaledSeries?ONE:area;
        Q positiveTailScale=a.scaledSeries&&minimum.signum()>0?a.div(maximum,minimum):ONE;
        Bound nextIntegral=null;
        for(int k=0;k<maxTerms;k++) {
            var integral=nextIntegral==null?product.integral(integralArea,a):nextIntegral;
            nextIntegral=null;
            sum=sum.plus(a.scaledSeries?integral:new Bound(a.div(integral.lower,maximum),a.div(integral.upper,maximum)),a);
            tail=tail.times(radial,a); product=product.times(radial,a);
            // Exact identity: remainder = integral[(S*C/H)*r^(k+1)].
            // 0 <= C <= H gives the first bound even at a zero-height pinch.
            Q remainder=tail.integral(integralArea,a).upper;
            if(a.scaledSeries)remainder=a.mul(remainder,maximum);
            if(minimum.signum()>0) {
                // The next term's exact integral is already required for this
                // positive-height tail. Bound/Q own no mutable polynomial data.
                var positiveIntegral=product.integral(integralArea,a);
                if(a.reusedIntegrals)nextIntegral=positiveIntegral;
                Q positiveTail=positiveIntegral.upper;
                remainder=a.min(remainder,a.scaledSeries?a.mul(positiveTail,positiveTailScale):a.div(positiveTail,minimum));
            }
            Q upper=a.add(sum.upper,remainder);
            if(a.sub(upper,sum.lower).compareTo(allowance)<=0) {
                var result=new Bound(sum.lower,upper);
                return a.scaledSeries?result.times(scale,a):result;
            }
        }
        if(analyticMarginal)return heightMarginal(h,s,c,area,error,maxDepth,maxTerms,a);
        if(depth==maxDepth)throw new Refusal("INTEGRATION_DEPTH_EXHAUSTED");
        Q[][] hh=quarters(h,a), ss=quarters(s,a), cc=quarters(c,a);
        Q quarterArea=a.div(area,a.of(4)); Bound result=Bound.zero();
        // A uniform area-only error split starves the zero-height corner even
        // as its absolute stock vanishes. Give poorly conditioned denominators
        // more of the SAME total error allowance; weights sum exactly.
        Q[] weights=new Q[4];Q total=ZERO;
        for(int i=0;i<4;i++) {
            Q hi=a.max(hh[i][0],a.max(hh[i][1],hh[i][2])),lo=a.min(hh[i][0],a.min(hh[i][1],hh[i][2]));
            weights[i]=hi.signum()==0?ONE:a.add(ONE,a.mul(a.of(3),a.sub(ONE,a.div(lo,hi))));
            total=a.add(total,weights[i]);
        }
        for(int i=0;i<4;i++) {
            Q childError=a.div(a.mul(error,weights[i]),total);
            var child=source(hh[i],ss[i],cc[i],quarterArea,childError,depth+1,maxDepth,maxTerms,a);
            result=result.plus(child,a);
        }
        return result;
    }
    /** Push the exact affine triangle onto its height coordinate. Each side
     * of the middle height has a cubic numerator divided by height; only
     * its constant coefficient needs a logarithm. No spatial sampling. */
    private static Bound heightMarginal(Q[] h,Q[] s,Q[] c,Q area,Q error,int maxDepth,int maxTerms,Arithmetic a) {
        Q dot=ZERO,sumS=ZERO,sumC=ZERO;
        for(int i=0;i<3;i++){dot=a.add(dot,a.mul(s[i],c[i]));sumS=a.add(sumS,s[i]);sumC=a.add(sumC,c[i]);}
        Q product=a.div(a.mul(area,a.add(a.mul(sumS,sumC),dot)),a.of(12));
        if(product.signum()==0)return Bound.zero();
        // Integral(S*C)/max(H) is a rigorous positive lower bound. Use it
        // only to request enough log accuracy to avoid cancellation; never
        // clamp a negative numerical result or discard a thin source.
        Q maximum=a.max(h[0],a.max(h[1],h[2]));
        error=a.min(error,a.div(product,a.mul(a.of(4),maximum)));
        int[] order={0,1,2};
        for(int i=1;i<3;i++)for(int j=i;j>0&&h[order[j-1]].compareTo(h[order[j]])>0;j--) {
            a.charge(1);int t=order[j];order[j]=order[j-1];order[j-1]=t;
        }
        int lo=order[0],mid=order[1],hi=order[2];Q half=a.div(error,a.of(2));
        Bound result=Bound.zero();
        if(!h[lo].equals(h[mid]))result=result.plus(heightPiece(h,s,c,lo,mid,hi,h[lo],h[mid],area,half,maxDepth,maxTerms,a),a);
        if(!h[mid].equals(h[hi]))result=result.plus(heightPiece(h,s,c,hi,lo,mid,h[mid],h[hi],area,half,maxDepth,maxTerms,a),a);
        if(result.lower.signum()<0||a.sub(result.upper,result.lower).compareTo(error)>0)
            throw new Refusal("OUTPUT_PRECISION_UNRESOLVED");
        return result;
    }
    private static Bound heightPiece(Q[] h,Q[] s,Q[] c,int anchor,int left,int right,Q low,Q high,Q area,Q error,
            int maxDepth,int maxTerms,Arithmetic a) {
        Q dl=a.sub(h[left],h[anchor]),dr=a.sub(h[right],h[anchor]);
        Q[] sl=edgeAffine(h,s,anchor,left,a),sr=edgeAffine(h,s,anchor,right,a);
        Q[] cl=edgeAffine(h,c,anchor,left,a),cr=edgeAffine(h,c,anchor,right,a);
        Q[] quadratic={ZERO,ZERO,ZERO};
        addProduct(quadratic,sl,cl,a.of(2),a);addProduct(quadratic,sl,cr,ONE,a);
        addProduct(quadratic,sr,cl,ONE,a);addProduct(quadratic,sr,cr,a.of(2),a);
        Q[] numerator={ZERO,ZERO,ZERO,ZERO};
        // The contour Jacobian is |t-anchor| / |dl*dr|.
        boolean ascending=low.equals(h[anchor]);
        Q constant=ascending?a.sub(ZERO,h[anchor]):h[anchor],slope=ascending?ONE:a.of(-1);
        for(int i=0;i<3;i++) {
            numerator[i]=a.add(numerator[i],a.mul(constant,quadratic[i]));
            numerator[i+1]=a.add(numerator[i+1],a.mul(slope,quadratic[i]));
        }
        Q denominator=a.mul(a.of(3),a.mul(dl,dr));
        if(denominator.signum()<0)denominator=a.sub(ZERO,denominator);
        Q factor=a.div(area,denominator),polynomial=ZERO;
        Q lp=ONE,hp=ONE;
        for(int i=1;i<4;i++) {
            lp=a.mul(lp,low);hp=a.mul(hp,high);
            polynomial=a.add(polynomial,a.div(a.mul(numerator[i],a.sub(hp,lp)),a.of(i)));
        }
        polynomial=a.mul(factor,polynomial);Q logCoefficient=a.mul(factor,numerator[0]);
        if(logCoefficient.signum()==0)return new Bound(polynomial,polynomial);
        if(low.signum()<=0)throw new Refusal("SOURCE_MISMATCH");
        Q magnitude=logCoefficient.signum()>0?logCoefficient:a.sub(ZERO,logCoefficient);
        var log=logRatio(low,high,a.div(error,magnitude),0,maxDepth,maxTerms,a);
        Q lower=logCoefficient.signum()>0?log.lower:log.upper,upper=logCoefficient.signum()>0?log.upper:log.lower;
        return new Bound(a.add(polynomial,a.mul(logCoefficient,lower)),a.add(polynomial,a.mul(logCoefficient,upper)));
    }
    private static Q[] edgeAffine(Q[] h,Q[] field,int anchor,int end,Arithmetic a) {
        Q slope=a.div(a.sub(field[end],field[anchor]),a.sub(h[end],h[anchor]));
        return new Q[]{a.sub(field[anchor],a.mul(slope,h[anchor])),slope};
    }
    private static void addProduct(Q[] out,Q[] left,Q[] right,Q factor,Arithmetic a) {
        for(int i=0;i<2;i++)for(int j=0;j<2;j++)out[i+j]=a.add(out[i+j],a.mul(factor,a.mul(left[i],right[j])));
    }
    /** log(high/low)=2*atanh((high-low)/(high+low)). Positive series plus
     * exact geometric tail. Directed dyadic argument bounds avoid enormous
     * powers of the input's arbitrary rational denominator. */
    private static Bound logRatio(Q low,Q high,Q error,int depth,int maxDepth,int maxTerms,Arithmetic a) {
        a.charge(1);Q q=a.div(a.sub(high,low),a.add(high,low));
        if(q.signum()==0)return Bound.zero();
        Q half=a.div(ONE,a.of(2));
        if(q.compareTo(half)<0) {
            Q widening=a.min(a.div(error,a.of(64L*maxTerms*maxTerms)),a.div(ONE,a.of(64)));
            var qb=a.dyadicEnclosure(new Bound(q,q),widening);
            if(qb.upper.compareTo(half)<=0) {
                Q l2=a.mul(qb.lower,qb.lower),u2=a.mul(qb.upper,qb.upper),lp=qb.lower,up=qb.upper;
                Q lower=ZERO,upper=ZERO;
                for(int k=0;k<maxTerms;k++) {
                    Q odd=a.of(2L*k+1);
                    var accumulated=a.dyadicEnclosure(new Bound(a.add(lower,a.div(lp,odd)),a.add(upper,a.div(up,odd))),widening);
                    lower=accumulated.lower;upper=accumulated.upper;
                    var power=a.dyadicEnclosure(new Bound(a.mul(lp,l2),a.mul(up,u2)),widening);
                    lp=power.lower;up=power.upper;
                    Q tail=a.div(up,a.mul(a.of(2L*k+3),a.sub(ONE,u2)));
                    var result=new Bound(a.mul(a.of(2),lower),a.mul(a.of(2),a.add(upper,tail)));
                    if(a.sub(result.upper,result.lower).compareTo(error)<=0)return result;
                }
            }
        }
        if(depth==maxDepth)throw new Refusal("INTEGRATION_DEPTH_EXHAUSTED");
        Q middle=a.div(a.add(low,high),a.of(2)),childError=a.div(error,a.of(2));
        var result=logRatio(low,middle,childError,depth+1,maxDepth,maxTerms,a)
                .plus(logRatio(middle,high,childError,depth+1,maxDepth,maxTerms,a),a);
        Q spare=a.sub(error,a.sub(result.upper,result.lower));
        return spare.signum()>0?a.dyadicEnclosure(result,spare):result;
    }
    private record MarginalShape(int anchor,int left,int right,Q low,Q high,Q factor,Q constant,Q slope,Q[] clipLeft,Q[] clipRight,Q[] powers) { }
    private record MarginalTerm(Q polynomial,Q logarithm) { }
    /** At most two height pieces and three moments, all invocation-local.
     * One strict log enclosure per piece serves all requesting basis fields. */
    private static Bound[] sharedFanMoments(Q[] h,Q[][] basis,Q[] c,Q area,Q error,List<Boolean> used,int maxDepth,int maxTerms,Arithmetic a) {
        var result=new Bound[]{Bound.zero(),Bound.zero(),Bound.zero()};var requested=new boolean[3];var errors=new Q[3];
        Q maximum=a.max(h[0],a.max(h[1],h[2])),minimum=a.min(h[0],a.min(h[1],h[2]));boolean any=false;
        double radialUpper=maximum.signum()>0?a.rounded(a.sub(ONE,a.div(minimum,maximum)),true):0;Q[] radial=null;
        for(int i=0;i<3;i++)if(used.get(i)) {
            a.charge(1);Q ratio=proportional(h,basis[i],a);
            if(ratio!=null) {
                Q exact=a.mul(ratio,linear(c,area,a));result[i]=new Bound(exact,exact);continue;
            }
            if(maximum.signum()<=0)throw new Refusal("SOURCE_MISMATCH");
            if(maximum.equals(minimum)) {
                Q dot=ZERO,sumS=ZERO,sumC=ZERO;
                for(int j=0;j<3;j++){dot=a.add(dot,a.mul(basis[i][j],c[j]));sumS=a.add(sumS,basis[i][j]);sumC=a.add(sumC,c[j]);}
                Q exact=a.div(a.mul(area,a.add(a.mul(sumS,sumC),dot)),a.mul(a.of(12),maximum));
                result[i]=new Bound(exact,exact);continue;
            }
            double tailUpper=a.rounded(linear(basis[i],area,a),true);
            for(int k=0;k<maxTerms;k++){a.charge(1);tailUpper=upMul(tailUpper,radialUpper);}
            if(tailUpper<=a.rounded(error,false)) {
                if(radial==null)radial=new Q[]{a.sub(ONE,a.div(h[0],maximum)),a.sub(ONE,a.div(h[1],maximum)),a.sub(ONE,a.div(h[2],maximum))};
                result[i]=sourceSeries(h,basis[i],c,area,error,0,maxDepth,maxTerms,a,true,maximum,minimum,radial);continue;
            }
            Q dot=ZERO,sumS=ZERO,sumC=ZERO;
            for(int j=0;j<3;j++){dot=a.add(dot,a.mul(basis[i][j],c[j]));sumS=a.add(sumS,basis[i][j]);sumC=a.add(sumC,c[j]);}
            Q product=a.div(a.mul(area,a.add(a.mul(sumS,sumC),dot)),a.of(12));
            if(product.signum()==0)continue;
            errors[i]=a.min(error,a.div(product,a.mul(a.of(4),maximum)));requested[i]=true;any=true;
        }
        if(!any)return result;
        int[] order={0,1,2};
        for(int i=1;i<3;i++)for(int j=i;j>0&&h[order[j-1]].compareTo(h[order[j]])>0;j--) {
            a.charge(1);int t=order[j];order[j]=order[j-1];order[j-1]=t;
        }
        int lo=order[0],mid=order[1],hi=order[2];var shapes=new ArrayList<MarginalShape>(2);
        if(!h[lo].equals(h[mid]))shapes.add(marginalShape(h,c,lo,mid,hi,h[lo],h[mid],area,a));
        if(!h[mid].equals(h[hi]))shapes.add(marginalShape(h,c,hi,lo,mid,h[mid],h[hi],area,a));
        for(var shape:shapes) {
            var terms=new MarginalTerm[3];Q strictError=null;
            for(int i=0;i<3;i++)if(requested[i]) {
                terms[i]=marginalTerm(h,basis[i],shape,a);Q coefficient=terms[i].logarithm;
                if(coefficient.signum()!=0) {
                    Q magnitude=coefficient.signum()>0?coefficient:a.sub(ZERO,coefficient);
                    Q target=a.div(errors[i],a.mul(a.of(2),magnitude));
                    strictError=strictError==null?target:a.min(strictError,target);
                }
            }
            Bound log=Bound.zero();
            if(strictError!=null) {
                if(shape.low.signum()<=0)throw new Refusal("SOURCE_MISMATCH");
                log=logRatio(shape.low,shape.high,strictError,0,maxDepth,maxTerms,a);
            }
            for(int i=0;i<3;i++)if(requested[i]) {
                var term=terms[i];Q lower=term.logarithm.signum()>=0?log.lower:log.upper,upper=term.logarithm.signum()>=0?log.upper:log.lower;
                var value=new Bound(a.add(term.polynomial,a.mul(term.logarithm,lower)),a.add(term.polynomial,a.mul(term.logarithm,upper)));
                result[i]=result[i].plus(value,a);
            }
        }
        for(int i=0;i<3;i++)if(requested[i]&&(result[i].lower.signum()<0||a.sub(result[i].upper,result[i].lower).compareTo(errors[i])>0))
            throw new Refusal("OUTPUT_PRECISION_UNRESOLVED");
        return result;
    }
    private static MarginalShape marginalShape(Q[] h,Q[] c,int anchor,int left,int right,Q low,Q high,Q area,Arithmetic a) {
        Q denominator=a.mul(a.of(3),a.mul(a.sub(h[left],h[anchor]),a.sub(h[right],h[anchor])));
        if(denominator.signum()<0)denominator=a.sub(ZERO,denominator);
        boolean ascending=low.equals(h[anchor]);var powers=new Q[3];Q lp=ONE,hp=ONE;
        for(int i=0;i<3;i++){lp=a.mul(lp,low);hp=a.mul(hp,high);powers[i]=a.div(a.sub(hp,lp),a.of(i+1));}
        return new MarginalShape(anchor,left,right,low,high,a.div(area,denominator),ascending?a.sub(ZERO,h[anchor]):h[anchor],ascending?ONE:a.of(-1),
                edgeAffine(h,c,anchor,left,a),edgeAffine(h,c,anchor,right,a),powers);
    }
    private static MarginalTerm marginalTerm(Q[] h,Q[] s,MarginalShape shape,Arithmetic a) {
        var left=edgeAffine(h,s,shape.anchor,shape.left,a);var right=edgeAffine(h,s,shape.anchor,shape.right,a);
        Q[] quadratic={ZERO,ZERO,ZERO};
        addProduct(quadratic,left,shape.clipLeft,a.of(2),a);addProduct(quadratic,left,shape.clipRight,ONE,a);
        addProduct(quadratic,right,shape.clipLeft,ONE,a);addProduct(quadratic,right,shape.clipRight,a.of(2),a);
        Q[] numerator={ZERO,ZERO,ZERO,ZERO};
        for(int i=0;i<3;i++) {
            numerator[i]=a.add(numerator[i],a.mul(shape.constant,quadratic[i]));
            numerator[i+1]=a.add(numerator[i+1],a.mul(shape.slope,quadratic[i]));
        }
        Q polynomial=ZERO;for(int i=0;i<3;i++)polynomial=a.add(polynomial,a.mul(numerator[i+1],shape.powers[i]));
        return new MarginalTerm(a.mul(shape.factor,polynomial),a.mul(shape.factor,numerator[0]));
    }
    private static Q[][] quarters(Q[] v,Arithmetic a) {
        Q ab=a.div(a.add(v[0],v[1]),a.of(2)),bc=a.div(a.add(v[1],v[2]),a.of(2)),ca=a.div(a.add(v[2],v[0]),a.of(2));
        return new Q[][]{{v[0],ab,ca},{ab,v[1],bc},{ca,bc,v[2]},{ab,bc,ca}};
    }
    /** Positive Bernstein coefficients with outward-rounded double intervals.
     * Exact rational clipping/moments remain outside these scratch arrays. */
    private record IntervalVector(double[] lower,double[] upper) {
        static IntervalVector of(Q[] values,Arithmetic a) {
            double[] lo=new double[3],hi=new double[3];
            for(int i=0;i<3;i++) {lo[i]=a.rounded(values[i],false);hi[i]=a.rounded(values[i],true);}
            return new IntervalVector(lo,hi);
        }
    }
    private interface Polynomial {
        Polynomial times(IntervalVector v,Arithmetic a);
        Bound integral(Q area,Arithmetic a);
    }
    private static Polynomial polynomial(IntervalVector source,Arithmetic a) {
        return a.reusedSeries?new ReusedPoly(source):Poly.linear(source);
    }
    private record Poly(int degree,double[][] lower,double[][] upper) implements Polynomial {
        static Poly linear(IntervalVector v) {
            double[] lo=v.lower,hi=v.upper;
            return new Poly(1,new double[][]{{lo[2],lo[1]},{lo[0]}},new double[][]{{hi[2],hi[1]},{hi[0]}});
        }
        public Poly times(IntervalVector v,Arithmetic a) {
            int n=degree+1;double[][] lo=new double[n+1][],hi=new double[n+1][];
            double[] vl=v.lower,vh=v.upper;
            for(int i=0;i<=n;i++) {
                a.charge(20L*(n-i+1));lo[i]=new double[n-i+1];hi[i]=new double[n-i+1];
                for(int j=0;j<=n-i;j++) {
                    int k=n-i-j;double l=0,u=0;
                    if(i>0) {l=downAdd(l,downMul(downMul(lower[i-1][j],vl[0]),i));u=upAdd(u,upMul(upMul(upper[i-1][j],vh[0]),i));}
                    if(j>0) {l=downAdd(l,downMul(downMul(lower[i][j-1],vl[1]),j));u=upAdd(u,upMul(upMul(upper[i][j-1],vh[1]),j));}
                    if(k>0) {l=downAdd(l,downMul(downMul(lower[i][j],vl[2]),k));u=upAdd(u,upMul(upMul(upper[i][j],vh[2]),k));}
                    lo[i][j]=Math.max(0,Math.nextDown(l/n));hi[i][j]=u==0?0:finite(Math.nextUp(u/n));
                }
            }
            return new Poly(n,lo,hi);
        }
        public Bound integral(Q area,Arithmetic a) {
            double l=0,u=0;
            for(int i=0;i<lower.length;i++)for(int j=0;j<lower[i].length;j++) {
                a.charge(2);l=downAdd(l,lower[i][j]);u=upAdd(u,upper[i][j]);
            }
            Q count=a.of((degree+1L)*(degree+2)/2);
            return new Bound(a.div(a.mul(a.of(l),area),count),a.div(a.mul(a.of(u),area),count));
        }
    }
    /** Private per-integrand ping-pong storage. Coefficient arithmetic and
     * integral traversal retain the reference order; no scratch escapes. */
    private static final class ReusedPoly implements Polynomial {
        private int degree=1;
        private double[] lower,upper,nextLower=new double[0],nextUpper=new double[0];
        ReusedPoly(IntervalVector v) {
            lower=new double[]{v.lower[2],v.lower[1],v.lower[0]};
            upper=new double[]{v.upper[2],v.upper[1],v.upper[0]};
        }
        private static int offset(int degree,int row) {return row*(degree+1)-row*(row-1)/2;}
        public Polynomial times(IntervalVector v,Arithmetic a) {
            int n=degree+1,count=(n+1)*(n+2)/2;
            if(nextLower.length<count) {
                int capacity=Math.max(count,2*nextLower.length);
                nextLower=new double[capacity];nextUpper=new double[capacity];
            }
            double[] vl=v.lower,vh=v.upper;
            for(int i=0;i<=n;i++) {
                a.charge(20L*(n-i+1));
                int out=offset(n,i),row=offset(degree,i),previous=offset(degree,i-1);
                for(int j=0;j<=n-i;j++) {
                    int k=n-i-j;double l=0,u=0;
                    if(i>0) {l=downAdd(l,downMul(downMul(lower[previous+j],vl[0]),i));u=upAdd(u,upMul(upMul(upper[previous+j],vh[0]),i));}
                    if(j>0) {l=downAdd(l,downMul(downMul(lower[row+j-1],vl[1]),j));u=upAdd(u,upMul(upMul(upper[row+j-1],vh[1]),j));}
                    if(k>0) {l=downAdd(l,downMul(downMul(lower[row+j],vl[2]),k));u=upAdd(u,upMul(upMul(upper[row+j],vh[2]),k));}
                    nextLower[out+j]=Math.max(0,Math.nextDown(l/n));nextUpper[out+j]=u==0?0:finite(Math.nextUp(u/n));
                }
            }
            var lo=lower;var hi=upper;lower=nextLower;upper=nextUpper;nextLower=lo;nextUpper=hi;degree=n;
            return this;
        }
        public Bound integral(Q area,Arithmetic a) {
            double l=0,u=0;int index=0;
            for(int i=0;i<=degree;i++)for(int j=0;j<=degree-i;j++) {
                a.charge(2);l=downAdd(l,lower[index]);u=upAdd(u,upper[index]);index++;
            }
            Q count=a.of((degree+1L)*(degree+2)/2);
            return new Bound(a.div(a.mul(a.of(l),area),count),a.div(a.mul(a.of(u),area),count));
        }
    }
    private static double finite(double v) {
        if(!Double.isFinite(v))throw new Refusal("NUMERICAL_UNRESOLVED");return v;
    }
    private static double downAdd(double a,double b) {return a==0?b:b==0?a:Math.max(0,Math.nextDown(finite(a+b)));}
    private static double upAdd(double a,double b) {return a==0?b:b==0?a:finite(Math.nextUp(finite(a+b)));}
    private static double downMul(double a,double b) {return a==0||b==0?0:a==1?b:b==1?a:Math.max(0,Math.nextDown(finite(a*b)));}
    private static double upMul(double a,double b) {return a==0||b==0?0:a==1?b:b==1?a:finite(Math.nextUp(finite(a*b)));}
}
