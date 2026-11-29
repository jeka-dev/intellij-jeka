package dev.jeka.ide.intellij.extension.toolwindow.explorer;

import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentManager;
import dev.jeka.ide.intellij.common.ModuleHelper;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;

public class JekaExplorerToolWindowFactory implements ToolWindowFactory, DumbAware {

    public static final String ID = "Jeka";

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        JekaExplorerPanel panel = new JekaExplorerPanel(project);
        final ContentManager contentManager = toolWindow.getContentManager();
        Content content = contentManager.getFactory().createContent(panel, "", false);
        toolWindow.getContentManager().addContent(content);
    }

    @Override
    public boolean shouldBeAvailable(@NotNull Project project) {
        return hasJekaModules(project);
    }

    public static boolean hasJekaModules(@NotNull Project project) {
        ModuleManager moduleManager = ModuleManager.getInstance(project);
        return Arrays.stream(moduleManager.getModules()).anyMatch(ModuleHelper::isJekaModule);
    }


}
