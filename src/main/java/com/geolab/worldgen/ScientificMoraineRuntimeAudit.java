package com.geolab.worldgen;

import com.geolab.GeoLab;
import com.geolab.worldgen.v3.MoraineObservation;
import com.geolab.worldgen.v3.ScientificTerrainV3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Opt-in caller supplies a disposable packaged server. Geometry is measured
 * from integer blocks; ancestry remains a model fact, not a vanilla block tag.
 * No terrain writes, no changed thresholds, no alternate seed or replacement
 * sample after a failed observation. This is NOT client visual acceptance. */
final class ScientificMoraineRuntimeAudit {
    private ScientificMoraineRuntimeAudit(){}
    static void run(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();var reader=new Reader(level,density);
        int bodies=0,lateral=0,margin=0,breached=0,unbreached=0,sequence=0;
        // Fixed 3x3 domain, identical to the first seed in the production test.
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++){
            var deposits=new HashMap<String,ScientificTerrainV3.Deposit>();
            for(var d:model.materials(rx,rz).deposits())deposits.put(d.id(),d);
            var intended=new HashMap<String,MoraineObservation.Observation>();
            for(var c:model.observeMoraines(rx,rz))intended.put(c.observation().id(),c.observation());
            var realized=new ArrayList<MoraineObservation.Observation>();
            for(var history:model.site(rx,rz).moraineHistories())for(var proposal:history.proposals()){
                var body=deposits.get(proposal.id());if(body==null)continue;
                var actual=MoraineObservation.observe(proposal,body,reader::at);bodies++;
                var expected=intended.get(proposal.id());
                require(expected!=null,"Missing planned observation "+proposal.id());
                require(actual.status()!=MoraineObservation.Status.BUDGET_EXHAUSTED,"Runtime moraine survey exhausted "+proposal.id());
                require(actual.visible()==expected.visible()&&actual.labels().equals(expected.labels()),
                        "Moraine voxel classification differs: id="+proposal.id()+" model="+expected+" blocks="+actual);
                realized.add(actual);
                if(!actual.visible())continue;
                if(actual.labels().contains("geolab:lateral_moraine"))lateral++;
                else {margin++;if(actual.breached())breached++;else unbreached++;}
                var target=model.targets(rx,rz).stream().filter(t->t.id().equals(actual.id())).findFirst().orElseThrow();
                var anchor=reader.at((int)Math.floor(target.x()),(int)Math.floor(target.z()));
                require(actual.id().equals(anchor.sourceId())&&anchor.thickness()>0&&!anchor.submerged(),
                        "Indexed moraine anchor lacks actual exposed parent till "+actual.id());
                GeoLab.LOGGER.info("GEOLAB_V3_MORAINE_BLOCK_SAMPLE id={} kind={} breached={} sections={} samples={} actual_height={}",
                        actual.id(),actual.kind(),actual.breached(),actual.visibleSections(),actual.samples(),actual.height());
            }
            Set<String> members=MoraineObservation.sequenceMembers(realized);
            require(members.equals(MoraineObservation.sequenceMembers(new ArrayList<>(intended.values()))),
                    "Moraine sequence did not survive voxel realization owner="+rx+","+rz);
            for(String id:members){
                require(model.targets(rx,rz).stream().anyMatch(t->t.id().equals(id)&&t.labels().contains("geolab:moraine_sequence")),
                        "Actual sequence member absent from index "+id);
                sequence++;
            }
        }
        require(lateral>0&&margin>0&&breached>0&&unbreached>0&&sequence>=2&&reader.voxels.size()>0,
                "Incomplete fixed-domain actual moraine coverage");
        GeoLab.LOGGER.info("GEOLAB_V3_MORAINE_GEOMETRY_OK bodies={} lateral={} margin={} breached={} unbreached_margin={} sequence_members={} columns={} till_voxels={} ancestry=model geometry=blocks client_tested=false",
                bodies,lateral,margin,breached,unbreached,sequence,reader.cache.size(),reader.voxels.size());
    }
    private record Cell(int x,int z){}
    private static final class Reader {
        final ServerLevel level;final HornPeakDensityFunction density;
        final Map<Cell,MoraineObservation.Surface> cache=new HashMap<>();
        final Set<BlockPos> voxels=new HashSet<>();
        Reader(ServerLevel level,HornPeakDensityFunction density){this.level=level;this.density=density;}
        MoraineObservation.Surface at(int x,int z){
            var key=new Cell(x,z);var old=cache.get(key);if(old!=null)return old;
            ScientificRuntimeAudit.retainAuditChunk(level,x,z);
            var sample=density.scientific().sample(x,z);int nominal=(int)Math.floor(sample.surface());
            int top=Integer.MIN_VALUE;
            // Scan real blocks, including a genuinely lowered passage support.
            // Planned fractional heights must never masquerade as measurements.
            for(int y=nominal+2;y>=-64;y--){
                var state=level.getBlockState(new BlockPos(x,y,z));
                if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){top=y;break;}
            }
            require(top!=Integer.MIN_VALUE&&top<=nominal,"Unexpected moraine substrate height at "+x+","+z+": "+top+" nominal="+nominal);
            final int measured=top;
            boolean opened=sample.passages().stream().anyMatch(p->nominal>=p.minY()&&nominal<=p.maxY());
            require(opened||top==nominal,"Missing generated moraine surface at "+x+","+z);
            String source=null;int thickness=0;
            for(var layer:sample.materials())if(layer.cover()==ScientificTerrainV3.Cover.TILL&&layer.maxY()==top&&!opened){
                for(int y=top;y>=layer.minY();y--){
                    var pos=new BlockPos(x,y,z);if(density.column(x,z).density(y)<=0)break;
                    var state=level.getBlockState(pos);
                    require(ScientificRuntimeAudit.tillMatches(level,pos,layer,state),"Wrong actual parent till recipe at "+pos+" actual="+state);
                    if(voxels.add(pos))ScientificRuntimeAudit.retainAuditMaterial(level,pos);
                    thickness++;
                }
                source=layer.sourceId();
            }
            var above=level.getBlockState(new BlockPos(x,measured+1,z));
            boolean submerged=!above.getFluidState().isEmpty()||above.is(Blocks.ICE);
            var result=new MoraineObservation.Surface(source,thickness,measured,submerged);cache.put(key,result);return result;
        }
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
