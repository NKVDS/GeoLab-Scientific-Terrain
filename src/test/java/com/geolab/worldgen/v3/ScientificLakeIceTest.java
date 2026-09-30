package com.geolab.worldgen.v3;

import java.util.EnumMap;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/** Real plans, active water routes and final column consumers; not just an
 * idealized frozen square. No Minecraft dependency or weather simulation. */
public final class ScientificLakeIceTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        long seed=19870423;
        var model=new ScientificTerrainV3(seed,"typical_landscape",new FiveScaleAtlas(seed,new Grid(-2,-2,5,5,WORLD_CELL)));
        var modes=new EnumMap<LakeIcePlan.Mode,Integer>(LakeIcePlan.Mode.class);
        int lakes=0,planned=0,visible=0,masked=0,activeRoutes=0,indexed=0;boolean preview=false;
        var observedKinds=new java.util.HashSet<IcePatchObservation.Kind>();
        for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++)for(var lake:model.lakes(rx,rz)) {
            lakes++;var snapshot=lake.icePlan().snapshot();modes.merge(snapshot.mode(),1,Integer::sum);
            check(snapshot.count()<=Math.floor(lake.wetCells()*.08),"production coverage remains sparse");
            for(var p:lake.iceCells()) {
                planned++;
                check(lake.contains(p.x(),p.z()),"planned ice on own realized lake");
                check(!lake.iceProtected(p.x(),p.z()),"own active routes remain open");
                var sample=model.sample(p.x(),p.z());
                check(sample.wet(),"ice material never appears on a dry column");
                if(sample.waterLevel()==lake.level()&&sample.ice())visible++;else masked++;
                check(sample.surface()==model.dryHeight(p.x(),p.z()),"ice plan never changes dry host");
                if(sample.ice())check(sample.snowLayers()==0,"wet ice cell is not an unbudgeted snow sink");
            }
            if(lake.surfaceOutflow()>0) {
                activeRoutes++;
                for(var p:lake.outletPath())if(lake.contains(p.x(),p.z())) {
                    check(lake.iceProtected(p.x(),p.z())&&!lake.containsIce(p.x(),p.z()),"surface outlet protected in compiled footprint");
                    var actual=model.sample(p.x(),p.z());
                    if(actual.waterLevel()==lake.level())check(!actual.ice(),"equal-level overlapping ice cannot override protected route");
                }
            }
            if(lake.underground()!=null&&lake.underground().wet()) {
                var p=lake.fractures().source();
                check(lake.iceProtected(p.x(),p.z())&&!lake.containsIce(p.x(),p.z()),"active recharge inlet stays open");
            }
            if(snapshot.count()>0) {
                var observed=model.observeLakeIce(lake);
                check(observed.visible(),"fixture's actual composed ice component has a complete observable boundary");
                observedKinds.add(observed.kind());
                var target=model.targets(rx,rz).stream().filter(t->t.id().equals(lake.id()+"/ice")).findFirst().orElseThrow();
                check(target.labels().contains("geolab:lake_ice"),"generic ice target is actually indexed");
                check(target.labels().contains(observed.kind()==IcePatchObservation.Kind.SHORE_ICE?"geolab:shore_ice":"geolab:lake_ice_patch"),"variant label follows final component observation");
                check(target.x()==observed.x()&&target.z()==observed.z()&&model.sample(observed.x(),observed.z()).ice(),"index anchored on final visible ice");indexed++;
            }
            if(!preview&&snapshot.count()>0&&System.getProperty("geolab.icePreview")!=null) {
                writePreview(model,lake,System.getProperty("geolab.icePreview"));preview=true;
            }
        }
        check(planned>0&&visible>0&&activeRoutes>0,"real generation exercises ice and protected flowing water");
        check(modes.getOrDefault(LakeIcePlan.Mode.OPEN_WATER,0)>0,"open-water counterexample exists");
        check(observedKinds.size()==2,"both measured ice target variants exercised");
        System.out.printf("SCIENTIFIC_LAKE_ICE_TEST_OK checks=%d lakes=%d modes=%s planned=%d visible=%d masked=%d active_routes=%d indexed=%d observed=%s%n",checks,lakes,modes,planned,visible,masked,activeRoutes,indexed,observedKinds);
    }
    private static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private static void writePreview(ScientificTerrainV3 model,ScientificTerrainV3.Lake lake,String path)throws Exception {
        int radius=75,size=151,scale=3;var image=new java.awt.image.BufferedImage(510,535,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,510,535);
        int cx=(int)Math.round(lake.x()),cz=(int)Math.round(lake.z());
        for(int dz=-radius;dz<=radius;dz++)for(int dx=-radius;dx<=radius;dx++) {
            int x=cx+dx,z=cz+dz;var actual=model.sample(x,z);
            int shade=(int)Math.clamp(135+4*(actual.surface()-lake.level()),40,215);
            g.setColor(new java.awt.Color(shade,shade,shade));
            if(actual.wet())g.setColor(new java.awt.Color(40,105,160));
            if(lake.contains(x,z)&&lake.iceProtected(x,z))g.setColor(new java.awt.Color(20,170,165));
            if(actual.ice())g.setColor(new java.awt.Color(215,243,255));
            g.fillRect(25+(dx+radius)*scale,40+(dz+radius)*scale,scale,scale);
        }
        g.setColor(java.awt.Color.BLACK);g.drawString("Production ice snapshot: "+lake.icePlan().snapshot().mode(),20,22);
        g.drawString("Blue=water, pale=ice, teal=protected water route",20,510);
        g.drawString("Not a Minecraft screenshot; "+lake.id(),20,529);g.dispose();
        javax.imageio.ImageIO.write(image,"png",new java.io.File(path));
    }
}
