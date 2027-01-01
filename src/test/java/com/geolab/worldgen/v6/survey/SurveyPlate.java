// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import static com.geolab.worldgen.v6.survey.V6TerrainSurvey.elevation;

import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin;
import com.geolab.worldgen.v6.survey.V6TerrainSurvey.Cell;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Locale;

/** All relief, section layers, outlet steps and numbers come from a single checked survey. */
final class SurveyPlate {
    private static final int W = 1760, H = 1160, MAP = 880, LEFT = 64, TOP = 152, PANEL = 1000, RIGHT = W - 64;
    private static final int INK = 0x142f35, FAINT = 0x526567, RULE = 0xc4ccc3, PAPER = 0xf7f6ef;
    private static final int WATER = 0x008fa3, ROCK = 0x465c60, SILT = 0xe6af63, HOT = 0xe54b20;
    private static final String CJK = "Noto Sans CJK SC";
    private static final boolean CHINESE = new Font(CJK, 0, 16).canDisplay('冰') || new Font(Font.SANS_SERIF, 0, 16).canDisplay('冰');
    private static final String SANS = new Font(CJK, 0, 16).canDisplay('冰') ? CJK : Font.SANS_SERIF;
    private final V6TerrainSurvey survey;
    private final AlpineCirqueBasin.Report report;
    private final BufferedImage plate = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    private final Graphics2D g = plate.createGraphics();
    private final double scale;

    SurveyPlate(V6TerrainSurvey survey) {
        this.survey = survey;
        this.report = survey.basin == null ? null : survey.basin.report();
        scale = MAP / (double) survey.side;
    }

    BufferedImage render() {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        rect(0, 0, W, H, PAPER);
        header();
        map();
        summary();
        section();
        budget();
        footer();
        g.dispose();
        return plate;
    }

    private static String tr(String chinese, String english) {
        return CHINESE ? chinese : english;
    }

    private static String number(double n) {
        return String.format(Locale.ROOT, "%,.0f", n);
    }

    private static String dec(double n) {
        return String.format(Locale.ROOT, "%.2f", n);
    }

    private void rect(int x, int y, int w, int h, int color) {
        g.setColor(new Color(color));
        g.fillRect(x, y, w, h);
    }

    private void line(int x1, int y1, int x2, int y2, int color, float width) {
        g.setColor(new Color(color));
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(x1, y1, x2, y2);
    }

    private void type(String s, int x, int y, int size, int color, boolean bold, double align) {
        g.setFont(new Font(SANS, bold ? Font.BOLD : Font.PLAIN, size));
        g.setColor(new Color(color));
        g.drawString(s, x - (int) (align * g.getFontMetrics().stringWidth(s)), y);
    }

    private void label(String s, int x, int y, int size, int color) {
        type(s, x, y, size, color, false, 0);
    }

    private void end(String s, int x, int y, int size, int color) {
        type(s, x, y, size, color, false, 1);
    }

    private void title(String s, int x, int y, int size, int color) {
        type(s, x, y, size, color, true, 0);
    }

    private void header() {
        String name = report == null ? tr("山地测线", "Alpine transect") : switch (report.state()) {
            case TARN -> tr("退冰后的冰斗湖", "A lake in an ice-cut hollow");
            case PERMEABLE -> tr("高渗岩层上的干冰斗", "A permeable dry cirque");
            case WATER_DEFICIT -> tr("水量亏损的冰斗", "A cirque with a water deficit");
            case INFILLED -> tr("沉积填满的冰斗", "An infilled cirque");
            case UNRESOLVED -> tr("未证实出口的冰斗", "An unconfirmed spillway");
            case SMALL_POCKET -> tr("浅岩洼", "A shallow pocket");
            case OPEN_BED -> tr("敞开的岩床", "An open rock bed");
            case ARID -> tr("干旱冰斗", "An arid cirque");
            case ICE_BOUND -> tr("寒冷冰斗", "A cold cirque");
            case GLACIER_FILLED -> tr("冰雪覆盖冰斗", "Ice-fed cirque");
        };
        rect(LEFT, 37, 13, 77, WATER);
        title("GEOLAB    /    ALPINE SURVEY    " + String.format(Locale.ROOT, "%02d", survey.id.formatVersion()),
                LEFT + 31, 54, 19, FAINT);
        title(name, LEFT + 29, 111, 45, INK);
        end("SEED  " + survey.id.worldSeed() + "       X  " + survey.x + "       Z  " + survey.z, RIGHT, 68, 26, INK);
        var id = survey.id;
        end(id.climateThermalCode() + "    " + id.spawnLatitudeDeg() + "°    " + id.moistureClass()
                + "    " + id.seasonCode() + "     /     " + id.mountainSkeleton().replace('_', ' '), RIGHT, 109, 19, FAINT);
    }

