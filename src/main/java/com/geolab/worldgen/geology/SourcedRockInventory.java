package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.*;

/** Measured removed voxel intervals, with original pore space excluded from particle stock.
 * Fractions below one cubic metre remain a named unallocated reserve, never rounded up. */
public final class SourcedRockInventory {
    public record Endmember(GeologicalMaterial rock,double solidM3,double massKg) {}
    private final String patchFingerprint,geologyFingerprint,fingerprint;
    private final List<Endmember> components;
    private final long removedVoxels,creditedSolidM3;
    private final double solidM3,massKg;
    private SourcedRockInventory(StagedMetrePatch patch,GeologicalField field,List<Endmember> members,long voxels,long credit){
        patchFingerprint=patch.witness().patchFingerprint();geologyFingerprint=field.fingerprint();components=List.copyOf(members);removedVoxels=voxels;
        solidM3=members.stream().mapToDouble(Endmember::solidM3).sum();massKg=members.stream().mapToDouble(Endmember::massKg).sum();
        creditedSolidM3=credit;fingerprint=GeologicalHistory.digest("removed-geological-particles-v2",patchFingerprint,geologyFingerprint,members.toString(),Long.toString(voxels),Long.toString(credit));
    }
    public static Optional<SourcedRockInventory> measure(StagedMetrePatch patch){
        var geology=patch.lineage().flatMap(l->l.environment().geology());if(geology.isEmpty())return Optional.empty();
        var field=geology.get();var b=patch.bounds();
        var lineage=patch.lineage().orElseThrow();
        boolean ancient=lineage.current().stage()==com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_EROSION||lineage.nodes().stream().anyMatch(node->lineage.current().parents().contains(node.id())&&node.stage()==com.geolab.worldgen.metre.MetreGenerationEvents.Stage.GLACIAL_EROSION);var solids=new TreeMap<String,Double>();var masses=new TreeMap<String,Double>();var rocks=new TreeMap<String,GeologicalMaterial>();long voxels=0;
        var exactSolid=java.math.BigDecimal.ZERO;
        for(int z=b.minZ();z<(long)b.minZ()+b.depth();z++)for(int x=b.minX();x<(long)b.minX()+b.width();x++){
            int low=Math.addExact((int)Math.floor(patch.stagedHeight(x,z)),1),high=(int)Math.floor(patch.stagedHostHeight(x,z));if(low>high)continue;
            for(var span:ancient?field.columnBeforeExposure(x,z,low,high):field.column(x,z,low,high)){
                long count=(long)span.maxY()-span.minY()+1;voxels=Math.addExact(voxels,count);var rock=span.material();double solid=count*(1-rock.properties().porosity());
                exactSolid=exactSolid.add(java.math.BigDecimal.valueOf(count).multiply(java.math.BigDecimal.ONE.subtract(java.math.BigDecimal.valueOf(rock.properties().porosity()))));
                // Structure orientation varies continuously; the original unit/alteration identifies composition.
                String key=rock.unitId()+"/"+rock.alteration();rocks.putIfAbsent(key,rock);solids.merge(key,solid,Double::sum);masses.merge(key,solid*rock.properties().grainDensityKgM3(),Double::sum);
            }
        }
        if(voxels!=patch.witness().removedCubicMetres())throw new IllegalArgumentException("Geological source differs from removed voxels");
        var members=new ArrayList<Endmember>();for(var e:solids.entrySet())members.add(new Endmember(rocks.get(e.getKey()),e.getValue(),masses.get(e.getKey())));
        return Optional.of(new SourcedRockInventory(patch,field,members,voxels,exactSolid.setScale(0,java.math.RoundingMode.FLOOR).longValueExact()));
    }
    public String patchFingerprint(){return patchFingerprint;}public String geologyFingerprint(){return geologyFingerprint;}public String fingerprint(){return fingerprint;}
    public List<Endmember> components(){return components;}public long removedVoxels(){return removedVoxels;}public long creditedSolidM3(){return creditedSolidM3;}
    public double solidM3(){return solidM3;}public double massKg(){return massKg;}public double reserveSolidM3(){return solidM3-creditedSolidM3;}
    public GeologicalMaterial clast(double quantile){
        if(components.isEmpty()||quantile<0||quantile>=1)throw new IllegalArgumentException("No evidenced clast composition");
        double at=quantile*solidM3;for(var e:components){at-=e.solidM3;if(at<0)return e.rock;}return components.get(components.size()-1).rock;
    }
    public double densityKgM3(){return massKg/solidM3;}
    /** Original source endmembers, not current clay mineral content after metamorphism. */
    public GeologicalMaterial.Composition sourceComposition(){
        double s=0,c=0,k=0;for(var e:components){var v=e.rock.lithology().composition();s+=e.solidM3*v.silicate();c+=e.solidM3*v.clayBearingSource();k+=e.solidM3*v.carbonate();}
        return new GeologicalMaterial.Composition(s/solidM3,c/solidM3,k/solidM3);
    }
    public OptionalDouble currentClayMineralFraction(){
        double clay=0;for(var e:components){var f=e.rock.clayMineralFraction();if(f.isEmpty())return OptionalDouble.empty();clay+=e.solidM3*f.getAsDouble();}return OptionalDouble.of(clay/solidM3);
    }
}
