package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;

/** Native metre-scale differential erosion of an existing crown. No additive
 * peak, fixed tooth count, seed occupancy or legacy teaching-window geometry.
 * Cut kinds describe processes; surviving variants are observed separately. */
public final class MetrePeakCrown {
    private MetrePeakCrown() {}
    public enum Kind { FLANK, CROWN_NOTCH, BLOCK_FACE, ROUNDING, TRUNCATION, BREACH }
    public record Point(int x, int z) {}
    public record Cut(String id, Kind kind, Point centre, double axisRadians,
                      double halfLengthMetres, double halfWidthMetres, double depthMetres,
                      OptionalDouble truncationY, String processEvidence) {
        public Cut {
            text(id);text(processEvidence);java.util.Objects.requireNonNull(kind);
            java.util.Objects.requireNonNull(centre);java.util.Objects.requireNonNull(truncationY);
            finite(axisRadians,halfLengthMetres,halfWidthMetres,depthMetres);
            if(halfLengthMetres<=0||halfWidthMetres<=0||depthMetres<=0
                    ||(kind==Kind.TRUNCATION)!=truncationY.isPresent())
                throw new IllegalArgumentException("Invalid native crown process dimensions");
            if(truncationY.isPresent())finite(truncationY.getAsDouble());
        }
        public StagedMetrePatch.Bounds bounds() {
            double c=Math.abs(Math.cos(axisRadians)),s=Math.abs(Math.sin(axisRadians));
            double dx=c*halfLengthMetres+s*halfWidthMetres,dz=s*halfLengthMetres+c*halfWidthMetres;
            double x0=Math.floor(centre.x()-dx),z0=Math.floor(centre.z()-dz);
            double x1=Math.ceil(centre.x()+dx),z1=Math.ceil(centre.z()+dz);
            if(x0<Integer.MIN_VALUE||z0<Integer.MIN_VALUE||x1>=Integer.MAX_VALUE||z1>=Integer.MAX_VALUE
                    ||x1-x0+1>Integer.MAX_VALUE||z1-z0+1>Integer.MAX_VALUE)
                throw new IllegalArgumentException("Unbounded native crown support");
            return new StagedMetrePatch.Bounds((int)x0,(int)z0,(int)(x1-x0+1),(int)(z1-z0+1));
        }
        public double removal(int x,int z,double ground) {
            double dx=(double)x-centre.x(),dz=(double)z-centre.z();
            double u=(Math.cos(axisRadians)*dx+Math.sin(axisRadians)*dz)/halfLengthMetres;
            double v=(-Math.sin(axisRadians)*dx+Math.cos(axisRadians)*dz)/halfWidthMetres;
            double r=kind==Kind.BLOCK_FACE?Math.max(Math.abs(u),Math.abs(v)):Math.hypot(u,v);
            if(r>=1)return 0;
            double weight=kind==Kind.BLOCK_FACE?1-r:kind==Kind.ROUNDING?1-r*r:smooth(Math.min(1,(1-r)*2));
            return (kind==Kind.TRUNCATION?Math.min(depthMetres,Math.max(0,ground-truncationY.orElseThrow())):depthMetres)*weight;
        }
    }
    public record Proposal(String id,String parentDryFingerprint,StagedMetrePatch.Bounds support,
                           Point anchor,List<String> cirqueIds,double protectedFloorY,List<Cut> cuts) {
        public Proposal {
            text(id);text(parentDryFingerprint);java.util.Objects.requireNonNull(support);java.util.Objects.requireNonNull(anchor);
            finite(protectedFloorY);cirqueIds=cirqueIds.stream().sorted().toList();cuts=cuts.stream().sorted(Comparator.comparing(Cut::id)).toList();
            if(cirqueIds.size()>32||cirqueIds.stream().distinct().count()!=cirqueIds.size()
                    ||cuts.size()>64||!contains(support,anchor.x(),anchor.z()))
                throw new IllegalArgumentException("Invalid bounded crown parent or process count");
            cirqueIds.forEach(MetrePeakCrown::text);
        }
    }
    public record Removal(String proposalId,long changedColumns,long addedSolidCubicMetres) {}
    public record Result(StagedMetrePatch dry,List<Proposal> proposals,List<Removal> removals) {
        public Result {proposals=List.copyOf(proposals);removals=List.copyOf(removals);}
    }
    public static Result compose(StagedMetrePatch base,List<Proposal> input,int maximumColumns,long maximumProcessVisits) {
        var proposals=input.stream().sorted(Comparator.comparing(Proposal::id)).toList();
        long columns=base.witness().columns(),visits=0;var ids=new HashSet<String>();var processIds=new HashSet<String>();
        if(columns>maximumColumns||maximumColumns<1||maximumProcessVisits<0)throw new IllegalArgumentException("Crown support budget exhausted");
        for(var proposal:proposals){
            if(!ids.add(proposal.id())||!proposal.parentDryFingerprint().equals(base.witness().patchFingerprint())
                    ||!contains(base.bounds(),proposal.support()))throw new IllegalArgumentException("Wrong, duplicate or incomplete native crown parent");
            for(var cut:proposal.cuts()){
                if(!processIds.add(cut.id())||!contains(proposal.support(),cut.bounds()))throw new IllegalArgumentException("Duplicate or incomplete native crown process");
                visits=Math.addExact(visits,columns);
                if(visits>maximumProcessVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: crown process survey");
            }
            visits=Math.addExact(visits,columns);
            if(visits>maximumProcessVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: crown parent survey");
        }
        if(proposals.isEmpty())return new Result(base,List.of(),List.of());
        var dry=StagedMetrePatch.sampleFinalDry((x,z)->{
            double before=base.stagedHeight(x,z),after=before;
            for(var p:proposals)after=Math.min(after,cutSurface(p,x,z,before));
            return new StagedMetrePatch.DryColumn(base.stagedHostHeight(x,z),after);
        },"native-peak-crown-v1/"+base.witness().patchFingerprint()+"/"+proposals,base.bounds(),maximumColumns);
        long[] changed=new long[proposals.size()],volumes=new long[proposals.size()];var b=base.bounds();
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
            int ax=b.minX()+x,az=b.minZ()+z;double before=base.stagedHeight(ax,az),after=dry.stagedHeight(ax,az);
            if(Math.floor(before)==Math.floor(after))continue;
            for(int i=0;i<proposals.size();i++)if(Double.compare(cutSurface(proposals.get(i),ax,az,before),after)==0){
                changed[i]++;volumes[i]=Math.addExact(volumes[i],(long)Math.floor(before)-(long)Math.floor(after));break;
            }
        }
        List<Removal> removals=new ArrayList<>();
        for(int i=0;i<proposals.size();i++)removals.add(new Removal(proposals.get(i).id(),changed[i],volumes[i]));
        dry=MetreGenerationEvents.derive(base,dry,MetreGenerationEvents.Stage.CROWN,dry.witness().patchFingerprint());
        return new Result(dry,proposals,removals);
    }
    private static double cutSurface(Proposal p,int x,int z,double before){
        if(!contains(p.support(),x,z))return before;
        double removal=0;for(var cut:p.cuts())removal=Math.max(removal,cut.removal(x,z,before));
        return before-Math.min(removal,Math.max(0,before-p.protectedFloorY()));
    }
    static boolean contains(StagedMetrePatch.Bounds b,int x,int z){return x>=b.minX()&&x<(long)b.minX()+b.width()&&z>=b.minZ()&&z<(long)b.minZ()+b.depth();}
    static boolean contains(StagedMetrePatch.Bounds a,StagedMetrePatch.Bounds b){return b.minX()>=a.minX()&&b.minZ()>=a.minZ()&&(long)b.minX()+b.width()<=(long)a.minX()+a.width()&&(long)b.minZ()+b.depth()<=(long)a.minZ()+a.depth();}
    static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    static double smooth(double t){return t*t*(3-2*t);}
    static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite native peak/ridge input");}
    static void text(String s){if(s==null||s.isBlank())throw new IllegalArgumentException("Missing native peak/ridge evidence");}
}
