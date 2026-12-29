// SPDX-License-Identifier: AGPL-3.0-only
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.tools.ToolProvider;

/**
 * Run from the project root with JDK 25. This builds only the dependency closure of
 * real model tests. No Gradle, Minecraft jars, generated sources or mock APIs.
 */
final class V6Model {
    private static final String ROOT = "com.geolab.worldgen.v6.";
    private static final List<String> TESTS = List.of(
            "V6ModularSpiAndJudgmentTreeTest", "V6PreBatchVerificationTest", "V6AlpineMainBatchVerificationTest",
            "V6AlpineGeometryRegressionTest", "modules.alpine.V6AlpineMicroformsTest",
            "modules.alpine.V6AlpineDrainageTest", "modules.alpine.V6AlpineBedrockLedgesTest",
            "V6MainCheckerIntegrityTest", "V6PreparedStrataRegressionTest", "V6DistantHorizonsGuardTest",
            "V6SavedTerrainRegressionTest", "V6ColumnMaterialTest", "V6CirqueReliefTest",
            "modules.alpine.V6CirqueBasinTest", "V6CirqueProjectionTest", "V6CirqueObservationTest");

    public static void main(String[] args) throws Exception {
        boolean survey = args.length > 0 && args[0].equals("survey");
        if (!survey && (args.length != 1 || !args[0].equals("verify"))) {
            throw new IllegalArgumentException("Run java tools/V6Model.java verify or java tools/V6Model.java survey");
        }
        var targets = survey ? List.of("survey.V6TerrainSurvey") : TESTS;
        Path output = Files.createDirectories(Path.of("build/v6-model"));
        var files = new ArrayList<String>(List.of("--release", "25", "-encoding", "UTF-8", "-d", output.toString(),
                "-sourcepath", "src/main/java" + File.pathSeparator + "src/test/java"));
        for (String test : targets) files.add("src/test/java/" + (ROOT + test).replace('.', '/') + ".java");
        var javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null || javac.run(null, null, null, files.toArray(String[]::new)) != 0) {
            throw new IllegalStateException("Failed to compile V6 model with JDK 25");
        }
        if (survey) {
            run(output, targets.getFirst(), java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        for (String test : TESTS) run(output, test);
        for (String flag : List.of("--natural", "--drainage", "--portals")) {
            run(output, "modules.alpine.V6AlpineMicroformsTest", flag);
        }
        System.out.println("V6_MODEL_OK runs=" + (TESTS.size() + 3) + " native=false");
    }

    private static void run(Path output, String main, String... args) throws Exception {
        var cmd = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx1536m", "-Djava.awt.headless=true", "-cp", output.toString(), ROOT + main));
        cmd.addAll(List.of(args));
        int exit = new ProcessBuilder(cmd).inheritIO().start().waitFor();
        if (exit != 0) throw new IllegalStateException(main + " exited with " + exit);
    }
}
