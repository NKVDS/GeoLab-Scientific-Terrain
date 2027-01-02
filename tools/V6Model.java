// SPDX-License-Identifier: AGPL-3.0-only
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;

/**
 * Run from the project root with JDK 25. This builds only the dependency closure of
 * real model tests. No Gradle, Minecraft jars, generated sources or mock APIs.
 */
final class V6Model {
    private static final String ROOT = "com.geolab.worldgen.v6.";
    private static final String APP = "survey.SurveyApp";
    private static final List<String> TESTS = List.of(
            "V6ModularSpiAndJudgmentTreeTest", "V6PreBatchVerificationTest", "V6AlpineMainBatchVerificationTest",
            "V6RegionalLandscapeTest", "modules.alpine.V6AlpineSurfaceTest",
            "modules.alpine.V6WatershedTest",
            "modules.alpine.V6HydrographyTest",
            "modules.alpine.V6RangeNetworkTest",
            "modules.alpine.V6CatchmentJudgmentTest",
            "V6AlpineGeometryRegressionTest", "modules.alpine.V6AlpineMicroformsTest",
            "modules.alpine.V6AlpineDrainageTest", "modules.alpine.V6AlpineBedrockLedgesTest",
            "V6MainCheckerIntegrityTest", "V6PreparedStrataRegressionTest", "V6DistantHorizonsGuardTest",
            "V6SavedTerrainRegressionTest", "V6ColumnMaterialTest", "V6CirqueReliefTest",
            "modules.alpine.V6CirqueBasinTest", "V6CirqueProjectionTest", "V6CirqueObservationTest",
            "V6CirqueRunoffTest", "modules.alpine.V6IceContactTest", "survey.V6SeasonalLakeTest", "survey.IceBodyTest");

    public static void main(String[] args) throws Exception {
        boolean verify = args.length == 1 && args[0].equals("verify");
        boolean pack = args.length == 2 && args[0].equals("survey-jar");
        if (!verify && !pack && (args.length == 0 || !Set.of("ice", "ice-grid", "water", "survey", "locate", "explain", "--help").contains(args[0]))) {
            throw new IllegalArgumentException("Use java tools/V6Model.java verify, survey, water, ice, ice-grid, locate, explain or survey-jar output.jar");
        }
        var targets = verify ? TESTS : List.of(APP);
        Path output = Files.createDirectories(Path.of("build/v6-model"));
        // A new package build must never pick up stale game adapters or previous test classes.
        if (pack) output = Files.createTempDirectory(output, "survey-");
        var files = new ArrayList<String>(List.of("--release", "25", "-encoding", "UTF-8", "-d", output.toString(),
                "-sourcepath", "src/main/java" + File.pathSeparator + "src/test/java"));
        for (String test : targets) files.add("src/test/java/" + (ROOT + test).replace('.', '/') + ".java");
        var javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null || javac.run(null, null, null, files.toArray(String[]::new)) != 0) {
            throw new IllegalStateException("Failed to compile V6 model with JDK 25");
        }
        if (pack) {
            packageSurvey(output, Path.of(args[1]));
            return;
        }
        if (!verify) {
            run(output, APP, args);
            return;
        }
        for (String test : TESTS) run(output, test);
        for (String flag : List.of("--natural", "--drainage", "--portals")) {
            run(output, "modules.alpine.V6AlpineMicroformsTest", flag);
        }
        System.out.println("V6_MODEL_OK runs=" + (TESTS.size() + 3) + " native=false");
    }

    /** Ship the exact corresponding Java sources and build command with the standalone survey. */
    private static void packageSurvey(Path classes, Path destination) throws IOException {
        var sources = new TreeSet<String>();
        sources.add("tools/V6Model.java");
        sources.add("LICENSE");
        Files.createDirectories(destination.toAbsolutePath().getParent());
        try (var files = Files.walk(classes);
             var jar = new JarOutputStream(Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW))) {
            entry(jar, "META-INF/MANIFEST.MF", ("Manifest-Version: 1.0\r\nMain-Class: " + ROOT + APP
                    + "\r\nImplementation-Title: GeoLab Alpine Survey\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                String path = classes.relativize(file).toString().replace(File.separatorChar, '/');
                if (!path.endsWith(".class")) continue;
                entry(jar, path, Files.readAllBytes(file));
                String java = path.substring(0, path.indexOf('$') < 0 ? path.length() - 6 : path.indexOf('$')) + ".java";
                sources.add(Files.exists(Path.of("src/main/java", java)) ? "src/main/java/" + java : "src/test/java/" + java);
            }
            for (String source : sources) entry(jar, "source/" + source, Files.readAllBytes(Path.of(source)));
        }
        System.out.println("V6_SURVEY_JAR_OK source_files=" + sources.size() + " output=" + destination);
    }

    private static void entry(JarOutputStream jar, String name, byte[] bytes) throws IOException {
        var item = new JarEntry(name);
        item.setTimeLocal(java.time.LocalDateTime.of(2000, 1, 1, 0, 0));
        jar.putNextEntry(item);
        jar.write(bytes);
        jar.closeEntry();
    }

    private static void run(Path output, String main, String... args) throws Exception {
        var cmd = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx1536m", "-Djava.awt.headless=true", "-cp", output.toString(), ROOT + main));
        cmd.addAll(List.of(args));
        int exit = new ProcessBuilder(cmd).inheritIO().start().waitFor();
        if (exit != 0) throw new IllegalStateException(main + " exited with " + exit);
    }
}
