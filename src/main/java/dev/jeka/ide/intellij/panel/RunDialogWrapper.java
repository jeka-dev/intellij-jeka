package dev.jeka.ide.intellij.panel;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.ui.DialogWrapper;
import dev.jeka.ide.intellij.engine.ConfigurationRunner;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;

public class RunDialogWrapper extends DialogWrapper {

    private final Module module;

    private final boolean debug;

    private RunFormPanel runFormPanel;

    private String originalCommand;

    private final String configurationName;

    public RunDialogWrapper(Module module, boolean debug, String originalCommand, @Nullable String configurationName) {
        super(module.getProject(), true);
        this.module = module;
        this.debug = debug;
        this.originalCommand = originalCommand;
        this.configurationName = configurationName;
        if (debug) {
            setTitle("Debug Jeka command");
        } else {
            setTitle("Execute Jeka command");
        }
        this.init();
    }

    @Nullable
    @Override
    protected JComponent createCenterPanel() {
        runFormPanel = new RunFormPanel(module.getProject(), originalCommand);
        runFormPanel.setModule(module);
        setOKButtonText(debug ? "Debug" : "Run");
        setOKButtonIcon(debug ? AllIcons.Actions.StartDebugger : AllIcons.Actions.Execute);
        return runFormPanel.getPanel();
    }

    @Override
    @NotNull
    protected Action[] createActions() {
        return super.createActions();
    }

    @Override
    protected void doOKAction() {
        ConfigurationRunner.run(module, configurationName, runFormPanel.getCmd(), debug);
        RunDialogWrapper.this.close(0);
    }

}