    private int sx(int x) { return LEFT + (int) Math.round((x - survey.minX + 0.5) * scale); }
    private int sz(int z) { return TOP + (int) Math.round((z - survey.minZ + 0.5) * scale); }
    private int h(int x, int z) {
        return survey.at(Math.clamp(x, survey.minX, survey.minX + survey.side - 1),
                Math.clamp(z, survey.minZ, survey.minZ + survey.side - 1)).top();
    }

    private static int rgb(double red, double green, double blue) {
        return Math.clamp((int) red, 0, 255) << 16 | Math.clamp((int) green, 0, 255) << 8
                | Math.clamp((int) blue, 0, 255);
    }

    private int relief(Cell c) {
        int x = c.x(), z = c.z(), y = c.top();
        double dx = (h(x + 2, z) - h(x - 2, z)) / 4.0;
        double dz = (h(x, z + 2) - h(x, z - 2)) / 4.0;
        double light = (0.49 * dx + 0.53 * dz + 0.70) / Math.sqrt(1 + dx * dx + dz * dz);
        double high = (y - survey.minTop) / (double) Math.max(1, survey.maxTop - survey.minTop);
        double sky = 0;
        for (int d = 2; d <= 32; d *= 2) sky = Math.max(sky, (h(x - d, z - d) - y) / (1.41 * d));
        double value = (0.77 + 0.30 * light - 0.14 * Math.min(1, sky * 0.6));
        if (c.depth() > 0) {
            double t = Math.exp(-c.depth() * 0.34);
            return rgb(5 + t * 60, 70 + 150 * t, 99 + 118 * t);
        }
        if (c.drainage().equals("BANK") || c.drainage().equals("UPLAND")) {
            return rgb(68 * value, 189 * value, 128 * value);
        }
        if (c.column().snowBlocks() > 0 || c.column().snowLayers() > 0 || c.column().iceThicknessBlocks() > 0) {
            return rgb(201 * value, 228 * value, 235 * value);
        }
        if (Math.floorDiv(y, 20) != Math.floorDiv(h(x - 1, z), 20)
                || Math.floorDiv(y, 20) != Math.floorDiv(h(x, z - 1), 20)) value *= 0.78;
        return rgb((138 + 97 * high) * value, (151 + 72 * high) * value, (135 + 70 * high) * value);
    }

