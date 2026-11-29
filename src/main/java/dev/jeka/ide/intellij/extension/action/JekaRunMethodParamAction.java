package dev.jeka.ide.intellij.extension.action;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import dev.jeka.ide.intellij.panel.RunDialogWrapper;
import org.jetbrains.annotations.NotNull;

public class JekaRunMethodParamAction extends AnAction {

    private final boolean debug;

    private final boolean allChildren;

    private JekaRunMethodParamAction(String name, boolean debug, boolean allChildren) {
        super(name,name,
                debug ? AllIcons.Actions.StartDebugger : AllIcons.RunConfigurations.TestState.Run);
        this.debug = debug;
        this.allChildren = allChildren;
    }

    public static JekaRunMethodParamAction of(boolean debug, boolean allChildren) {
        String name = JekaRunMethodAction.name(debug, allChildren) + " ...";
        return new JekaRunMethodParamAction(name, debug, allChildren);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        ApplicationManager.getApplication().runReadAction(() -> {
            JekaRunMethodAction.CallContext callContext = JekaRunMethodAction.getCallContext(event.getProject(),
                    event.getDataContext(), allChildren);
            String configurationName = callContext.toConfigName();
            RunDialogWrapper runDialogWrapper = new RunDialogWrapper(callContext.getModule(), debug, callContext.cmd(),
                    configurationName);
            runDialogWrapper.show();
        });
    }

}
