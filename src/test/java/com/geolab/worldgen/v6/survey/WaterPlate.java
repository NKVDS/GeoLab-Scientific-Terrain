// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.survey.V6SeasonalLake.Point;
import com.geolab.worldgen.v6.survey.V6SeasonalLake.Scenario;
import com.geolab.worldgen.v6.survey.V6SeasonalLake.Study;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.stream.Collectors;

/** Common extent, lighting and depth scale across the two drawdown experiments and the original bed. */
final class WaterPlate {
    private static final int SIZE = 510, W = 1680, H = 1000;
    private static final int PAPER = 0xf7f6ef, INK = 0x142f35, FAINT = 0x526567, RULE = 0xc4ccc3;
    private static final int RUST = 0xae411d, EXPOSED = 0xe4a25e;
    private static final String CJK = "Noto Sans CJK SC";
    private static final String FACE = new Font(CJK, 0, 16).canDisplay('湖') ? CJK : Font.SANS_SERIF;
    private static final boolean ZH = new Font(FACE, 0, 16).canDisplay('湖');
    private final V6TerrainSurvey survey;
    private final Study study;
    private final BufferedImage plate = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    private final Graphics2D g = plate.createGraphics();
    private final int width, x0, z0, depth;
    private final double scale;

    WaterPlate(V6TerrainSurvey survey, Study study) {
        this.survey = survey;
        this.study = study;
        var xs = study.bed().stream().mapToInt(p -> p.point().x()).summaryStatistics();
        var zs = study.bed().stream().mapToInt(p -> p.point().z()).summaryStatistics();
        width = Math.min(survey.side, Math.max(24, 13 + Math.max(xs.getMax() - xs.getMin(), zs.getMax() - zs.getMin())));
        x0 = Math.clamp(Math.floorDiv(xs.getMin() + xs.getMax() + 1 - width, 2), survey.minX, survey.minX + survey.side - width);
        z0 = Math.clamp(Math.floorDiv(zs.getMin() + zs.getMax() + 1 - width, 2), survey.minZ, survey.minZ + survey.side - width);
        scale = (double) SIZE / width;
        depth = study.layers().size();
    }

    BufferedImage render() {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        box(0, 0, W, H, PAPER);
        label(50, 45, 18, true, FAINT, "GEOLAB    /    V6." + survey.id.formatVersion() + "     +     " + tr("季节蒸发试算", "SEASONAL EVAPORATION")
                + "      ·      " + tr("种子 ", "Seed ") + survey.id.worldSeed() + "      ·      X " + survey.x + "      Z " + survey.z);
        label(50, 108, 43, true, INK, tr("冰斗湖退水后的蓄水量", "Storage after drawdown"));
        var full = study.full();
        var original = survey.basin.report().budget();
        label(770, 70, 23, true, INK, f(tr("满池年余量   %+.1f → %+.1f m³/年", "Full-stage balance    %+.1f → %+.1f m³/yr"),
                original.net(), full.net()));
        label(770, 107, 20, false, FAINT, f(tr("参考蒸发  %.3f mm/日     ·     平均正温期  %.1f 天",
                "Reference    %.3f mm/day     ·     Mean thaw period    %.1f days"), study.dailyMm(), full.days()));
        panel(50, "01   " + tr("原始满池", "Original"), null);
        panel(585, "02   " + tr("各池独立收支", "Independent pools"), study.direct());
        panel(1120, "03   " + tr("允许鞍部输水", "Saddle transfer allowed"), study.routed());
        box(50, 811, 1580, 1, RULE);
        label(50, 860, 19, true, INK, tr("水深", "Depth"));
        for (int i = 0; i < 160; i++) box(130 + i, 842, 1, 21, blue(i / 159.0));
        label(307, 861, 19, false, INK, "1 – " + depth + " m");
        box(444, 842, 25, 21, EXPOSED);
        label(482, 861, 19, false, INK, tr("露出湖底", "Exposed bed"));
        label(725, 861, 19, false, INK, tr("同一岩面、同一沉积层    ·    1 格 = 1 m²", "Fixed rock and sediment    ·    1 cell = 1 m²"));
        label(1370, 861, 19, true, INK, "N ↑     +X →     +Z ↓");
        if (study.transfer() == null) {
            label(50, 915, 22, true, INK, tr("该样地未启用跨池输水，两种试算采用相同的水量条件。",
                    "No saddle transfer applied. Both scenarios use the same water budget."));
        } else {
            var t = study.transfer();
            Point sill = t.path().get(1);
            label(50, 915, 22, true, RUST, f(tr("内鞍部  (%d, %d)    ·    供水池年盈余  %.1f m³    ·    接收池至少需要其中 %.2f%%",
                    "Saddle  (%d, %d)    ·    Donor surplus  %.1f m³/yr    ·    Minimum delivery  %.2f%%"),
                    sill.x(), sill.z(), t.source().net(), 100 * t.requiredFraction()));
        }
        label(50, 963, 18, false, FAINT, tr("整米水位的年收支试算，未模拟逐日流量。参考蒸发来自 O’Hara 湖 2005 年 7–8 月。",
                "Whole-metre stages under annual budgets. Daily flows unresolved. Lake O’Hara, July–August 2005.")
                + "     doi:10.1029/2006GL026611");
        g.dispose();
        return plate;
    }

