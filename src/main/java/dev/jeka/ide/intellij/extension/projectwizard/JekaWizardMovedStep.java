package dev.jeka.ide.intellij.extension.projectwizard;

import com.intellij.ide.util.projectWizard.ModuleWizardStep;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.ui.components.JBLabel;
import com.intellij.util.ui.JBUI;

import javax.swing.*;
import java.awt.*;

/**
 * Step of the former 'Jeka' generator, telling that JeKa projects are now created from the Java and Kotlin generators.
 */
class JekaWizardMovedStep extends ModuleWizardStep {

    private static final String MESSAGE = """
            <html>
            <b>The JeKa wizard has moved.</b><br/><br/>
            Select <b>Java</b> or <b>Kotlin</b> on the left, then <b>JeKa</b> as <i>Build system</i>.
            </html>
            """;

    private final JPanel panel = new JPanel(new BorderLayout());

    JekaWizardMovedStep() {
        panel.setBorder(JBUI.Borders.empty(25));
        panel.add(new JBLabel(MESSAGE), BorderLayout.NORTH);
    }

    @Override
    public JComponent getComponent() {
        return panel;
    }

    @Override
    public void updateDataModel() {
    }

    @Override
    public boolean validate() throws ConfigurationException {
        throw new ConfigurationException("Select Java or Kotlin on the left, then JeKa as Build system.");
    }

}
