package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Checks whether both flanks of a fixed fine-grid ridge approach distinct eroding cirques. */
final class RidgeBasinSupport {
    private static final int M = CirqueWallHistory.SPACING;
    private static final int BASIN_RADIUS = CirqueSummitSources.WIDE_BASIN_RADIUS;
    private static final int SIDE = 2 * BASIN_RADIUS + 1;
    private static final double RECEIPT_REACH = 2 * M;

    static void report(S2MacroPatchEngine engine, int x, int y, int z, List<int[]> tracks, boolean layered) {
        for (var bearings : tracks)
            if (bearings.length != 22 || java.util.Arrays.stream(bearings).anyMatch(a -> a < 0 || a >= 360))
                throw new IllegalArgumentException("Expected 22 bearings for radii 16..100 m");
        var id = engine.worldIdentity();
        var relief = engine.inheritedRelief();
        var rock = engine.lithologyField();
        var valleys = new AntecedentValleyOperator(relief,rock,id);
        int gx = Math.floorDiv(x + M/2,M), gz = Math.floorDiv(z + M/2,M);
        int half = SeededCirqueHistory.historyHalo(id.model()) + BASIN_RADIUS;
        int nx = gx-half, nz = gz-half;
        var input = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(
                relief,id,rock,nx,nz,2*half+1,()->{},valleys),id);
        var result = layered ? SeededCirqueHistory.evolveWallTrial(input,id,rock,nx,nz,()->{},null,null,true)
                : SeededCirqueHistory.evolve(input,id,rock,nx,nz,()->{});
        CirqueWallContact.checkSolidBudget(input,result);
        var w = new SeededCirqueHistory.Window(nx,nz,input,result);
        var anchor = new CirquePeakAnchors.Anchor(gx,gz,x,z,y);
        Map<Integer,Group> groups = new LinkedHashMap<>();
        var probe = new CirqueSummitSources.BasinProbe();
        probe.receipt = r -> {
            var group = groups.computeIfAbsent(r.group(), ignored -> new Group());
            group.upstream.or(r.basin().upstream());
            group.outlets.add(r.basin().outlet());
            group.receipts.add(r);
        };
        var walls = CirqueSummitSources.finePeakFaces(w,anchor,probe,BASIN_RADIUS,CirqueSummitSources.RADIUS);
        if (groups.size() != walls.size()) throw new AssertionError("Audit changed the independent basin count");
        int minX = (gx-BASIN_RADIUS)*M, minZ = (gz-BASIN_RADIUS)*M;
        System.out.printf("RIDGE_BASIN seed=%d summit=%d,%d,%d layered=%b half=%d grid_m=%d groups=%d "
                        + "receipts=%d solid_closed=true%n",id.seed(),x,y,z,layered,half,M,groups.size(),probe.supportedFaces);
        groups.forEach((key,group)->{
            var outlets = group.outlets.stream().map(i->(minX+i%SIDE*M)+"/"+(minZ+i/SIDE*M)).toList();
            System.out.printf("RIDGE_BASIN_GROUP group=%d outlets=%s upstream_cells=%d nearby_walls=%d%n",
                    key,outlets,group.upstream.cardinality(),group.receipts.size());
        });
        for (var bearings : tracks) {
            System.out.printf("RIDGE_BASIN_TRACK start=%d end=%d%n",bearings[0],bearings[bearings.length-1]);
            for (int offset : new int[]{20,35,50}) reportSections(groups,bearings,offset,x,z,minX,minZ);
        }
    }

    private static void reportSections(Map<Integer,Group> groups, int[] bearings, int offset,
                                       int x, int z, int minX, int minZ) {
        int distinct = 0, phases = 0, run = 0, longest = 0, oldLeft = -1, oldRight = -1;
        for (int i=0; i<bearings.length; i++) {
            int r = 16+4*i, angle = bearings[i];
            var crest = at(x,z,r,angle);
            var left = at(x,z,r,angle-offset);
            var right = at(x,z,r,angle+offset);
            int a = owner(groups,(left.x-minX)/M,(left.z-minZ)/M);
            int b = owner(groups,(right.x-minX)/M,(right.z-minZ)/M);
            boolean split = a>=0 && b>=0 && a!=b;
            int aPhases = nearbyPhases(groups.get(a),crest,crest.x-x,crest.z-z,-1);
            int bPhases = nearbyPhases(groups.get(b),crest,crest.x-x,crest.z-z,1);
            int overlap = split ? aPhases & bPhases : 0;
            if (split) distinct++;
            if (overlap!=0) {
                phases++;
                run = a==oldLeft && b==oldRight ? run+1 : 1;
                longest = Math.max(longest,run);
            } else run = 0;
            oldLeft = a;
            oldRight = b;
            if (offset==20)
                System.out.printf(Locale.ROOT,"RIDGE_BASIN_CROSS radius=%d angle=%d left=%d right=%d "
                                + "left_phase=%02x right_phase=%02x shared_distinct=%02x%n",
                        r,angle,a,b,aPhases,bPhases,overlap);
        }
        System.out.printf("RIDGE_BASIN_SUMMARY flank_degrees=%d sections=%d distinct=%d common_phase=%d longest_pair=%d%n",
                offset,bearings.length,distinct,phases,longest);
    }

    private static int owner(Map<Integer,Group> groups, double x, double z) {
        int gx = (int)Math.floor(x), gz = (int)Math.floor(z);
        if (gx<0 || gz<0 || gx+1>=SIDE || gz+1>=SIDE) return -1;
        double fx = x-gx, fz = z-gz;
        int owner = -1;
        for (var entry : groups.entrySet()) {
            double weight = 0;
            for (int dz=0; dz<=1; dz++) for (int dx=0; dx<=1; dx++)
                if (entry.getValue().upstream.get((gz+dz)*SIDE+gx+dx))
                    weight += (dx==0 ? 1-fx : fx) * (dz==0 ? 1-fz : fz);
            if (weight<=.5) continue;
            if (owner>=0) return -1; // Overlapping or tied catchments do not resolve a flank.
            owner = entry.getKey();
        }
        return owner;
    }

    private static int nearbyPhases(Group group, Point crest, double east, double south, int side) {
        if (group==null) return 0;
        int phases = 0;
        for (var r : group.receipts) {
            var w = r.wall();
            if (side*(east*(w.toeZ()-crest.z)-south*(w.toeX()-crest.x)) <= 0) continue;
            if (Math.hypot(w.wallX()-crest.x,w.wallZ()-crest.z)<=RECEIPT_REACH)
                phases |= r.phases();
        }
        return phases;
    }

    static void verify() {
        var west = new Group();
        var east = new Group();
        west.upstream.set(0);
        west.upstream.set(SIDE);
        east.upstream.set(1);
        east.upstream.set(SIDE+1);
        var groups = Map.of(1,west,2,east);
        if (owner(groups,.25,.25)!=1 || owner(groups,.75,.25)!=2 || owner(groups,.5,.25)!=-1)
            throw new AssertionError("Basin crossing should distinguish both sides and leave the tie unresolved");
        east.upstream.or(west.upstream);
        if (owner(groups,.25,.25)!=-1) throw new AssertionError("Overlapping basins cannot prove a divide");
        var crest = new Point(0,0);
        west.receipts.add(new CirqueSummitSources.BasinReceipt(1,
                new CirqueSummitSources.Wall(-24,0,0,0,1,0),null,5));
        west.receipts.add(new CirqueSummitSources.BasinReceipt(1,
                new CirqueSummitSources.Wall(-72,0,-72,0,1,0),null,8));
        if (nearbyPhases(west,crest,0,-1,-1)!=5 || nearbyPhases(west,crest,0,-1,1)!=0)
            throw new AssertionError("Distant or opposite-face receipts must not support this cross section");
        System.out.println("RIDGE_BASIN_CONTROLS_OK split=true tie=true overlap=true sided=true distant_rejected=true");
    }

    private static Point at(int x, int z, int r, int angle) {
        double a = Math.toRadians(angle);
        return new Point(x+r*Math.sin(a),z-r*Math.cos(a));
    }

    private static final class Group {
        final BitSet upstream = new BitSet(SIDE*SIDE);
        final TreeSet<Integer> outlets = new TreeSet<>();
        final List<CirqueSummitSources.BasinReceipt> receipts = new ArrayList<>();
    }
    private record Point(double x, double z) {}
    private RidgeBasinSupport() {}
}
