package dev.jeka.ide.intellij.extension.projectwizard;

import com.intellij.ide.wizard.NewProjectWizardStep;
import dev.jeka.ide.intellij.common.model.JekaTemplate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.kotlin.tools.projectWizard.BuildSystemKotlinNewProjectWizard;
import org.jetbrains.kotlin.tools.projectWizard.KotlinNewProjectWizard;

/**
 * 'JeKa' build system of the Kotlin new project wizard, beside IntelliJ, Maven and Gradle.
 */
public final class JekaKotlinNewProjectWizard implements BuildSystemKotlinNewProjectWizard {

    @Override
    public @NotNull String getName() {
        return "JeKa";
    }

    @Override
    public int getOrdinal() {
        return 300;  // after Maven and Gradle
    }

    @Override
    public @NotNull NewProjectWizardStep createStep(@NotNull KotlinNewProjectWizard.Step parent) {
        return new JekaNewProjectWizardStep(parent, JekaTemplate.kotlinBuiltins());
    }

}
