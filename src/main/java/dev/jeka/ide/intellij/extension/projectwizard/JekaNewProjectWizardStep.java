package dev.jeka.ide.intellij.extension.projectwizard;

import com.intellij.ide.wizard.AbstractNewProjectWizardStep;
import com.intellij.ide.wizard.NewProjectWizardBaseData;
import com.intellij.ide.wizard.NewProjectWizardStep;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.dsl.builder.ComboBoxKt;
import com.intellij.ui.dsl.builder.HyperlinkEventAction;
import com.intellij.ui.dsl.builder.Panel;
import com.intellij.ui.dsl.builder.Row;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.model.JekaTemplate;
import dev.jeka.ide.intellij.panel.ScaffoldFormPanel;
import dev.jeka.ide.intellij.panel.TemplatesPanel;
import kotlin.Unit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.nio.file.Path;
import java.util.List;

/**
 * Step of the JeKa build system, shared by the Java and Kotlin new project wizards.
 * Name and location are provided by the parent step of the language.
 */
final class JekaNewProjectWizardStep extends AbstractNewProjectWizardStep {

    private final NewProjectWizardBaseData parent;

    private final List<JekaTemplate> templates;

    // Same width as JDK combobox of IntelliJ, Maven and Gradle build systems
    private static final int COMBO_BOX_COLUMNS = 25;

    // Max characters per line of comments, so that they fit in the wizard without enlarging it
    private static final int COMMENT_WIDTH = 60;

    private ComboBox<String> jekaVersionComboBox;

    private TemplatesPanel templatesPanel;

    private JBCheckBox simpleLayoutCheckBox;

    <P extends NewProjectWizardStep & NewProjectWizardBaseData> JekaNewProjectWizardStep(
            P parent, List<JekaTemplate> templates) {
        super(parent);
        this.parent = parent;
        this.templates = templates;
    }

    @Override
    public void setupUI(@NotNull Panel panel) {
        jekaVersionComboBox = ScaffoldFormPanel.createJekaVersionComboBox();
        templatesPanel = new TemplatesPanel(templates);
        ComboBox<JekaTemplate> templateComboBox = templatesPanel.getComboBox();

        panel.row("JeKa version:", row -> {
            ComboBoxKt.columns(row.cell(jekaVersionComboBox), COMBO_BOX_COLUMNS);
            row.contextHelp(ScaffoldFormPanel.JEKA_VERSION_HELP, "JeKa Version");
            return Unit.INSTANCE;
        });
        panel.row("Template:", row -> {
            ComboBoxKt.columns(row.cell(templateComboBox), COMBO_BOX_COLUMNS)
                    .validationOnApply((builder, comboBox) -> comboBox.getItem() == null
                            ? builder.error("You must choose a template.")
                            : null);
            row.contextHelp(ScaffoldFormPanel.TEMPLATE_HELP, "Template");
            return Unit.INSTANCE;
        });
        panel.row("", row -> {
            JEditorPane description = row.comment(descriptionOf(templateComboBox.getItem()),
                    COMMENT_WIDTH, HyperlinkEventAction.HTML_HYPERLINK_INSTANCE).getComponent();
            templateComboBox.addItemListener(event ->
                    description.setText(descriptionOf(templateComboBox.getItem())));
            return Unit.INSTANCE;
        });
        Row simpleLayoutRow = panel.row("", row -> {
            simpleLayoutCheckBox = row.checkBox(ScaffoldFormPanel.SIMPLE_LAYOUT_LABEL)
                    .comment(toHtmlLines(ScaffoldFormPanel.SIMPLE_LAYOUT_HELP), COMMENT_WIDTH,
                            HyperlinkEventAction.HTML_HYPERLINK_INSTANCE)
                    .getComponent();
            return Unit.INSTANCE;
        });
        Runnable updateSimpleLayoutRow = () -> simpleLayoutRow.visible(supportsSimpleLayout(templateComboBox.getItem()));
        updateSimpleLayoutRow.run();
        templateComboBox.addItemListener(event -> updateSimpleLayoutRow.run());
    }

    private static boolean supportsSimpleLayout(@Nullable JekaTemplate template) {
        return template != null && template.supportsSimpleLayout();
    }

    private static String descriptionOf(@Nullable JekaTemplate template) {
        if (template == null || template.getDescription() == null) {
            return "";
        }
        return toHtmlLines(template.getDescription().strip());
    }

    private static String toHtmlLines(String text) {
        return StringUtil.escapeXmlEntities(text).replace("\n", "<br/>");
    }

    @Override
    public void setupProject(@NotNull Project project) {
        Path moduleDir = Path.of(parent.getPath()).resolve(parent.getName());  // location + name
        JekaModuleBuilder builder = new JekaModuleBuilder();
        builder.setName(parent.getName());
        builder.setContentEntryPath(moduleDir.toString());
        builder.setModuleFilePath(JkExternalToolApi.getImlFile(moduleDir).toString());
        JekaModuleBuilder.ModuleData moduleData = builder.moduleData;
        moduleData.setModuleDir(moduleDir.toString());
        moduleData.setTemplate(templatesPanel.getTemplate());
        moduleData.setJekaVersion(ScaffoldFormPanel.getJekaVersion(jekaVersionComboBox));
        moduleData.setSimpleLayout(supportsSimpleLayout(templatesPanel.getTemplate())
                && simpleLayoutCheckBox.isSelected());
        moduleData.setProjectCreation(getContext().isCreatingNewProject());
        builder.commit(project);
    }

}
