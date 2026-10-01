package com.geolab.worldgen.metre;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.metre.MetreCatchmentDiscovery.*;

/** Exact-mask / dry-topographic evidence, not a production or water approval. */
public final class MetreCatchmentMaskedCompilerTest {
    private static int assertions;
    private static final Search SEARCH = new Search(-7,-7,15,15);
    private static final TopographicSettings SEARCH_SETTINGS = new TopographicSettings(289,100_000,3);
    private static final MetreValleyNetwork.Settings VALLEY = new MetreValleyNetwork.Settings(0,600,.02,.5,3000,100_000);
    private static final MetreCatchmentCompiler.Settings COMPILE = new MetreCatchmentCompiler.Settings(3,.01,2,289,289);
    public static void main(String[] args) {
        Discovered dry = discoverTopographic(SEARCH,MetreCatchmentMaskedCompilerTest::dryTerrain,SEARCH_SETTINGS);
        check(dry.kind() == DiscoveryKind.TOPOGRAPHIC_ONLY && !dry.evidence().authorizesWaterBudget(),
                "positive-area dry topographic basin is legitimate but gives no water authority");
        check(dry.evidence().integratedRechargeCubicMetresPerSecond() == 0 && Double.isNaN(dry.outlet().waterSurfaceY()),
                "no wet point or numerical recharge invented to admit dry geometry");
        Discovered expanded = discoverTopographic(new Search(-8,-8,17,17),MetreCatchmentMaskedCompilerTest::dryTerrain,
                new TopographicSettings(361,100_000,3));
        check(new HashSet<>(expanded.cells()).equals(new HashSet<>(dry.cells()))
                && expanded.outlet().cell().equals(dry.outlet().cell()),
                "enlarging observation rectangle does not expand this true closed upstream support");
        AtomicInteger conditionReads = new AtomicInteger();
        var parent = new MetreCatchmentCompiler.MaskedParent("dry-mask","dry-condition-source",dry,"real-port",VALLEY);
        var compiled = MetreCatchmentCompiler.compile(parent,(x,z) -> {
            conditionReads.incrementAndGet(); return new MetreCatchmentCompiler.Conditions(.5,.6,.1);
        },COMPILE);
        check(conditionReads.get() == dry.cells().size(),"conditions frozen once per actual upstream cell only");
        var reachId = compiled.network().reaches().keySet().stream().sorted().findFirst().orElseThrow();
        var nativeGrade = new MetreValleyGrade("mask-grade-fixture", compiled.evidence().drainage().fingerprint(),
                MetreValleyGrade.Kind.HANGING_TRIBUTARY, java.util.List.of(new MetreValleyGrade.Knot(0,0),
                new MetreValleyGrade.Knot(.6,.08), new MetreValleyGrade.Knot(.8,.88), new MetreValleyGrade.Knot(1,1)));
        var shaped = compiled.withGrades(java.util.Map.of(reachId,nativeGrade));
        check(shaped.boundary().equals(compiled.boundary()) && shaped.outletConnection().equals(compiled.outletConnection()),
                "longitudinal proposals preserve actual mask boundaries and unchanged downstream port");
        check(shaped.network().contributingAreas().equals(compiled.network().contributingAreas())
                && conditionReads.get() == dry.cells().size(), "profile adapter does not reread conditions or invent catchment area");
        check(!shaped.evidence().authorizesWaterBudget(), "native grade cannot promote a dry mask to water authority");
        var nativeSection = new MetreValleySection("mask-section-fixture", compiled.evidence().drainage().fingerprint(),
                java.util.List.of(MetreValleySection.Station.neutral(0),
                    new MetreValleySection.Station(.5,1.5,.6,1.4,
                        new MetreValleySection.Shoulder(1,2,.2),MetreValleySection.Shoulder.none()),
                    MetreValleySection.Station.neutral(1)));
        var crossShaped = shaped.withSections(java.util.Map.of(reachId,nativeSection));
        check(crossShaped.outletConnection().equals(compiled.outletConnection())
                && crossShaped.boundary().equals(compiled.boundary())
                && crossShaped.network().contributingAreas().equals(compiled.network().contributingAreas()),
                "cross-sections retain actual mask, frozen halo, area and external port");
        check(crossShaped.network().grades().equals(shaped.network().grades())
                && conditionReads.get()==dry.cells().size() && !crossShaped.evidence().authorizesWaterBudget(),
                "cross-sections retain long profiles without rereading or inventing water");
        rejectsAny(() -> crossShaped.column(6,6));
        rejectsAny(() -> compiled.withSections(java.util.Map.of(reachId,
                new MetreValleySection("wrong-parent","unrelated",nativeSection.stations()))));
        var nativePatch = crossShaped.stage(new StagedMetrePatch.Bounds(-1,-1,3,3),9);
        var batch = MetreMountainDryCompiler.compile(compiled,new MetreMountainDryCompiler.Request(nativePatch.bounds(),
                java.util.Map.of(reachId,nativeGrade),java.util.Map.of(reachId,nativeSection),java.util.List.of(),9,1,0));
        check(batch.dry().witness().equals(nativePatch.witness()), "batch also consumes the exact masked compiler, with no rectangular fallback");
        rejectsAny(() -> shaped.column(6,6));
        rejectsAny(() -> shaped.hostHeight(.5,0));
        check(compiled.network().contributingAreas().get("real-port") == dry.cells().size(),
                "one mask square metre once; halo and downstream external cell have no invented area");
        check(compiled.evidence().drainage().contributingAreaSquareMetres() == dry.cells().size()
                && compiled.evidence().drainage().routingStepMetres() == 1,"exact native mask area and native step");
        var cross = compiled.outletConnection();
        check(cross.outlet().equals(dry.outlet().cell()) && cross.downstream().equals(dry.outlet().downstream())
                && cross.lengthMetres() <= Math.sqrt(2),"real one-cell downhill short outlet, no remote prescribed port");
        check(cross.outletBedY() > cross.unchangedDownstreamBedY()
                && cross.unchangedDownstreamBedY() == dry.observation(cross.downstream().x(),cross.downstream().z()).sample().hostY(),
                "compiled bed drains into existing frozen external host, without reshaping it");
        check(!compiled.evidence().authorizesWaterBudget(),"dry skeleton cannot approve recharge or lakes");
        check(compiled.boundary().size() == dry.boundary().size()
                && compiled.boundary().stream().filter(e -> e.edge().kind() == EdgeKind.OUTLET).count() == 1,
                "all actual boundary observations frozen with one this-mask outlet");
        Set<Point> externalReceivers = new HashSet<>();
        for (var edge : compiled.boundary()) edge.outside().receiver().ifPresent(externalReceivers::add);
        check(externalReceivers.size() > 1,"other external divide neighbours may have distinct paths, not forced into this outlet");
        for (var reach : compiled.network().reaches().values()) {
            check(reach.centreline().size() == 2,"one-cell grade is not a long interpolated route proxy");
            var up = compiled.network().section(reach.id(),0); var down = compiled.network().section(reach.id(),1);
            check(up.bedY() > down.bedY(),"every native network edge strictly descends");
            for (var p : reach.centreline()) {
                check(dry.contains((int)p.x(),(int)p.z()),"network centreline never traverses excluded or external area");
                check(compiled.column((int)p.x(),(int)p.z()).surfaceY() <= compiled.hostHeight(p.x(),p.z()),"no host fill");
            }
        }
        var replay = MetreCatchmentCompiler.compile(parent,(x,z) -> new MetreCatchmentCompiler.Conditions(.5,.6,.1),COMPILE);
        check(replay.network().fingerprint().equals(compiled.network().fingerprint()),"frozen mask and conditions deterministic");
        var patch = compiled.stage(new StagedMetrePatch.Bounds(0,-4,1,1),1);
        check(patch.witness().columns() == 1 && patch.witness().removedCubicMetres() > 0,"actual exact outlet column stages");
        rejectsAny(() -> compiled.column(6,6));
        rejectsAny(() -> compiled.hostHeight(.5,0));
        rejectsAny(() -> compiled.stage(new StagedMetrePatch.Bounds(-7,-7,15,15),225));
        Discovered irregular = discoverTopographic(SEARCH,(x,z) -> x == 2 && z == 2 ? Sample.dry(50,0) : dryTerrain(x,z),SEARCH_SETTINGS);
        check(!irregular.contains(2,2) && irregular.cells().size() < dry.cells().size(),"actual competing sink leaves an irregular hole");
        var changed = MetreCatchmentCompiler.compile(new MetreCatchmentCompiler.MaskedParent("irregular","conditions",irregular,"irregular-port",VALLEY),
                (x,z) -> new MetreCatchmentCompiler.Conditions(.5,.6,.1),COMPILE);
        check(changed.network().contributingAreas().get("irregular-port") == irregular.cells().size(),
                "hole is not repopulated by flood or enclosing rectangle area");
        rejectsAny(() -> changed.column(2,2));
        rejects(Failure.NO_GEOMETRIC_OUTLET,() -> discoverTopographic(SEARCH,(x,z) -> Sample.dry(100,0),SEARCH_SETTINGS));
        rejects(Failure.OPEN_BOUNDARY_UNKNOWN,() -> discoverTopographic(SEARCH,(x,z) -> Sample.dry(200+4*x+z,0),SEARCH_SETTINGS));
        rejects(Failure.OPEN_BOUNDARY_UNKNOWN,() -> discoverTopographic(new Search(-3,-5,7,9),
                MetreCatchmentMaskedCompilerTest::dryTerrain,new TopographicSettings(1000,100_000,3)));
        rejects(Failure.SEARCH_EXHAUSTED_UNKNOWN,() -> discoverTopographic(SEARCH,MetreCatchmentMaskedCompilerTest::dryTerrain,
                new TopographicSettings(288,100_000,3)));
        compileRejects(MetreCatchmentCompiler.Failure.UNREALIZABLE_GRADE,() -> MetreCatchmentCompiler.compile(parent,
                (x,z) -> new MetreCatchmentCompiler.Conditions(.5,.6,.1),new MetreCatchmentCompiler.Settings(3,.01,50,289,289)));
        compileRejects(MetreCatchmentCompiler.Failure.SEARCH_EXHAUSTED_UNKNOWN,() -> MetreCatchmentCompiler.compile(parent,
                (x,z) -> new MetreCatchmentCompiler.Conditions(.5,.6,.1),new MetreCatchmentCompiler.Settings(3,.01,2,2,289)));
        System.out.println("MetreCatchmentMaskedCompilerTest PASS assertions="+assertions+" evidence="+compiled.evidence());
    }
    private static Sample dryTerrain(int x, int z) {
        int r = Math.max(Math.abs(x),Math.abs(z));
        double y = r <= 3 ? 100+8*x*x+4*(z+3) : 500-10*(Math.abs(x)+Math.abs(z))+x*.001+z*.002;
        if (x == 0 && z >= -6 && z <= -3) y = 100+5*(z+3);
        return Sample.dry(y,0);
    }
    private static void check(boolean good,String message) { assertions++; if (!good) throw new AssertionError(message); }
    private static void rejects(Failure reason,Runnable run) {
        try { run.run(); throw new AssertionError("expected "+reason); }
        catch (DiscoveryFailure e) { check(e.reason()==reason,"expected "+reason+" got "+e); }
    }
    private static void compileRejects(MetreCatchmentCompiler.Failure reason,Runnable run) {
        try { run.run(); throw new AssertionError("expected "+reason); }
        catch (MetreCatchmentCompiler.CompilationFailure e) { check(e.reason()==reason,"expected "+reason+" got "+e); }
    }
    private static void rejectsAny(Runnable run) {
        try { run.run(); throw new AssertionError("expected support rejection"); }
        catch (IllegalArgumentException expected) { assertions++; }
    }
}
