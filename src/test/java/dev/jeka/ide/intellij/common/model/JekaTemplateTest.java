package dev.jeka.ide.intellij.common.model;

import dev.jeka.core.api.utils.JkUtilsString;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JekaTemplateTest {

    @Test
    void simpleLayout_isAddedToProjectTemplatesOnly() {
        JekaTemplate springboot = JekaTemplate.springbootProject();
        assertTrue(springboot.supportsSimpleLayout());
        assertEquals(List.of("-cp=dev.jeka:springboot-plugin", "project:", "scaffold", "scaffold.jekaVersion=0.11.72",
                        "layout.style=SIMPLE", "layout.mixSourcesAndResources=true", "springboot:"),
                args(springboot.resolvedCommand("0.11.72", true)));
        assertEquals(List.of("-cp=dev.jeka:springboot-plugin", "project:", "scaffold", "scaffold.jekaVersion=0.11.72",
                        "springboot:"),
                args(springboot.resolvedCommand("0.11.72", false)));

        JekaTemplate script = JekaTemplate.script();
        assertFalse(script.supportsSimpleLayout());
        assertEquals(List.of("base:", "scaffold", "scaffold.jekaVersion=NO"), args(script.resolvedCommand(null, true)));
    }

    private static List<String> args(String command) {
        return List.of(JkUtilsString.parseCommandline(command));
    }

}
