package dev.jeka.ide.intellij.extension;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.actionSystem.ex.ActionUtil;
import com.intellij.openapi.actionSystem.impl.SimpleDataContext;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.fileEditor.*;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.extension.action.SyncAction;
import com.intellij.util.ui.JBUI;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class JekaSyncFloatingIconService implements Disposable {

    private static final List<String> SYNC_FILES = List.of(
            JkConstants.PROPERTIES_FILE,
            "dependencies.txt",
            "jeka.project.deps"
    );


    private final Map<Editor, FloatingButton> buttons = new HashMap<>();

    public JekaSyncFloatingIconService(Project project) {
        project.getMessageBus().connect(this).subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, new FileEditorManagerListener() {
            @Override
            public void fileOpened(@NotNull FileEditorManager source, @NotNull VirtualFile file) {
                if (SYNC_FILES.contains(file.getName())) {
                    for (FileEditor fileEditor : source.getEditors(file)) {
                        if (fileEditor instanceof TextEditor textEditor) {
                            Editor editor = textEditor.getEditor();
                            attachButton(editor);
                        }
                    }
                }
            }

            @Override
            public void fileClosed(@NotNull FileEditorManager source, @NotNull VirtualFile file) {
                if (SYNC_FILES.contains(file.getName())) {
                    for (FileEditor fileEditor : source.getEditors(file)) {
                        if (fileEditor instanceof TextEditor textEditor) {
                            Editor editor = textEditor.getEditor();
                            detachButton(editor);
                        }
                    }
                }
            }
        });

        // Handle already open files
        ApplicationManager.getApplication().invokeLater(() -> {
            FileEditorManager fileEditorManager = FileEditorManager.getInstance(project);
            for (VirtualFile openFile : fileEditorManager.getOpenFiles()) {
                if (SYNC_FILES.contains(openFile.getName())) {
                    for (FileEditor fileEditor : fileEditorManager.getEditors(openFile)) {
                        if (fileEditor instanceof TextEditor textEditor) {
                            attachButton(textEditor.getEditor());
                        }
                    }
                }
            }
        });
    }

    private void attachButton(Editor editor) {
        if (buttons.containsKey(editor)) return;

        FloatingButton button = new FloatingButton(editor);
        buttons.put(editor, button);
        JComponent component = editor.getContentComponent();
        component.add(button);
        
        component.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                button.updatePosition();
            }
        });

        editor.getScrollingModel().addVisibleAreaListener(e -> button.updatePosition());

        DocumentListener listener = new DocumentListener() {
            @Override
            public void documentChanged(@NotNull DocumentEvent event) {
                button.setVisible(true);
            }
        };
        editor.getDocument().addDocumentListener(listener, this);
        
        button.updatePosition();
    }

    private void detachButton(Editor editor) {
        FloatingButton button = buttons.remove(editor);
        if (button != null) {
            JComponent component = editor.getContentComponent();
            component.remove(button);
            component.revalidate();
            component.repaint();
        }
    }

    @Override
    public void dispose() {
        for (Editor editor : new HashSet<>(buttons.keySet())) {
            detachButton(editor);
        }
        buttons.clear();
    }

    private static class FloatingButton extends JPanel {
        private final Editor editor;

        public FloatingButton(Editor editor) {
            this.editor = editor;
            setLayout(new BorderLayout());
            setOpaque(false);
            setVisible(false);

            AnAction syncAction = SyncAction.get();
            JButton button = new JButton(syncAction.getTemplatePresentation().getIcon());
            button.setToolTipText(syncAction.getTemplatePresentation().getText());
            button.setPreferredSize(new Dimension(22, 22));
            button.setBorderPainted(false);
            button.setContentAreaFilled(false);
            button.setFocusPainted(false);
            button.setCursor(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));
            button.addActionListener(e -> {
                VirtualFile file = FileDocumentManager.getInstance().getFile(editor.getDocument());
                DataContext dataContext = SimpleDataContext.builder()
                        .add(CommonDataKeys.PROJECT, editor.getProject())
                        .add(CommonDataKeys.EDITOR, editor)
                        .add(CommonDataKeys.VIRTUAL_FILE, file)
                        .build();
                AnActionEvent event = AnActionEvent.createEvent(
                        dataContext, syncAction.getTemplatePresentation().clone(),
                        "JekaEditorFloatingToolbar", ActionUiKind.NONE, null);

                ActionUtil.performAction(syncAction, event);
                FloatingButton.this.setVisible(false);
            });

            JPanel container = new JPanel(new BorderLayout()) {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setColor(getBackground());
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                    g2.dispose();
                }
            };
            container.setOpaque(false);
            container.setBackground(JBUI.CurrentTheme.ActionButton.hoverBackground());
            container.setBorder(JBUI.Borders.empty(2));
            container.add(button, BorderLayout.CENTER);

            add(container, BorderLayout.CENTER);
        }

        public void updatePosition() {
            Dimension size = getPreferredSize();
            int margin = 20;
            // Place at 90% on the right
            Rectangle visibleArea = editor.getScrollingModel().getVisibleArea();
            int x = visibleArea.x + (visibleArea.width - size.width) * 9 / 10;
            int y = visibleArea.y + margin;
            setBounds(x, y, size.width, size.height);
        }
    }
}
