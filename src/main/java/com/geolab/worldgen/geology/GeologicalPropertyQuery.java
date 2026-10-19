package com.geolab.worldgen.geology;

import static com.geolab.worldgen.geology.GeologicalMaterial.*;
import com.geolab.worldgen.geology.GeologicalMaterial.Properties;
import com.geolab.worldgen.geology.GeologicalHistory.Point;
import com.geolab.worldgen.geology.GeologicalHistory.PropertySample;

/** Exact scalar projection of the immutable history, not a new geological model.
 * Full sample() remains the independent identity/orientation reference. No spatial
 * cache, provenance substitution, world-write authority or normal approximation.
 */
final class GeologicalPropertyQuery {
    private final GeologicalHistory history;
    private final boolean safeFrame;

    GeologicalPropertyQuery(GeologicalHistory history) {
        this.history=history;
        safeFrame=history.frame().changes().size()<=32 && history.frame().changes().stream().allMatch(c ->
                c instanceof GeologicalFrame.Fold fold&&fold.amplitudeMetres()<=30_000_000
                        ||c instanceof GeologicalFrame.Fault fault&&Math.abs(fault.throwMetres())<=30_000_000);
    }

    PropertySample sample(double x,double y,double z) {
        // Retain the full oracle for extreme inputs outside the bounded projection proof.
        if(!safeFrame||Math.abs(x)>30_000_000||Math.abs(y)>30_000_000||Math.abs(z)>30_000_000)
            return fromMaterial(history.sample(x,y,z));
        var present=new Point(x,y,z);
        var country=history.frame().atEpoch(present,0);
        GeologicalMaterial rock=null;
        int originOrder=0;
        boolean heated=false;
        var intrusions=history.intrusions();
        for(int i=intrusions.size()-1;i>=0;i--) {
            var d=intrusions.get(i);
            if(d.contains(country)){rock=d.rock();originOrder=d.coolingOrder();break;}
            if(d.heatedCountry(country))heated=true;
            country=d.priorCountryPoint(country);
        }
        if(rock==null&&history.volcanism().isPresent()) {
            var volcanic=history.volcanism().orElseThrow();
            rock=volcanic.materialAt(country);
            if(rock!=null)originOrder=volcanic.originOrder(rock.origin());
        }
        if(rock==null) {
            rock=history.hostAt(country.y());
            for(var layer:history.layers())if(layer.material().origin().equals(rock.origin()))
                originOrder=layer.result().lithificationOrder();
        }
        var type=rock.lithology();
        var properties=rock.properties();
        double aperture=rock.structure().connectedApertureMetres();
        if(heated) {
            var changed=switch(type) {
                case MUDSTONE -> Lithology.HORNFELS_PROXY;
                case SANDSTONE -> Lithology.QUARTZITE_PROXY;
                case CARBONATE_ROCK -> Lithology.MARBLE_PROXY;
                default -> null;
            };
            if(changed!=null) {
                type=changed;
                properties=new Properties(properties.grainDensityKgM3(),properties.porosity(),
                        2e-10,.82,.2,"isochoric-contact-teaching-v3");
            }
        }
        for(var episode:history.metamorphism())if(episode.order()>originOrder) {
            // A rejected metamorphic episode must discard even its intermediate aperture.
            var epochPoint=history.frame().atEpoch(present,episode.order());
            if(!episode.affected().contains(epochPoint)||!episode.sources().contains(rock.origin())
                    ||episode.temperatureC()<350||episode.pressureGPa()<.1||episode.seconds()<3.15576e12)continue;
            aperture=apertureUntil(aperture,present.x(),originOrder,episode.order());
            boolean directional=episode.deviatoricStrain()>=.15;
            type=switch(type) {
                case MUDSTONE,HORNFELS_PROXY -> directional?Lithology.SCHIST_PROXY:Lithology.HORNFELS_PROXY;
                case SANDSTONE,QUARTZITE_PROXY -> Lithology.QUARTZITE_PROXY;
                case CARBONATE_ROCK,MARBLE_PROXY -> Lithology.MARBLE_PROXY;
                case GRANITIC_INTRUSIVE,GNEISS_PROXY -> directional?Lithology.GNEISS_PROXY:type;
                default -> type;
            };
            properties=new Properties(properties.grainDensityKgM3(),properties.porosity(),properties.conductivityMPerS(),
                    Math.min(1,properties.resistance()+.1),properties.jointDensity(),"isochoric-regional-metamorphic-teaching-v1");
            originOrder=episode.order();
        }
        double finalAperture=apertureUntil(aperture,present.x(),originOrder,Integer.MAX_VALUE);
        if(finalAperture>aperture) {
            double ratio=finalAperture/Math.max(1e-5,aperture);
            properties=new Properties(properties.grainDensityKgM3(),properties.porosity(),
                    Math.min(.01,properties.conductivityMPerS()*Math.pow(ratio,3)),properties.resistance(),
                    properties.jointDensity(),properties.calibration()+"/fault-connectivity-cubic-proxy");
        }
        return new PropertySample(properties,finalAperture);
    }

    private double apertureUntil(double aperture,double presentX,int originOrder,int endOrder) {
        // All admitted changes preserve X, the only coordinate read by fault
        // aperture. Normal rotations and forward Y cannot affect this scalar.
        for(var change:history.frame().changes())if(change.order()>originOrder&&change.order()<=endOrder) {
            if(change instanceof GeologicalFrame.Fault f && !(Math.abs(presentX-f.planeX())>f.damageHalfWidthMetres()))
                aperture=Math.max(aperture,f.connectedApertureMetres());
        }
        return aperture;
    }

    private static PropertySample fromMaterial(GeologicalMaterial rock) {
        return new PropertySample(rock.properties(),rock.structure().connectedApertureMetres());
    }
}
