package dev.jeka.ide.intellij.extension.depcheck;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VersionProvisionTest {

    @Test
    void declaredVersions_readsTheVersionSection() {
        DeclaredVersions declared = DeclaredVersions.parse("""
                [version]
                org.foo:bar:1.0          # sets a module version
                org.wild:*:2.0
                org.boot:boot-bom:3.0@pom
                org.other:other-bom::pom:4.0

                [compile]
                org.ignored:ignored:1.0
                """);

        assertEquals(Set.of("org.foo:bar"), declared.modules());
        assertEquals(List.of(new DeclaredVersions.Bom("org.boot:boot-bom", "3.0"),
                new DeclaredVersions.Bom("org.other:other-bom", "4.0")), declared.boms());
        assertFalse(declared.uncertain());
        assertTrue(declared.sets("org.foo:bar"));
        assertTrue(declared.sets("org.wild:anything"));
        assertFalse(declared.sets("org.ignored:ignored"));
    }

    @Test
    void declaredVersions_isUncertainWithPlaceholders() {
        assertTrue(DeclaredVersions.parse("[version]\norg.foo:bar:${foo.version}").uncertain());
        assertTrue(DeclaredVersions.parse("[version]\norg.foo:bar:1.0")
                .and(DeclaredVersions.parse("[version]\n${coordinate}")).uncertain());
    }

    @Test
    void inDepsFile_flagsVersionlessDependencies() {
        String text = """
                [version]
                org.foo:bom:1.0@pom
                org.wild:*:2.0

                [compile]
                org.foo:bar
                org.foo:baz:1.0
                org.foo:qux:jdk8:
                """;
        List<DependencyCoordinateAnnotator.Candidate> candidates = DependencyCoordinateAnnotator.inDepsFile(text);

        assertEquals(List.of("org.foo:bom", "org.foo:bar", "org.foo:baz", "org.foo:qux"),
                candidates.stream().map(candidate -> candidate.coordinate().moduleId()).toList());
        assertEquals(List.of(false, true, false, true),
                candidates.stream().map(DependencyCoordinateAnnotator.Candidate::versionless).toList());
    }

    @Test
    void bomManagedModules_followsParentsPropertiesAndImports() {
        Map<String, String> poms = Map.of(
                "org.boot:boot-bom:3.0", """
                        <project xmlns="http://maven.apache.org/POM/4.0.0">
                          <parent><groupId>org.boot</groupId><artifactId>boot-parent</artifactId><version>3.0</version></parent>
                          <artifactId>boot-bom</artifactId>
                          <packaging>pom</packaging>
                          <properties><jackson.version>2.18</jackson.version></properties>
                          <dependencyManagement><dependencies>
                            <dependency><groupId>${project.groupId}</groupId><artifactId>boot-starter</artifactId><version>${project.version}</version></dependency>
                            <dependency><groupId>org.jackson</groupId><artifactId>jackson-bom</artifactId><version>${jackson.version}</version><type>pom</type><scope>import</scope></dependency>
                          </dependencies></dependencyManagement>
                        </project>""",
                "org.boot:boot-parent:3.0", """
                        <project>
                          <dependencyManagement><dependencies>
                            <dependency><groupId>org.from-parent</groupId><artifactId>inherited</artifactId><version>1</version></dependency>
                          </dependencies></dependencyManagement>
                        </project>""",
                "org.jackson:jackson-bom:2.18", """
                        <project>
                          <dependencyManagement><dependencies>
                            <dependency><groupId>org.jackson</groupId><artifactId>jackson-databind</artifactId><version>2.18</version></dependency>
                          </dependencies></dependencyManagement>
                        </project>""");
        BomManagedModules.PomSource source = (group, name, version) -> poms.get(group + ":" + name + ":" + version);

        assertEquals(Set.of("org.from-parent:inherited", "org.boot:boot-starter", "org.jackson:jackson-databind"),
                BomManagedModules.resolve("org.boot", "boot-bom", "3.0", source));
        assertTrue(BomManagedModules.isBom(poms.get("org.boot:boot-bom:3.0")));
        assertFalse(BomManagedModules.isBom(poms.get("org.jackson:jackson-bom:2.18")));
    }

    @Test
    void bomManagedModules_isUnknownWhenAnImportedPomIsMissing() {
        BomManagedModules.PomSource source = (group, name, version) -> name.equals("bom") ? """
                <project><dependencyManagement><dependencies>
                  <dependency><groupId>org.x</groupId><artifactId>missing-bom</artifactId><version>1</version><type>pom</type><scope>import</scope></dependency>
                </dependencies></dependencyManagement></project>""" : null;

        assertNull(BomManagedModules.resolve("org.x", "bom", "1", source));
        assertNull(BomManagedModules.resolve("org.x", "unknown", "1", source));
    }

    @Test
    void interpolate_resolvesNestedPlaceholders() {
        Map<String, String> properties = Map.of("a", "${b}-x", "b", "1.0");
        assertEquals("1.0-x", BomManagedModules.interpolate("${a}", properties));
        assertNull(BomManagedModules.interpolate("${unknown}", properties));
    }

    @Test
    void checkedCoordinate_skipsWildcardsAndDetectsMissingVersions() {
        assertNull(CheckedCoordinate.parse("org.wild:*:2.0"));
        assertTrue(CheckedCoordinate.hasNoVersion("org.foo:bar"));
        assertTrue(CheckedCoordinate.hasNoVersion("org.foo:bar:jdk8:"));
        assertFalse(CheckedCoordinate.hasNoVersion("org.foo:bar:1.0"));
        assertFalse(CheckedCoordinate.hasNoVersion("org.foo:bar:1.0@pom"));
    }
}
