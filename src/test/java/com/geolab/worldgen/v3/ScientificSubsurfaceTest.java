package com.geolab.worldgen.v3;

import java.util.EnumMap;
import java.util.Map;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Integration: pure network fixtures alone do not prove the terrain consumes a route. */
public final class ScientificSubsurfaceTest {
    public static void main(String[] args){
        ScientificTerrainV3 model=new ScientificTerrainV3(19870423,"typical_landscape",new FiveScaleAtlas(19870423,new Grid(-2,-2,5,5,WORLD_CELL)));
        Map<StaticFractureNetwork.Status,Integer> states=new EnumMap<>(StaticFractureNetwork.Status.class);
        int absent=0,wet=0,dry=0,voxels=0,assertions=0,wideWet=0,maxPorts=0,seamCells=0;boolean preview=false;
        // Directional floor excavation can legitimately move a local spring.
        // Keep the dry-network assertion while checking a broader fixed region.
        for(int z=-2;z<=2;z++)for(int x=-2;x<=2;x++)for(var lake:model.lakes(x,z)){
            double realizedFlux=lake.underground()==null?0:lake.underground().flux();
            if(Math.abs(realizedFlux-lake.groundOutflow())>1e-7)throw new AssertionError("Any accepted/dry/absent route must match basin groundwater debit");
            assertions++;
            if(lake.fractures()==null){absent++;continue;}
            states.merge(lake.fractures().status(),1,Integer::sum);
            var net=lake.underground();if(net==null)continue;
            if(net.wet())wet++;else dry++;
            var geometry=lake.fractures();
            seamCells+=geometry.aperturePlan().additions().size();
            maxPorts=Math.max(maxPorts,geometry.springs().size());
            if(net.wet()&&geometry.springs().size()>1) {
                wideWet++;
                if(!preview&&System.getProperty("geolab.springPreview")!=null) {
                    writePreview(model,geometry,System.getProperty("geolab.springPreview"));preview=true;
                }
            }
            double portConductance=0;
            for(var port:geometry.springs()) {
                if(port.y()!=(int)Math.floor(model.dryHeight(port.x(),port.z()))+1)throw new AssertionError("Outlet not on measured host");
                if(!net.voxels().containsKey(port))throw new AssertionError("Declared outlet missing from filled geometry");
                if(port.y()!=geometry.spring().y())throw new AssertionError("Different receiving elevations incorrectly merged");
                portConductance+=geometry.outletConductance(port);assertions+=3;
            }
            if(Math.abs(portConductance-geometry.conductance())>1e-7)throw new AssertionError("Shared source does not equal all outlet fluxes");
            for(var entry:net.voxels().entrySet()){
                var v=entry.getKey();var column=model.sample(v.x(),v.z());
                assertions++;
                if(column.passages().stream().noneMatch(s->s.minY()<=v.y()&&s.maxY()>=v.y()&&s.fill()==entry.getValue()))
                    throw new AssertionError("Compiled subsurface voxel not consumed at "+v);
                assertions++;
                if(column.surface()!=model.dryHeight(v.x(),v.z()))throw new AssertionError("Network built a surface roof/dam");
                voxels++;
            }
            if(net.flux()>lake.recharge()+1e-7)throw new AssertionError("Groundwater exceeds supply");
            if(net.wet()&&Math.abs(net.flux()-lake.groundOutflow())>1e-7)throw new AssertionError("Network and basin disagree on groundwater budget");
            if(lake.state()!=StaticBasinSolver.State.UNRESOLVED_BOUNDARY&&Math.abs(lake.groundOutflow()+lake.surfaceOutflow()-lake.recharge())>1e-7)throw new AssertionError("Surface plus groundwater does not equal source");
        }
        System.out.printf("SCIENTIFIC_SUBSURFACE_COVERAGE assertions=%d states=%s absent=%d wet=%d dry=%d voxels=%d wide_wet=%d max_ports=%d seam_cells=%d%n",assertions,states,absent,wet,dry,voxels,wideWet,maxPorts,seamCells);
        if(wet==0||voxels==0)throw new AssertionError("Integration has no generated wet network; standalone path test cannot replace this gate");
        if(dry==0)throw new AssertionError("Dry fracture counterexample not realized");
        if(wideWet==0)throw new AssertionError("No actual broad wet spring; a unit fixture cannot establish production widening");
        if(seamCells==0)throw new AssertionError("No actual variable-aperture seams");
        System.out.println("SCIENTIFIC_SUBSURFACE_TEST_OK");
    }

    /** Local mouth map and strike-aligned section from production geometry. */
    private static void writePreview(ScientificTerrainV3 model,StaticFractureNetwork.Geometry net,String path) {
        var image=new java.awt.image.BufferedImage(920,480,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,920,480);
        var origin=net.spring();int step=24,range=7;
        for(int dz=-range;dz<=range;dz++)for(int dx=-range;dx<=range;dx++) {
            int x=origin.x()+dx,z=origin.z()+dz;
            double h=model.dryHeight(x,z);int shade=(int)Math.clamp(130+18*(h-origin.y()),35,220);
            g.setColor(new java.awt.Color(shade,shade,shade));g.fillRect(20+(dx+range)*step,50+(dz+range)*step,step-1,step-1);
            if(net.springs().stream().anyMatch(p->p.x()==x&&p.z()==z)) {
                g.setColor(new java.awt.Color(35,145,215));g.fillRect(20+(dx+range)*step,50+(dz+range)*step,step-1,step-1);
            }
        }
        // X/Y section through the anchor, looking along Z. It deliberately
        // does not project all depths into a falsely connected single slice.
        for(int dx=-range;dx<=range;dx++)for(int dy=-8;dy<=5;dy++) {
            int x=origin.x()+dx,y=origin.y()+dy,z=origin.z();
            boolean rock=y<=Math.floor(model.dryHeight(x,z));
            g.setColor(rock?new java.awt.Color(110,105,98):new java.awt.Color(235,243,247));
            if(net.voxels().contains(new StaticFractureNetwork.Voxel(x,y,z)))g.setColor(new java.awt.Color(35,145,215));
            g.fillRect(470+(dx+range)*step,60+(5-dy)*step,step-1,step-1);
        }
        g.setColor(java.awt.Color.BLACK);g.drawString("Plan: measured ground (gray), receiving cells (blue)",20,25);
        g.drawString("Anchor X/Y slice: host + actual carved cells",470,25);
        g.drawString("Production geometry diagnostic, NOT Minecraft screenshot. Ports="+net.springs().size()+", head="+net.receivingHead(),20,437);
        g.drawString(net.id(),20,458);g.dispose();
        try{javax.imageio.ImageIO.write(image,"png",new java.io.File(path));}catch(java.io.IOException e){throw new RuntimeException(e);}
    }
}
