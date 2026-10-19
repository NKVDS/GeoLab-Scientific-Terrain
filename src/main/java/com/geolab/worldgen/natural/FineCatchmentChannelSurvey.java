package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Finite one-metre drainage observation. It does not certify a river or lake. */
public final class FineCatchmentChannelSurvey {
    public static final String VERSION="fine-d4-catchment-survey-v1";
    public static final int MAXIMUM_COLUMNS=16_384;
    private static final int SPACING=RegionalParentDrainage.SPACING;
    private static final int SQUARE=SPACING*SPACING;
    private static final int[][] D4={{-1,0},{0,-1},{0,1},{1,0}};

    @FunctionalInterface public interface Bed {double at(int x,int z);}
    /** A complete inherited 128 m rain account, never a newly estimated rain rate. */
    public record ParentCredit(int x,int z,double discharge,String upstreamFingerprint) {
        public ParentCredit {
            if(!Double.isFinite(discharge)||discharge<0||upstreamFingerprint==null||upstreamFingerprint.isBlank())
                throw new IllegalArgumentException("Invalid frozen parent credit");
        }
    }
    public enum End { CLOSED_MINIMUM, OPEN_BOUNDARY_UNKNOWN, FLAT_UNKNOWN }
    public record Terminus(int x,int z,End end,double discharge,int contributingColumns,
                           boolean boundaryContributor,String evidenceFingerprint) {}
    public record Share(ParentCredit credit,int observedColumns,double observedDischarge,double outsideDischarge) {}
    public record BankEvidence(int x,int z,int leftDistance,int rightDistance,double minimumRise) {}

    public static final class Result {
        private final StagedMetrePatch.Bounds bounds;
        private final double[] bed,local,accumulated;
        private final int[] receiver,contributing;
        private final boolean[] boundaryContributor;
        private final List<Terminus> termini;
        private final List<Share> shares;
        private final String fingerprint;
        private Result(StagedMetrePatch.Bounds b,double[] bed,double[] local,double[] accumulated,
                       int[] receiver,int[] contributing,boolean[] boundaryContributor,
                       List<Terminus> termini,List<Share> shares,String fingerprint) {
            this.bounds=b;this.bed=bed;this.local=local;this.accumulated=accumulated;
            this.receiver=receiver;this.contributing=contributing;this.boundaryContributor=boundaryContributor;
            this.termini=List.copyOf(termini);this.shares=List.copyOf(shares);this.fingerprint=fingerprint;
        }
        public StagedMetrePatch.Bounds bounds(){return bounds;}
        public List<Terminus> termini(){return termini;}
        public List<Share> shares(){return shares;}
        public String fingerprint(){return fingerprint;}
        public double bed(int x,int z){return bed[index(bounds,x,z)];}
        public double localDischarge(int x,int z){return local[index(bounds,x,z)];}
        public double accumulatedDischarge(int x,int z){return accumulated[index(bounds,x,z)];}
        public int contributingColumns(int x,int z){return contributing[index(bounds,x,z)];}
        public boolean boundaryContributor(int x,int z){return boundaryContributor[index(bounds,x,z)];}
        public Optional<int[]> receiver(int x,int z){int to=receiver[index(bounds,x,z)];return to<0?Optional.empty():Optional.of(new int[]{bounds.minX()+to%bounds.width(),bounds.minZ()+to/bounds.width()});}
        /** Necessary geometry only: Manning capacity, seasonal liquid state and ownership remain unproved. */
        public Optional<BankEvidence> banks(int x,int z,int maximumHalfWidth,double minimumRise) {
            if(maximumHalfWidth<1||!Double.isFinite(minimumRise)||minimumRise<=0)throw new IllegalArgumentException("Invalid bank survey");
            int i=index(bounds,x,z),to=receiver[i];if(to<0)return Optional.empty();
            int dx=(to%bounds.width())-(i%bounds.width()),dz=(to/bounds.width())-(i/bounds.width());
            int left=bank(x,z,-dz,dx,maximumHalfWidth,minimumRise,bed[i]);
            int right=bank(x,z,dz,-dx,maximumHalfWidth,minimumRise,bed[i]);
            return left>0&&right>0?Optional.of(new BankEvidence(x,z,left,right,minimumRise)):Optional.empty();
        }
        private int bank(int x,int z,int dx,int dz,int limit,double rise,double base) {
            for(int k=1;k<=limit;k++) {
                long xx=(long)x+k*dx,zz=(long)z+k*dz;
                if(xx<bounds.minX()||zz<bounds.minZ()||xx>=(long)bounds.minX()+bounds.width()
                        ||zz>=(long)bounds.minZ()+bounds.depth())return -1;
                if(bed[index(bounds,(int)xx,(int)zz)]>=base+rise)return k;
            }
            return -1;
        }
    }

    private FineCatchmentChannelSurvey() {}

