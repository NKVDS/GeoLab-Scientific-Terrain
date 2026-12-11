package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2DrySlabHistory;
import com.geolab.worldgen.v5.dag.S2BedrockLithologyField;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Locale;

/** Read directional receipts near a fixed horn, before any fine-grid projection. */
final class WallContactSurvey {
    private static final int M = CirqueWallHistory.SPACING;
    private static final int RADIUS = 4;
    private static final int WIDTH = 2 * RADIUS + 1;

    static void report(S2MacroPatchEngine engine, int x, int z, boolean compareLayers) {
        var id = engine.worldIdentity();
        var relief = engine.inheritedRelief();
        var lithology = engine.lithologyField();
        var valleys = new AntecedentValleyOperator(relief,lithology,id);
        int anchorX = Math.floorDiv(x + M/2,M), anchorZ = Math.floorDiv(z + M/2,M);
        for (int half : new int[]{96,128}) {
            int side = 2 * half + 1, nx = anchorX - half, nz = anchorZ - half;
            var original = SeededCirqueHistory.occupationStock(
                    SeededCirqueHistory.sample(relief,id,lithology,nx,nz,side,()->{},valleys),id);
            var plainAudit = new Pulses(half, side);
            var trialAudit = new Pulses(half, side);
            var plain = SeededCirqueHistory.evolveWithContact(original,id,lithology,nx,nz,()->{},null,plainAudit);
            var contact = new CirqueWallContact(original,nx,nz,relief,valleys,id.regionalMinY(),()->{});
            long[] restricted = new long[2];
            CirqueWallHistory.WallVisibility screen = (toe,wall,d,rock,ground)->{
                double limit = contact.maxExposedHeight(toe,wall,d,rock,ground);
                if (Double.isFinite(limit) && Math.max(Math.abs(wall%side-half), Math.abs(wall/side-half)) <= RADIUS)
                    restricted[limit == 0 ? 0 : 1]++;
                return limit;
            };
            var trial = SeededCirqueHistory.evolveWithContact(original,id,lithology,nx,nz,()->{},screen,trialAudit);
            CirqueWallContact.checkSolidBudget(original,plain);
            CirqueWallContact.checkSolidBudget(original,trial);
            double oldTotal = 0, newTotal = 0, strongest = 0;
            int rx = 0, rz = 0, toeX = 0, toeZ = 0, less = 0, more = 0;
            for(int j = half-RADIUS; j <= half+RADIUS; j++) for (int i = half-RADIUS; i <= half+RADIUS; i++) {
                int wall = j*side+i;
                double oldWall = 0, newWall = 0;
                for (int dz=-1; dz<=1; dz++) for (int dx=-1; dx<=1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int toe = wall - (dz * side + dx);
                    double a = plain.wallFromToe(toe,dx,dz), b = trial.wallFromToe(toe,dx,dz);
                    oldWall += a;
                    newWall += b;
                    if (a-b > 1e-9) less++;
                    if (b-a > 1e-9) more++;
                    if (a-b > strongest) {
                        strongest = a-b;
                        rx = (nx+i)*M; rz = (nz+j)*M;
                        toeX = rx-dx*M; toeZ = rz-dz*M;
                    }
                }
                if (Math.abs(oldWall-plain.wallCut()[wall]) > 1e-9 || Math.abs(newWall-trial.wallCut()[wall]) > 1e-9)
                    throw new AssertionError("Directional wall receipts do not reconcile");
                oldTotal += oldWall;
                newTotal += newWall;
            }
            System.out.printf(Locale.ROOT, "CONTACT_SOURCE seed=%d anchor=%d,%d window_half=%d support_nodes=%d "
                            + "screen_queries_full=%d partial=%d less_receipts=%d more_receipts=%d "
                            + "wall_solid_m3=%.5f->%.5f max_receipt_reduction_m=%.6f wall=%d,%d toe=%d,%d solid_closed=true%n",
                    id.seed(),anchorX*M,anchorZ*M,half,(2*RADIUS+1)*(2*RADIUS+1),restricted[0],restricted[1],less,more,
                    oldTotal*M*M,newTotal*M*M,strongest,rx,rz,toeX,toeZ);
            for (int pulse = 0; pulse < CirqueWallHistory.STAGES; pulse++)
                System.out.printf(Locale.ROOT,"CONTACT_PULSE half=%d pulse=%d cumulative_wall_m3=%.6f->%.6f%n",
                        half,pulse+1,plainAudit.volume[pulse],trialAudit.volume[pulse]);
            int strongestGain = reportLateGain(plainAudit,trialAudit,nx,nz,lithology,original.floor());
            if (compareLayers) {
                var before = new Pulses(half,side);
                var after = new Pulses(half,side);
                CirqueWallContact.checkSolidBudget(original,SeededCirqueHistory.evolveWallTrial(
                        original,id,lithology,nx,nz,()->{},null,before,true));
                CirqueWallContact.checkSolidBudget(original,SeededCirqueHistory.evolveWallTrial(
                        original,id,lithology,nx,nz,()->{},contact,after,true));
                System.out.printf(Locale.ROOT,"CONTACT_LAYERS half=%d local_wall_m3=%.6f->%.6f solid_closed=true%n",
                        half,before.volume[7],after.volume[7]);
                if (strongestGain >= 0)
                    System.out.printf(Locale.ROOT,"CONTACT_LAYERS_EDGE half=%d pulse=7 old_cut_m=%.9f->%.9f "
                                    + "layered_cut_m=%.9f->%.9f layered_request_m=%.9f->%.9f "
                                    + "layered_room_m=%.9f->%.9f%n",half,
                            plainAudit.seventh[strongestGain],trialAudit.seventh[strongestGain],
                            before.seventh[strongestGain],after.seventh[strongestGain],
                            before.layerRequest[strongestGain],after.layerRequest[strongestGain],
                            before.layerRoom[strongestGain],after.layerRoom[strongestGain]);
            }
        }
    }

