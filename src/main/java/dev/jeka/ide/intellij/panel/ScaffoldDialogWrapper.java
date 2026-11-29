package dev.jeka.ide.intellij.panel;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import dev.jeka.ide.intellij.common.JekaDistribution;
import dev.jeka.ide.intellij.common.model.JekaTemplate;
import dev.jeka.ide.intellij.engine.JekaCommandRunner;
import dev.jeka.ide.intellij.extension.toolwindow.JekaConsoleToolWindowFactory;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.JekaExplorerToolWindowFactory;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.List;

public class ScaffoldDialogWrapper extends DialogWrapper {

    private VirtualFile moduleDir;

    private Project project;

    private ScaffoldFormPanel scaffoldFormPanel;

    private Module existingModule;

    public ScaffoldDialogWrapper(Project project, VirtualFile moduleDir, Module existingModule) {
        super(project, true);
        this.project = project;
        this.moduleDir = moduleDir;
        this.existingModule = existingModule;
        this.init();
        setTitle("Create Jeka files");
    }

    @Nullable
    @Override
    protected JComponent createCenterPanel() {
        scaffoldFormPanel = ScaffoldFormPanel.of(project, true);
        scaffoldFormPanel.getPanel().setPreferredSize(new Dimension(0, 400));
        return scaffoldFormPanel.getPanel();
    }

    @Override
    protected void doOKAction() {
        ApplicationManager.getApplication().invokeAndWait(() -> {
            FileDocumentManager.getInstance().saveAllDocuments();
            JekaCommandRunner jekaCommandRunner = JekaCommandRunner.getInstance(project);
            JekaTemplate jekaTemplate = scaffoldFormPanel.getTemplate();
            boolean createJekaSrcAsModule = hasMvnOrGrade(moduleDir);
            if (createJekaSrcAsModule) {
                String projectBaseDir = project.getBasePath();
                String jekaSrcModulePrefix = "";
                if (!moduleDir.toNioPath().toString().equals(projectBaseDir)) {
                    jekaSrcModulePrefix = moduleDir.getName() + "-";
                }
                jekaTemplate.setJekaPropsContent(jekaTemplate.getJekaPropsContent() +
                        "\n@intellij.imlFile=jeka-src/.idea/" + jekaSrcModulePrefix + "jeka-src.iml");
            }
            String templateCmd = jekaTemplate.resolvedCommand("", scaffoldFormPanel.isSimpleLayout());
            jekaCommandRunner.scaffoldModule(
                    moduleDir.toNioPath(),
                    JekaDistribution.ofBaseDir(moduleDir.toNioPath()),
                    existingModule,
                    templateCmd);
            ScaffoldDialogWrapper.this.close(0);

            ToolWindowManager.getInstance(project)
                    .invokeLater(() -> {
                        ToolWindow toolWindow = ToolWindowManager.getInstance(project)
                                .getToolWindow(JekaConsoleToolWindowFactory.ID);
                        if (toolWindow != null) {
                            toolWindow.setAvailable(true);
                            toolWindow.show();
                        }
                        toolWindow = ToolWindowManager.getInstance(project)
                                .getToolWindow(JekaExplorerToolWindowFactory.ID);
                        if (toolWindow != null) {
                            toolWindow.setAvailable(true);
                            toolWindow.show();
                        }
                    });
        });
    }

    private static boolean hasMvnOrGrade(VirtualFile dir) {
        List<String> childNames = Arrays.stream(dir.getChildren())
                .map(VirtualFile::getName)
                .toList();
        return childNames.contains("pom.xml") || childNames.contains("build.gradle")
                || childNames.contains("gradle.build.kts");
    }

}
