// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.mainbatch;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.CatchmentRelief;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.AdjustmentDirective;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.Violation;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;

/** Inspect the realised contacts even when a generator omitted a boundary port. */
public final class V6FluvialGate {
    private V6FluvialGate() {}
    private static final int[] DX={-1,1,0,0},DZ={0,0,-1,1};

    @FunctionalInterface
    public interface Columns { V6ColumnProfile at(int x,int z); }

    private static Violation reject(V6ColumnProfile c,String code,String detail) {
        return new Violation(code,c.situationId(),c.worldX(),c.worldZ(),detail,AdjustmentDirective.FATAL_UNRECOVERABLE);
    }

    public static Violation inspect(V6ColumnProfile c,Columns nearby,CatchmentRelief frame) {
        int x=c.worldX(),z=c.worldZ();
        String id=c.situationId();
        if (id.endsWith("flood_plain")) {
            if (c.depositThicknessBlocks()==0 || c.depositType()!=ScientificDepositType.ALLUVIAL_SILT
                    || c.localSlopeTan()>=0.24 || c.iceThicknessBlocks()!=0 || c.hasSurfaceWater())
                return reject(c,"MC-06-FLOOD-SUBSTRATE","Floodplain lacks an exposed low-gradient sediment surface");
            var section=frame.at(x,z);
            if (section==null || !section.floor() || section.slope()>=0.29
                    || c.solidOrIceTopY()>V6WorldIdentity.toWorldY(section.gradeM()+Math.sqrt(section.radius())))
                return reject(c,"MC-06-FLOOD-REACH","Bench exceeds the receiving valley flood envelope");
        }
        if (c.plant()!=V6ColumnProfile.Plant.NONE && (c.groundCover()==V6ColumnProfile.Cover.NONE
                || c.snowBlocks()+c.snowLayers()>0 || c.localSlopeTan()>0.51 || c.iceThicknessBlocks()>0
                || id.endsWith("_horn") || id.endsWith("_arete")))
            return reject(c,"MC-06-PLANT-SUPPORT","Plant lacks exposed stable soil");
        if (!c.hasFlowingWater()) return null;
        // An artificial sill is distinguishable from a natural divide: the pre-deposit
        // bed is already at or below the receiving water on both sides.
        for (int d=0;d<4;d++) {
            var barrier=nearby.at(x+DX[d],z+DZ[d]);
            if (barrier.hasSurfaceWater() || barrier.iceThicknessBlocks()>0
                    || barrier.depositThicknessBlocks()<2 || barrier.solidOrIceTopY()<=c.waterSurfaceY()
                    || barrier.bedrockTopY()>=c.waterSurfaceY()
                    || !barrier.situationId().endsWith("flood_plain")) continue;
            var receiver=nearby.at(x+2*DX[d],z+2*DZ[d]);
            if (receiver.hasFlowingWater() && receiver.waterSurfaceY()<=c.waterSurfaceY()
                    && barrier.bedrockTopY()<=receiver.waterSurfaceY() && !receiver.situationId().equals(id))
                return reject(c,"MC-06-BLOCKED-RECEIVER","Deposited bench separates a downhill water contact");
        }
        return null;
    }

    // Use the realised water surfaces, independently of the planner's list
    // of ports. Flow can turn through a shared face or descend a single lip.
    public static boolean reaches(Columns columns,V6ColumnProfile donor,V6ColumnProfile receiver,int collar) {
        if (!donor.hasSurfaceWater() || !receiver.hasSurfaceWater()) return false;
        int x0=Math.min(donor.worldX(),receiver.worldX())-collar;
        int z0=Math.min(donor.worldZ(),receiver.worldZ())-collar;
        int x1=Math.max(donor.worldX(),receiver.worldX())+collar;
        int z1=Math.max(donor.worldZ(),receiver.worldZ())+collar;
        var seen=new HashSet<Long>();
        var next=new ArrayDeque<V6ColumnProfile>();
        next.add(donor);
        while (!next.isEmpty()) {
            var c=next.removeFirst();
            if (c.worldX()==receiver.worldX() && c.worldZ()==receiver.worldZ()) return true;
            for (int d=0;d<4;d++) {
                int x=c.worldX()+DX[d],z=c.worldZ()+DZ[d];
                if (x<x0 || x>x1 || z<z0 || z>z1) continue;
                long key=((long)x<<32) | (z & 0xffffffffL);
                if (seen.contains(key)) continue;
                var side=columns.at(x,z);
                if (!side.hasSurfaceWater()) { seen.add(key); continue; }
                int drop=c.waterSurfaceY()-side.waterSurfaceY();
                if (drop<0 || drop>1) continue;
                seen.add(key);
                next.addLast(side);
            }
        }
        return false;
    }

    public static Violation junction(Columns nearby,CatchmentRelief frame,CatchmentRelief.Inlet inlet) {
        var a=inlet.mouth();
        int approach=(int)Math.ceil(a.widthM()+inlet.width());
        int t=(int)Math.round(a.centre())+inlet.side()*approach;
        int s=(int)Math.round(inlet.station(approach));
        var donor=nearby.at(frame.x(s,t),frame.z(s,t));
        if (!donor.hasFlowingWater()) return null;
        int centre=(int)Math.round(a.centre());
        var target=nearby.at(frame.x(a.s(),centre),frame.z(a.s(),centre));
        if (target.iceThicknessBlocks()>0) return null;
        if (!reaches(nearby,donor,target,(int)Math.ceil(inlet.width())))
            return reject(donor,"MC-06-JUNCTION","An inlet cannot reach its receiving valley at "
                    +target.worldX()+","+target.worldZ());
        return null;
    }

    static void domain(FrozenSituationDomain domain,List<Violation> sink) {
        var landscape=RegionalLandscape.from(domain.fieldBus());
        if (landscape==null || landscape.relief()==null || !sink.isEmpty()) return;
        for (int i=0;i<FrozenSituationDomain.TOTAL_NODES;i++) {
            var c=domain.witnessColumnAtNode(i);
            var failure=inspect(c,domain::synthesizeColumnAt,landscape.relief());
            if (failure!=null) { sink.add(failure); return; }
        }
    }

    public static void chunk(FrozenSituationDomain domain,V6ColumnProfile[] columns) {
        int x0=columns[0].worldX(),z0=columns[0].worldZ();
        var landscape=RegionalLandscape.from(domain.fieldBus());
        if (landscape==null || landscape.relief()==null) return;
        var frame=landscape.relief();
        Columns adjacent=(x,z)->x>=x0 && x<x0+16 && z>=z0 && z<z0+16
                ? columns[(z-z0)*16+x-x0] : domain.synthesizeColumnAt(x,z);
        for (var c:columns) {
            var failure=inspect(c,adjacent,frame);
            // Check each mouth once in its owning chunk, even if neither
            // adjacent domain published a channel port.
            if (failure==null && c.hasSurfaceWater()) {
                int x=c.worldX(),z=c.worldZ();
                var p=frame.at(x,z);
                if (p!=null && p.inlet()!=null && p.inlet().mouth().s()==frame.station(x,z)
                        && Math.round(p.inlet().mouth().centre())==frame.transverse(x,z)) {
                    failure=junction(adjacent,frame,p.inlet());
                }
            }
            if (failure!=null) throw new IllegalStateException("V6 rejected river contact: "+failure);
        }
    }
}
