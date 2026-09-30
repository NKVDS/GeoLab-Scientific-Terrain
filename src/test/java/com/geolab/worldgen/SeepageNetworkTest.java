package com.geolab.worldgen;

import java.util.*;
import static com.geolab.worldgen.AlpineRegionPlanner.*;

/** Contract tests for the replacement network before it is wired into generation. */
public final class SeepageNetworkTest {
    public static void main(String[] args) {
        int assertions = 0;
        Set<SeepageNetwork.Style> styles = EnumSet.noneOf(SeepageNetwork.Style.class);
        for (int sample = 0; sample < 24; sample++) {
            Plan p = fixture(sample);
            var sampler = host(p, sample % 2 == 0 ? 45 : -45);
            var result = SeepageNetwork.compile(p, sampler);
            require(!result.links().isEmpty(), "missing link"); assertions++;
            require(result.voxels() <= SeepageNetwork.MAX_VOXELS, "unbounded geometry"); assertions++;
            require(result.expansions() <= 8 * SeepageNetwork.MAX_EXPANSIONS, "unbounded search"); assertions++;
            require(result.equals(SeepageNetwork.compile(p, sampler)), "nondeterministic result"); assertions++;
            for (var link : result.links()) {
                styles.add(link.style());
                require(link.branches().stream().filter(b -> !b.crossConnection()).count() == 4, "not a multi-branch seepage system"); assertions++;
                Set<List<SeepageNetwork.Voxel>> unique = new HashSet<>();
                for (var branch : link.branches()) {
                    unique.add(branch.voxels());
                    SeepageNetwork.requireFaceConnected(branch.voxels());
                    var first = branch.voxels().getFirst(); var last = branch.voxels().getLast();
                    if (branch.crossConnection()) {
                        require(link.branches().stream().filter(b -> !b.crossConnection()).anyMatch(b -> b.voxels().contains(first))
                            && link.branches().stream().filter(b -> !b.crossConnection()).anyMatch(b -> b.voxels().contains(last)), "unattached cross-connection");
                    } else {
                        require(sampler.sample(first.x(), first.z()).wet() && sampler.sample(last.x(), last.z()).wet(), "dry terminal");
                    }
                    assertions++;
                    for (var v : branch.voxels()) {
                        var h = sampler.sample(v.x(), v.z());
                        require(v.y() < h.surface() - 1 || (h.wet() && v.y() < h.water()), "path breaches terrain"); assertions++;
                        require(result.at(v.x(), v.z()).stream().anyMatch(s -> s.fill() == SeepageNetwork.Fill.WATER && s.minY() <= v.y() && s.maxY() >= v.y()), "lost water voxel"); assertions++;
                    }
                }
                require(unique.size() == link.branches().size(), "identical duplicate branches"); assertions++;
                if (link.style() == SeepageNetwork.Style.COLLAPSED_COLLECTOR) {
                    require(link.chambers() > 0, "collapse without a chamber"); assertions++;
                }
            }
        }
        Plan terrainCase = fixture(7);
        require(!SeepageNetwork.compile(terrainCase, host(terrainCase, 60)).columns()
            .equals(SeepageNetwork.compile(terrainCase, host(terrainCase, -60)).columns()), "terrain ignored"); assertions++;
        require(styles.contains(SeepageNetwork.Style.FRACTURED_SEEPAGE) && styles.contains(SeepageNetwork.Style.BLOCKED_REROUTED), "styles unreachable");
        List<SeepageNetwork.Voxel> line = new ArrayList<>();
        for (int x=0;x<=24;x++) line.add(new SeepageNetwork.Voxel(x,8,0));
        List<SeepageNetwork.Branch> branches = List.of(new SeepageNetwork.Branch(line));
        SeepageNetwork.Sampler pocket = (x,z) -> new SeepageNetwork.Host(
            x>=10 && x<=12 && z>=-1 && z<=1 ? 11 : 14, Double.NaN, true);
        var exposed = SeepageNetwork.proposeExposure(3, branches, pocket, 18, 8).orElseThrow();
        require(exposed.surfaceWater().size()==9, "natural pocket not followed");
        require(exposed.spring().y()==12 && exposed.sink().y()==12, "surface water datum wrong");
        require(!exposed.mouths().contains(new SeepageNetwork.Voxel(11,11,0)), "natural bed excavated");
        require(line.contains(exposed.feed()) && line.contains(exposed.returnPoint()), "exposure detached from network");
        require(SeepageNetwork.proposeExposure(3,branches,(x,z)->new SeepageNetwork.Host(11,Double.NaN,true),18,8).isEmpty(), "unbounded flat flooded");
        require(SeepageNetwork.proposeExposure(3,branches,pocket,12,8).isEmpty(), "insufficient head ignored");
        require(SeepageNetwork.proposeExposure(3,branches,pocket,18,14).isEmpty(), "higher receiving head ignored");
        assertions+=7;
        System.out.println("SEEPAGE_NETWORK_TEST_OK assertions=" + assertions + " styles=" + styles);
    }

    private static Plan fixture(int i) {
        List<Event> events = new ArrayList<>();
        var a = new Point(180, 120, 220); var b = new Point(385, 103, 375);
        events.add(new Event(0, Kind.LAKE_BASIN, List.of(), a, a, 38, 28));
        events.add(new Event(1, Kind.LAKE_BASIN, List.of(), b, b, 43, 31));
        events.add(new Event(2, Kind.DEBRIS_DEPOSIT, List.of(), new Point(280, 132, 290), new Point(310, 110, 320), 55, 16));
        boolean covered = i % 4 != 0;
        events.add(new Event(3, covered ? Kind.DEBRIS_SEEPAGE_LINK : Kind.SEEPAGE_LINK, covered ? List.of(0,1,2) : List.of(0,1), a, b, 1, 1));
        return new Plan(new Key(0, 0), Variant.BEDROCK_TARN, i % 2 == 0,
            new Latents(0.7, 0.8, 0.8, i % 3 == 0 ? 0.8 : 0.3, 0.4, 0.7), i * 0.17, events, 1, false);
    }

    private static SeepageNetwork.Sampler host(Plan p, double offset) {
        return (x, z) -> {
            for (Event e : p.events(Kind.LAKE_BASIN)) {
                if (Math.hypot(x - e.start().x(), z - e.start().z()) < e.width() * 0.85)
                    return new SeepageNetwork.Host(e.start().y() - e.depth(), e.start().y(), false);
            }
            double ridge = 95 * Math.exp(-Math.pow((z - x - offset) / 24, 2));
            return new SeepageNetwork.Host(145 + ridge + 8 * Math.sin(x / 23.0), Double.NaN, true);
        };
    }

    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
