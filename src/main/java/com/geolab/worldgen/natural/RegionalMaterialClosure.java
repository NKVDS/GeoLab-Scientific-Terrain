package com.geolab.worldgen.natural;

import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.metre.*;
import java.util.*;

/** Audit the complete executed process once, before storage windows. No
 * demand-sized source, clipped stock or duplicated rounded deposit debit. */
public final class RegionalMaterialClosure {
    public record Balance(long measured,long deposited,long exported) {}
    public static Map<String,Balance> inspect(SeededV4SolidAssembler.Result solid) {
        var balances=new TreeMap<String,Balance>();
        var received=new TreeMap<String,Long>();var common=solid.dry().lineage().orElseThrow().environment();
        solid.ancientIce().ifPresent(r->{
            if(!r.dry().witness().patchFingerprint().equals(solid.dry().witness().patchFingerprint())||!r.materials().fingerprint().equals(solid.materials().fingerprint()))throw new IllegalArgumentException("Stale executed ice material process");
            for(var e:r.exports()) {
                var port=e.port();var source=r.history().source(port.sourceId());var path=e.route().points();
                if(e.solidVolume()<=0||path.isEmpty()||!path.getFirst().equals(source.start())||!path.getLast().equals(port.inside())
                        ||Double.compare(common.height(port.outside().x(),port.outside().z()),port.outsideBedY())!=0
                        ||port.outsideIceSurfaceY()<=port.outsideBedY()||port.outsideIceSurfaceY()>r.history().cell(port.epochId(),port.inside()).surfaceY())throw new IllegalArgumentException("Unreceived old-ice remainder");
                var previous=path.getFirst();for(var p:path) {
                    var a=r.history().cell(port.epochId(),previous);var b=r.history().cell(port.epochId(),p);
                    if(!b.occupied()||Math.abs((long)p.x()-previous.x())+Math.abs((long)p.z()-previous.z())>1||b.surfaceY()>a.surfaceY()+1e-9||b.along()+1e-9<a.along())throw new IllegalArgumentException("Broken executed ice export path");previous=p;
                }
                received.merge(port.sourceId(),e.solidVolume(),Math::addExact);
            }
        });
        solid.debris().ifPresent(r->{
            if(!r.dry().witness().patchFingerprint().equals(solid.dry().witness().patchFingerprint())||!r.materials().fingerprint().equals(solid.materials().fingerprint()))throw new IllegalArgumentException("Stale executed debris material process");
            for(var e:r.exports()) {
                var port=e.port();var path=e.route().points();
                if(e.solidCubicMetres()<=0||e.route().status()!=MetreDebrisRouting.Status.FOUND||path.isEmpty()||!path.getLast().equals(port.inside())
                        ||Double.compare(common.height(port.outside().x(),port.outside().z()),port.frozenOutsideSurfaceY())!=0
                        ||port.frozenOutsideSurfaceY()>solid.dry().stagedHeight(port.inside().x(),port.inside().z()))throw new IllegalArgumentException("Unreceived debris remainder");
                var previous=path.getFirst();for(var p:path) {
                    if(Math.max(Math.abs((long)p.x()-previous.x()),Math.abs((long)p.z()-previous.z()))>1||solid.dry().stagedHeight(p.x(),p.z())>solid.dry().stagedHeight(previous.x(),previous.z()))throw new IllegalArgumentException("Broken executed debris export path");previous=p;
                }
                received.merge(e.sourceId(),e.solidCubicMetres(),Math::addExact);
            }
        });
        solid.ancientIce().ifPresent(r->r.balances().forEach((id,b)->balances.put(id,new Balance(b.measuredSolid(),b.depositedSolid(),b.exportedSolid()))));
        solid.debris().ifPresent(r->r.balances().forEach((id,b)->{
            if(b.unplacedSolid()!=0)throw new IllegalArgumentException("Unreceived debris remainder");
            balances.put(id,new Balance(b.measuredSolid(),b.depositedSolid(),b.exportedSolid()));
        }));
        if(solid.selectedModule()==SeededV4SolidAssembler.SolidModule.RELICT_TONGUE)
            throw new IllegalArgumentException("Relict process needs its own complete receiver account");
        if(balances.size()!=solid.sources().size())throw new IllegalArgumentException("Material source/receiver directory mismatch");
        var inventory=solid.sources().isEmpty()?null:new MetreErosionInventory(solid.sources());
        if(inventory==null&&!solid.materials().demand().isEmpty())throw new IllegalArgumentException("Deposits have no physical source inventory");
        for(var source:solid.sources()) {
            var b=balances.get(source.id());long demand=solid.materials().demand().getOrDefault(source.resource(),0L);
            if(b==null||b.measured()!=source.solidCubicMetres()||b.deposited()!=demand||b.exported()<0||b.exported()!=received.getOrDefault(source.id(),0L)
                    ||Math.addExact(b.deposited(),b.exported())!=b.measured())throw new IllegalArgumentException("Complete material conservation failed: "+source.id());
            var sb=source.patch().bounds();var db=solid.dry().bounds();
            if(sb.minX()<db.minX()||sb.minZ()<db.minZ()||(long)sb.minX()+sb.width()>(long)db.minX()+db.width()
                    ||(long)sb.minZ()+sb.depth()>(long)db.minZ()+db.depth())throw new IllegalArgumentException("Truncated physical source");
            for(int z=sb.minZ();z<(long)sb.minZ()+sb.depth();z++)for(int x=sb.minX();x<(long)sb.minX()+sb.width();x++)
                if(Double.compare(source.patch().stagedHeight(x,z),solid.dry().stagedHeight(x,z))!=0)throw new IllegalArgumentException("Source cut absent from final physical bed");
        }
        if(inventory!=null)for(var d:solid.materials().demand().entrySet())
            if(d.getValue()>inventory.supplies().getOrDefault(d.getKey(),0L))throw new IllegalArgumentException("Unfunded physical deposit");
        return Map.copyOf(balances);
    }
    private RegionalMaterialClosure(){}
}
