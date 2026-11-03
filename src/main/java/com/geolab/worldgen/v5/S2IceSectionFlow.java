package com.geolab.worldgen.v5;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Linear triangular finite elements for straight-valley, along-flow ice speed.
 * Minimizes the convex n=3 Glen energy with one shared shear invariant.
 * Geometry, ice occupancy, A and grounded sliding state must be supplied.
 * Natural edges are zero-traction; fixed nodes have zero speed; bed edges use
 * tau.n=-beta*u. No climate, ice-volume evolution or erosion is inferred.
 * Equations: https://arxiv.org/html/0901.1177v1 (1)-(7), tau0=0 here.
 */
public final class S2IceSectionFlow {
    private S2IceSectionFlow() {}
    public record Vertex(double yMetres, double zMetres, boolean locked) {
        public Vertex { finite(yMetres); finite(zMetres); }
    }
    public record Triangle(int a, int b, int c) {}
    /** Sliding traction coefficient beta in Pa s/m on an actual mesh edge. */
    public record BedEdge(int a, int b, double betaPascalSecondsPerMetre) {
        public BedEdge { finite(betaPascalSecondsPerMetre);
            if (betaPascalSecondsPerMetre < 0) throw new IllegalArgumentException("Negative bed drag"); }
    }
    public record Plan(List<Vertex> vertices, List<Triangle> triangles, List<BedEdge> bedEdges,
                       double glenA, double forcingNewtonsPerCubicMetre,
                       int maximumSweeps, long maximumElementVisits,
                       double relativeForceTolerance, String supportEvidence) {
        public Plan {
            vertices = List.copyOf(vertices); triangles = List.copyOf(triangles); bedEdges = List.copyOf(bedEdges);
            finite(glenA); finite(forcingNewtonsPerCubicMetre); finite(relativeForceTolerance);
            if (vertices.size() < 3 || vertices.size() > 256 || triangles.isEmpty() || triangles.size() > 512
                    || glenA <= 0 || forcingNewtonsPerCubicMetre < 0 || maximumSweeps < 1 || maximumSweeps > 10000
                    || maximumElementVisits < 1 || maximumElementVisits > 200_000_000L
                    || relativeForceTolerance <= 0 || relativeForceTolerance > 1e-2
                    || supportEvidence == null || supportEvidence.isBlank())
                throw new IllegalArgumentException("Unsupported bounded section plan");
        }
    }
    public enum Status { COMPLETE, WORK_BUDGET, SWEEP_BUDGET, CANCELLED, UNSUPPORTED_RANGE }
    public record Result(Status status, List<Double> speedMetresPerSecond, int sweeps,
                         long elementVisits, double drivingNewtonsPerMetre,
                         double slidingResistanceNewtonsPerMetre,
                         double lockedResistanceNewtonsPerMetre,
                         double relativeLocalResidual, double relativeForceImbalance) {
        public Result { speedMetresPerSecond = List.copyOf(speedMetresPerSecond); }
    }
    private record Element(int[] nodes, double area, double[] gy, double[] gz) {}
    private static final class Halt extends RuntimeException {
        final Status status;
        Halt(Status status) { this.status = status; }
    }
    private static final class Work {
        final Plan p; final BooleanSupplier cancelled; long visits;
        Work(Plan p, BooleanSupplier cancelled) { this.p = p; this.cancelled = cancelled; }
        void visit() {
            if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new Halt(Status.CANCELLED);
            if (++visits > p.maximumElementVisits()) throw new Halt(Status.WORK_BUDGET);
        }
    }

