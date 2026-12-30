// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.survey.V6SeasonalLake.Pool;
import com.geolab.worldgen.v6.survey.V6SeasonalLake.Study;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.StringJoiner;

final class WaterStudy {
    private WaterStudy() {}

    private static BufferedWriter writer(Path dir, String name) throws IOException {
        return Files.newBufferedWriter(dir.resolve(name), StandardOpenOption.CREATE_NEW);
    }

    private static void row(BufferedWriter out, Object... fields) throws IOException {
        var text = new StringJoiner(",");
        for (var f : fields) text.add(String.valueOf(f));
        out.write(text + "\n");
    }

    static void write(V6TerrainSurvey survey, Path dir) throws IOException {
        Study study = V6SeasonalLake.evaluate(survey, V6SeasonalLake.DAILY_MM);
        var r = survey.basin.report();
        var tr = study.transfer();
        Files.createDirectories(dir);
        try (var out = writer(dir, "pools.csv")) {
            out.write("stage_y,pool,area_m2,water_m3,mean_thaw_days,rain_m3_yr,runoff_m3_yr,evaporation_m3_yr,seepage_m3_yr,net_m3_yr,direct_selected,routed_selected,transfer_m3_yr,routed_net_m3_yr\n");
            for (var layer : study.layers()) {
                for (Pool s : layer) {
                    double transfer = tr == null ? 0 : s == tr.source() ? -s.net() : s == tr.target() ? tr.source().net() : 0;
                    row(out, s.y(), s.number(), s.area(), s.volume(), s.days(), s.rain(), s.runoff(), s.evap(),
                            s.seep(), s.net(), study.direct().pools().contains(s), study.routed().pools().contains(s),
                            transfer, s.net() + transfer);
                }
            }
        }
        try (var out = writer(dir, "storage.csv")) {
            out.write("x,z,rock_y,floor_y,log10_k,precip_mm,sea_temp_c,lapse_c_m,amplitude_c,original_depth_m,direct_depth_m,routed_depth_m\n");
            for (var p : study.bed()) {
                var c = p.climate();
                row(out, p.point().x(), p.point().z(), p.rock(), p.floor(), p.logK(), c.annualPrecipMm(),
                        c.meanSeaLevelTempC(), c.lapseRateCPerM(), c.seasonalAmpC(), r.spillY() - p.floor(),
                        study.direct().depth(p), study.routed().depth(p));
            }
        }
        if (tr != null) {
            try (var out = writer(dir, "saddle.csv")) {
                out.write("step,x,z,floor_y\n");
                int i = 0;
                for (var p : tr.path()) row(out, i++, p.x(), p.z(), survey.at(p.x(), p.z()).floor());
            }
        }
        try (var out = writer(dir, "water.properties")) {
            var id = survey.id;
            out.write("seed=" + id.worldSeed() + "\nx=" + survey.x + "\nz=" + survey.z
                    + "\nformat=" + id.formatVersion() + "\nthermal=" + id.climateThermalCode()
                    + "\nlatitude=" + id.spawnLatitudeDeg() + "\nmoisture=" + id.moistureClass()
                    + "\nseason=" + id.seasonCode() + "\nskeleton=" + id.mountainSkeleton()
                    + "\nreference_doi=10.1029/2006GL026611\ndaily_mm=" + study.dailyMm()
                    + "\nseptember_published_mm=" + V6SeasonalLake.SEPTEMBER_MM
                    + "\nseptember_prediction_mm=" + (30 * study.dailyMm()) + "\nspill_y=" + r.spillY()
                    + "\nrunoff_m3_yr=" + r.budget().runoff() + "\noriginal_net_m3_yr=" + r.budget().net()
                    + "\noriginal_evaporation_m3_yr=" + r.budget().evaporation()
                    + "\nfull_net_m3_yr=" + study.full().net() + "\nbreak_even_mm_day=" + study.full().breakEvenMmPerDay()
                    + "\noriginal_water_m3=" + r.waterM3() + "\ndirect_m3=" + study.direct().volume()
                    + "\nrouted_m3=" + study.routed().volume() + "\n");
            if (tr != null) out.write("minimum_delivery_fraction=" + tr.requiredFraction() + "\n");
        }
        try (var out = Files.newOutputStream(dir.resolve("water.png"), StandardOpenOption.CREATE_NEW)) {
            if (!javax.imageio.ImageIO.write(new WaterPlate(survey, study).render(), "png", out)) {
                throw new IOException("PNG writer unavailable");
            }
        }
        System.out.printf(Locale.ROOT, "V6_WATER_STUDY x=%d z=%d old_net=%.2f full_net=%.2f original=%d direct=%d routed=%d%n",
                survey.x, survey.z, r.budget().net(), study.full().net(), r.waterM3(),
                study.direct().volume(), study.routed().volume());
    }
}
