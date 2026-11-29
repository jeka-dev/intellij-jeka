package dev.jeka.ide.intellij.extension.projectwizard;

import com.intellij.ide.projectWizard.ProjectSettingsStep;
import com.intellij.ide.util.projectWizard.ModuleBuilder;
import com.intellij.ide.util.projectWizard.ModuleWizardStep;
import com.intellij.ide.util.projectWizard.WizardContext;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.module.JavaModuleType;
import com.intellij.openapi.module.ModifiableModuleModel;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleType;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.util.NlsContexts;
import dev.jeka.core.api.utils.JkUtilsPath;
import dev.jeka.core.tool.JkConstants;
import com.intellij.openapi.vfs.LocalFileSystem;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.JekaDistribution;
import dev.jeka.ide.intellij.common.model.JekaTemplate;
import dev.jeka.ide.intellij.engine.JekaCommandRunner;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ExplorerTreeService;
import icons.JekaIcons;
import lombok.Data;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.function.Consumer;

/**
 * Creates JeKa modules, for the JeKa build system of the Java generator (see {@link JekaJavaNewProjectWizard}).
 * Registered as a generator too, only to tell users that the wizard has moved there.
 */
public class JekaModuleBuilder extends ModuleBuilder {

    // Minimal Java module, completed by JeKa sync once the project is scaffolded
    private static final String NAKED_IML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <module type="JAVA_MODULE" version="4">
              <component name="NewModuleRootManager" inherit-compiler-output="true">
                <exclude-output />
                <content url="file://$MODULE_DIR$" />
                <orderEntry type="inheritedJdk" />
                <orderEntry type="sourceFolder" forTests="false" />
              </component>
            </module>
            """;

    final ModuleData moduleData = new ModuleData();

    JekaModuleBuilder() {
        this.addListener(this::moduleCreated);
    }

    // Projects are now created from the Java generator (see JekaJavaNewProjectWizard): this one only says so
    @Override
    public @Nullable ModuleWizardStep getCustomOptionsStep(WizardContext context, Disposable parentDisposable) {
        return new JekaWizardMovedStep();
    }

    @Override
    public @NotNull List<Class<? extends ModuleWizardStep>> getIgnoredSteps() {
       return List.of(ProjectSettingsStep.class);
    }

    @Override
    public ModuleType<?> getModuleType() {
        return null;
    }

    @Override
    public @NlsContexts.DetailedDescription String getDescription() {
        return "Module built with Jeka";
    }

    @Override
    public boolean canCreateModule() {
        return true;
    }

    @Override
    public String getPresentableName() {
        return "Jeka";
    }

    @Override
    public String getParentGroup() {
        return JavaModuleType.JAVA_GROUP;
    }

    @Override
    public Icon getNodeIcon() {
        return JekaIcons.JEKA_GROUP_ACTION;
    }

    @Override
    public String getName() {
        return "Jeka";
    }

    @Override
    public int getWeight() {
        return 2;
    }

    @Override
    public @Nullable @NonNls String getBuilderId() {
        return this.getClass().getName();
    }

    @Override
    public Module createModule(ModifiableModuleModel model) throws ConfigurationException, IOException {
        Path moduleDir = Paths.get(moduleData.moduleDir);
        Path imlFile = JkExternalToolApi.getImlFile(moduleDir);

        // Load the module from an actual .iml file. If the file does not exist yet, IntelliJ creates a module
        // that is not bound to it: the .iml generated later by JeKa sync would be ignored until the project
        // is reopened, and IntelliJ would save the .iml without the JDK and dependencies.
        if (!Files.exists(imlFile)) {
            JkUtilsPath.createDirectories(imlFile.getParent());
            JkUtilsPath.write(imlFile, NAKED_IML.getBytes(StandardCharsets.UTF_8));
            LocalFileSystem.getInstance().refreshAndFindFileByNioFile(imlFile);
        }

        // force Toolwindow activation as it detect early that's a JeKa project
        JkUtilsPath.createDirectories(moduleDir);
        JkUtilsPath.createFile(moduleDir.resolve(JkConstants.PROPERTIES_FILE));

        // Sometimes, at project creation this
        if (moduleData.isProjectCreation()) {
            createModulesXml(moduleDir);
        }

        Module module = model.loadModule(imlFile);
        setupModule(module);
        return module;

    }

    private void moduleCreated(@NotNull Module module) {
        Path moduleDir = Paths.get(moduleData.moduleDir);
        JkUtilsPath.createDirectories(moduleDir);

        String version = moduleData.jekaVersion;
        JekaDistribution jekaDistribution = JekaDistribution.ofVersion(version);
        JekaCommandRunner.getInstance(module.getProject()).scaffoldModule(
                moduleDir,
                jekaDistribution,
                null,
                moduleData.template.resolvedCommand(version, moduleData.simpleLayout),
                kotlinScaffold(moduleData)
        );
        module.getProject().getService(ExplorerTreeService.class).reloadAndRefresh();
    }

    // Kotlin templates are scaffolded as Java projects, then switched to Kotlin
    private static Consumer<Path> kotlinScaffold(ModuleData moduleData) {
        JekaTemplate.KotlinSample kotlinSample = moduleData.template.getKotlinSample();
        if (kotlinSample == null) {
            return null;
        }
        return moduleDir -> KotlinScaffold.apply(moduleDir, kotlinSample, moduleData.simpleLayout);
    }

    @Data
    static class ModuleData {

        private boolean valid = true;

        private String moduleDir;

        private JekaTemplate template;

        private String jekaVersion;

        private boolean simpleLayout;

        private boolean projectCreation; // vs module creation
    }

    private void createModulesXml(Path baseDir) {
        String content = """
                <?xml version="1.0" encoding="UTF-8"?>
                <project version="4">
                  <component name="ProjectModuleManager">
                    <modules>
                    </modules>
                  </component>
                </project>
                """;
        Path path = baseDir.resolve(".idea/modules.xml");
        JkUtilsPath.createDirectories(path.getParent());
        JkUtilsPath.write(path, content.getBytes(StandardCharsets.UTF_8));

        String miscContent = """
                <?xml version="1.0" encoding="UTF-8"?>
                <project version="4">
                  <component name="ProjectRootManager" version="2" languageLevel="JDK_21" default="true" project-jdk-name="jeka-temurin-21" project-jdk-type="JavaSDK">
                    <output url="file://$PROJECT_DIR$/out" />
                  </component>
                </project>
                """;
        JkUtilsPath.write(baseDir.resolve(".idea/misc.xml"), miscContent.getBytes(StandardCharsets.UTF_8));
    }

}
