package com.geolab.worldgen;

import com.geolab.GeoLab;
import com.geolab.GeoLabCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in packaged-JAR regression on a disposable world, never a player's save. */
public final class ShortOutletRuntimeAudit {
    private static MinecraftServer active;
    private static boolean passed;
    private static int ticks;
    private ShortOutletRuntimeAudit(){}
    public static void onStarted(ServerStartedEvent event){
        var server=event.getServer();
        if(!server.getWorldData().getLevelName().startsWith("geolab-short-outlet-validation-")){
            GeoLab.LOGGER.error("GEOLAB_SHORT_OUTLET_REFUSED not_an_isolated_world=true");return;
        }
        active=server;passed=false;ticks=0;
        try{
            String source=GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toString();
            require(source.contains(".jar"),"Requires packaged JAR");
            GeoLab.LOGGER.info("GEOLAB_SHORT_OUTLET_CODE_SOURCE {}",source);
            int profiles=0,chunks=0;
            for(var level:server.getAllLevels()){
                var density=GeoLabCommands.density(level);
                if(density==null||density.scientific()==null)continue;
                var model=density.scientific();
                require(level.getSeed()==-831572445785207772L&&model.seed()==level.getSeed(),"Wrong regression seed");
                var site=model.site(1,-1);
                var cut=site.cuts().stream().filter(c->c.id().equals("geolab:site/1/-1/cut/0")).findFirst().orElseThrow();
                var outlet=site.outlets().stream().filter(o->o.x0()==cut.x()&&o.z0()==cut.z()).findFirst().orElseThrow();
                double span=Math.hypot(outlet.x1()-outlet.x0(),outlet.z1()-outlet.z0());
                require(Math.abs(span-.711295306974)<1e-9,"Not the original unsupported route");
                require(model.overdeepenings(1,-1).basins().stream().noneMatch(b->b.shape().parent().id().equals(cut.id())),"Unsupported excavation emitted");
                int x=(int)Math.round(cut.x()),z=(int)Math.round(cut.z());
                int cx=Math.floorDiv(x,16),cz=Math.floorDiv(z,16);
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                    level.getChunk(cx+dx,cz+dz);chunks++;
                }
                require(level.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK),"Missing realized surface feature");
                int support=model.solidSurface(x,z).supportY();
                var block=level.getBlockState(new BlockPos(x,support,z));
                require(!block.isAir()&&block.getFluidState().isEmpty(),"Missing ordinary solid host");
                profiles++;
                GeoLab.LOGGER.info("GEOLAB_SHORT_OUTLET_PROFILE_OK profile={} seed={} owner=1,-1 span={} chunks=9 x={} z={} support={}",model.profile(),model.seed(),span,x,z,support);
            }
            require(profiles==6&&chunks==54,"All six profiles and 54 requested chunks required");
            passed=true;
        }catch(Throwable failure){
            GeoLab.LOGGER.error("GEOLAB_SHORT_OUTLET_FAILED",failure);
        }
    }
    public static void onTick(ServerTickEvent.Post event){
        if(event.getServer()!=active||++ticks<40)return;
        GeoLab.LOGGER.info("GEOLAB_SHORT_OUTLET_COMPLETE success={} ticks={} client_tested=false",passed,ticks);
        active=null;event.getServer().halt(false);
    }
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
}
