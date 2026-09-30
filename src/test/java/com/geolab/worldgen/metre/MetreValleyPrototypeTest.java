package com.geolab.worldgen.metre;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import static com.geolab.worldgen.metre.MetreValleyNetwork.*;

/** One native-scale stage witness. Fixed parent inputs are test data, NOT a production landform template. */
public final class MetreValleyPrototypeTest {
    private static final String HOST_ID = "h3-staging-host-20260927-v1";
    private static int assertions;
    private static final Host HOST = (x, z) -> 2540 + 230 * Math.sin(x / 1800 + .6) * Math.cos(z / 2400)
            + 145 * Math.cos(x / 870 - z / 1500);
    private static List<Node> nodes() {
        return List.of(new Node("head", new Point(-1800, 3400), 1450, 3_500_000, .72, .72, -.14),
                new Node("upper-join", new Point(-600, 1400), 1150, 2_500_000, .61, .83, .10),
                new Node("lower-join", new Point(600, -1200), 900, 3_000_000, .79, .77, -.09),
                new Node("terminal", new Point(900, -4300), 650, 4_000_000, .59, .85, .16),
                new Node("east-head", new Point(2700, 2600), 1640, 2_000_000, .88, .58, -.2),
                new Node("west-head", new Point(-3000, -1300), 1510, 2_800_000, .48, .65, .22));
    }
    private static List<Reach> reaches() {
        return List.of(new Reach("upper", "head", "upper-join", List.of(new Point(-1800, 3400),
                        new Point(-1570, 2830), new Point(-820, 2070), new Point(-600, 1400))),
                new Reach("middle", "upper-join", "lower-join", List.of(new Point(-600, 1400),
                        new Point(-500, 550), new Point(130, -230), new Point(600, -1200))),
                new Reach("lower", "lower-join", "terminal", List.of(new Point(600, -1200),
                        new Point(1240, -2090), new Point(1090, -3190), new Point(900, -4300))),
                new Reach("east", "east-head", "upper-join", List.of(new Point(2700, 2600),
                        new Point(1870, 2210), new Point(750, 1900), new Point(-600, 1400))),
                new Reach("west", "west-head", "lower-join", List.of(new Point(-3000, -1300),
                        new Point(-1770, -1610), new Point(-590, -1680), new Point(600, -1200))));
    }
    public static void main(String[] args) throws Exception {
        var n = new MetreValleyNetwork(nodes(), reaches(), Settings.prototype(), HOST_ID);
        check(Math.abs(n.contributingAreas().get("terminal") - 17_800_000) < .01, "catchment supply credited once");
        check(n.section("lower", 1).floorHalfWidthMetres() > n.section("upper", 0).floorHalfWidthMetres(),
                "shared accumulated support, not random valley width");
        check(n.section("east", 1).bedY() == n.section("middle", 0).bedY(), "shared confluence bed port");
        check(n.section("east", 1).floorHalfWidthMetres() == n.section("middle", 0).floorHalfWidthMetres(),
                "shared confluence width port");
        var reversedNodes = new ArrayList<>(nodes()); Collections.reverse(reversedNodes);
        var reversedReaches = new ArrayList<>(reaches()); Collections.reverse(reversedReaches);
        var reversed = new MetreValleyNetwork(reversedNodes, reversedReaches, Settings.prototype(), HOST_ID);
        check(n.fingerprint().equals(reversed.fingerprint()), "generation order cannot change identity");
        double minimum = Double.POSITIVE_INFINITY, maximum = Double.NEGATIVE_INFINITY;
        for (int z = -4400; z <= 3600; z += 200) for (int x = -3600; x <= 3200; x += 200) {
            Column c = n.column(x, z, HOST, HOST_ID);
            check(c.surfaceY() <= c.hostY(), "erosion cannot add material");
            check(c.equals(reversed.column(x, z, HOST, HOST_ID)), "order-independent negative and positive coordinates");
            minimum = Math.min(minimum, c.surfaceY()); maximum = Math.max(maximum, c.surfaceY());
        }
        var route = n.observeRoute(List.of("upper", "middle", "lower"), HOST, HOST_ID, 1);
        check(route.horizontalMetres() >= 6000 && route.horizontalMetres() <= 10000, "prototype route uses kilometres, not a compressed old cell");
        var erosion = n.measureErosion(-800, 1200, 16, 16, 1, HOST, HOST_ID, 256);
        check(erosion.exactColumnCount() && erosion.sampledColumns() == 256 && erosion.removedBlockEquivalent() > 0,
                "combined quantized removal witness counts each column once");
        rejects(() -> n.column(0, 0, HOST, "wrong-host"));
        rejects(() -> n.column(0, 0, (x, z) -> 5000, HOST_ID));
        rejects(() -> n.observeRoute(List.of("upper", "west"), HOST, HOST_ID, 1));
        rejects(() -> n.measureErosion(0, 0, 16, 16, 1, HOST, HOST_ID, 255));
        var zeroIce = nodes().stream().map(p -> new Node(p.id(), p.position(), p.bedY(),
                p.localAreaSquareMetres(), p.rockResistance(), 0, p.lateralContrast())).toList();
        var noIce = new MetreValleyNetwork(zeroIce, reaches(), Settings.prototype(), HOST_ID);
        check(noIce.section("upper", .5).floorHalfWidthMetres() == 0, "no historical ice does not invent a broad glacial floor");
        var wrongPorts = new ArrayList<>(reaches());
        wrongPorts.set(0, new Reach("upper", "head", "upper-join", List.of(new Point(-1800, 3399), new Point(-600, 1400))));
        rejects(() -> new MetreValleyNetwork(nodes(), wrongPorts, Settings.prototype(), HOST_ID));
        Path out = Path.of("build/metre-valley-prototype"); Files.createDirectories(out);
        render(n, out.resolve("native-metre-valley.png"));
        String report = "status=staging_geometry_only\nnetwork_fingerprint=" + n.fingerprint()
                + "\nheight_min=" + minimum + "\nheight_max=" + maximum
                + "\nroute=" + route + "\nerosion=" + erosion + "\nassertions=" + assertions
                + "\nnot_proven=approved_plan,3:2,actual_blocks,player_walk,visibility,cirques,materials,snow,release\n";
        Files.writeString(out.resolve("witness.txt"), report);
        System.out.println("METRE_VALLEY_PROTOTYPE_OK\n" + report);
    }

