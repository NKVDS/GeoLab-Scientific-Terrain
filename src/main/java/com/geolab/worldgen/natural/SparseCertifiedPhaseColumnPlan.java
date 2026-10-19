package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact binary-original-PL phase observer. This preserves hydrology's rounded
 * nodal surface, NOT unprojected sediment stock. The signed contact projection
 * residual is retained; neither this observer nor a full phase grants a block. */
public final class SparseCertifiedPhaseColumnPlan {
    public static final String MODEL="original-binary-pl-exact-phase-cut-cells-v1";
    public static final String EXECUTION="original-node-proved-pure-ranges-exact-contact-fallback-v1";
    private static final Enclosure EMPTY=new Enclosure(new ExactRational(java.math.BigInteger.ZERO,java.math.BigInteger.ONE),0,0);
    private static final Enclosure UNIT=new Enclosure(new ExactRational(java.math.BigInteger.ONE,java.math.BigInteger.ONE),1,1);
    private SparseCertifiedPhaseColumnPlan() { }
    public record Limits(int maximumCandidates,int maximumRationalBits,long maximumWork) {
        public Limits {
            if(maximumCandidates<1||maximumCandidates>1_000_000||maximumRationalBits<64||maximumRationalBits>65536||maximumWork<1)
                throw new IllegalArgumentException("Invalid exact phase admission");
        }
    }
    public enum Reason { NONE,WATER_UNKNOWN,SUPPORT_UNKNOWN,STRUCTURE_LIMIT,WORK_EXHAUSTED,RATIONAL_BITS_EXHAUSTED,GEOMETRY_UNRESOLVED }
    record LakeHead(String id,double headY) { }
    record SourceTriangle(SparseHistoryReconstruction.OriginalSurfaceTriangle geometry,Optional<LakeHead> lake) { }
    /** Directed endpoints enclose the EXACT fraction, not a tolerance check. */
    public record Enclosure(ExactRational exact,double lower,double upper) { }
    public record Cube(int x,int y,int z,String planFingerprint,Enclosure rockBulkM3,Enclosure sedimentBulkM3,
                       Map<String,Enclosure> waterByLakeM3,Enclosure airM3,
                       Optional<SparseFinalPhaseColumnPlan.Phase> completePhase) {
        public Cube { waterByLakeM3=Collections.unmodifiableMap(new TreeMap<>(waterByLakeM3)); }
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Plan> plan,Reason reason,String detail,long workConsumed) {
        public Plan requireComplete(){return plan.orElseThrow(()->new IllegalStateException(reason+": "+detail));}
    }
    public record Measurement(Optional<List<Cube>> cubes,Reason reason,String detail,long workConsumed) {
        public Measurement { cubes=cubes.map(List::copyOf); }
        public List<Cube> requireComplete(){return cubes.orElseThrow(()->new IllegalStateException(reason+": "+detail));}
    }
    private record Patch(ContactField bed,ContactField surface,Q area,
                         Q minBed,Q maxBed,Q minSurface,Q maxSurface,Optional<LakeHead> lake) { }
    private record PureBounds(int rockTop,int sedimentBottom,int sedimentTop,int waterBottom,int waterTop,String lakeId,int airBottom) { }
    public static final class Plan {
        private final int x,z,maximumBits,admittedCandidates,pureRockTopExclusive;
        private final String fingerprint,waterFingerprint,geometryFingerprint;
        private final List<Patch> patches;
        private final PureBounds pure;
        private final Enclosure contactProjectionResidualM3,nodalAbsoluteProjectionBoundM3;
        private Plan(int x,int z,Limits limits,int candidates,String water,String geometry,List<Patch> patches,
                     Enclosure projection,Enclosure absoluteProjectionBound,PureBounds pure,String intrinsic) {
            this.x=x;this.z=z;maximumBits=limits.maximumRationalBits();admittedCandidates=candidates;
            waterFingerprint=water;geometryFingerprint=geometry;this.patches=List.copyOf(patches);
            contactProjectionResidualM3=projection;
            nodalAbsoluteProjectionBoundM3=absoluteProjectionBound;
            this.pure=pure;pureRockTopExclusive=pure.rockTop;
            fingerprint=NaturalDigests.digest(MODEL,water,geometry,Integer.toString(x),Integer.toString(z),intrinsic);
        }
        public int x(){return x;}
        public int z(){return z;}
        public int admittedCandidates(){return admittedCandidates;}
        public String fingerprint(){return fingerprint;}
        public String execution(){return EXECUTION;}
        public String waterFingerprint(){return waterFingerprint;}
        public String finalGeometryFingerprint(){return geometryFingerprint;}
        /** Conservative original-node bound, not a centre/corner sample. */
        public int conservativePureRockTopExclusive(){return pureRockTopExclusive;}
        /** Integral(surface - bed - storedBulk). Never folded into source stock. */
        public Enclosure contactProjectionResidualM3(){return contactProjectionResidualM3;}
        /** Integral PL(abs(nodal projection residual)) bounds absolute local
         * contact displacement volume. Signed cancellation is NOT alignment. */
        public Enclosure nodalAbsoluteProjectionBoundM3(){return nodalAbsoluteProjectionBoundM3;}
        public boolean publicationAuthorized(){return false;}
        public boolean nativeBlockQuantizationPerformed(){return false;}
        public boolean sourceStockAlignmentProved(){return false;}
        /** One total allowance, bounded before copying, original order/duplicates
         * preserved. Any late failure returns NO successful prefix. */
        public Measurement measureCubes(List<Integer> heights,int maximumCells,long maximumWork) {
            return measureCubes(heights,maximumCells,maximumWork,true);
        }
        Measurement measureCubesContactReference(List<Integer> heights,int maximumCells,long maximumWork) {
            return measureCubes(heights,maximumCells,maximumWork,false);
        }
        private Measurement measureCubes(List<Integer> heights,int maximumCells,long maximumWork,boolean provedRanges) {
            Objects.requireNonNull(heights);
            if(maximumCells<1||maximumCells>65536)throw new IllegalArgumentException("Invalid exact phase cell cap");
            var work=new Work(maximumWork);PlanningCancellation.checkpoint();
            if(heights.size()>maximumCells)return new Measurement(Optional.empty(),Reason.STRUCTURE_LIMIT,"Cell cap before input copy",0);
            try {
                work.add(heights.size()+1L);
                var input=List.copyOf(heights);
                for(int y:input)if(y<TallWorldSpec.MIN_Y||y>=TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT)
                    throw new IllegalArgumentException("Exact phase cube exceeds native envelope");
                var a=new Arithmetic(maximumBits,work::add);var result=new ArrayList<Cube>(input.size());
                for(int y:input)result.add(provedRanges?measure(y,a):measureContact(y,a));
                work.add(result.size()+1L);PlanningCancellation.checkpoint();
                return new Measurement(Optional.of(result),Reason.NONE,"Exact original-PL phases; no stock/native authority",work.used);
            }catch(Halt failure){return new Measurement(Optional.empty(),failure.reason,failure.getMessage(),work.used);}
            catch(Refusal failure){return new Measurement(Optional.empty(),reason(failure),failure.reason,work.used);}
        }
        private Cube measure(int y,Arithmetic a) {
            a.charge(1);
            if(y<pure.rockTop)return pureCube(y,SparseFinalPhaseColumnPlan.Phase.ROCK,a);
            if(y>=pure.airBottom)return pureCube(y,SparseFinalPhaseColumnPlan.Phase.AIR,a);
            if(y>=pure.sedimentBottom&&y<pure.sedimentTop)return pureCube(y,SparseFinalPhaseColumnPlan.Phase.SEDIMENT,a);
            if(pure.lakeId!=null&&y>=pure.waterBottom&&y<pure.waterTop)return pureCube(y,SparseFinalPhaseColumnPlan.Phase.WATER,a);
            return measureContact(y,a);
        }
        private Cube pureCube(int y,SparseFinalPhaseColumnPlan.Phase phase,Arithmetic a) {
            var water=phase==SparseFinalPhaseColumnPlan.Phase.WATER?Map.of(pure.lakeId,UNIT):Map.<String,Enclosure>of();
            a.charge(2L+water.size());
            return new Cube(x,y,z,fingerprint,phase==SparseFinalPhaseColumnPlan.Phase.ROCK?UNIT:EMPTY,
                    phase==SparseFinalPhaseColumnPlan.Phase.SEDIMENT?UNIT:EMPTY,water,
                    phase==SparseFinalPhaseColumnPlan.Phase.AIR?UNIT:EMPTY,Optional.of(phase));
        }
        private Cube measureContact(int y,Arithmetic a) {
            Q rock=ZERO,sediment=ZERO;var water=new TreeMap<String,Q>();var window=window(x,z,y,y+1,a);
            for(var p:patches) {
                a.charge(1);Q rb=below(p,p.bed,p.minBed,p.maxBed,window,a);
                Q cover=below(p,p.surface,p.minSurface,p.maxSurface,window,a);
                rock=a.add(rock,rb);sediment=a.add(sediment,a.sub(cover,rb));
                if(p.lake.isPresent()) {
                    var lake=p.lake.orElseThrow();Q top=a.min(window.maxY(),a.of(lake.headY()));
                    if(top.compareTo(window.minY())>0) {
                        var wetWindow=new Window(window.minX(),window.minZ(),window.maxX(),window.maxZ(),window.minY(),top);
                        Q amount=a.sub(a.mul(p.area,a.sub(top,window.minY())),below(p,p.surface,p.minSurface,p.maxSurface,wetWindow,a));
                        requireNonnegative(amount);if(amount.signum()>0)water.merge(lake.id(),amount,a::add);
                    }
                }
            }
            Q liquid=ZERO;for(var amount:water.values())liquid=a.add(liquid,amount);
            Q air=a.sub(a.sub(a.sub(ONE,rock),sediment),liquid);
            for(var v:List.of(rock,sediment,liquid,air))if(v.signum()<0||v.compareTo(ONE)>0)
                throw new Halt(Reason.GEOMETRY_UNRESOLVED,"Exact phase partition outside unit cube");
            // Exact subtraction, not normalization or an assumed FP residual.
            if(!a.add(a.add(rock,sediment),a.add(liquid,air)).equals(ONE))
                throw new Halt(Reason.GEOMETRY_UNRESOLVED,"Exact partition mismatch");
            Optional<SparseFinalPhaseColumnPlan.Phase> phase=Optional.empty();
            if(rock.equals(ONE))phase=Optional.of(SparseFinalPhaseColumnPlan.Phase.ROCK);
            else if(sediment.equals(ONE))phase=Optional.of(SparseFinalPhaseColumnPlan.Phase.SEDIMENT);
            else if(liquid.equals(ONE)&&water.size()==1)phase=Optional.of(SparseFinalPhaseColumnPlan.Phase.WATER);
            else if(air.equals(ONE))phase=Optional.of(SparseFinalPhaseColumnPlan.Phase.AIR);
            var waterOutput=new TreeMap<String,Enclosure>();
            for(var e:water.entrySet())waterOutput.put(e.getKey(),enclose(e.getValue(),a));
            a.charge(waterOutput.size()+1L);
            return new Cube(x,y,z,fingerprint,enclose(rock,a),enclose(sediment,a),waterOutput,enclose(air,a),phase);
        }
    }
    public static Outcome compile(SparseFinalHydrology.Result water,int x,int z,Limits limits) {
        Objects.requireNonNull(water);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        var work=new Work(limits.maximumWork());
        try {
            work.add(1);
            if(water.status()!=SparseFinalHydrology.Status.COMPLETE)throw new Halt(Reason.WATER_UNKNOWN,"Requires complete same-bed finite water");
            int[] candidates={0};List<SourceTriangle> input;
            try {input=water.originalPhaseTriangles(x,z,work::add,count->{
                if(count>limits.maximumCandidates())throw new Halt(Reason.STRUCTURE_LIMIT,"Candidate cap before retention");candidates[0]=count;
            });}catch(IllegalArgumentException failure){throw new Halt(Reason.SUPPORT_UNKNOWN,failure.getMessage());}
            return compileGeometry(x,z,limits,candidates[0],water.fingerprint(),water.finalGeometryFingerprint(),input,work);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,failure.getMessage(),work.used);}
        catch(Refusal failure){return new Outcome(Optional.empty(),reason(failure),failure.reason,work.used);}
    }
    private static Outcome compileGeometry(int x,int z,Limits limits,int candidates,String water,String geometry,List<SourceTriangle> input,Work work) {
        var a=new Arithmetic(limits.maximumRationalBits(),work::add);var window=window(x,z,TallWorldSpec.MIN_Y,TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT,a);
        var patches=new ArrayList<Patch>();Q covered=ZERO,projection=ZERO,absoluteProjectionBound=ZERO;
        int rockTop=TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT;
        int sedimentBottom=TallWorldSpec.MIN_Y,sedimentTop=rockTop,waterBottom=TallWorldSpec.MIN_Y,waterTop=rockTop,airBottom=TallWorldSpec.MIN_Y;
        String commonLake=null;boolean everyPatchSameLake=true;
        for(var t:input) {
            a.charge(1);var bed=new ArrayList<Vertex>(3);var bedContacts=new ArrayList<Q>(3);var surfaceContacts=new ArrayList<Q>(3);
            var residual=new ArrayList<Q>(3);var absoluteResidual=new ArrayList<Q>(3);
            Q minBed=null,maxBed=null,minSurface=null,maxSurface=null;
            int triangleRockTop=TallWorldSpec.MIN_Y+TallWorldSpec.HEIGHT;
            int triangleBedCeil=TallWorldSpec.MIN_Y,triangleSurfaceFloor=triangleRockTop,triangleSurfaceCeil=TallWorldSpec.MIN_Y;
            for(var v:t.geometry.nodes()) {
                Q px=a.of(v.x()),pz=a.of(v.z()),b=a.of(v.bedY()),s=a.of(v.surfaceY()),bulk=a.of(v.bulkThickness());
                if(b.compareTo(window.minY())<0||s.compareTo(window.maxY())>0||s.compareTo(b)<0||bulk.signum()<0)
                    throw new Halt(Reason.GEOMETRY_UNRESOLVED,"Original nodal contacts outside native envelope or reversed");
                // floor/ceil are exact for the admitted binary64 native-height
                // inputs; all three original nodes bound the full affine face.
                a.charge(4);triangleRockTop=Math.min(triangleRockTop,(int)Math.floor(v.bedY()));
                triangleBedCeil=Math.max(triangleBedCeil,(int)Math.ceil(v.bedY()));
                triangleSurfaceFloor=Math.min(triangleSurfaceFloor,(int)Math.floor(v.surfaceY()));
                triangleSurfaceCeil=Math.max(triangleSurfaceCeil,(int)Math.ceil(v.surfaceY()));
                bed.add(new Vertex(px,pz,window.minY(),a.sub(b,window.minY()),ZERO,ZERO));
                bedContacts.add(b);surfaceContacts.add(s);
                Q r=a.sub(a.sub(s,b),bulk);residual.add(r);absoluteResidual.add(r.signum()<0?a.sub(ZERO,r):r);
                minBed=minBed==null?b:a.min(minBed,b);maxBed=maxBed==null?b:a.max(maxBed,b);
                minSurface=minSurface==null?s:a.min(minSurface,s);maxSurface=maxSurface==null?s:a.max(maxSurface,s);
            }
            if(bed.size()!=3)throw new Halt(Reason.GEOMETRY_UNRESOLVED,"Original triangle required");
            if(t.lake.isPresent()&&a.of(t.lake.orElseThrow().headY()).compareTo(window.maxY())>0)
                throw new Halt(Reason.GEOMETRY_UNRESOLVED,"Finite water exceeds native envelope");
            var horizontal=prepareHorizontal(bed,window,a);
            Q area=horizontalIntegral(horizontal,List.of(ONE,ONE,ONE),a);
            projection=a.add(projection,horizontalIntegral(horizontal,residual,a));covered=a.add(covered,area);
            absoluteProjectionBound=a.add(absoluteProjectionBound,horizontalIntegral(horizontal,absoluteResidual,a));
            if(area.signum()>0) {
                a.charge(7);
                rockTop=Math.min(rockTop,triangleRockTop);
                sedimentBottom=Math.max(sedimentBottom,triangleBedCeil);sedimentTop=Math.min(sedimentTop,triangleSurfaceFloor);
                waterBottom=Math.max(waterBottom,triangleSurfaceCeil);airBottom=Math.max(airBottom,triangleSurfaceCeil);
                if(t.lake.isEmpty())everyPatchSameLake=false;
                else {
                    var lake=t.lake.orElseThrow();
                    if(commonLake==null)commonLake=lake.id;else if(!commonLake.equals(lake.id))everyPatchSameLake=false;
                    waterTop=Math.min(waterTop,(int)Math.floor(lake.headY));airBottom=Math.max(airBottom,(int)Math.ceil(lake.headY));
                }
                patches.add(new Patch(prepareContact(horizontal,bedContacts,a),prepareContact(horizontal,surfaceContacts,a),area,
                        minBed,maxBed,minSurface,maxSurface,t.lake));
            }
        }
        if(!covered.equals(ONE))throw new Halt(Reason.SUPPORT_UNKNOWN,"Exact original triangles do not cover unit footprint: "+covered);
        a.charge(patches.size()+8L);
        var pure=new PureBounds(rockTop,sedimentBottom,sedimentTop,waterBottom,waterTop,everyPatchSameLake?commonLake:null,airBottom);
        var plan=new Plan(x,z,limits,candidates,water,geometry,patches,enclose(projection,a),enclose(absoluteProjectionBound,a),pure,input.toString());
        PlanningCancellation.checkpoint();return new Outcome(Optional.of(plan),Reason.NONE,"Exact binary original contacts; signed stock projection residual retained",work.used);
    }
    private static Q below(Patch patch,ContactField field,Q min,Q max,Window window,Arithmetic a) {
        if(window.maxY().compareTo(min)<=0)return a.mul(patch.area,a.sub(window.maxY(),window.minY()));
        if(window.minY().compareTo(max)>=0)return ZERO;
        return belowContact(field,window.minY(),window.maxY(),a);
    }
    private static Window window(int x,int z,int minY,int maxY,Arithmetic a) {
        return new Window(a.of(x),a.of(z),a.of((long)x+1),a.of((long)z+1),a.of(minY),a.of(maxY));
    }
    private static void requireNonnegative(Q q){if(q.signum()<0)throw new Halt(Reason.GEOMETRY_UNRESOLVED,"Negative exact water");}
    private static Enclosure enclose(Q q,Arithmetic a){a.charge(1);return new Enclosure(new ExactRational(q.n(),q.d()),a.rounded(q,false),a.rounded(q,true));}
    private static Reason reason(Refusal failure){return failure.reason.equals("RATIONAL_BITS_EXHAUSTED")?Reason.RATIONAL_BITS_EXHAUSTED:Reason.GEOMETRY_UNRESOLVED;}
    private static final class Halt extends RuntimeException {
        final Reason reason;Halt(Reason reason,String detail){super(detail);this.reason=reason;}
    }
    private static final class Work {
        final long limit;long used;Work(long limit){if(limit<1)throw new IllegalArgumentException("Positive exact phase work required");this.limit=limit;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>limit-used)throw new Halt(Reason.WORK_EXHAUSTED,"Exact phase total work exhausted");used+=n;}
    }
}
