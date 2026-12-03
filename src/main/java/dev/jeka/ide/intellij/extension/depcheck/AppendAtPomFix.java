package dev.jeka.ide.intellij.extension.depcheck;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.codeInsight.intention.PriorityAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;

/**
 * Appends '@pom' to a BOM coordinate of the [version] section, so that JeKa imports it as a BOM.
 */
class AppendAtPomFix implements IntentionAction, PriorityAction {

    private final int offset;

    AppendAtPomFix(int offset) {
        this.offset = offset;
    }

    @Override
    public @NotNull String getText() {
        return "Add @pom to import as BOM";
    }

    @Override
    public @NotNull String getFamilyName() {
        return getText();
    }

    @Override
    public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        Document document = editor == null ? null : editor.getDocument();
        return document != null && offset <= document.getTextLength();
    }

    @Override
    public void invoke(@NotNull Project project, Editor editor, PsiFile file) {
        editor.getDocument().insertString(offset, "@pom");
        PsiDocumentManager.getInstance(project).commitDocument(editor.getDocument());
    }

    @Override
    public boolean startInWriteAction() {
        return true;
    }

    @Override
    public @NotNull Priority getPriority() {
        return Priority.TOP;
    }
}
