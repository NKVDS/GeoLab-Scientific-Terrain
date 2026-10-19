package com.geolab.worldgen.performance;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class RegionalPlanningTraceTest {
    private static int checks;
    public static void main(String[] args) {
        var output = new ByteArrayOutputStream();
        var original = System.out;
        String property = System.getProperty("geolab.regionalPlanningTrace");
        try (var capture = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            System.clearProperty("geolab.regionalPlanningTrace");
            try (var owner = RegionalPlanningTrace.owner(73, 0, 0, "test", new Object())) {
                require(RegionalPlanningTrace.call("disabled", () -> 17) == 17, "disabled result");
            }
            require(output.size() == 0, "default off");
            System.setProperty("geolab.regionalPlanningTrace", "true");
            Supplier<Integer> task;
            try (var owner = RegionalPlanningTrace.owner(73, 1, 2, "test", new Object())) {
                try (var parent = RegionalPlanningTrace.begin("parent", "domain-a")) {
                    task = RegionalPlanningTrace.task("worker", "domain-b", () -> {
                        require(RegionalPlanningTrace.call("child", () -> 19) == 19, "nested result");
                        return 23;
                    });
                    require(CompletableFuture.supplyAsync(task).join() == 23, "worker result");
                    try {
                        RegionalPlanningTrace.call("failure", () -> { throw new IllegalStateException("expected"); });
                        throw new AssertionError("failure swallowed");
                    } catch (IllegalStateException expected) { checks++; }
                    RegionalPlanningTrace.call("after-failure", () -> 29);
                }
                RegionalPlanningTrace.call("after-parent", () -> 31);
            }
            String text = output.toString(StandardCharsets.UTF_8);
            require(text.contains("stage=worker domain=domain-b"), "worker context");
            require(text.contains("stage=child domain=domain-b"), "nested worker context");
            require(text.contains("stage=after-failure domain=domain-a"), "failure restoration");
            require(text.contains("stage=after-parent domain=region"), "parent restoration");
            require(text.contains("outcome=IllegalStateException"), "failure receipt");
            for (String line : text.lines().filter(l -> l.startsWith("REGIONAL_TRACE_SPAN ")).toList()) {
                long start = field(line, "start_ns"), end = field(line, "end_ns");
                require(end >= start && field(line, "wall_ns") == end - start, "duration");
                require(field(line, "queue_ns") >= 0 && field(line, "cpu_ns") >= -1, "cpu/queue");
            }
            int before = output.size();
            RegionalPlanningTrace.call("outside", () -> 37);
            require(output.size() == before, "owner cleaned up");
            output.reset();
            try (var owner = RegionalPlanningTrace.owner(73, 2, 2, "test", new Object())) {
                for (int i = 0; i < 1100; i++) RegionalPlanningTrace.call("bounded", () -> 41);
            }
            text = output.toString(StandardCharsets.UTF_8);
            require(text.lines().filter(l -> l.startsWith("REGIONAL_TRACE_SPAN ")).count() == 1024, "bounded rows");
            require(text.lines().filter(l -> l.startsWith("REGIONAL_TRACE_LIMIT ")).count() == 1, "one truncation marker");
        } finally {
            System.setOut(original);
            if (property == null) System.clearProperty("geolab.regionalPlanningTrace");
            else System.setProperty("geolab.regionalPlanningTrace", property);
        }
        System.out.println("RegionalPlanningTraceTest passed checks=" + checks);
    }
    private static long field(String line, String key) {
        return Long.parseLong(java.util.regex.Pattern.compile("(?:^| )" + key + "=(-?\\d+)").matcher(line).results()
                .findFirst().orElseThrow().group(1));
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
