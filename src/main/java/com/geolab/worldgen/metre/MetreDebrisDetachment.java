package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Freeze independent incremental source removals BEFORE seeing deposit demand.
 * Source supports are disjoint. Failed batch compilation never publishes this
 * tentative dry cut, preventing isolated scars from rejected settlement. */
public final class MetreDebrisDetachment {
    private MetreDebrisDetachment() {}
    public record Shoulder(Point summit, double minimumReliefMetres) {
        public Shoulder { java.util.Objects.requireNonNull(summit);
            if(!Double.isFinite(minimumReliefMetres)||minimumReliefMetres<=0)throw new IllegalArgumentException("Missing shoulder relief proxy"); }
    }
    public record Proposal(String id, String parentDryFingerprint, String failureEvidence, Footprint scar,
                           double maximumCutMetres, Optional<Shoulder> shoulder) {
        public Proposal {
            text(id);text(parentDryFingerprint);text(failureEvidence);java.util.Objects.requireNonNull(scar);java.util.Objects.requireNonNull(shoulder);
            if(scar.shape()!=Shape.SOURCE_SCAR||!Double.isFinite(maximumCutMetres)||maximumCutMetres<=0)
                throw new IllegalArgumentException("Invalid native detachment geometry");
        }
    }
    public record Source(Proposal proposal, MetreErosionInventory.Source measured, Point exit,
                         long changedColumns, double minimumReleasedBlockY) {}
    public record Result(StagedMetrePatch dry, List<Source> sources, MetreErosionInventory inventory) {
        public Result { sources=List.copyOf(sources); }
    }
    public static Result freeze(StagedMetrePatch base,List<Proposal> proposals,int maximumSources,int maximumColumns,long maximumSourceColumns) {
        java.util.Objects.requireNonNull(base);proposals=List.copyOf(proposals);
        long count=(long)base.bounds().width()*base.bounds().depth();
        if(proposals.isEmpty()||maximumSources<1||proposals.size()>maximumSources||maximumColumns<count||maximumSourceColumns<1)
            throw new IllegalArgumentException("Missing or excessive native source work");
        var sorted=proposals.stream().sorted(Comparator.comparing(Proposal::id)).toList();HashSet<String> ids=new HashSet<>();long sourceColumns=0;
        for(int i=0;i<sorted.size();i++) {
            var p=sorted.get(i);var b=p.scar().bounds();
            if(!ids.add(p.id())||!p.parentDryFingerprint().equals(base.witness().patchFingerprint())||!contains(base.bounds(),b))
                throw new IllegalArgumentException("Duplicate source, wrong frozen host or incomplete source support");
            if(b.equals(base.bounds()))throw new IllegalArgumentException("Incremental source requires a proper sub-support of the existing spatial candidate");
            sourceColumns=Math.addExact(sourceColumns,(long)b.width()*b.depth());
            if(sourceColumns>maximumSourceColumns)throw new IllegalArgumentException("Source survey budget exhausted");
            for(int j=0;j<i;j++)if(overlaps(b,sorted.get(j).scar().bounds()))throw new IllegalArgumentException("Overlapping measured source supports");
            if(p.shoulder().isPresent()) {
                var s=p.shoulder().orElseThrow();
                if(!contains(base.bounds(),s.summit())||p.scar().weight(s.summit().x(),s.summit().z())>0
                        ||base.stagedHeight(s.summit().x(),s.summit().z())-base.stagedHeight(p.scar().centre().x(),p.scar().centre().z())<s.minimumReliefMetres())
                    throw new IllegalArgumentException("Detachment is not below a surviving distinct native summit");
                if(sorted.stream().anyMatch(other->other.scar().weight(s.summit().x(),s.summit().z())>0))
                    throw new IllegalArgumentException("Another detachment would remove the shared shoulder summit");
            }
        }
        var rawDry=StagedMetrePatch.sampleFinalDry((x,z)->{
            double surface=base.stagedHeight(x,z);
            for(var p:sorted)if(contains(p.scar().bounds(),new Point(x,z))){
                double proposed=p.maximumCutMetres()*p.scar().weight(x,z);
                surface-=base.lineage().isEmpty()?proposed:com.geolab.worldgen.geology.GeologicalErosion.proposed(base.lineage().orElseThrow().environment(),x,z,surface,proposed);
            }
            return new StagedMetrePatch.DryColumn(base.stagedHostHeight(x,z),surface);
        },"native-debris-detachment-v1/"+base.witness().patchFingerprint()+"/"+sorted,base.bounds(),maximumColumns);
        var dry=MetreGenerationEvents.derive(base,rawDry,MetreGenerationEvents.Stage.DETACHMENT,rawDry.witness().patchFingerprint());
        List<Source> sources=new ArrayList<>();
        for(var p:sorted) {
            var b=p.scar().bounds();
            // The donor host is the PRE-detachment surface, not the original
            // pre-valley host. Prior valley/cirque erosion is never recredited.
            var incremental=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(base.stagedHeight(x,z),dry.stagedHeight(x,z)),
                    "native-incremental-source/"+p, b, maximumColumns);
            incremental=MetreGenerationEvents.incrementalSource(base,incremental);
            long changed=0;Point exit=null;double lowest=Double.POSITIVE_INFINITY,minReleased=Double.POSITIVE_INFINITY;
            for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++) {
                Point point=new Point(b.minX()+x,b.minZ()+z);
                double before=base.stagedHeight(point.x(),point.z()),after=dry.stagedHeight(point.x(),point.z());
                if(Math.floor(before)>Math.floor(after)) {
                    changed++;minReleased=Math.min(minReleased,Math.floor(after)+1);
                    if(after<lowest){lowest=after;exit=point;}
                }
            }
            if(exit==null)throw new IllegalArgumentException("Source removal is below actual block resolution");
            sources.add(new Source(p,new MetreErosionInventory.Source(p.id(),incremental),exit,changed,minReleased));
        }
        return new Result(dry,sources,new MetreErosionInventory(sources.stream().map(Source::measured).toList()));
    }
    private static void text(String s){if(s==null||s.isBlank())throw new IllegalArgumentException("Missing native failure/source evidence");}
}