    public static Result survey(StagedMetrePatch.Bounds bounds,Bed terrain,Collection<ParentCredit> input) {
        Objects.requireNonNull(bounds);Objects.requireNonNull(terrain);Objects.requireNonNull(input);
        long count=(long)bounds.width()*bounds.depth();
        if(bounds.width()<3||bounds.depth()<3||count>MAXIMUM_COLUMNS)
            throw new IllegalStateException("UNKNOWN: finite fine catchment support exceeds budget or has no interior");
        int n=(int)count;var credits=new TreeMap<Long,ParentCredit>();
        for(var c:input){Objects.requireNonNull(c);if(credits.putIfAbsent(key(c.x(),c.z()),c)!=null)throw new IllegalArgumentException("Duplicate parent rainfall owner");}
        var observed=new TreeMap<Long,Integer>();
        double[] bed=new double[n],local=new double[n],accumulated=new double[n];
        int[] receiver=new int[n],indegree=new int[n],contributing=new int[n];
        boolean[] boundaryContributor=new boolean[n],flat=new boolean[n];
        Arrays.fill(receiver,-1);
        MessageDigest digest=digest();put(digest,VERSION);put(digest,bounds.toString());
        for(int i=0;i<n;i++) {
            if((i&1023)==0)com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            int x=Math.addExact(bounds.minX(),i%bounds.width()),z=Math.addExact(bounds.minZ(),i/bounds.width());
            double h=terrain.at(x,z);if(!Double.isFinite(h))throw new IllegalArgumentException("Nonfinite final bed");
            bed[i]=h;put(digest,Double.toHexString(h));
            long owner=key(Math.floorDiv(x,SPACING),Math.floorDiv(z,SPACING));
            var c=credits.get(owner);if(c==null)throw new IllegalStateException("UNKNOWN: missing inherited parent rain credit at "+x+","+z);
            observed.merge(owner,1,Integer::sum);
            local[i]=c.discharge()/SQUARE;accumulated[i]=local[i];contributing[i]=1;
            boundaryContributor[i]=edge(bounds,i);
        }
        for(int i=0;i<n;i++) {
            if((i&1023)==0)com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            int x=i%bounds.width(),z=i/bounds.width();double lowest=bed[i];int to=-1;
            for(int[] d:D4) {
                int xx=x+d[0],zz=z+d[1];
                if(xx<0||zz<0||xx>=bounds.width()||zz>=bounds.depth())continue;
                int j=zz*bounds.width()+xx;
                if(bed[j]<lowest){lowest=bed[j];to=j;}
                if(bed[j]==bed[i])flat[i]=true;
            }
            receiver[i]=to;if(to>=0)indegree[to]++;
        }
        // Strict descent is acyclic. Kahn accumulation retains one owner per column.
        int[] queue=new int[n];int read=0,write=0;
        for(int i=0;i<n;i++)if(indegree[i]==0)queue[write++]=i;
        while(read<write) {
            if((read&1023)==0)com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            int i=queue[read++],to=receiver[i];
            if(to>=0) {
                accumulated[to]+=accumulated[i];contributing[to]=Math.addExact(contributing[to],contributing[i]);
                if(!Double.isFinite(accumulated[to]))throw new IllegalStateException("UNKNOWN: fine runoff exceeds finite range");
                boundaryContributor[to]|=boundaryContributor[i];
                if(--indegree[to]==0)queue[write++]=to;
            }
        }
        if(write!=n)throw new IllegalStateException("UNKNOWN: cyclic fine receiver graph");
        var shares=new ArrayList<Share>();
        for(var entry:credits.entrySet()) {
            int cells=observed.getOrDefault(entry.getKey(),0);
            if(cells==0)throw new IllegalArgumentException("Parent credit does not intersect survey support");
            var c=entry.getValue();double here=c.discharge()*cells/SQUARE;
            if(!Double.isFinite(here))throw new IllegalStateException("UNKNOWN: fine owner share exceeds finite range");
            shares.add(new Share(c,cells,here,c.discharge()-here));
            put(digest,c.x()+","+c.z()+":"+Double.toHexString(c.discharge())+":"+c.upstreamFingerprint()+":"+cells);
        }
        var fingerprint=HexFormat.of().formatHex(digest.digest());
        var termini=new ArrayList<Terminus>();
        for(int i=0;i<n;i++)if(receiver[i]<0) {
            int x=Math.addExact(bounds.minX(),i%bounds.width()),z=Math.addExact(bounds.minZ(),i/bounds.width());
            End end=edge(bounds,i)||boundaryContributor[i]?End.OPEN_BOUNDARY_UNKNOWN:flat[i]?End.FLAT_UNKNOWN:End.CLOSED_MINIMUM;
            termini.add(new Terminus(x,z,end,accumulated[i],contributing[i],boundaryContributor[i],
                    NaturalDigests.digest(fingerprint,x+","+z,end.name(),Double.toHexString(accumulated[i]))));
        }
        double inputRate=0,outputRate=0;for(var s:shares)inputRate+=s.observedDischarge();
        for(var t:termini)outputRate+=t.discharge();
        if(!Double.isFinite(inputRate)||!Double.isFinite(outputRate)
                ||Math.abs(inputRate-outputRate)>1e-10*Math.max(1,inputRate))throw new IllegalStateException("UNKNOWN: fine runoff balance");
        return new Result(bounds,bed,local,accumulated,receiver,contributing,boundaryContributor,termini,shares,fingerprint);
    }
    private static boolean edge(StagedMetrePatch.Bounds b,int i){int x=i%b.width(),z=i/b.width();return x==0||z==0||x==b.width()-1||z==b.depth()-1;}
    private static int index(StagedMetrePatch.Bounds b,int x,int z){long dx=(long)x-b.minX(),dz=(long)z-b.minZ();if(dx<0||dz<0||dx>=b.width()||dz>=b.depth())throw new IllegalArgumentException("Outside fine survey support");return (int)(dz*b.width()+dx);}
    private static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    private static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException ex){throw new AssertionError(ex);}}
    private static void put(MessageDigest digest,String text){byte[] bytes=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());digest.update(bytes);}
}