    private void panel(int left, String title, Scenario scenario) {
        int top = 210;
        box(left, 136, SIZE, 2, RULE);
        label(left, 181, 23, true, INK, title);
        for (int z = 0; z < width; z++) {
            for (int x = 0; x < width; x++) {
                int h = floor(x, z);
                double shade = (floor(x + 1, z) - floor(x - 1, z) + floor(x, z + 1) - floor(x, z - 1)) / 22.0;
                double relief = Math.clamp(.54 + .22 * Math.tanh(shade) + .12 * Math.tanh((h - study.full().y()) / 12.0), 0, 1);
                if (Math.floorDiv(h, 5) != Math.floorDiv(floor(x - 1, z), 5)
                        || Math.floorDiv(h, 5) != Math.floorDiv(floor(x, z - 1), 5)) relief -= .11;
                cell(left, top, x, z, mix(0x9a9e90, 0xffffff, relief));
            }
        }
        for (var patch : study.bed()) {
            int d = scenario == null ? study.full().y() - patch.floor() : scenario.depth(patch);
            cell(left, top, patch.point().x() - x0, patch.point().z() - z0,
                    d == 0 ? EXPOSED : blue((d - 1.0) / Math.max(1, depth - 1)));
        }
        if (scenario == study.routed() && study.transfer() != null) {
            var path = study.transfer().path();
            Point p = path.get(1);
            int x = left + pixel(p.x() - x0 + .5), z = top + pixel(p.z() - z0 + .5);
            for (int line : new int[]{6, 3}) {
                g.setStroke(new BasicStroke(line, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(line == 6 ? PAPER : RUST));
                g.drawOval(x - 20, z - 20, 40, 40);
                for (int i = 1; i < path.size(); i++) {
                    Point a = path.get(i - 1), b = path.get(i);
                    g.drawLine(left + pixel(a.x() - x0 + .5), top + pixel(a.z() - z0 + .5),
                            left + pixel(b.x() - x0 + .5), top + pixel(b.z() - z0 + .5));
                }
            }
        }
        int volume = scenario == null ? study.full().volume() : scenario.volume();
        int area = scenario == null ? study.full().area() : scenario.water().size();
        String levels = scenario == null ? "" + study.full().y() : scenario.pools().stream()
                .map(p -> "" + p.y()).distinct().collect(Collectors.joining(" / "));
        if (levels.length() > 23) levels = levels.substring(0, 21) + "…";
        label(left, 763, 32, true, INK, f("%,d m³", volume));
        label(left + 254, 758, 20, true, INK, levels.isEmpty() ? "—" : "Y " + levels);
        label(left, 791, 18, false, FAINT, f(tr("水面  %,d m²", "Area   %,d m²"), area));
        int metre = width >= 60 ? 10 : 5;
        box(left + SIZE - pixel(metre), 782, pixel(metre), 4, INK);
        label(left + SIZE - pixel(metre) - 64, 790, 17, false, INK, metre + " m");
    }

    private int floor(int x, int z) {
        return survey.at(x0 + Math.clamp(x, 0, width - 1), z0 + Math.clamp(z, 0, width - 1)).floor();
    }

    private void cell(int left, int top, int x, int z, int rgb) {
        box(left + pixel(x), top + pixel(z), pixel(x + 1) - pixel(x), pixel(z + 1) - pixel(z), rgb);
    }

    private int pixel(double metres) { return (int) Math.round(metres * scale); }

    private static int blue(double t) { return mix(0x8bdcd9, 0x0d435d, t); }

    private static int mix(int a, int b, double t) {
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int lo = (a >> shift) & 255, hi = (b >> shift) & 255;
            result |= (int) Math.round(lo + (hi - lo) * t) << shift;
        }
        return result;
    }

    private void box(int x, int y, int w, int h, int rgb) {
        g.setColor(new Color(rgb));
        g.fillRect(x, y, w, h);
    }

    private void label(int x, int y, int size, boolean bold, int rgb, String value) {
        g.setColor(new Color(rgb));
        g.setFont(new Font(FACE, bold ? Font.BOLD : Font.PLAIN, size));
        g.drawString(value, x, y);
    }

    private static String tr(String zh, String en) { return ZH ? zh : en; }
    private static String f(String format, Object... args) { return String.format(Locale.ROOT, format, args); }
}
