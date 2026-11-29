package dev.jeka.ide.intellij.extension;

import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.ProjectActivity;
import dev.jeka.ide.intellij.extension.action.SyncAllAction;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ExplorerTreeService;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class JekaProjectPostStartupActivity implements ProjectActivity {

    @Nullable
    @Override
    public Object execute(@NotNull Project project, @NotNull Continuation<? super Unit> continuation) {
        DumbService.getInstance(project).waitForSmartMode();
        project.getService(ExplorerTreeService.class).reloadAndRefresh();
        project.getService(JekaSyncFloatingIconService.class);
        SyncAllAction.exec(project);
        return null;
    }
}