    private static int reportLateGain(Pulses plain, Pulses trial, int nx, int nz,
                                       S2BedrockLithologyField lithology, double[] floor) {
        int k = 0;
        for (int i = 1; i < plain.seventh.length; i++)
            if (trial.seventh[i] - plain.seventh[i] > trial.seventh[k] - plain.seventh[k]) k=i;
        if (trial.seventh[k] <= plain.seventh[k]) {
            System.out.printf("CONTACT_LATE_GAIN half=%d pulse=7 no_positive_change=true%n",plain.centre);
            return -1;
        }
        int x = k/9 % WIDTH + plain.centre-RADIUS, z = k/9/WIDTH + plain.centre-RADIUS;
        int dx = k%3-1, dz = k%9/3-1;
        System.out.printf(Locale.ROOT,"CONTACT_LATE_GAIN half=%d pulse=7 wall=%d,%d toe=%d,%d "
                        + "wall_cut_m=%.9f->%.9f toe_end_ice_m=%.9f->%.9f toe_peak_ice_m=%.9f->%.9f "
                        + "toe_discharge_m=%.9f->%.9f meltout_debit_route=%b->%b "
                        + "wall_grade=%.9f->%.9f wall_cover_m=%.9f->%.9f reconstructed_safety=%.9f->%.9f "
                        + "face_exposure_m_year=%.9f->%.9f frost_exposure_m_year=%.9f->%.9f "
                        + "donor_request_m=%.9f->%.9f donor_depth_limited_m=%.9f->%.9f donor_stock_scale=%.9f->%.9f%n",
                plain.centre,(nx+x)*M,(nz+z)*M,(nx+x-dx)*M,(nz+z-dz)*M,
                plain.seventh[k],trial.seventh[k],plain.end[k],trial.end[k],plain.peak[k],trial.peak[k],
                plain.discharge[k],trial.discharge[k],plain.local(k),trial.local(k),
                plain.grade[k],trial.grade[k],plain.cover[k],trial.cover[k],
                plain.safety(k,(nx+x)*M,(nz+z)*M,lithology,floor),trial.safety(k,(nx+x)*M,(nz+z)*M,lithology,floor),
                plain.exposure[k],trial.exposure[k],plain.frost[k],trial.frost[k],
                plain.request[k/9],trial.request[k/9],plain.admitted[k/9],trial.admitted[k/9],plain.stock[k/9],trial.stock[k/9]);
        int toe = plain.source(k)-dz*plain.side-dx;
        for (var p : java.util.List.of(plain,trial)) {
            var limit = p.talus.get(toe);
            if (limit == null) continue;
            int wall = limit.wall();
            System.out.printf(Locale.ROOT,"CONTACT_TALUS half=%d scenario=%s controlling_wall=%d,%d "
                            + "relief_m=%.9f proposed_m=%.9f admitted_fraction=%.9f%n",
                    p.centre,p==plain?"plain":"screen",(nx+wall%p.side)*M,(nz+wall/p.side)*M,
                    limit.gap(),limit.request(),limit.fraction());
        }
        return k;
    }

    private record TalusLimit(int wall, double gap, double request, double fraction) {}

    private static final class Pulses implements CirqueWallHistory.IcePulseObserver {
        private final int centre, side;
        private final java.util.Map<Integer,TalusLimit> talus = new java.util.HashMap<>();
        private final double[] volume = new double[CirqueWallHistory.STAGES], seventh = new double[WIDTH*WIDTH*9],
                end = new double[seventh.length], peak = new double[seventh.length], discharge = new double[seventh.length],
                grade = new double[seventh.length], cover = new double[seventh.length], bed = new double[seventh.length],
                exposure = new double[seventh.length], frost = new double[seventh.length],
                layerRequest = new double[seventh.length], layerRoom = new double[seventh.length],
                request = new double[WIDTH*WIDTH], admitted = new double[request.length], stock = new double[request.length];

