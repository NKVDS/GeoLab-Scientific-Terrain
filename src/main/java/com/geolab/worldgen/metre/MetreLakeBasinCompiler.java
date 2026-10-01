package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Native-metre subtractive basin/floor proposals on the actual shared dry
 * parent. Directed host gradient is a flow proxy; historical ice/resistance
 * scale excavation, not lake demand. Smooth compact weights meet unchanged
 * rock with zero slope; no flat clipped floor, raised wall or old V3 window.
 * Proposal names are not classifications of the surviving final geometry. */
public final class MetreLakeBasinCompiler {
    private MetreLakeBasinCompiler(){}
    public enum Kind { SHALLOW, BROAD, FLOW_ELONGATED, UNEQUAL_ENDS, NARROW_TROUGH, OFFSET_TROUGH, SUBBASIN, OUTLET_NOTCH }
    public record Cut(String id,String parentDryFingerprint,String historyEvidence,Kind kind,
                      Point centre,Point flowUpstream,Point flowDownstream,double halfLengthMetres,
                      double halfWidthMetres,double maximumRemovalMetres,double endSkew) {
        public Cut {
            MetreGenerationEvents.text(id);MetreGenerationEvents.text(parentDryFingerprint);MetreGenerationEvents.text(historyEvidence);
            java.util.Objects.requireNonNull(kind);java.util.Objects.requireNonNull(centre);
            java.util.Objects.requireNonNull(flowUpstream);java.util.Objects.requireNonNull(flowDownstream);
            for(double v:new double[]{halfLengthMetres,halfWidthMetres,maximumRemovalMetres,endSkew})if(!Double.isFinite(v))throw new IllegalArgumentException("Nonfinite basin dimensions");
            if(halfLengthMetres<1||halfWidthMetres<1||maximumRemovalMetres<=0||Math.abs(endSkew)>.6||flowUpstream.equals(flowDownstream))throw new IllegalArgumentException("Invalid native basin proposal");
            if(kind==Kind.BROAD&&(halfLengthMetres/halfWidthMetres>1.6||halfWidthMetres/halfLengthMetres>1.6)
                    ||kind==Kind.FLOW_ELONGATED&&halfLengthMetres<1.4*halfWidthMetres
                    ||(kind==Kind.NARROW_TROUGH||kind==Kind.OFFSET_TROUGH)&&halfLengthMetres<2*halfWidthMetres
                    ||kind==Kind.UNEQUAL_ENDS&&Math.abs(endSkew)<.15
                    ||kind!=Kind.UNEQUAL_ENDS&&endSkew!=0)
                throw new IllegalArgumentException("Contradictory basin axis dimensions");
        }
        double axis(){return Math.atan2((double)flowDownstream.z()-flowUpstream.z(),(double)flowDownstream.x()-flowUpstream.x());}
    }
    public record Observation(String id,Kind proposedKind,long changedColumns,long addedRemovedBlocks,
                              double minimumSurfaceY,double maximumRemovalMetres,String historyEvidence) {}
    public record Result(StagedMetrePatch before,StagedMetrePatch dry,List<Cut> cuts,List<Observation> observations,long addedRemovedBlocks) {
        public Result {cuts=List.copyOf(cuts);observations=List.copyOf(observations);}
        /** Independent incremental stock; do not credit older cirque/valley removal again. */
        public MetreErosionInventory.Source measuredSource(String id,StagedMetrePatch.Bounds support,int maximumColumns) {
            if(!MetrePeakCrown.contains(dry.bounds(),support))throw new IllegalArgumentException("Basin erosion source leaves actual support");
            var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(before.stagedHeight(x,z),dry.stagedHeight(x,z)),
                    MetreGenerationEvents.digest(dry.witness().patchFingerprint(),id),support,maximumColumns);
            return new MetreErosionInventory.Source(id,MetreGenerationEvents.incrementalSource(before,raw));
        }
    }
    public static Result compile(StagedMetrePatch base,List<Cut> proposals,int maximumColumns,int maximumCuts,long maximumColumnVisits) {
        java.util.Objects.requireNonNull(base);proposals=List.copyOf(proposals);
        var common=base.lineage().orElseThrow(()->new IllegalArgumentException("Native basin requires shared V4 environment")).environment();
        var b=base.bounds();long count=(long)b.width()*b.depth();
        if(maximumColumns<1||count>maximumColumns||count>com.geolab.worldgen.v3.StaticBasinSolver.MAX_NATIVE_CELLS||maximumCuts<1||proposals.size()>maximumCuts||maximumColumnVisits<1
                ||!proposals.isEmpty()&&count>maximumColumnVisits/proposals.size())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete native basin cuts");
        var ids=new HashSet<String>();var ordered=proposals.stream().sorted(Comparator.comparing(Cut::id)).toList();
        for(var p:ordered){
            if(!ids.add(p.id())||!p.parentDryFingerprint().equals(base.witness().patchFingerprint()))throw new IllegalArgumentException("Duplicate or stale basin parent");
            for(var point:List.of(p.centre(),p.flowUpstream(),p.flowDownstream()))if(!MetreDebrisGeometry.contains(b,point))throw new IllegalArgumentException("Basin flow proxy leaves frozen host");
            if(base.stagedHeight(p.flowUpstream().x(),p.flowUpstream().z())<base.stagedHeight(p.flowDownstream().x(),p.flowDownstream().z()))throw new IllegalArgumentException("Directed basin flow points uphill");
            double ex=Math.hypot(p.halfLengthMetres()*Math.cos(p.axis()),p.halfWidthMetres()*Math.sin(p.axis()));
            double ez=Math.hypot(p.halfLengthMetres()*Math.sin(p.axis()),p.halfWidthMetres()*Math.cos(p.axis()));
            if(p.centre().x()-ex<b.minX()||p.centre().x()+ex>b.minX()+b.width()-1L
                    ||p.centre().z()-ez<b.minZ()||p.centre().z()+ez>b.minZ()+b.depth()-1L)throw new IllegalArgumentException("Complete smooth basin support is missing");
            if(p.kind()==Kind.OUTLET_NOTCH){if(!p.historyEvidence().equals(common.fingerprint()))throw new IllegalArgumentException("Notch lacks shared structure parent");}
            else if(!p.historyEvidence().equals(common.ancientIceEvidence())||common.sample(p.centre().x(),p.centre().z()).ancientIce()<=0)
                throw new IllegalArgumentException("Excavation lacks common ancient ice evidence");
        }
        double[] target=new double[(int)count];int[] owners=new int[(int)count];java.util.Arrays.fill(owners,-1);
        var changed=new long[ordered.size()];var removed=new long[ordered.size()];var lowest=new double[ordered.size()];var deepest=new double[ordered.size()];java.util.Arrays.fill(lowest,Double.POSITIVE_INFINITY);
        long total=0;
        for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++){
            int ax=b.minX()+x,az=b.minZ()+z,i=z*b.width()+x;double host=base.stagedHeight(ax,az),best=0;
            for(int k=0;k<ordered.size();k++){
                var p=ordered.get(k);double dx=(double)ax-p.centre().x(),dz=(double)az-p.centre().z(),axis=p.axis();
                double u=(dx*Math.cos(axis)+dz*Math.sin(axis))/p.halfLengthMetres(),v=(-dx*Math.sin(axis)+dz*Math.cos(axis))/p.halfWidthMetres();
                double q=u*u+v*v;if(q>=1)continue;
                var field=common.sample(ax,az);double factor=p.kind()==Kind.OUTLET_NOTCH?1:field.ancientIce()/(.5+field.rockResistance());
                double removal=p.maximumRemovalMetres()*factor*(1-q)*(1-q)*(1+p.endSkew()*u);
                if(removal>best){best=removal;owners[i]=k;}
            }
            target[i]=host-best;common.requireNatural(target[i]);long debit=(long)Math.floor(host)-(long)Math.floor(target[i]);total=Math.addExact(total,debit);
            int owner=owners[i];if(owner>=0&&debit>0){changed[owner]++;removed[owner]+=debit;lowest[owner]=Math.min(lowest[owner],target[i]);deepest[owner]=Math.max(deepest[owner],best);}
        }
        String evidence=MetreGenerationEvents.digest("native-lake-basin-v1",base.witness().patchFingerprint(),ordered.toString());
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(base.stagedHostHeight(x,z),target[(z-b.minZ())*b.width()+x-b.minX()]),evidence,b,maximumColumns);
        var dry=MetreGenerationEvents.derive(base,raw,MetreGenerationEvents.Stage.BASIN_DRY,evidence);
        var observations=new ArrayList<Observation>();for(int i=0;i<ordered.size();i++)if(changed[i]>0){var p=ordered.get(i);observations.add(new Observation(p.id(),p.kind(),changed[i],removed[i],lowest[i],deepest[i],p.historyEvidence()));}
        return new Result(base,dry,ordered,observations,total);
    }
}
