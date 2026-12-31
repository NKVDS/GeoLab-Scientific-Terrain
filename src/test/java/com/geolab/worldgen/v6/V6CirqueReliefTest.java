package com.geolab.worldgen.v6;

import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.mainbatch.CirqueErosion;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.ArrayList;
import java.util.Locale;

public final class V6CirqueReliefTest {
    private V6CirqueReliefTest() {}

    public static void main(String[] args) {
        var module = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var draft = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", module.moduleId(), "Dc", 42.5, "Im-B", "w",
                "DEEPLY_INCISED_RANGE");
        // The documented 7 -> 8 steps belong to the archived field family.
        var id = draft.resolveIdentity(73L, registry, 11);
        var fields = new V6GeophysicalFieldSampler(id, module.designatedEnvelopeFor(
                id.climateThermalCode(), id.moistureClass(), id.mountainSkeleton()), 0);

        for (int[] pair : new int[][]{{1326, 325}, {115, -670}}) {
            double before = step(fields, pair, Geometry.STRUCTURAL);
            double after = step(fields, pair, Geometry.CIRQUE_BASINS);
            require(before > 50 && after < 7, "Discontinuous cirque contact at " + pair[0] + "," + pair[1]);
            System.out.printf(Locale.ROOT, "contact=%d,%d vertical_step=%.2f->%.2f m%n", pair[0], pair[1], before, after);
        }
        var sites = new ArrayList<CirqueErosion.Site>();
        for (int cz = -2; cz < 2; cz++) for (int cx = -2; cx < 2; cx++) {
            sites.addAll(TectonicSkeletonExtractor.cirquesInCell(fields, cx, cz));
        }
        int cutColumns = 0;
        int withLip = 0;
        double maxCut = 0;
        for (var site : sites) {
            for (var other : sites) {
                if (site == other) continue;
                require(Math.hypot(other.x() - site.x(), other.z() - site.z()) >= site.lengthM() + other.lengthM(),
                        "Overlapping sites");
            }
            double floor = height(fields, site.x(), site.z(), Geometry.CIRQUE_BASINS);
            double lip = floor;
            for (int i = 0; i <= Math.ceil(site.lengthM()); i++) {
                int x = site.x() + (int) Math.round(i * site.axisX());
                int z = site.z() + (int) Math.round(i * site.axisZ());
                lip = Math.max(lip, height(fields, x, z, Geometry.CIRQUE_BASINS));
            }
            if (lip >= floor + 2.0) withLip++;
            for (int z = site.z() - 84; z <= site.z() + 84; z += 3) {
                for (int x = site.x() - 84; x <= site.x() + 84; x += 3) {
                    var p = TectonicSkeletonExtractor.evaluatePoint(fields, x, z, Geometry.CIRQUE_BASINS);
                    double h = p.continuousBedrockElevationM();
                    require(h == height(fields, x, z, Geometry.CIRQUE_BASINS), "Height-only sampling changed a cut");
                    if (!site.contains(x, z)) continue;
                    require(site.equals(p.cirqueSite()), "Missing site across sampling stencil");
                    double cut = p.cirqueCutM();
                    require(cut >= 0 && cut < site.cutLimitM(), "Rock added or unlimited cutting");
                    require(Math.abs(cut - site.cutM(x, z, h + cut)) < 1e-8, "Inconsistent removal");
                    if (cut > 0.5) cutColumns++;
                    maxCut = Math.max(maxCut, cut);
                }
            }
        }
        require(sites.size() >= 3 && withLip >= 2 && cutColumns > 1000 && maxCut > 15.0, "Missing incised shoulders");
        System.out.printf(Locale.ROOT, "V6_CIRQUE_RELIEF_OK sites=%d with_lip=%d cuts_sampled=%d max_cut=%.2f m%n",
                sites.size(), withLip, cutColumns, maxCut);
    }

    private static double step(FoundationFieldBus fields, int[] pair, Geometry geometry) {
        return Math.abs(height(fields, pair[0], pair[1], geometry) - height(fields, pair[0], pair[1] + 1, geometry));
    }

    private static double height(FoundationFieldBus fields, int x, int z, Geometry geometry) {
        return TectonicSkeletonExtractor.evaluateBedrockElevationOnly(fields, x, z, geometry);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
