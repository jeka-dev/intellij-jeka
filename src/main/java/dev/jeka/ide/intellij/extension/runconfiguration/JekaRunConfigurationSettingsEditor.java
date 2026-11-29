package dev.jeka.ide.intellij.extension.runconfiguration;

import com.intellij.execution.application.ApplicationConfiguration;
import com.intellij.execution.application.JavaSettingsEditorBase;
import com.intellij.execution.ui.*;
import com.intellij.openapi.module.Module;
import com.intellij.ui.EditorTextField;
import com.intellij.util.ui.UIUtil;
import dev.jeka.ide.intellij.panel.RunFormPanel;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.util.Collection;
import java.util.List;

public class JekaRunConfigurationSettingsEditor extends JavaSettingsEditorBase<ApplicationConfiguration> {

    private final RunFormPanel runFormPanel;


    public JekaRunConfigurationSettingsEditor(ApplicationConfiguration configuration) {
        super(configuration);
        runFormPanel = new RunFormPanel(this.getProject(),  "");
    }

    @Override
    public boolean isInplaceValidationSupported() {
        return true;
    }

    @Override
    protected void customizeFragments(
            List<SettingsEditorFragment<ApplicationConfiguration, ?>> fragments,
            SettingsEditorFragment<ApplicationConfiguration, ModuleClasspathCombo> moduleClasspath,
            CommonParameterFragments<ApplicationConfiguration> commonParameterFragments) {

        fragments.add(createJekaFormFragment());
        SettingsEditorFragment<ApplicationConfiguration, EditorTextField> mainClassFragment =
                createMainClass();
        fragments.add(mainClassFragment);
        DefaultJreSelector jreSelector = DefaultJreSelector.fromSourceRootsDependencies(moduleClasspath.component(),
                mainClassFragment.component());
        SettingsEditorFragment<ApplicationConfiguration, JrePathEditor> jrePath =
                CommonJavaFragments.createJrePath(jreSelector);
        moduleClasspath.addSettingsEditorListener(editor -> {
            ModuleClasspathCombo moduleClasspathCombo = (ModuleClasspathCombo) moduleClasspath.getComponent();
            Module selectedModule = moduleClasspathCombo.getSelectedModule();
            this.runFormPanel.setModule(selectedModule);
        });
        fragments.add(jrePath);

    }

    @NotNull
    private SettingsEditorFragment<ApplicationConfiguration, EditorTextField> createMainClass() {
        EditorTextField textField = new EditorTextField();
        textField.setEnabled(false);
        textField.setBackground(UIUtil.getTextFieldBackground());
        textField.setText(dev.jeka.core.tool.Main.class.getName());
        CommonParameterFragments.setMonospaced(textField);
        SettingsEditorFragment<ApplicationConfiguration, EditorTextField> mainClassFragment =
                new SettingsEditorFragment<>("mainClass", "Main class", null, textField, 20,
                        (configuration, editorTextField) -> {},
                        (configuration, editorTextField) -> {},
                        configuration -> true);
        return mainClassFragment;
    }

    private SettingsEditorFragment createJekaFormFragment() {
        SettingsEditorFragment<ApplicationConfiguration, JPanel> settingsEditorFragment =
                new SettingsEditorFragment<>("", "Jeka", null, runFormPanel.getPanel(),
                        SettingsEditorFragmentType.COMMAND_LINE,
                        (configuration, jPanel) -> {
                            runFormPanel.setCmd(configuration.getProgramParameters());
                            runFormPanel.setModule(configuration.getConfigurationModule().getModule());
                        },
                        (configuration, jPanel) -> {
                            configuration.setProgramParameters(runFormPanel.getCmd());
                        },
                        configuration -> true);
        settingsEditorFragment.setRemovable(false);
        return settingsEditorFragment;
    }

    @Override
    protected void initFragments(Collection<? extends SettingsEditorFragment<ApplicationConfiguration, ?>> settingsEditorFragments) {
        super.initFragments(settingsEditorFragments);
    }

    @Override
    public void disposeEditor() {
        super.disposeEditor();
    }
}
