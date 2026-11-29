package dev.jeka.ide.intellij.panel;

import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.ui.components.JBTextArea;
import dev.jeka.ide.intellij.common.model.JekaTemplate;
import dev.jeka.ide.intellij.extension.TemplatePersistentStateComponent;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class TemplatesPanel {


    private final ComboBox<JekaTemplate> templateComboBox = new ComboBox<>();

    private final JBTextArea descTextarea = new JBTextArea();

    private volatile boolean skipChange;

    @Getter
    private JComponent component;

    public TemplatesPanel() {
        this(TemplatePersistentStateComponent.getInstance().getAllTemplates());
    }

    /**
     * Proposes the specified templates.
     */
    public TemplatesPanel(List<JekaTemplate> templates) {
        this.component = component(templates);
        this.descTextarea.setOpaque(false);
        this.descTextarea.setLineWrap(true);
        this.descTextarea.setWrapStyleWord(true);
        Font font = Font.getFont("Arial");
        this.descTextarea.setFont(font);
    }

    public void setEnabled(boolean enabled) {
        templateComboBox.setEnabled(enabled);
    }

    /**
     * The template combobox, for forms laying out the template description by themselves.
     */
    public ComboBox<JekaTemplate> getComboBox() {
        return templateComboBox;
    }

    public JekaTemplate getTemplate() {
        return templateComboBox.getItem();
    }

    private JComponent component(List<JekaTemplate> templates) {
        templates.forEach(template -> this.templateComboBox.addItem(template));
        templateComboBox.addItemListener(event -> {
            if (skipChange) {
                return;
            }
            if (templateComboBox.getItem() != null) {
                this.descTextarea.setText(templateComboBox.getItem().getDescription());
            }
        });
        // Built-in templates in italic
        templateComboBox.setRenderer(new SimpleListCellRenderer<>() {
            @Override
            public void customize(@NotNull JList<? extends JekaTemplate> list, JekaTemplate value, int index,
                                  boolean selected, boolean hasFocus) {
                if (value == null) {
                    return;
                }
                setText(value.getName());
                setFont(list.getFont().deriveFont(value.isBuiltin() ? Font.ITALIC : Font.PLAIN));
            }
        });
        templateComboBox.setSelectedIndex(0);
        this.descTextarea.setText(templateComboBox.getItem().getDescription());
        JPanel panel = new JPanel();
        BorderLayout borderLayout = new BorderLayout();
        borderLayout.setVgap(15);
        panel.setLayout(borderLayout);
        panel.add(templateComboBox, BorderLayout.NORTH);
        panel.add(descTextarea, BorderLayout.CENTER);
        return panel;
    }

    void update(List<JekaTemplate> templates, JekaTemplate selectedTemplate) {
        skipChange = true;
        this.templateComboBox.removeAllItems();
        templates.forEach(template -> this.templateComboBox.addItem(template));
        skipChange = false;
        if (templates.size() > 0) {
            if (selectedTemplate == null) {
                templateComboBox.setSelectedIndex(0);
            } else {
                templateComboBox.setSelectedItem(selectedTemplate);
            }
        }
    }

}