    private static void render(MetreValleyNetwork n, Path path) throws Exception {
        int size = 640, width = 1280, height = 780;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics(); g.setColor(new Color(18, 24, 31)); g.fillRect(0, 0, width, height);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setFont(new Font("SansSerif", Font.BOLD, 23)); g.setColor(Color.WHITE);
        g.drawString("Native-metre valley | staging geometry", 24, 36);
        g.setFont(new Font("SansSerif", Font.PLAIN, 14));
        g.drawString("Fixed parent graph is a test fixture, not a production template. No vertical stretching or summit clipping.", 24, 61);
        double worldMinX = -4200, worldMaxZ = 4100, span = 9000;
        for (int py = 0; py < size; py++) for (int px = 0; px < size; px++) {
            double x = worldMinX + px * span / size, z = worldMaxZ - py * span / size;
            double y = n.column(x, z, HOST, HOST_ID).surfaceY();
            double gx = (n.column(x + 8, z, HOST, HOST_ID).surfaceY() - y) / 8;
            double gz = (n.column(x, z + 8, HOST, HOST_ID).surfaceY() - y) / 8;
            double light = Math.max(.25, Math.min(1, .75 + .24 * (gx - gz) / Math.sqrt(1 + gx * gx + gz * gz)));
            double t = Math.max(0, Math.min(1, (y - 600) / 2400));
            int r = (int) ((68 + 151 * t) * light), green = (int) ((101 + 105 * t) * light), b = (int) ((100 + 94 * t) * light);
            image.setRGB(20 + px, 85 + py, new Color(r, green, b).getRGB());
        }
        for (Reach r : n.reaches().values()) {
            g.setColor(new Color(91, 214, 224));
            for (int i = 1; i < r.centreline().size(); i++) {
                Point a = r.centreline().get(i - 1), b = r.centreline().get(i);
                g.drawLine(20 + (int) ((a.x() - worldMinX) * size / span), 85 + (int) ((worldMaxZ - a.z()) * size / span),
                        20 + (int) ((b.x() - worldMinX) * size / span), 85 + (int) ((worldMaxZ - b.z()) * size / span));
            }
        }
        g.setColor(Color.WHITE); g.drawString("Plan view: 9 km x 9 km. Cyan = parent drainage centreline", 24, 751);
        drawSection(g, n, 700, 140, 530, 240, -3800, 3800, 1400, "Cross-section at the upper confluence (metres)");
        drawSection(g, n, 700, 460, 530, 240, -3800, 3800, -1200, "Cross-section at the lower confluence (metres)");
        g.dispose(); ImageIO.write(image, "png", path.toFile());
    }
    private static void drawSection(java.awt.Graphics2D g, MetreValleyNetwork n, int left, int top, int width,
                                    int height, double minX, double maxX, double z, String title) {
        g.setColor(Color.WHITE); g.drawString(title, left, top - 20);
        g.setColor(new Color(48, 59, 70));
        for (int y = 600; y <= 3000; y += 600) {
            int py = top + height - (int) ((y - 600) / 2600.0 * height);
            g.drawLine(left, py, left + width, py); g.drawString(Integer.toString(y), left, py - 4);
        }
        int lastHost = 0, lastSurface = 0;
        for (int i = 0; i <= width; i++) {
            double x = minX + (maxX - minX) * i / width; var c = n.column(x, z, HOST, HOST_ID);
            int host = top + height - (int) ((c.hostY() - 600) / 2600 * height);
            int surface = top + height - (int) ((c.surfaceY() - 600) / 2600 * height);
            if (i > 0) {
                g.setColor(new Color(140, 147, 154)); g.drawLine(left + i - 1, lastHost, left + i, host);
                g.setColor(new Color(91, 214, 224)); g.drawLine(left + i - 1, lastSurface, left + i, surface);
            }
            lastHost = host; lastSurface = surface;
        }
        g.setColor(Color.WHITE); g.drawString("Grey: host before erosion    Cyan: shared final bedrock", left, top + height + 24);
    }
    private static void check(boolean ok, String detail) { assertions++; if (!ok) throw new AssertionError(detail); }
    private static void rejects(Runnable action) {
        assertions++; try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid metre geometry was accepted");
    }
}
