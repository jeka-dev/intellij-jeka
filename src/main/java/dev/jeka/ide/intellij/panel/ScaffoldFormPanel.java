package dev.jeka.ide.intellij.panel;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.util.ui.FormBuilder;
import com.intellij.ui.ContextHelpLabel;
import com.intellij.util.ui.JBUI;
import dev.jeka.ide.intellij.common.JekaDistributions;
import dev.jeka.ide.intellij.common.model.JekaTemplate;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class ScaffoldFormPanel {

    // How many versionss to propone in the combobox
    private static final int MAX_VERSION_COUNT = 7;

    private static final String UNSPECIFIED_VERSION = "Unspecified";

    public static final String JEKA_VERSION_HELP = """
            The version of JeKa used to run this project.<br/>
            If unspecified, JeKa uses the version of the parent project or, if there is none,
            the version installed on this machine.
            """;

    public static final String SIMPLE_LAYOUT_LABEL = "Simple layout";

    // Lines are separated by '\n'
    public static final String SIMPLE_LAYOUT_HELP = """
            Code in 'src' and 'test' instead of 'src/main/java'
            and 'src/test/java', with resources beside the code.""";

    public static final String TEMPLATE_HELP =
            "Pre-configured command-line arguments to generate a customized Jeka project.";

    private final Project project;

    private final boolean showCreateStructure;

    // Only visible from scaffolding menu
    private JCheckBox generateStructureCheckBox;

    private ComboBox<String> versionsComboBox;


    private TemplatesPanel templatesPanel;

    private JCheckBox simpleLayoutCheckBox;

    @Getter
    private JPanel panel;

    public ScaffoldFormPanel(Project project, boolean showCreateStructure) {
        this.showCreateStructure = showCreateStructure;
        this.project = project;
        this.panel = panel();
    }

    public static ScaffoldFormPanel of(@Nullable Project project,  boolean showCreateStructure) {
        return new ScaffoldFormPanel(project, showCreateStructure);
    }

    private JPanel panel() {
        FormBuilder formBuilder = FormBuilder.createFormBuilder();

        // jeka-version combobox
        versionsComboBox = createJekaVersionComboBox();
        JPanel versionsPanel = withHelp(versionsComboBox, ContextHelpLabel.create("Jeka Version", JEKA_VERSION_HELP));
        formBuilder.addLabeledComponent("Jeka version:", versionsPanel);


        formBuilder.addVerticalGap(15);
        templatesPanel = new TemplatesPanel();
        JComponent templatesComponent = templatesPanel.getComponent();
        if (showCreateStructure) {
            generateStructureCheckBox = new JCheckBox();
            generateStructureCheckBox.addItemListener(item -> {
                templatesPanel.setEnabled(generateStructureCheckBox.isSelected());
                simpleLayoutCheckBox.setEnabled(generateStructureCheckBox.isSelected());
            });
            generateStructureCheckBox.setSelected(true);
            formBuilder.addLabeledComponent("Generate structure and Build class", generateStructureCheckBox);
            formBuilder.addComponentFillVertically( templatesComponent, 5);
        }
        JPanel templateLabel = withHelp(new JLabel("Template"), ContextHelpLabel.create("Template", TEMPLATE_HELP));
        formBuilder.addComponent(templateLabel);
        formBuilder.addComponentFillVertically(templatesComponent, 5);

        simpleLayoutCheckBox = new JCheckBox(SIMPLE_LAYOUT_LABEL);
        simpleLayoutCheckBox.setToolTipText("<html>" + SIMPLE_LAYOUT_HELP.replace("\n", "<br/>") + "</html>");
        updateSimpleLayoutCheckBox();
        templatesPanel.getComboBox().addItemListener(event -> updateSimpleLayoutCheckBox());
        formBuilder.addComponent(simpleLayoutCheckBox, 10);

        JPanel panel = formBuilder.getPanel();
        panel.setMinimumSize(new Dimension(600, 0));
        return panel;
    }

    private static JPanel withHelp(JComponent component, ContextHelpLabel helpLabel) {
        JPanel panel = new JPanel(new BorderLayout(JBUI.scale(5), 0));
        panel.add(component, BorderLayout.WEST);
        panel.add(helpLabel, BorderLayout.CENTER);
        return panel;
    }

    // Only shown for templates supporting it
    private void updateSimpleLayoutCheckBox() {
        JekaTemplate template = templatesPanel.getTemplate();
        simpleLayoutCheckBox.setVisible(template != null && template.supportsSimpleLayout());
    }

    public boolean isSimpleLayout() {
        return simpleLayoutCheckBox.isVisible() && simpleLayoutCheckBox.isSelected();
    }

    public String getSelectedJekaVersion() {
        return getJekaVersion(versionsComboBox);
    }

    /**
     * Creates a combobox proposing the latest JeKa versions, and 'Unspecified'.
     */
    public static ComboBox<String> createJekaVersionComboBox() {
        ComboBox<String> comboBox = new ComboBox<>();
        List<String> versions = JekaDistributions.searchVersionsSortedByDesc();
        if (versions.size() > MAX_VERSION_COUNT) {
            versions = versions.subList(0, MAX_VERSION_COUNT);
        }
        versions.forEach(comboBox::addItem);
        comboBox.addItem(UNSPECIFIED_VERSION);
        return comboBox;
    }

    /**
     * Returns the JeKa version selected in a combobox created by {@link #createJekaVersionComboBox()},
     * or null if unspecified.
     */
    public static String getJekaVersion(ComboBox<String> comboBox) {
        String value = comboBox.getItem();
        return UNSPECIFIED_VERSION.equals(value) ? null : value;
    }


    public JekaTemplate getTemplate() {
        return templatesPanel.getTemplate();
    }

}
