package dev.jeka.ide.intellij.extension.projectwizard;

import dev.jeka.ide.intellij.common.model.JekaTemplate.KotlinSample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KotlinScaffoldTest {

    @Test
    void springboot_standardLayout(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("jeka.properties"), "jeka.classpath=dev.jeka:springboot-plugin\n@springboot=on\n");
        for (String file : new String[] {"src/main/java/app/Application.java", "src/main/java/app/Controller.java",
                "src/test/java/app/ControllerIT.java"}) {
            Files.createDirectories(dir.resolve(file).getParent());
            Files.writeString(dir.resolve(file), "java");
        }

        KotlinScaffold.apply(dir, KotlinSample.SPRINGBOOT, false);

        String props = Files.readString(dir.resolve("jeka.properties"));
        assertTrue(props.contains("jeka.classpath=dev.jeka:kotlin-plugin dev.jeka:springboot-plugin\n"), props);
        assertTrue(props.contains("@kotlin=on") && props.contains("@kotlin.preset.0=SPRING")
                && props.contains("jeka.kotlin.version="), props);
        assertTrue(Files.exists(dir.resolve("src/main/kotlin/app/Application.kt")));
        assertTrue(Files.exists(dir.resolve("src/main/kotlin/app/Controller.kt")));
        assertTrue(Files.exists(dir.resolve("src/test/kotlin/app/ControllerIT.kt")));
        assertFalse(Files.exists(dir.resolve("src/main/java")), "empty Java dirs are removed");
        assertFalse(Files.exists(dir.resolve("src/test/java")));
    }

    @Test
    void app_simpleLayout(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("jeka.properties"), "jeka.kbean.default=project\n");
        Files.createDirectories(dir.resolve("src/app"));
        Files.createDirectories(dir.resolve("test/app"));
        Files.writeString(dir.resolve("src/app/Main.java"), "java");
        Files.writeString(dir.resolve("test/app/MainTest.java"), "java");

        KotlinScaffold.apply(dir, KotlinSample.APP, true);

        String props = Files.readString(dir.resolve("jeka.properties"));
        assertTrue(props.contains("jeka.classpath=dev.jeka:kotlin-plugin\n"), props);
        assertTrue(props.contains("@kotlin.sourceDir=src") && props.contains("@kotlin.testSourceDir=test"), props);
        assertFalse(props.contains("preset"), props);
        assertTrue(Files.exists(dir.resolve("src/app/Main.kt")));
        assertFalse(Files.exists(dir.resolve("src/app/Main.java")));
        assertTrue(Files.exists(dir.resolve("test/app/MainTest.kt")));
    }

}
