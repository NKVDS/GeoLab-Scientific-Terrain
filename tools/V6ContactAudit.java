// SPDX-License-Identifier: AGPL-3.0-only
import com.geolab.worldgen.v6.core.*;
import com.geolab.worldgen.v6.mainbatch.V6FluvialGate;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.CatchmentRelief;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.spi.*;

import java.util.*;

/** Trace actual wet voxel faces, including sections with no reported connection. */
public final class V6ContactAudit {
    private static final V6ModuleRegistry MODULES=new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    private final V6PipelineEngine engine;
    private final CatchmentRelief frame;
    private final CatchmentRelief.Lobe fold;
    private int failures;

    private V6ContactAudit(long seed) {
        var spec=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,
                "Do",45,"Im-A","f","DEEPLY_INCISED_RANGE");
        engine=new V6PipelineEngine(spec.resolveIdentity(seed,MODULES,18),MODULES);
        frame=RegionalLandscape.from(engine.fieldBusForBlock(0,0)).relief();
        fold=frame.foldAt(0,0);
    }

    private record Cell(int ground,int water,boolean wet,boolean ice) {
        static Cell read(V6ColumnProfile c) {
            return new Cell(c.solidOrIceTopY(),c.waterSurfaceY(),c.hasSurfaceWater(),c.iceThicknessBlocks()>0);
        }
        boolean spills(Cell other) {
            return other!=null && wet && !other.wet && water>other.ground;
        }
        boolean receives(Cell other) {
            return other!=null && wet && other.wet && water<=other.water && water>=other.water-1;
        }
    }

    private void survey(CatchmentRelief.Inlet j,int start,int end) {
        int direction=Integer.compare(end,start);
        int rows=0, active=0, edges=0, issues=0, ice=0, breaks=0, prior=0, first=-1;
        int unexplained=0;
        int offset=0;
        Cell[] previous=null;
        boolean[] priorPath=null;
        Set<Integer> widths=new TreeSet<>();
        for (int v=start;;v+=direction) {
            int middle=(int)Math.round(j==null ? frame.centre(fold,v) : j.station(v));
            int half=(int)Math.ceil(j==null ? frame.axis(fold,v).widthM() : j.width())+2;
            int left=middle-half;
            Cell[] row=new Cell[2*half+1];
            boolean[] path=new boolean[row.length];
            int water=0;
            boolean frozen=false;
            for (int k=0;k<row.length;k++) {
                int s=j==null ? v : left+k;
                int t=j==null ? left+k : (int)Math.round(j.mouth().centre()+j.side()*v);
                var c=engine.projectColumn(frame.x(s,t),frame.z(s,t));
                Cell q=row[k]=Cell.read(c);
                int i=left+k-offset;
                Cell upstream=previous!=null && i>=0 && i<previous.length ? previous[i] : null;
                if (q.wet) {
                    water++;
                    path[k]=prior==0 || q.receives(upstream) && priorPath[i];
                }
                if (q.ice) frozen=true;
                Cell side=k>0 ? row[k-1] : null;
                if (q.spills(side) || q.spills(upstream) || side!=null && side.spills(q)
                        || upstream!=null && upstream.spills(q)) {
                    if (++issues<5) System.out.printf("BANK %d,%d %s%n",c.worldX(),c.worldZ(),c.situationId());
                }
            }
            for (int i=1;i<row.length;i++) path[i]|=path[i-1] && row[i].receives(row[i-1]);
            for (int i=row.length-2;i>=0;i--) path[i]|=path[i+1] && row[i].receives(row[i+1]);
            boolean linked=false;
            for (boolean b:path) linked|=b;
            if (water>0) {
                if (first<0) first=rows;
                active++;
                widths.add(water);
                if (prior>0 && !linked) {
                    if (++breaks<5) System.out.printf("BROKEN station=%d centre=%d%n",v,middle);
                    for (int k=0;k<row.length;k++) path[k]=row[k].wet;
                }
            } else if (frozen) ice++;
            if (water==0 && prior>0) {
                edges++;
                if (!frozen) {
                    unexplained++;
                    System.out.printf("UNEXPLAINED station=%d centre=%d%n",v,middle);
                }
            }
            prior=water;
            previous=row;
            priorPath=path;
            offset=left;
            rows++;
            if (v==end) break;
        }
        System.out.printf("path=%s sections=%d wet=%d head=%d widths=%d dryAfterWater=%d ice=%d lostLinks=%d bank=%d%n",
                j==null ? "axis" : j.mouth().s(),rows,active,first,widths.size(),edges,ice,breaks,issues);
        failures+=issues+breaks;
        failures+=unexplained;
        if (engine.identity().worldSeed()==-5468045178781649767L && edges>0) failures++;
        if (active==0) failures++;
    }

    private void run(boolean longSurvey) {
        var a=frame.axis(fold,0);
        if (longSurvey) survey(null,a.divide(),a.low());
        int count=0;
        for (int s=Math.min(a.low(),a.divide());s<=Math.max(a.low(),a.divide());s=frame.saddle(fold,s).right()) {
            var inlet=frame.inlet(fold,s);
            if (inlet==null) continue;
            var failure=V6FluvialGate.junction(engine::projectColumn,frame,inlet);
            if (failure!=null) {
                System.out.println("MOUTH "+failure);
                failures++;
            }
            count++;
            if (longSurvey) survey(inlet,(int)Math.ceil(inlet.reach()),0);
        }
        System.out.printf("seed=%d inlets=%d issues=%d%n",engine.identity().worldSeed(),count,failures);
    }

    public static void main(String[] args) {
        int issues=0;
        long[] seeds=args.length==0 ? new long[]{-5468045178781649767L} :
                Arrays.stream(args).mapToLong(Long::parseLong).toArray();
        for (long seed:seeds) {
            var audit=new V6ContactAudit(seed);
            audit.run(seeds.length==1);
            issues+=audit.failures;
        }
        if (issues>0) throw new AssertionError("Contact failures="+issues);
        System.out.println("CONTACT_AUDIT_OK");
    }
}
