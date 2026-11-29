package dev.jeka.ide.intellij.panel;

import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.ui.EditorTextField;
import com.intellij.util.textCompletion.TextFieldWithCompletion;
import com.intellij.util.ui.FormBuilder;
import dev.jeka.ide.intellij.extension.autocompletion.JekaCmdCompletionProvider;
import lombok.Getter;

import javax.swing.*;
import java.awt.*;

public class RunFormPanel {

    @Getter
    private JPanel panel;

    private final Project project;

    private final EditorTextField cmdEditorTextField;

    private JekaCmdCompletionProvider completionProvider;


    public RunFormPanel(Project project, String originalCommand) {
        this.project = project;
        completionProvider = new JekaCmdCompletionProvider();
        cmdEditorTextField = textFieldWithCompletion();
        cmdEditorTextField.setText(originalCommand);
        this.panel = panel();
    }

    private TextFieldWithCompletion textFieldWithCompletion() {
        return new TextFieldWithCompletion(project, completionProvider, "",
                true,
                true,
                true);
    }

    public String getCmd() {
        return cmdEditorTextField.getText();
    }

    public void setCmd(String cmd) {
        cmdEditorTextField.setText(cmd);
    }

    public void setModule(Module module) {
        completionProvider.setModule(module);
    }

    private JPanel panel() {
        JPanel result = FormBuilder.createFormBuilder()
                .addLabeledComponent("Cmd arguments:", cmdEditorTextField, true)
                .getPanel();
        result.setMinimumSize(new Dimension(400, 0));
        result.setMaximumSize(new Dimension(600, 0));
        return result;
    }


}
