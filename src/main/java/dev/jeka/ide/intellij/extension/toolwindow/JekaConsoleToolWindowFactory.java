package dev.jeka.ide.intellij.extension.toolwindow;

import com.intellij.execution.filters.TextConsoleBuilder;
import com.intellij.execution.filters.TextConsoleBuilderFactory;
import com.intellij.execution.ui.ConsoleView;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowFactory;
import com.intellij.ui.content.Content;
import com.intellij.ui.content.ContentManager;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.JekaExplorerToolWindowFactory;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;

/**
 * @author Jerome Angibaud
 */
public class JekaConsoleToolWindowFactory implements ToolWindowFactory, DumbAware {

    public static final String ID = "Jeka console";

    private static final Logger LOGGER = Logger.getInstance(JekaConsoleToolWindowFactory.class);

    @Override
    public void createToolWindowContent(@NotNull Project project, @NotNull ToolWindow toolWindow) {
        final ContentManager contentManager = toolWindow.getContentManager();
        Content content = contentManager
                .getFactory()
                .createContent(getConsoleView(project).getComponent(), "", false);
        contentManager.addContent(content);
    }

    @Override
    public boolean shouldBeAvailable(@NotNull Project project) {
        return JekaExplorerToolWindowFactory.hasJekaModules(project);
    }

    public static ConsoleView getConsoleView(Project project) {
        ConsoleView consoleView = null;
        try {
            consoleView = project.getService(JekaConsoleViewService.class).getConsoleView();
        } catch (com.intellij.serviceContainer.AlreadyDisposedException e) {
            LOGGER.warn("Jeka console view already disposed for project " + project.getName(), e);
        }
        if (consoleView == null && !project.isDisposed()) {
            consoleView = createConsoleView(project);
            project.getService(JekaConsoleViewService.class).setConsoleView(consoleView);
        }
        return consoleView;
    }


    private static ConsoleView createConsoleView(Project project) {
        TextConsoleBuilderFactory factory = TextConsoleBuilderFactory.getInstance();
        TextConsoleBuilder builder = factory.createBuilder(project);
        ConsoleView consoleView = builder.getConsole();
        Disposer.register(project, consoleView);
        return consoleView;
    }


    @Service
    private static final class JekaConsoleViewService implements Disposable {

        @Getter
        @Setter
        private ConsoleView consoleView;

        @Override
        public void dispose() {
            consoleView = null;
        }
    }
}