    public static Result solve(Plan p, BooleanSupplier cancelled) {
        Objects.requireNonNull(p); Objects.requireNonNull(cancelled);
        Work work = new Work(p, cancelled);
        Element[] elements = new Element[p.triangles().size()];
        int n = p.vertices().size(); boolean[] used = new boolean[n];
        var incidence = new java.util.ArrayList<java.util.ArrayList<Integer>>();
        for (int i = 0; i < n; i++) incidence.add(new java.util.ArrayList<>());
        var edgeCounts = new java.util.HashMap<Long, Integer>();
        int[] parent = new int[n];
        for (int i=0;i<n;i++) parent[i]=i;
        double[] load = new double[n], u = new double[n]; double totalLoad = 0;
        for (int t = 0; t < elements.length; t++) {
            Triangle triangle = p.triangles().get(t);
            int[] ids = {triangle.a(), triangle.b(), triangle.c()};
            for (int id : ids) index(id, n);
            Vertex a = p.vertices().get(ids[0]), b = p.vertices().get(ids[1]), c = p.vertices().get(ids[2]);
            double det = (b.yMetres() - a.yMetres()) * (c.zMetres() - a.zMetres())
                    - (c.yMetres() - a.yMetres()) * (b.zMetres() - a.zMetres());
            if (!(det > 0) || !Double.isFinite(det)) throw new IllegalArgumentException("Triangles must be finite and counterclockwise");
            double[] gy = {(b.zMetres()-c.zMetres())/det, (c.zMetres()-a.zMetres())/det, (a.zMetres()-b.zMetres())/det};
            double[] gz = {(c.yMetres()-b.yMetres())/det, (a.yMetres()-c.yMetres())/det, (b.yMetres()-a.yMetres())/det};
            double area = det / 2, f = area * p.forcingNewtonsPerCubicMetre() / 3;
            finite(area); finite(f);
            if (area == 0 || (p.forcingNewtonsPerCubicMetre()>0 && f==0))
                throw new IllegalArgumentException("Unrepresentable mesh load");
            for (int k=0;k<3;k++) {
                int r=ids[k]; while(parent[r]!=r) r=parent[r];
                int s=ids[(k+1)%3]; while(parent[s]!=s) s=parent[s];
                parent[r]=s;
            }
            elements[t] = new Element(ids, area, gy, gz);
            for (int k = 0; k < 3; k++) {
                int id = ids[k]; used[id] = true; incidence.get(id).add(t); load[id] += f; totalLoad += f;
                edgeCounts.merge(edgeKey(ids[k], ids[(k+1)%3]), 1, Integer::sum);
            }
        }
        for (boolean present : used) if (!present) throw new IllegalArgumentException("Unused mesh vertex");
        int root=0; while(parent[root]!=root) root=parent[root];
        for(int i=0;i<n;i++) {
            int r=i; while(parent[r]!=r) r=parent[r];
            if(r!=root) throw new IllegalArgumentException("Disconnected ice section");
        }
        for (int count : edgeCounts.values()) if (count > 2) throw new IllegalArgumentException("Nonmanifold section");
        var beds = new java.util.ArrayList<java.util.ArrayList<BedEdge>>();
        for (int i = 0; i < n; i++) beds.add(new java.util.ArrayList<>());
        var seen = new java.util.HashSet<Long>();
        boolean anchored = p.vertices().stream().anyMatch(Vertex::locked);
        for (BedEdge e : p.bedEdges()) {
            index(e.a(), n); index(e.b(), n);
            long key = edgeKey(e.a(),e.b());
            if (!seen.add(key) || edgeCounts.getOrDefault(key, 0) != 1)
                throw new IllegalArgumentException("Sliding law needs unique exterior mesh edge");
            beds.get(e.a()).add(e); beds.get(e.b()).add(e);
            anchored |= e.betaPascalSecondsPerMetre() > 0;
        }
        if (!anchored) throw new IllegalArgumentException("No resistance anchors ice motion");
        finite(totalLoad);
        int sweep = 0;
        try {
            work.visit();
            if (totalLoad == 0) return new Result(Status.COMPLETE,
                    java.util.Arrays.stream(u).boxed().toList(), 0, work.visits, 0, 0, 0, 0, 0);
            for (sweep = 0; sweep <= p.maximumSweeps(); sweep++) {
                // With no fixed nodes, u stores deformation relative to node zero.
                // Eliminate the uniform sliding mode using exact total force balance.
                double offset = slidingOffset(p,u,totalLoad,work);
                double[] residual = new double[n];
                double local = 0, sliding = 0, locked = 0;
                for (int i = 0; i < n; i++) {
                    residual[i] = derivative(i, u[i], u, elements, incidence.get(i), beds.get(i), load[i], offset, p, work);
                    if (p.vertices().get(i).locked()) locked -= residual[i];
                    else local = Math.max(local, Math.abs(residual[i]) / Math.max(load[i], totalLoad / n));
                }
                for (BedEdge e : p.bedEdges()) {
                    work.visit(); sliding += e.betaPascalSecondsPerMetre() * length(e,p) * ((u[e.a()]+offset)+(u[e.b()]+offset))/2;
                }
                double imbalance = totalLoad == 0 ? 0 : Math.abs(totalLoad - sliding - locked)/totalLoad;
                if (local <= p.relativeForceTolerance() && imbalance <= p.relativeForceTolerance()) {
                    for(double value:u) if(!Double.isFinite(value+offset) || value+offset<0 || value+offset>1)
                        throw new Halt(Status.UNSUPPORTED_RANGE);
                    work.visit();
                    return new Result(Status.COMPLETE, java.util.Arrays.stream(u).map(v -> v+offset).boxed().toList(), sweep, work.visits,
                            totalLoad, sliding, locked, local, imbalance);
                }
                if (sweep == p.maximumSweeps()) break;
                double[] direction = newtonDirection(p, elements, u, residual, work);
                double energy = energy(p,elements,u,load,work), slope=0;
                for(int i=0;i<n;i++) slope+=residual[i]*direction[i];
                if(!(slope<0)) throw new Halt(Status.UNSUPPORTED_RANGE);
                boolean accepted=false;
                double alpha=1;
                for(int trial=0;trial<60;trial++,alpha*=.5) {
                    double[] candidate=new double[n]; boolean valid=true;
                    for(int i=0;i<n;i++) {
                        candidate[i]=u[i]+alpha*direction[i];
                    }
                    double candidateOffset=slidingOffset(p,candidate,totalLoad,work);
                    for(double value:candidate) valid &= Double.isFinite(value+candidateOffset)
                            && value+candidateOffset>=0 && value+candidateOffset<=1;
                    if(valid && energy(p,elements,candidate,load,work)<=energy+1e-4*alpha*slope) {
                        u=candidate; accepted=true; break;
                    }
                }
                if(!accepted) throw new Halt(Status.UNSUPPORTED_RANGE);
            }
            return unresolved(Status.SWEEP_BUDGET, sweep, work);
        } catch (Halt halt) { return unresolved(halt.status, sweep, work); }
          catch (ArithmeticException unsupported) { return unresolved(Status.UNSUPPORTED_RANGE, sweep, work); }
    }
    private static double[] newtonDirection(Plan p,Element[] elements,double[] u,double[] residual,Work work) {
        int n=u.length; double[][] h=new double[n][n];
        double maxGradient=0;
        for(Element e:elements) {
            work.visit(); double gy=0,gz=0;
            for(int k=0;k<3;k++) {gy+=e.gy()[k]*u[e.nodes()[k]];gz+=e.gz()[k]*u[e.nodes()[k]];}
            maxGradient=Math.max(maxGradient,Math.hypot(gy,gz));
        }
        // Only the search-direction tangent is capped. Stress, energy and all
        // acceptance residuals remain the exact unregularized Glen relation.
        double floor=Math.max(1e-30,maxGradient*1e-8);
        for(Element e:elements) {
            work.visit(); double gy=0,gz=0;
            for(int k=0;k<3;k++) {gy+=e.gy()[k]*u[e.nodes()[k]];gz+=e.gz()[k]*u[e.nodes()[k]];}
            double norm=Math.hypot(gy,gz), effective=Math.max(norm,floor);
            double mu=Math.exp((-Math.log(2)-Math.log(p.glenA())-2*Math.log(effective))/3);
            double ny=norm==0?0:gy/norm,nz=norm==0?0:gz/norm;
            for(int i=0;i<3;i++) for(int j=0;j<3;j++) {
                double dot=e.gy()[i]*e.gy()[j]+e.gz()[i]*e.gz()[j];
                double pi=e.gy()[i]*ny+e.gz()[i]*nz,pj=e.gy()[j]*ny+e.gz()[j]*nz;
                h[e.nodes()[i]][e.nodes()[j]]+=e.area()*mu*(dot-2*pi*pj/3);
            }
        }
        for(BedEdge e:p.bedEdges()) {
            work.visit(); double c=e.betaPascalSecondsPerMetre()*length(e,p)/6;
            h[e.a()][e.a()]+=2*c;h[e.b()][e.b()]+=2*c;h[e.a()][e.b()]+=c;h[e.b()][e.a()]+=c;
        }
        boolean split=p.vertices().stream().noneMatch(Vertex::locked);
        if(split) {
            // Schur complement of the uniform mode; fixing deformation[0] is only a gauge.
            double[] b=bedWeights(p,work); double total=java.util.Arrays.stream(b).sum();
            for(int i=0;i<n;i++) for(int j=0;j<n;j++) {
                work.visit(); h[i][j]-=(b[i]/total)*b[j];
            }
        }
        double[] rhs=new double[n];
        for(int i=0;i<n;i++) rhs[i]=-residual[i];
        for(int i=0;i<n;i++) if(p.vertices().get(i).locked() || (split && i==0)) {
            for(int j=0;j<n;j++) {h[i][j]=0;h[j][i]=0;}
            h[i][i]=1;rhs[i]=0;
        }
        // Diagonal equilibration preserves the Newton system while reducing cancellation
        // between Glen tangent entries and much smaller basal-drag entries.
        double[] scale=new double[n];
        for(int i=0;i<n;i++) {
            work.visit();
            if(!(h[i][i]>0)||!Double.isFinite(h[i][i])) throw new Halt(Status.UNSUPPORTED_RANGE);
            scale[i]=Math.sqrt(h[i][i]);
            rhs[i]/=scale[i];
        }
        for(int i=0;i<n;i++) for(int j=0;j<n;j++) {
            work.visit(); h[i][j]=(h[i][j]/scale[i])/scale[j];
        }
        // Bounded dense Cholesky on the equilibrated symmetric tangent.
        for(int i=0;i<n;i++) for(int j=0;j<=i;j++) {
            work.visit(); double sum=h[i][j];
            for(int k=0;k<j;k++) sum-=h[i][k]*h[j][k];
            if(i==j) {
                if(!(sum>0)||!Double.isFinite(sum)) throw new Halt(Status.UNSUPPORTED_RANGE);
                h[i][j]=Math.sqrt(sum);
            } else h[i][j]=sum/h[j][j];
        }
        for(int i=0;i<n;i++) {
            work.visit(); for(int j=0;j<i;j++) rhs[i]-=h[i][j]*rhs[j];
            rhs[i]/=h[i][i];
        }
        for(int i=n-1;i>=0;i--) {
            work.visit(); for(int j=i+1;j<n;j++) rhs[i]-=h[j][i]*rhs[j];
            rhs[i]/=h[i][i];
        }
        for(int i=0;i<n;i++) { work.visit(); rhs[i]/=scale[i]; }
        return rhs;
    }
    private static double energy(Plan p,Element[] elements,double[] u,double[] load,Work work) {
        double result=0;
        for(Element e:elements) {
            work.visit(); double gy=0,gz=0;
            for(int k=0;k<3;k++) {gy+=e.gy()[k]*u[e.nodes()[k]];gz+=e.gz()[k]*u[e.nodes()[k]];}
            var tau=S2GlenShear.stress(p.glenA(),gy,gz);
            result+=.75*e.area()*(tau.lateralPascals()*gy+tau.verticalPascals()*gz);
        }
        for(BedEdge e:p.bedEdges()) {
            work.visit();double a=u[e.a()],b=u[e.b()];
            result+=e.betaPascalSecondsPerMetre()*length(e,p)*(a*a+a*b+b*b)/6;
        }
        if(p.vertices().stream().noneMatch(Vertex::locked)) {
            double[] b=bedWeights(p,work); double total=java.util.Arrays.stream(b).sum();
            double driving=java.util.Arrays.stream(load).sum(), weighted=0;
            for(int i=0;i<u.length;i++) weighted+=b[i]*u[i];
            // Reduced energy omits the constant bulk sliding energy, preserving small deformation changes.
            result-=.5*weighted*(weighted/total);
            for(int i=0;i<u.length;i++) result-=(load[i]-driving*(b[i]/total))*u[i];
        } else for(int i=0;i<u.length;i++) result-=load[i]*u[i];
        if(!Double.isFinite(result)) throw new ArithmeticException("Energy overflow");
        return result;
    }
    private static double derivative(int node, double candidate, double[] u, Element[] elements,
                                     List<Integer> adjacent, List<BedEdge> beds, double load, double offset, Plan p, Work work) {
        double result = -load;
        for (int t : adjacent) {
            work.visit(); Element e = elements[t]; double gy=0, gz=0; int local=0;
            for (int k=0;k<3;k++) {
                int id=e.nodes()[k]; double value=id==node?candidate:u[id];
                gy+=e.gy()[k]*value; gz+=e.gz()[k]*value;
                if(id==node) local=k;
            }
            var stress=S2GlenShear.stress(p.glenA(),gy,gz);
            result+=e.area()*(e.gy()[local]*stress.lateralPascals()+e.gz()[local]*stress.verticalPascals());
        }
        for (BedEdge edge : beds) {
            work.visit(); int other = edge.a()==node?edge.b():edge.a();
            result+=edge.betaPascalSecondsPerMetre()*length(edge,p)*(2*(candidate+offset)+(u[other]+offset))/6;
        }
        if(!Double.isFinite(result)) throw new ArithmeticException("Nonfinite force residual");
        return result;
    }
    private static double[] bedWeights(Plan p,Work work) {
        double[] weights=new double[p.vertices().size()];
        for(BedEdge edge:p.bedEdges()) {
            work.visit(); double weight=edge.betaPascalSecondsPerMetre()*length(edge,p)/2;
            weights[edge.a()]+=weight; weights[edge.b()]+=weight;
        }
        return weights;
    }
    private static double slidingOffset(Plan p,double[] deformation,double driving,Work work) {
        if(p.vertices().stream().anyMatch(Vertex::locked)) return 0;
        double[] weights=bedWeights(p,work); double total=0,weighted=0;
        for(int i=0;i<weights.length;i++) { total+=weights[i]; weighted+=weights[i]*deformation[i]; }
        double offset=(driving-weighted)/total;
        if(!Double.isFinite(offset)) throw new Halt(Status.UNSUPPORTED_RANGE);
        return offset;
    }
    private static double length(BedEdge e,Plan p) {
        Vertex a=p.vertices().get(e.a()), b=p.vertices().get(e.b());
        return Math.hypot(a.yMetres()-b.yMetres(),a.zMetres()-b.zMetres());
    }
    private static long edgeKey(int a,int b) { return ((long)Math.min(a,b)<<32)|(Math.max(a,b)&0xffffffffL); }
    private static void index(int i,int n) { if(i<0||i>=n) throw new IllegalArgumentException("Bad mesh index"); }
    private static void finite(double value) { if(!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite input"); }
    private static Result unresolved(Status status,int sweep,Work work) {
        return new Result(status,List.of(),sweep,work.visits,0,0,0,0,0);
    }
}
