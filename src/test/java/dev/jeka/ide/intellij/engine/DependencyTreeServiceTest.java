package dev.jeka.ide.intellij.engine;

import dev.jeka.ide.intellij.engine.DependencyTreeService.DependencyTrees;
import dev.jeka.ide.intellij.engine.DependencyTreeService.ResolvedDependency;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DependencyTreeServiceTest {

    // Shaped as the output of 'jeka project: depTreeAsXml'
    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?><dependencies>
                <rootDependency purpose="compile">
                    <dependency configurations="default" declaredVersion="1.6.6" moduleId="ch.qos.logback:logback-classic" resolvedVersion="1.6.6">
                        <dependency configurations="compile" declaredVersion="2.0.19" moduleId="org.slf4j:slf4j-api" resolvedVersion="2.0.20"/>
                    </dependency>
                    <dependency/>
                </rootDependency>
                <rootDependency purpose="runtime"/>
                <rootDependency purpose="test">
                    <dependency declaredVersion="1.0" evicted="true" moduleId="org.example:old" resolvedVersion="2.0"/>
                </rootDependency>
            </dependencies>
            """;

    @Test
    void parse_keepsPurposesOrderAndNesting(@TempDir Path tempDir) throws Exception {
        Path xmlFile = tempDir.resolve("deps.xml");
        Files.writeString(xmlFile, XML);

        DependencyTrees trees = DependencyTreeService.parse(xmlFile);

        assertEquals(List.of("compile", "runtime", "test"), List.copyOf(trees.byPurpose().keySet()));

        List<ResolvedDependency> compile = trees.byPurpose().get("compile");
        assertEquals(1, compile.size(), "non-module dependencies are skipped");
        ResolvedDependency logback = compile.getFirst();
        assertEquals("ch.qos.logback:logback-classic", logback.moduleId());
        assertFalse(logback.evicted());
        ResolvedDependency slf4j = logback.children().getFirst();
        assertEquals("2.0.19", slf4j.declaredVersion());
        assertEquals("2.0.20", slf4j.resolvedVersion());

        assertTrue(trees.byPurpose().get("runtime").isEmpty());
        assertTrue(trees.byPurpose().get("test").getFirst().evicted());
    }

}
