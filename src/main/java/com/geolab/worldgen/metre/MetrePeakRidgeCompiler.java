package com.geolab.worldgen.metre;

import java.util.Comparator;
import java.util.List;
import java.util.function.IntBinaryOperator;

/** S01/S02/S04-S08/F06 native crown -> actual residual crest -> final
 * observation/candidate chain. Explicit proposals and complete supports only.
 * New material/water, production parents and game verification remain separate. */
public final class MetrePeakRidgeCompiler {
    private MetrePeakRidgeCompiler() {}
    public record Request(String parentDryFingerprint,String cirqueHistoryEvidence,List<MetrePeakCrown.Proposal> crowns,
                          List<MetreResidualRidgeNetwork.Node> nodes,List<MetreResidualRidgeNetwork.Edge> edges,
                          MetrePeakRidgeObservation.Settings observation,int maximumColumns,long maximumCrownProcessVisits,
                          int maximumNodes,int maximumEdges,long maximumRouteVisits,long maximumProjectionVisits,int maximumRouteSteps) {
        public Request {
            MetrePeakCrown.text(parentDryFingerprint);MetrePeakCrown.text(cirqueHistoryEvidence);java.util.Objects.requireNonNull(observation);
            crowns=List.copyOf(crowns);nodes=List.copyOf(nodes);edges=List.copyOf(edges);
            if(maximumColumns<1||maximumCrownProcessVisits<0||maximumNodes<1||maximumEdges<1||crowns.size()>maximumNodes
                    ||maximumRouteVisits<1||maximumProjectionVisits<0||maximumRouteSteps<1)
                throw new IllegalArgumentException("Invalid native peak/ridge compilation budget");
        }
    }
    public static final class Result {
        private final StagedMetrePatch original,dry;
        private final MetrePeakCrown.Result crowns;
        private final MetreResidualRidgeNetwork.Result ridges;
        private final List<MetreCirqueDryAdapter.Cut> cirques;
        private final MetrePeakRidgeObservation.Settings settings;
        private final MetrePeakRidgeObservation.Evidence observations;
        private Result(StagedMetrePatch original,StagedMetrePatch dry,MetrePeakCrown.Result crowns,MetreResidualRidgeNetwork.Result ridges,
                       List<MetreCirqueDryAdapter.Cut> cirques,MetrePeakRidgeObservation.Settings settings){
            this.original=original;this.dry=dry;this.crowns=crowns;this.ridges=ridges;this.cirques=List.copyOf(cirques);this.settings=settings;
            observations=MetrePeakRidgeObservation.observe(original,dry,crowns.proposals(),cirques,ridges,settings);
        }
        public StagedMetrePatch dry(){return dry;}
        public MetrePeakCrown.Result crowns(){return crowns;}
        public MetreResidualRidgeNetwork.Result ridges(){return ridges;}
        public MetrePeakRidgeObservation.Evidence observations(){return observations;}
        public java.util.Optional<MetreGenerationEvents.Lineage> eventTree(){
            return dry.lineage().map(p->MetreGenerationEvents.append(p,MetreGenerationEvents.Stage.OBSERVATION,
                    MetreGenerationEvents.digest("native-peak-ridge-observation-v1",observations.finalSurfaceFingerprint(),settings.toString())));
        }
        /** Exactly one measured final source, not independent overlapping credits per cut. */
        public MetreErosionInventory.Source erosionSource(String id){return new MetreErosionInventory.Source(id,dry);}
        public SpatialMetrePlanCompiler.Geometry candidate(String slot,String alternative,SpatialMetreMaterialLedger materials,StagedMetreHydrology water){
            if(materials==null||!materials.binds(dry))throw new IllegalArgumentException("Peak/ridge materials must bind the exact final dry patch");
            if(water!=null&&!water.witness().dryFingerprint().equals(dry.witness().patchFingerprint()))throw new IllegalArgumentException("Re-solve peak/ridge water on the final substrate");
            return new SpatialMetrePlanCompiler.Geometry(slot,alternative,dry,water,materials);
        }
        /** Final deposited tops can hide teeth or fill saddles; never retain old dry labels. */
        public MetrePeakRidgeObservation.Evidence observeMaterials(SpatialMetreMaterialLedger materials){
            if(materials==null||!materials.binds(dry))throw new IllegalArgumentException("Unrelated final material geometry");
            return observeFinal(dry.witness().patchFingerprint()+"/"+materials.fingerprint(),
                    (x,z)->Math.toIntExact((long)Math.floor(materials.finalSurfaceY(dry,x,z))));
        }
        /** Used only after the caller verifies the selected native approval and exact dry binding. */
        MetrePeakRidgeObservation.Evidence observeFinal(String fingerprint,IntBinaryOperator solidTop){
            return MetrePeakRidgeObservation.observeFinalSurface(original,dry.bounds(),fingerprint,solidTop,crowns.proposals(),cirques,ridges,settings);
        }
    }
    public static Result compile(MetreMountainDryCompiler.Result mountain,Request request){
        // Preserve the validated placement/ice provenance, not only loose cut IDs.
        var inherited=new Request(request.parentDryFingerprint(),request.cirqueHistoryEvidence()+"/"+mountain.frozenParentEvidence()
                +"/"+mountain.cirques().placements(),request.crowns(),request.nodes(),request.edges(),request.observation(),
                request.maximumColumns(),request.maximumCrownProcessVisits(),request.maximumNodes(),request.maximumEdges(),
                request.maximumRouteVisits(),request.maximumProjectionVisits(),request.maximumRouteSteps());
        return compile(mountain.dry(),mountain.cirques().placements().stream().map(MetreCirquePlacement.Placed::cut).toList(),inherited);
    }
    /** Frozen native cirque identities/history supplied by the parent. Not a legacy Site adapter. */
    public static Result compile(StagedMetrePatch base,List<MetreCirqueDryAdapter.Cut> nativeCirques,Request request){
        if(!request.parentDryFingerprint().equals(base.witness().patchFingerprint()))throw new IllegalArgumentException("Wrong frozen peak/ridge parent");
        var cirques=nativeCirques.stream().sorted(Comparator.comparing(MetreCirqueDryAdapter.Cut::id)).toList();
        var ids=new java.util.HashSet<String>();
        for(var cut:cirques){
            int x=Math.toIntExact(Math.round(cut.xMetres())),z=Math.toIntExact(Math.round(cut.zMetres()));
            if(!ids.add(cut.id())||!MetrePeakCrown.contains(base.bounds(),x,z))throw new IllegalArgumentException("Duplicate or unsupported native cirque parent");
        }
        for(var crown:request.crowns())if(crown.cirqueIds().stream().anyMatch(id->!ids.contains(id)))throw new IllegalArgumentException("Unknown native crown face");
        var processes=new java.util.HashSet<String>();
        for(var crown:request.crowns())for(var cut:crown.cuts())if(!processes.add(cut.id()))throw new IllegalArgumentException("Duplicate crown process identity");
        for(var edge:request.edges())for(var notch:edge.notches())if(!processes.add(notch.id()))throw new IllegalArgumentException("Crown/crest process identity counted twice");
        var crowns=MetrePeakCrown.compose(base,request.crowns(),request.maximumColumns(),request.maximumCrownProcessVisits());
        var ridges=MetreResidualRidgeNetwork.compile(crowns.dry(),new MetreResidualRidgeNetwork.Request(crowns.dry().witness().patchFingerprint(),
                request.nodes(),request.edges(),request.maximumColumns(),request.maximumNodes(),request.maximumEdges(),request.maximumRouteVisits(),request.maximumProjectionVisits(),request.maximumRouteSteps()));
        // Bind classification parents and fixed proxies to the same geometry
        // that the existing material/spatial approval reader will consume.
        var finalDry=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(ridges.dry().stagedHostHeight(x,z),ridges.dry().stagedHeight(x,z)),
                "native-peak-ridge-batch-v1/"+ridges.dry().witness().patchFingerprint()+"/"+request.cirqueHistoryEvidence()+"/"+cirques+"/"+request.observation(),
                ridges.dry().bounds(),request.maximumColumns());
        finalDry=MetreGenerationEvents.derive(ridges.dry(),finalDry,MetreGenerationEvents.Stage.FINAL_DRY,finalDry.witness().patchFingerprint());
        return new Result(base,finalDry,crowns,ridges,cirques,request.observation());
    }
}
