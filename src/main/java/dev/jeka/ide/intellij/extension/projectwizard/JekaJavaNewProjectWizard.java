package dev.jeka.ide.intellij.extension.projectwizard;

import com.intellij.ide.projectWizard.generators.BuildSystemJavaNewProjectWizard;
import com.intellij.ide.projectWizard.generators.JavaNewProjectWizard;
import com.intellij.ide.wizard.NewProjectWizardStep;
import dev.jeka.ide.intellij.extension.TemplatePersistentStateComponent;
import org.jetbrains.annotations.NotNull;

/**
 * 'JeKa' build system of the Java new project wizard, beside IntelliJ, Maven and Gradle.
 */
public final class JekaJavaNewProjectWizard implements BuildSystemJavaNewProjectWizard {

    @Override
    public @NotNull String getName() {
        return "JeKa";
    }

    @Override
    public int getOrdinal() {
        return 300;  // after Maven and Gradle
    }

    @Override
    public @NotNull NewProjectWizardStep createStep(@NotNull JavaNewProjectWizard.Step parent) {
        return new JekaNewProjectWizardStep(parent, TemplatePersistentStateComponent.getInstance().getAllTemplates());
    }

}
