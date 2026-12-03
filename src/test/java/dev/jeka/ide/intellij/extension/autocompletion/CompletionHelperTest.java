package dev.jeka.ide.intellij.extension.autocompletion;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CompletionHelperTest {

    @Test
    void atPomVariant_isSuggestedForCompleteCoordinate() {
        assertEquals("org.foo:bar:1.0@pom", CompletionHelper.atPomVariant("org.foo:bar:1.0"));
    }

    @Test
    void atPomVariant_completesPartlyTypedSuffix() {
        assertEquals("org.foo:bar:1.0@pom", CompletionHelper.atPomVariant("org.foo:bar:1.0@"));
        assertEquals("org.foo:bar:1.0@pom", CompletionHelper.atPomVariant("org.foo:bar:1.0@p"));
        assertEquals("org.foo:bar:1.0@pom", CompletionHelper.atPomVariant("org.foo:bar:1.0@pom"));
    }

    @Test
    void atPomVariant_isNotSuggestedOtherwise() {
        assertNull(CompletionHelper.atPomVariant(""));
        assertNull(CompletionHelper.atPomVariant("org.foo"));
        assertNull(CompletionHelper.atPomVariant("org.foo:bar"));
        assertNull(CompletionHelper.atPomVariant("org.foo:bar:"));
        assertNull(CompletionHelper.atPomVariant("org.foo:bar:jdk8:1.0"));
        assertNull(CompletionHelper.atPomVariant("org.foo:bar:1.0@b"));
    }

    @Test
    void versionSearchBase_dropsThePartlyTypedVersion() {
        assertEquals("org.foo:bar:", CompletionHelper.versionSearchBase("org.foo:bar:"));
        assertEquals("org.foo:bar:", CompletionHelper.versionSearchBase("org.foo:bar:4.1"));
        assertEquals("org.foo:bar:jdk8:", CompletionHelper.versionSearchBase("org.foo:bar:jdk8:4.1"));
    }

    @Test
    void newestFirst_sortsVersionsSemantically() {
        assertEquals(List.of("4.2.0", "4.2.0-RC2", "4.2.0-M1", "4.1.10", "4.1.3", "3.5.9"),
                CompletionHelper.newestFirst(List.of("3.5.9", "4.1.3", "4.2.0-M1", "4.1.10", "4.2.0-RC2", "4.2.0")));
    }
}
