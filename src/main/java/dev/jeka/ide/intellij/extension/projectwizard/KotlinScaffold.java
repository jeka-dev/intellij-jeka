package dev.jeka.ide.intellij.extension.projectwizard;

import dev.jeka.core.api.utils.JkUtilsPath;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.common.model.JekaTemplate.KotlinSample;
import org.jetbrains.kotlin.tools.projectWizard.BuildSystemKotlinNewProjectWizard;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Switches a project scaffolded by JeKa to Kotlin: JeKa only generates Java sample code, and the Kotlin plugin
 * of JeKa doesn't contribute to scaffolding.
 * <p>
 * Configures the JeKa Kotlin plugin in jeka.properties, and replaces the Java sample code with Kotlin one.
 */
final class KotlinScaffold {

    private static final String KOTLIN_PLUGIN = "dev.jeka:kotlin-plugin";

    private static final String CLASSPATH_PROP = "jeka.classpath=";

    private static final String APP_PACKAGE = "app";

    private static final Map<KotlinSample, Map<String, String>> MAIN_SAMPLES = Map.of(
            KotlinSample.APP, Map.of("Main", """
                    package app

                    fun main() {
                        println("Hello World!")
                    }
                    """),
            KotlinSample.SPRINGBOOT, Map.of(
                    "Application", """
                    package app

                    import org.springframework.boot.autoconfigure.SpringBootApplication
                    import org.springframework.boot.runApplication

                    @SpringBootApplication
                    class Application

                    fun main(args: Array<String>) {
                        runApplication<Application>(*args)
                    }
                    """,
                    "Controller", """
                    package app

                    import org.springframework.web.bind.annotation.GetMapping
                    import org.springframework.web.bind.annotation.RestController

                    @RestController
                    class Controller {

                        @GetMapping("/")
                        fun helloWorld(): String = "Hello World"

                    }
                    """));

    private static final Map<KotlinSample, Map<String, String>> TEST_SAMPLES = Map.of(
            KotlinSample.APP, Map.of("MainTest", """
                    package app

                    import org.junit.jupiter.api.Test

                    class MainTest {

                        @Test
                        fun dummyTest() {
                        }

                    }
                    """),
            KotlinSample.SPRINGBOOT, Map.of("ControllerIT", """
                    package app

                    import org.junit.jupiter.api.Test
                    import org.springframework.beans.factory.annotation.Autowired
                    import org.springframework.boot.test.context.SpringBootTest
                    import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
                    import org.springframework.test.web.servlet.MockMvc
                    import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    import org.springframework.test.web.servlet.result.MockMvcResultMatchers

                    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
                    @AutoConfigureMockMvc
                    class ControllerIT {

                        @Autowired
                        private lateinit var mvc: MockMvc

                        @Test
                        fun helloWorld() {
                            mvc.perform(MockMvcRequestBuilders.get("/"))
                                .andExpect(MockMvcResultMatchers.status().`is`(200))
                        }

                    }
                    """));

    private KotlinScaffold() {
    }

    static void apply(Path moduleDir, KotlinSample sample, boolean simpleLayout) {
        configureKotlinPlugin(moduleDir.resolve(JkConstants.PROPERTIES_FILE), sample, simpleLayout);
        Path javaMainDir = moduleDir.resolve(simpleLayout ? "src" : "src/main/java");
        Path javaTestDir = moduleDir.resolve(simpleLayout ? "test" : "src/test/java");
        Path kotlinMainDir = moduleDir.resolve(simpleLayout ? "src" : "src/main/kotlin");
        Path kotlinTestDir = moduleDir.resolve(simpleLayout ? "test" : "src/test/kotlin");
        replaceSamples(javaMainDir, kotlinMainDir, MAIN_SAMPLES.get(sample));
        replaceSamples(javaTestDir, kotlinTestDir, TEST_SAMPLES.get(sample));
        if (!simpleLayout) {
            deleteIfEmpty(javaMainDir);
            deleteIfEmpty(javaTestDir);
        }
    }

    private static void configureKotlinPlugin(Path jekaProperties, KotlinSample sample, boolean simpleLayout) {
        List<String> lines = new ArrayList<>(readLines(jekaProperties));
        boolean classpathFound = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.startsWith(CLASSPATH_PROP)) {
                classpathFound = true;
                if (!line.contains(KOTLIN_PLUGIN)) {
                    lines.set(i, CLASSPATH_PROP + KOTLIN_PLUGIN + " " + line.substring(CLASSPATH_PROP.length()).trim());
                }
            }
        }
        lines.add("");
        if (!classpathFound) {
            lines.add(CLASSPATH_PROP + KOTLIN_PLUGIN);
        }
        lines.add("jeka.kotlin.version=" + BuildSystemKotlinNewProjectWizard.DEFAULT_KOTLIN_VERSION);
        lines.add("@kotlin=on");
        if (sample == KotlinSample.SPRINGBOOT) {
            lines.add("@kotlin.preset.0=SPRING");  // makes Spring annotated classes open
        }
        if (simpleLayout) {
            lines.add("@kotlin.sourceDir=src");
            lines.add("@kotlin.testSourceDir=test");
        }
        write(jekaProperties, String.join("\n", lines) + "\n");
    }

    // Replaces the Java classes of the sample package by Kotlin ones of the same name
    private static void replaceSamples(Path javaDir, Path kotlinDir, Map<String, String> kotlinSamples) {
        Path javaPackageDir = javaDir.resolve(APP_PACKAGE);
        Path kotlinPackageDir = kotlinDir.resolve(APP_PACKAGE);
        JkUtilsPath.createDirectories(kotlinPackageDir);
        kotlinSamples.forEach((className, content) -> {
            JkUtilsPath.deleteIfExists(javaPackageDir.resolve(className + ".java"));
            Path kotlinFile = kotlinPackageDir.resolve(className + ".kt");
            if (!Files.exists(kotlinFile)) {
                write(kotlinFile, content);
            }
        });
        deleteIfEmpty(javaPackageDir);
    }

    private static void deleteIfEmpty(Path dir) {
        try (var children = Files.list(dir)) {
            if (children.findAny().isEmpty()) {
                Files.delete(dir);
            }
        } catch (IOException e) {
            // missing or not empty: keep it
        }
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Path file, String content) {
        try {
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

}