    private void map() {
        for (int j = 0; j < survey.side; j++) for (int i = 0; i < survey.side; i++) {
            Cell c = survey.at(survey.minX + i, survey.minZ + j);
            int x = LEFT + (int) Math.round(i * scale), z = TOP + (int) Math.round(j * scale);
            rect(x, z, (int) Math.ceil(scale), (int) Math.ceil(scale), relief(c));
        }
        var oldClip = g.getClip();
        g.clipRect(LEFT, TOP, MAP, MAP);
        if (report != null && !report.outlet().isEmpty()) {
            var path = new Path2D.Double();
            for (var p : report.outlet()) {
                if (path.getCurrentPoint() == null) path.moveTo(sx(p.x()), sz(p.z()));
                else path.lineTo(sx(p.x()), sz(p.z()));
            }
            g.setStroke(new BasicStroke(8, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(PAPER));
            g.draw(path);
            g.setColor(new Color(HOT));
            g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(path);
            var first = report.outlet().getFirst();
            var last = report.outlet().getLast();
            dot(sx(last.x()), sz(last.z()), HOT, 6);
            dot(sx(first.x()), sz(first.z()), HOT, 8);
        }
        var a = survey.sectionAt(survey.section.first());
        var b = survey.sectionAt(survey.section.last());
        int xa = sx(a.x()), za = sz(a.z()), xb = sx(b.x()), zb = sz(b.z());
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[]{7, 6}, 0));
        g.setColor(new Color(PAPER));
        g.drawLine(xa, za, xb, zb);
        dot(sx(survey.x), sz(survey.z), INK, 5);
        tag("A", xa, za - 24);
        tag("B", xb, zb - 24);
        rect(LEFT + 22, TOP + 22, 49, 91, INK);
        type("N", LEFT + 46, TOP + 48, 18, PAPER, true, .5);
        line(LEFT + 46, TOP + 59, LEFT + 46, TOP + 98, PAPER, 2);
        line(LEFT + 46, TOP + 59, LEFT + 38, TOP + 74, PAPER, 2);
        line(LEFT + 46, TOP + 59, LEFT + 54, TOP + 74, PAPER, 2);
        int markerY = TOP + MAP - 46;
        rect(LEFT + 22, markerY - 28, 240, 53, INK);
        int base = LEFT + 43;
        line(base, markerY + 1, base + (int) (20 * scale), markerY + 1, PAPER, 3);
        for (int i = 0; i <= 2; i++) {
            int u = base + (int) (i * 10 * scale);
            line(u, markerY - 5, u, markerY + 7, PAPER, 2);
        }
        title("20 m", base + 124, markerY + 8, 20, PAPER);
        g.setClip(oldClip);
        label(tr("北向上 · 20 m 等高距", "North up · contours 20 m"), LEFT, 1066, 18, FAINT);
        if (resolved()) {
            legend(LEFT + 259, 1066, 0x329661,
                    tr("汇水坡面 ", "Catchment ") + report.budget().runoffAreaM2() + " m²");
            line(LEFT + 516, 1059, LEFT + 546, 1059, HOT, 4);
            label(tr("下泄路径", "Outlet route"), LEFT + 557, 1066, 18, INK);
        }
        end("A – B    " + tr("剖面", "Section"), LEFT + MAP, 1066, 18, INK);
    }

    private void dot(int x, int y, int color, int r) {
        g.setColor(new Color(PAPER));
        g.fillOval(x - r - 2, y - r - 2, 2 * r + 4, 2 * r + 4);
        g.setColor(new Color(color));
        g.fillOval(x - r, y - r, 2 * r, 2 * r);
    }

    private void tag(String text, int x, int z) {
        rect(x - 16, z - 16, 32, 32, INK);
        type(text, x, z + 7, 19, PAPER, true, .5);
    }

    private boolean resolved() {
        return report != null && !report.outlet().isEmpty();
    }

    private void metric(int x, String name, String value) {
        label(name, x, 219, 19, FAINT);
        title(value, x, 267, 35, INK);
    }

    private void summary() {
        line(PANEL, TOP, RIGHT, TOP, INK, 2);
        title(tr("实测地形柱", "Surveyed columns"), PANEL, 184, 22, INK);
        end(report == null ? "TERRAIN" : report.state().name(), RIGHT, 184, 19, WATER);
        if (resolved()) {
            metric(PANEL, tr("洼地面积", "Footprint"), number(report.footprintM2()) + " m²");
            metric(PANEL + 248, tr("蓄水量", "Water"), number(report.waterM3()) + " m³");
            metric(PANEL + 495, tr("粉砂体积", "Silt"), number(report.retainedSiltM3()) + " m³");
        } else {
            metric(PANEL, tr("最低海拔", "Minimum"), number(elevation(survey.minTop)) + " m");
            metric(PANEL + 248, tr("最高海拔", "Maximum"), number(elevation(survey.maxTop)) + " m");
            metric(PANEL + 495, tr("地形柱", "Columns"), number(survey.side * survey.side));
        }
        line(PANEL, 294, RIGHT, 294, RULE, 1);
    }

    private void legend(int x, int y, int color, String text) {
        rect(x, y - 14, 21, 14, color);
        label(text, x + 30, y, 17, FAINT);
    }

    private void section() {
        var s = survey.section;
        title("A – B     " + tr("地形剖面", "Cross-section"), PANEL, 338, 23, INK);
        end(tr("真海拔 / m", "Elevation / m"), RIGHT, 338, 17, FAINT);
        int l = PANEL + 64, r = RIGHT, t = 385, b = 690;
        int ref = resolved() ? report.spillY() : survey.at(survey.x, survey.z).top();
        int min = ref, max = ref;
        for (int i = s.first(); i <= s.last(); i++) {
            min = Math.min(min, survey.sectionAt(i).rock());
            max = Math.max(max, survey.sectionAt(i).top());
        }
        min -= 2;
        max = Math.max(max + 3, ref + 8);
        int yMin = min;
        double sy = (b - t) / (double) (max - min);
        double sx = (r - l) / (double) (s.last() - s.first() + 1);
        java.util.function.IntUnaryOperator y = value -> b - (int) Math.round((value - yMin) * sy);
        java.util.function.IntUnaryOperator x = i -> l + (int) Math.round((i - s.first()) * sx);
        rect(l, t, r - l, b - t, 0xe7ece7);
        int stride = (int) (5 * Math.ceil((max - min) / 30.0));
        for (int i = min; i <= max; i++) {
            if (elevation(i) % stride != 0) continue;
            int yy = y.applyAsInt(i);
            line(l, yy, r, yy, 0xcad5cf, 1);
            end(Integer.toString(elevation(i)), l - 10, yy + 6, 16, FAINT);
        }
        var clip = g.getClip();
        g.clipRect(l, t, r - l, b - t);
        for (int i = s.first(); i <= s.last(); i++) {
            Cell c = survey.sectionAt(i);
            int xx = x.applyAsInt(i), w = x.applyAsInt(i + 1) - xx;
            int roof = y.applyAsInt(c.top()), floor = y.applyAsInt(c.floor()), rock = y.applyAsInt(c.rock());
            rect(xx, rock, w, b - rock, ROCK);
            int fill = c.column().iceThicknessBlocks() > 0 ? 0xbcdae0
                    : c.column().depositType() == com.geolab.worldgen.geology.ScientificDepositType.ALLUVIAL_SILT
                            ? SILT : 0x9e9282;
            rect(xx, floor, w, rock - floor, fill);
            rect(xx, roof, w, floor - roof, c.depth() > 0 ? WATER : 0xc7e0e8);
            line(xx, rock, xx + w, rock, INK, 1.2f);
        }
        if (resolved()) {
            int yy = y.applyAsInt(ref);
            g.setColor(new Color(report.wet() ? 0x005064 : HOT));
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[]{7, 5}, 0));
            g.drawLine(l, yy, r, yy);
            if (s.sill() > 0) {
                int lipX = x.applyAsInt(s.sill()) + (int) (sx / 2);
                dot(lipX, yy, HOT, 6);
                line(lipX, yy - 10, lipX, t + 50, HOT, 1.5f);
                end(tr("岩槛 ", "Sill ") + elevation(ref) + " m", Math.min(r - 10, lipX + 39), t + 35, 18, INK);
            }
        }
        g.setClip(clip);
        line(l, b, r, b, INK, 1);
        label("A", l, b + 25, 17, INK);
        end("B", r, b + 25, 17, INK);
        type(tr("长度 ", "Length ") + number((s.last() - s.first()) * s.step()) + " m    /    "
                        + tr("垂直比例 ×", "Vertical scale ×") + dec(sy * s.step() / sx),
                (l + r) / 2, b + 25, 17, FAINT, false, .5);
        legend(l, 755, ROCK, tr("基岩", "Rock"));
        legend(l + 149, 755, SILT, tr("粉砂", "Silt"));
        legend(l + 291, 755, WATER, tr("水体", "Water"));
        legend(l + 454, 755, 0x9e9282, tr("其他覆盖", "Other cover"));
    }

    private void budget() {
        line(PANEL, 787, RIGHT, 787, RULE, 1);
        if (resolved()) {
            title(tr("岩槛水位下的年收支估算", "Annual balance at sill stage"), PANEL, 828, 22, INK);
            end(tr("m³ / 年", "m³ / year"), RIGHT, 828, 18, FAINT);
            var b = report.budget();
            row(874, tr("直接降水 + 坡面径流", "Precipitation + slope runoff"),
                    dec(b.precipitation()) + " + " + dec(b.runoff()));
            row(913, tr("蒸发 + 岩床潜在渗漏", "Evaporation + potential seepage"),
                    dec(b.evaporation()) + " + " + dec(b.seepage()));
            line(PANEL, 934, RIGHT, 934, RULE, 1);
            title(report.wet() ? tr("潜在溢流", "Potential overflow") : tr("假设蓄满时的净收支", "Net if filled"),
                    PANEL, 977, 22, INK);
            type((b.net() > 0 ? "+" : "") + dec(b.net()), RIGHT, 977, 29, report.wet() ? WATER : HOT, true, 1);
            double stressed = b.net() - 0.02 * b.seepage();
            String note = !report.wet() ? tr("无常年地表水。橙线为地形路径，通量是假设值。",
                    "Dry bed. The route and budget are hypothetical.")
                    : stressed < 0 ? tr("若渗漏增加 2%，年收支为 ", "With 2% more leakage, net annual balance is ")
                            + dec(stressed) + " m³"
                    : tr("出水岩槽在常水位出露，橙线为高水位下泄路径。",
                            "The exposed spillway carries potential high-stage overflow.");
            label(note, PANEL, 1024, 18, FAINT);
        } else {
            title(tr("测点信息", "Survey point"), PANEL, 828, 22, INK);
            var c = survey.at(survey.x, survey.z);
            row(878, tr("地表海拔", "Surface elevation"), elevation(c.top()) + " m");
            row(926, tr("基岩", "Rock"), c.column().surfaceBedrock().name());
            row(974, tr("地表水深", "Surface water depth"), c.depth() + " m");
            label(c.column().situationId(), PANEL, 1024, 18, FAINT);
        }
    }

    private void row(int baseline, String label, String value) {
        label(label, PANEL, baseline, 20, FAINT);
        end(value, RIGHT, baseline, 21, INK);
    }

    private void footer() {
        line(LEFT, 1093, RIGHT, 1093, RULE, 1);
        label(tr("源自游戏生成器的逐米模型投影", "Production terrain projection")
                + "    /    " + survey.side + " × " + survey.side + " m    /    " + survey.chunks + " "
                + tr("个区块", "chunks"), LEFT, 1132, 18, FAINT);
        end("GeoLab    ·    AGPL-3.0-only    /    Y + 1024 m", RIGHT, 1132, 18, FAINT);
    }
}