        Pulses(int centre,int side) { this.centre=centre; this.side=side; }

        private boolean local(int k) { return end[k] == 0 && peak[k] >= 1 && discharge[k] > 1e-9; }

        @Override public void localTalusLimit(int pulse, int toe, int wall, double gap, double requested, double admitted) {
            if (pulse == 6 && Math.abs(toe%side-centre) <= RADIUS+1 && Math.abs(toe/side-centre) <= RADIUS+1)
                talus.put(toe,new TalusLimit(wall,gap,requested,admitted));
        }

        @Override public void localTalusLayers(int pulse, int toe, double[] requests, double[] rooms, double[] accepted) {
            if (pulse != 6 || Math.abs(toe%side-centre)>RADIUS+1 || Math.abs(toe/side-centre)>RADIUS+1) return;
            for (int dz=-1; dz<=1; dz++) for (int dx=-1; dx<=1; dx++) {
                if (dx==0 && dz==0) continue;
                int x = toe%side+dx-centre+RADIUS, z = toe/side+dz-centre+RADIUS;
                if (x<0 || x>=WIDTH || z<0 || z>=WIDTH) continue;
                int d = direction(dx,dz), k = 9*(z*WIDTH+x)+3*(dz+1)+dx+1;
                layerRequest[k] = requests[d];
                layerRoom[k] = rooms[d];
                if (accepted[d]<0 || accepted[d]>requests[d]) throw new AssertionError("Invalid layered toe debit");
            }
        }

        private static int direction(int dx, int dz) {
            return ((int)Math.round(4 * Math.atan2(dz,dx) / Math.PI)) & 7;
        }

        private double safety(int k, int x, int z, S2BedrockLithologyField lithology, double[] floor) {
            var layer = lithology.fracturedColumn(x,z,bed[k]);
            double release = Math.min(layer.weakZoneThicknessMetres(),Math.max(0,bed[k]-floor[source(k)]));
            return S2DrySlabHistory.factorOfSafety(Math.max(0,grade[k]),release,layer.cohesionPa());
        }

        @Override public void observe(int pulse, double[] previousIce, CirqueIceTransport.Result ice) {
            if (pulse != 6) return;
            for (int k = 0; k < seventh.length; k++) {
                int dx = k%3-1, dz = k%9/3-1;
                if (dx == 0 && dz == 0) continue;
                int wall = source(k), toe = wall - (dz * side + dx);
                end[k] = ice.ice()[toe];
                peak[k] = ice.peakIce()[toe];
                var flows = ice.outgoing();
                discharge[k] = flows[4*toe] + flows[4*toe+1] + flows[4*toe+2] + flows[4*toe+3];
                bed[k] = ice.rockSurface()[wall];
                grade[k] = (bed[k]-ice.groundSurface()[toe]) / (M*Math.hypot(dx,dz));
                cover[k] = ice.groundSurface()[wall]-bed[k];
                int d = direction(dx,dz);
                exposure[k] = ice.exposedFaceMetreYears()[8*toe+d];
                frost[k] = ice.frostWeightedFaceMetreYears()[8*toe+d];
            }
        }

        @Override public void wallLimits(int pulse, double[] requested, double[] demand, double[] basal, double[] scale) {
            if (pulse != 6) return;
            for (int k = 0; k < request.length; k++) {
                int wall = source(9*k);
                request[k] = requested[wall];
                admitted[k] = demand[wall]-basal[wall];
                stock[k] = scale[wall];
            }
        }

        private int source(int k) {
            return (centre-RADIUS+k/9/WIDTH)*side + centre-RADIUS+k/9%WIDTH;
        }

        @Override public void afterRock(int pulse, CirqueWallHistory.Result result) {
            double sum = 0;
            for (int z = centre-RADIUS; z <= centre+RADIUS; z++) for (int x = centre-RADIUS; x <= centre+RADIUS; x++)
                sum += result.wallCut()[z*side+x];
            volume[pulse] = sum*M*M;
            if (pulse != 5 && pulse != 6) return;
            for (int k = 0; k < seventh.length; k++) {
                int dx = k%3-1, dz = k%9/3-1;
                if (dx == 0 && dz == 0) continue;
                double receipt = result.wallFromToe(source(k)-(dz*side+dx),dx,dz);
                seventh[k] = pulse == 5 ? receipt : receipt-seventh[k];
            }
        }
    }

    private WallContactSurvey() {}
}
