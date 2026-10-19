package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Explicit format4 spatial selection; no stored exterior/world authority. */
public final class CausalSpatialManifestArchiveTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits NODAL = new SparseSedimentStratigraphy.Limits(1000,100000,4000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.Limits SPATIAL = new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,4_000_000);
    private static final SparseSpatialSedimentStratigraphy.QueryLimits QUERY = new SparseSpatialSedimentStratigraphy.QueryLimits(4000,10000,200000,4_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000,4000,4_000_000,96,1e-10,1800);
    private static final AtomicInteger WITNESSES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint(){return "spatial-archive-prescribed-laboratory-wall-v1";}
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){WITNESSES.incrementAndGet();return NaturalSparseParentPlan.BoundaryWitness.divide(q,"Finite history wall, not natural closure");}
    };
    private static CausalRockManifestArchive.Inputs fixture(boolean water){
        var base=CausalSpatialStratigraphyTest.fixture();
        var d=new CausalRockEvolutionCompiler.Declaration(base.geology(),base.epoch(),base.approvalEpoch(),base.output(),base.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(.25,base.forcing().runoffFraction(),base.forcing().sedimentPorosity(),base.forcing().parameters()),
                base.evolution(),base.parentLimits(),base.maximumSegments(),base.particleLimits(),base.maximumCombinedWork());
        return CausalRockManifestArchive.Inputs.spatialStratified(CausalRockComponentCompiler.Manifest.from(d,water?Optional.of(WATER):Optional.empty()),NODAL,SPATIAL);
    }
    private static CausalRockComponentCompiler.Program rebuild(CausalRockManifestArchive.Inputs inputs){
        return CausalRockComponentCompiler.finish(inputs.prepare(new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48,-48,64,64),LAB),List.of()).requireComplete();
    }
    public static void main(String[] args)throws Exception{
        if(args.length==2){
            var file=Path.of(args[1]);
            if(args[0].equals("write")){
                var inputs=fixture(true);byte[] encoded=CausalRockManifestArchive.write(inputs);var p=rebuild(inputs);
                Files.createDirectories(file.getParent());Files.write(file,encoded);Files.writeString(Path.of(file+".expected"),ProcessHandle.current().pid()+"\n"+snapshot(p),StandardCharsets.UTF_8);
                System.out.println("SPATIAL_MANIFEST_CROSS_JVM_WRITTEN pid="+ProcessHandle.current().pid()+" bytes="+encoded.length+" format4=true exterior_saved=false");return;
            }
            if(args[0].equals("read")){
                var expected=Files.readString(Path.of(file+".expected"),StandardCharsets.UTF_8);int newline=expected.indexOf('\n');long writer=Long.parseLong(expected.substring(0,newline));
                check(writer!=ProcessHandle.current().pid(),"separate writer/reader JVMs");var p=rebuild(CausalRockManifestArchive.read(Files.readAllBytes(file)));
                check(expected.substring(newline+1).equals(snapshot(p)),"actual spatial layers/point slabs/source footprints/water/view results rebuilt across JVMs");
                System.out.println("SPATIAL_MANIFEST_CROSS_JVM_REBUILT_OK checks="+checks+" writer_pid="+writer+" reader_pid="+ProcessHandle.current().pid()+" actual_spatial_queries=true actual_certified_slabs=true actual_certified_batches=true actual_spatial_joint_cells=true live_exterior_required=true world_reopen=false native=false publication=false");return;
            }
            throw new IllegalArgumentException("Expected write/read");
        }
        var overflowing=CausalRockManifestArchive.Inputs.spatialStratified(CausalRockComponentCompiler.Manifest.from(CausalSpatialStratigraphyTest.fixture(),Optional.of(WATER)),NODAL,SPATIAL);
        var overflow=CausalRockComponentCompiler.finish(overflowing.prepare(new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48,-48,64,64),LAB),List.of());
        check(overflow.program().isEmpty()&&overflow.reason().equals("WATER_BOUNDARY_UNKNOWN"),"actual high-rain finite water must refuse unclosed final exterior");
        byte[] wet=null;
        for(boolean water:new boolean[]{false,true}){
            var inputs=fixture(water);var encoded=CausalRockManifestArchive.write(inputs);int witnesses=WITNESSES.get();var decoded=CausalRockManifestArchive.read(encoded);
            check(WITNESSES.get()==witnesses,"decode does not execute source/exterior");
            check(ByteBuffer.wrap(encoded).getInt(4)==4&&decoded.spatialStratigraphyLimits().equals(Optional.of(SPATIAL))&&decoded.stratigraphyLimits().equals(Optional.of(NODAL)),"actual selected operators and all limits persisted");
            check(Arrays.equals(encoded,CausalRockManifestArchive.write(decoded)),"canonical full input roundtrip");
            rejects(IllegalStateException.class,decoded::recompileGeology,"no legacy-only downgrade");
            var before=rebuild(inputs);var after=rebuild(decoded);
            check(before.fingerprint().equals(after.fingerprint())&&snapshot(before).equals(snapshot(after)),"actual scientific outputs rebuilt from decoded input");
            check(after.spatialSedimentStratigraphy().isPresent()&&after.finalWater().isPresent()==water,"spatial and optional final-water stages restored");
            if(water)close(after.finalWater().orElseThrow().ledger().retainedFiniteVolumeInputCubicMetres(),3*.25*7372.8,"finite declared low-rain three-epoch input water");
            var dir=Files.createTempDirectory(Path.of("build"),"spatial-manifest-disk-");var file=dir.resolve("manifest.gcrm");Files.write(file,encoded);
            check(Arrays.equals(encoded,Files.readAllBytes(file))&&snapshot(rebuild(CausalRockManifestArchive.read(Files.readAllBytes(file)))).equals(snapshot(before)),"actual disk-input restart");
            var noSource=new CausalWetCompiler.Exterior(){@Override public String fingerprint(){return "unknown-exterior";}@Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q){return NaturalSparseParentPlan.BoundaryWitness.unknown(q,"not saved");}};
            check(CausalRockComponentCompiler.finish(decoded.prepare(new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48,-48,64,64),noSource),List.of()).program().isEmpty(),"saved inputs cannot replace unknown live exterior");
            var missingSource=new CausalRockManifestArchive.Inputs(inputs.geology(),inputs.epoch(),inputs.approvalEpoch(),inputs.minimumSourcedY(),inputs.forcing(),inputs.evolution(),inputs.parentLimits(),inputs.maximumSegments(),inputs.particleLimits(),inputs.finalWater(),inputs.maximumCombinedWork(),Optional.of(new SparseSedimentStratigraphy.Limits(1000,100000,4000,1)),inputs.spatialStratigraphyLimits());
            check(CausalRockComponentCompiler.finish(CausalRockManifestArchive.read(CausalRockManifestArchive.write(missingSource)).prepare(new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48,-48,64,64),LAB),List.of()).reason().equals("ROCK_STRATIGRAPHY_WORK_EXHAUSTED"),"selected nodal prerequisite cannot be skipped by archive");
            var missingSpatial=new CausalRockManifestArchive.Inputs(inputs.geology(),inputs.epoch(),inputs.approvalEpoch(),inputs.minimumSourcedY(),inputs.forcing(),inputs.evolution(),inputs.parentLimits(),inputs.maximumSegments(),inputs.particleLimits(),inputs.finalWater(),inputs.maximumCombinedWork(),inputs.stratigraphyLimits(),Optional.of(new SparseSpatialSedimentStratigraphy.Limits(1000,10000,200000,1)));
            check(CausalRockComponentCompiler.finish(CausalRockManifestArchive.read(CausalRockManifestArchive.write(missingSpatial)).prepare(new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(-48,-48,64,64),LAB),List.of()).reason().equals("SPATIAL_WORK_EXHAUSTED"),"spatial exhaustion never falls back to nodal-only output");
            rejects(IllegalArgumentException.class,()->new CausalRockManifestArchive.Inputs(inputs.geology(),inputs.epoch(),inputs.approvalEpoch(),inputs.minimumSourcedY(),inputs.forcing(),inputs.evolution(),inputs.parentLimits(),inputs.maximumSegments(),inputs.particleLimits(),inputs.finalWater(),inputs.maximumCombinedWork(),Optional.empty(),inputs.spatialStratigraphyLimits()),"spatial activation requires its actual nodal dependency");
            if(water)wet=encoded;
        }
        var encoded=wet;int offset=12;var header=ByteBuffer.wrap(encoded);
        for(int i=0;i<header.getInt(8);i++){int n=header.getInt(offset);offset+=4+n;}
        for(int i=0;i<offset;i++){var mutation=encoded.clone();mutation[i]^=1;rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(mutation),"foreign header/module byte");}
        for(int i=0;i<encoded.length;i++){var truncated=Arrays.copyOf(encoded,i);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(truncated),"every input truncation");}
        for(int format:new int[]{2,3}){var mutation=encoded.clone();ByteBuffer.wrap(mutation).putInt(4,format);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(mutation),"cannot downgrade spatial module table");}
        var trailing=Arrays.copyOf(encoded,encoded.length+1);rejects(IllegalArgumentException.class,()->CausalRockManifestArchive.read(trailing),"trailing input");
        rejects(PlanningCancellation.Cancelled.class,()->PlanningCancellation.run(()->true,()->CausalRockManifestArchive.read(encoded)),"decode cancellation");
        check(Arrays.equals(encoded,CausalRockManifestArchive.write(CausalRockManifestArchive.read(encoded))),"failure/cancellation leaves subsequent input intact");
        System.out.println("CAUSAL_SPATIAL_MANIFEST_ARCHIVE_OK checks="+checks+" format4=true selected_lateral_dispatch=true dry_and_wet=true actual_multi_epoch=true disk_inputs=true exterior_saved=false world_reopen=false native=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static String snapshot(CausalRockComponentCompiler.Program p){
        check(p.recipe().algorithmVersion().equals(CausalRockComponentCompiler.SPATIAL_STRATIFIED_MODEL),"actual restored lateral recipe");
        var spatial=p.spatialSedimentStratigraphy().orElseThrow();var out=new StringBuilder("qa-spatial-results-v1/no-authority\n").append(p.fingerprint()).append('\n').append(spatial.fingerprint()).append('\n');
        for(int z=-48;z<16;z++)for(int x=-48;x<16;x++){
            var c=spatial.column(x+.5,z+.5,QUERY).requireComplete();out.append(c).append('\n');
            if(!c.layers().isEmpty())out.append(spatial.slice(x+.5,z+.5,c.bedrockY(),c.representedSurfaceY(),QUERY).requireComplete()).append('\n');
        }
        for(double[] r:new double[][]{{-64,-64,32,32},{-48,-48,16,16},{-15.25,-17.125,9.75,12.625}})out.append(spatial.inventory(r[0],r[1],r[2],r[3],QUERY).requireComplete()).append('\n');
        // The numerical observer is invoked explicitly, not stored as executable
        // activation or substituted for the live exterior by this QA sidecar.
        var policy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(1e-7,1e-3,12,8,8192);
        int joinedPositives=0;
        for(double[] xz:new double[][]{{-32,-32},{-16,-16},{0,0}}) {
            var c=spatial.column(xz[0],xz[1],QUERY).requireComplete();
            double y=c.layers().isEmpty()?c.bedrockY():c.layers().getLast().minY();
            out.append(spatial.certifiedFootprintSlice(xz[0],xz[1],xz[0]+1,xz[1]+1,y,y+1,QUERY,policy).requireComplete()).append('\n');
            out.append(spatial.certifiedFootprintSlices(xz[0],xz[1],xz[0]+1,xz[1]+1,List.of(
                    new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1),
                    new SparseSpatialSedimentStratigraphy.VerticalSlab(y-1,y),
                    new SparseSpatialSedimentStratigraphy.VerticalSlab(y,y+1),
                    new SparseSpatialSedimentStratigraphy.VerticalSlab(1e6,1e6+1)),
                    new SparseSpatialSedimentStratigraphy.SliceBatchLimits(4,QUERY),policy).requireComplete()).append('\n');
            if(p.finalWater().isPresent()) {
                int cellY=(int)Math.floor(y);
                var joint=p.spatialJointCells((int)xz[0],(int)xz[1],List.of(cellY,cellY+1,cellY,2000),CausalSpatialJointColumnQueryTest.LIMITS);
                out.append("spatial-joint/").append(joint.reason()).append('\n');
                if(joint.batch().isPresent()) {
                    var batch=joint.requireComplete();out.append(CausalSpatialJointColumnQueryTest.snapshot(batch)).append('\n');
                    if(batch.cells().stream().anyMatch(cell->cell.sediment().solidM3().upper()>0))joinedPositives++;
                } else check(joint.reason().equals("CELL_NEGATIVE_RAW_PHASE"),"joined restart refusals retain actual raw geometry failure");
            }
        }
        check(p.finalWater().isEmpty()||joinedPositives>0,"wet restart includes positive actual joint per-cell sediment source outputs");
        out.append(p.particles()).append('\n').append(p.finalWater().map(SparseFinalHydrology.Result::ledger)).append('\n');
        check(!p.publicationAuthorized()&&!spatial.publicationAuthorized(),"saved QA expected results not world publication");return out.toString();
    }
    private static void close(double a,double b,String message){check(Math.abs(a-b)<1e-8*Math.max(1,Math.max(Math.abs(a),Math.abs(b))),message);}
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private static void rejects(Class<? extends Throwable> type,Runnable action,String message){try{action.run();throw new AssertionError(message);}catch(Throwable t){if(!type.isInstance(t))throw t;checks++;}}
}
