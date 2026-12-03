package dev.jeka.ide.intellij.extension.depcheck;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DependencyCoordinateCheckTest {

    @Test
    void parse_extractsModuleAndVersion() {
        assertEquals(new CheckedCoordinate("org.foo:bar", "1.0", 12, false, true), CheckedCoordinate.parse("org.foo:bar:1.0"));
        assertEquals(new CheckedCoordinate("org.foo:bar", "1.0", 12, true), CheckedCoordinate.parse("org.foo:bar:1.0@pom"));
        assertEquals(new CheckedCoordinate("org.foo:bar", "1.0", 17), CheckedCoordinate.parse("org.foo:bar:jdk8:1.0"));
        assertEquals(new CheckedCoordinate("org.foo:bar", "1.0", 17, true), CheckedCoordinate.parse("org.foo:bar::pom:1.0"));
    }

    @Test
    void parse_checksOnlyTheModuleWhenVersionCantBeChecked() {
        CheckedCoordinate moduleOnly = new CheckedCoordinate("org.foo:bar", null, -1);
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar"));
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar:"));
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar:+"));
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar:1.+"));
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar:?"));
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar:[1.0,2.0)"));
        assertEquals(moduleOnly, CheckedCoordinate.parse("org.foo:bar:latest.release"));
        assertEquals(new CheckedCoordinate("org.foo:bar", null, -1, true), CheckedCoordinate.parse("org.foo:bar:jdk8:pom:"));
    }

    @Test
    void parse_rejectsNonCoordinates() {
        assertNull(CheckedCoordinate.parse(""));
        assertNull(CheckedCoordinate.parse("libs/foo.jar"));
        assertNull(CheckedCoordinate.parse("C:\\libs\\foo.jar"));
        assertNull(CheckedCoordinate.parse("../other-project"));
        assertNull(CheckedCoordinate.parse("org.foo"));
        assertNull(CheckedCoordinate.parse(":bar:1.0"));
        assertNull(CheckedCoordinate.parse("org.foo:bar:${foo.version}"));
        assertNull(CheckedCoordinate.parse("org.foo:bar:1.0@bom"));
        assertNull(CheckedCoordinate.parse("a:b:c:d:e:f"));
    }

    @Test
    void inDepsFile_findsCoordinatesWithTheirOffsets() {
        String text = """
                # comment org.foo:ignored:1.0
                [compile]
                  org.foo:bar:1.0   # trailing comment
                !org.foo:excluded
                !! org.foo:excluded
                libs/foo.jar
                [test]
                org.junit:junit:4.13""";
        List<DependencyCoordinateAnnotator.Candidate> candidates = DependencyCoordinateAnnotator.inDepsFile(text);

        assertEquals(2, candidates.size());
        DependencyCoordinateAnnotator.Candidate first = candidates.get(0);
        assertEquals("org.foo:bar:1.0", first.range().substring(text));
        assertEquals("org.foo:bar", first.coordinate().moduleId());
        DependencyCoordinateAnnotator.Candidate second = candidates.get(1);
        assertEquals("org.junit:junit:4.13", second.range().substring(text));
    }

    @Test
    void inDepsFile_flagsTheVersionSection() {
        String text = """
                [version]
                org.foo:bom:1.0
                org.foo:other-bom:1.0@pom

                [compile]
                org.foo:bar
                """;
        List<DependencyCoordinateAnnotator.Candidate> candidates = DependencyCoordinateAnnotator.inDepsFile(text);

        assertEquals(3, candidates.size());
        assertTrue(candidates.get(0).inVersionSection());
        assertFalse(candidates.get(0).coordinate().pom());
        assertTrue(candidates.get(1).inVersionSection());
        assertTrue(candidates.get(1).coordinate().pom());
        assertFalse(candidates.get(2).inVersionSection());
    }

    @Test
    void inDepsComment_findsCoordinateWithItsOffset() {
        String comment = "//DEPS   org.foo:bar:1.0  ";
        DependencyCoordinateAnnotator.Candidate candidate = DependencyCoordinateAnnotator.inDepsComment(comment, 100);

        assertNotNull(candidate);
        assertEquals("org.foo:bar:1.0", candidate.range().shiftLeft(100).substring(comment));
        assertEquals("1.0", candidate.coordinate().version());
    }

    @Test
    void inDepsComment_ignoresOtherComments() {
        assertNull(DependencyCoordinateAnnotator.inDepsComment("// org.foo:bar:1.0", 0));
        assertNull(DependencyCoordinateAnnotator.inDepsComment("//DEPS", 0));
        assertNull(DependencyCoordinateAnnotator.inDepsComment("//DEPS libs/foo.jar", 0));
        assertNull(DependencyCoordinateAnnotator.inDepsComment("/* //DEPS org.foo:bar:1.0 */", 0));
    }

    @Test
    void result_flagsMissingOnlyWhenEveryRepositoryAnswered() {
        RepoModuleLookup.Result found = new RepoModuleLookup.Result(Set.of("1.0", "2.0"), true);
        assertFalse(found.moduleMissing());
        assertFalse(found.versionMissing("1.0"));
        assertTrue(found.versionMissing("3.0"));

        RepoModuleLookup.Result notFound = new RepoModuleLookup.Result(Set.of(), true);
        assertTrue(notFound.moduleMissing());
        assertFalse(notFound.versionMissing("1.0"));

        RepoModuleLookup.Result incomplete = new RepoModuleLookup.Result(Set.of("1.0"), false);
        assertFalse(incomplete.versionMissing("3.0"));
        assertFalse(new RepoModuleLookup.Result(Set.of(), false).moduleMissing());
    }
}
